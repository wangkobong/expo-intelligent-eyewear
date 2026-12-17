package expo.modules.intelligenteyewear

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch

internal data class ConnectionState(val status: String, val reason: String? = null)

// Accessed only on the module's main dispatcher. Reads share the listener's collection.
internal class ConnectionObserver(
  private val scope: CoroutineScope,
  private val source: Flow<ConnectionState>,
  private val emit: (Map<String, Any>) -> Unit
) {
  private val pending = mutableListOf<(Map<String, Any>?) -> Unit>()
  private var listening = false
  private var collection: Job? = null
  private var revision = 0L
  private var latest: Map<String, Any>? = null
  private var closed = false

  fun read(reply: (Map<String, Any>?) -> Unit) {
    if (closed || latest != null) return reply(latest)
    pending.add(reply)
    start()
  }

  fun setListening(enabled: Boolean) {
    if (closed) return
    listening = enabled
    if (enabled) start() else stopIfIdle()
  }

  private fun start() {
    if (collection != null) return
    val job = scope.launch(start = CoroutineStart.LAZY) {
      val timeout = launch {
        delay(5_000)
        publish(ConnectionState("unknown", "timeout"))
      }
      source
        .onCompletion { cause ->
          if (cause == null && latest?.get("status") != "unsupported") {
            emit(ConnectionState("unknown", "observationFailed"))
          }
        }
        .catch { emit(ConnectionState("unknown", "observationFailed")) }
        .collect { state ->
          ensureActive()
          timeout.cancel()
          publish(state)
        }
      // Unsupported or failed sources can be retried by the next explicit read.
      if (collection === coroutineContext[Job]) stop()
    }
    collection = job
    job.start()
  }

  private fun publish(state: ConnectionState) {
    if (latest?.get("status") == state.status && latest?.get("reason") == state.reason) return
    val result = buildMap<String, Any> {
      put("status", state.status)
      put("revision", ++revision)
      state.reason?.let { put("reason", it) }
    }
    latest = result
    if (listening) emit(result)
    pending.forEach { it(result) }
    pending.clear()
    stopIfIdle()
  }

  private fun stopIfIdle() {
    if (!listening && pending.isEmpty()) stop()
  }

  private fun stop() {
    collection?.cancel()
    collection = null
    latest = null
  }

  fun close() {
    closed = true
    listening = false
    stop()
    pending.forEach { it(null) }
    pending.clear()
  }
}
