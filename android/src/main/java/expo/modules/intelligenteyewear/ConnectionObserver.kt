package expo.modules.intelligenteyewear

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch

internal enum class ConnectionState(val status: String, val reason: String? = null) {
  CONNECTED("connected"),
  DISCONNECTED("disconnected"),
  OS_VERSION("unsupported", "osVersion"),
  SERVICE_UNAVAILABLE("unsupported", "serviceUnavailable"),
  TIMEOUT("unknown", "timeout"),
  OBSERVATION_FAILED("unknown", "observationFailed")
}

// Expo calls and destruction can come from different threads. Only the Flow runs on Main.
internal class ConnectionObserver(
  private val scope: CoroutineScope,
  private val source: Flow<ConnectionState>,
  private val report: (String, Throwable) -> Unit,
  private val emit: (Map<String, Any>) -> Unit
) {
  private val pending = mutableListOf<(Map<String, Any>?) -> Unit>()
  private var listening = false
  private var collection: Job? = null
  private var revision = 0L
  private var latest: Map<String, Any>? = null
  private var closed = false

  @Synchronized
  fun read(reply: (Map<String, Any>?) -> Unit) {
    if (closed || latest != null) return deliver(reply, latest)
    pending.add(reply)
    start()
  }

  @Synchronized
  fun setListening(enabled: Boolean) {
    if (closed) return
    listening = enabled
    if (enabled) start() else stopIfIdle()
  }

  private fun start() {
    if (collection != null) return
    val job = scope.launch(start = CoroutineStart.LAZY) {
      val owner = coroutineContext[Job]!!
      val timeout = launch {
        delay(5_000)
        publish(owner, ConnectionState.TIMEOUT)
      }
      var unsupported = false
      try {
        source
          .onCompletion { cause ->
            if (cause == null && !unsupported) {
              emit(ConnectionState.OBSERVATION_FAILED)
            }
          }
          .catch { error ->
            report("Connection observation failed", error)
            emit(ConnectionState.OBSERVATION_FAILED)
          }
          .collect { state ->
            unsupported = state == ConnectionState.OS_VERSION || state == ConnectionState.SERVICE_UNAVAILABLE
            timeout.cancel()
            publish(owner, state)
          }
      } finally {
        timeout.cancel()
        synchronized(this@ConnectionObserver) {
          if (collection === owner) stop()
        }
      }
    }
    collection = job
    job.start()
  }

  @Synchronized
  private fun publish(owner: Job, state: ConnectionState) {
    if (closed || collection !== owner) return
    if (latest?.get("status") == state.status && latest?.get("reason") == state.reason) return
    val result = buildMap<String, Any> {
      put("status", state.status)
      put("revision", ++revision)
      state.reason?.let { put("reason", it) }
    }
    latest = result
    finishReads(result)
    stopIfIdle()
    if (listening) {
      try {
        emit(result)
      } catch (error: Exception) {
        report("Connection event delivery failed", error)
      }
    }
  }

  private fun deliver(reply: (Map<String, Any>?) -> Unit, result: Map<String, Any>?) {
    try {
      reply(result)
    } catch (error: Exception) {
      report("Connection read delivery failed", error)
    }
  }

  private fun finishReads(result: Map<String, Any>?) {
    val replies = pending.toList()
    pending.clear()
    replies.forEach { deliver(it, result) }
  }

  private fun stopIfIdle() {
    if (!listening && pending.isEmpty()) stop()
  }

  private fun stop() {
    collection?.cancel()
    collection = null
    latest = null
  }

  @Synchronized
  fun close() {
    closed = true
    listening = false
    stop()
    finishReads(null)
  }
}
