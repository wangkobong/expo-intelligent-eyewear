package expo.modules.intelligenteyewear

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch

internal sealed interface DeviceState {
  val status: String
  val reason: String? get() = null
}

internal enum class ConnectionState(
  override val status: String,
  override val reason: String? = null
) : DeviceState {
  CONNECTED("connected"),
  DISCONNECTED("disconnected"),
  OS_VERSION("unsupported", "osVersion"),
  SERVICE_UNAVAILABLE("unsupported", "serviceUnavailable"),
  TIMEOUT("unknown", "timeout"),
  OBSERVATION_FAILED("unknown", "observationFailed")
}

// Expo calls and destruction can come from different threads. Only the Flow runs on Main.
internal class StateObserver(
  private val scope: CoroutineScope,
  private val source: Flow<DeviceState>,
  private val report: (String, Throwable) -> Unit,
  private val emit: (Map<String, Any>) -> Unit = {}
) {
  private val pending = mutableListOf<(Map<String, Any>?) -> Unit>()
  private var listening = false
  private var collection: Job? = null
  @Volatile private var revision = 0L
  private var connection: ConnectionUpdate? = null
  private var latest: Map<String, Any>? = null
  private var closed = false
  private var lastState: DeviceState? = null
  private val subscribers = mutableSetOf<(DeviceState) -> Unit>()

  // Internal consumers (e.g. battery) share the same SDK connection listener as JS.
  fun updates(): Flow<ConnectionUpdate> = callbackFlow {
    val forward: (DeviceState) -> Unit = { state ->
      // Invalidate old readings before notifying JS, even if Flow delivery is queued.
      val version = revision
      trySend(ConnectionUpdate(state) { revision == version })
      if (state.status == "unsupported" || state == ConnectionState.OBSERVATION_FAILED) channel.close()
    }
    synchronized(this@StateObserver) {
      if (closed) {
        channel.close()
      } else {
        subscribers.add(forward)
        lastState?.let(forward)
        start()
      }
    }
    awaitClose {
      synchronized(this@StateObserver) {
        subscribers.remove(forward)
        stopIfIdle()
      }
    }
  }

  @Synchronized
  fun read(reply: (Map<String, Any>?) -> Unit) {
    if (closed) return deliver(reply, null)
    currentResult()?.let { return deliver(reply, it) }
    pending.add(reply)
    start()
  }

  @Synchronized
  fun setListening(enabled: Boolean) {
    if (closed || listening == enabled) return
    listening = enabled
    if (enabled) {
      currentResult()?.let(::send)
      start()
    } else {
      stopIfIdle()
    }
  }

  private fun currentResult() = latest?.takeUnless { connection?.isCurrent() == false }

  private fun start() {
    if (collection != null) return
    val job = scope.launch(start = CoroutineStart.LAZY) {
      val owner = coroutineContext[Job]!!
      fun startTimeout() = launch {
        delay(5_000)
        publish(owner, ConnectionState.TIMEOUT, synchronized(this@StateObserver) { connection })
      }
      var timeout = startTimeout()
      var terminal = false
      try {
        source
          .onCompletion { cause ->
            if (cause == null && !terminal) {
              emit(ConnectionState.OBSERVATION_FAILED)
            }
          }
          .catch { error ->
            report("Device observation failed", error)
            emit(ConnectionState.OBSERVATION_FAILED)
          }
          .collect { update ->
            val snapshot = update as? ConnectionUpdate
            if (snapshot != null && !snapshot.isCurrent()) return@collect
            val state = snapshot?.value ?: update
            terminal = state.status == "unsupported" || state == ConnectionState.OBSERVATION_FAILED
            if (state === AwaitingReading) {
              synchronized(this@StateObserver) {
                if (collection === owner) {
                  connection = snapshot
                  latest = null
                  lastState = null
                }
              }
              // Keep the initial deadline. Only a new connection needs a fresh timer.
              if (!timeout.isActive) timeout = startTimeout()
            } else {
              timeout.cancel()
              publish(owner, state, snapshot)
            }
          }
      } finally {
        timeout.cancel()
        synchronized(this@StateObserver) {
          if (collection === owner) stop()
        }
      }
    }
    collection = job
    job.start()
  }

  @Synchronized
  private fun publish(owner: Job, state: DeviceState, snapshot: ConnectionUpdate? = null) {
    if (closed || collection !== owner) return
    if (snapshot != null && !snapshot.isCurrent()) return
    // XR lifecycle destruction may precede the phone's disconnect notification.
    if (lastState == ConnectionState.DISCONNECTED && state == lastState) {
      connection = snapshot
      finishReads(latest)
      stopIfIdle()
      return
    }
    if (lastState == state && currentResult() != null) return
    connection = snapshot
    lastState = state
    val result = buildMap<String, Any> {
      put("status", state.status)
      put("revision", ++revision)
      state.reason?.let { put("reason", it) }
      if (state is CapabilityReading) put("supportsVisualUi", state.supportsVisualUi)
      if (state is BatteryReading) {
        put("batteryLevel", state.batteryLevel)
        put("isCharging", state.isCharging)
      }
    }
    latest = result
    subscribers.toList().forEach { it(state) }
    finishReads(result)
    stopIfIdle()
    if (listening) send(result)
  }

  private fun send(result: Map<String, Any>) {
    try {
      emit(result)
    } catch (error: Exception) {
      report("Device event delivery failed", error)
    }
  }

  private fun deliver(reply: (Map<String, Any>?) -> Unit, result: Map<String, Any>?) {
    try {
      reply(result)
    } catch (error: Exception) {
      report("Device read delivery failed", error)
    }
  }

  private fun finishReads(result: Map<String, Any>?) {
    val replies = pending.toList()
    pending.clear()
    replies.forEach { deliver(it, result) }
  }

  private fun stopIfIdle() {
    if (!listening && pending.isEmpty() && subscribers.isEmpty()) stop()
  }

  private fun stop() {
    collection?.cancel()
    collection = null
    connection = null
    latest = null
    lastState = null
  }

  @Synchronized
  fun close() {
    closed = true
    subscribers.clear()
    listening = false
    stop()
    finishReads(null)
  }
}
