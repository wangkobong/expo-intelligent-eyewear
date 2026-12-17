package expo.modules.intelligenteyewear

import androidx.xr.projected.ProjectedDeviceController.Capability
import androidx.xr.projected.experimental.ExperimentalProjectedApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalProjectedApi::class)
class CapabilitiesTest {
  private val report: (String, Throwable) -> Unit = { _, error -> throw AssertionError(error) }
  private val connection = MutableStateFlow(ConnectionState.CONNECTED)
  private val replies = mutableListOf<Map<String, Any>?>()

  @Test fun concurrentReadsShareOneLookupAndNextReadChecksAgain() = runTest {
    val phone = StateObserver(this, connection, report)
    var calls = 0
    val capabilities = StateObserver(this, connectedStates(phone.updates()) {
      flow {
        val flags = if (++calls == 1) emptySet() else setOf(Capability.CAPABILITY_VISUAL_UI)
        emit(CapabilityReading(flags))
      }
    }, report)
    repeat(2) { capabilities.read { replies.add(it) } }
    runCurrent()
    assertEquals(1, calls)
    assertEquals(0, connection.subscriptionCount.value)
    capabilities.read { replies.add(it) }
    runCurrent()
    assertEquals(listOf(false, false, true), replies.map { it?.get("supportsVisualUi") })
    assertEquals(listOf("available", "available", "available"), replies.map { it?.get("status") })
    assertEquals(0, connection.subscriptionCount.value)
  }

  @Test fun unavailableDevicesDoNotReportFalseOrOpenAController() = runTest {
    val phone = StateObserver(this, connection, report)
    val capabilities = StateObserver(this, connectedStates(phone.updates()) {
      error("Unexpected controller lookup")
    }, report)
    for (state in listOf(ConnectionState.DISCONNECTED, ConnectionState.OS_VERSION, ConnectionState.SERVICE_UNAVAILABLE)) {
      connection.value = state
      capabilities.read { replies.add(it) }
      runCurrent()
      val result = replies.last()!!
      assertEquals(state.status, result["status"])
      assertEquals(state.reason, result["reason"])
      assertFalse(result.containsKey("supportsVisualUi"))
    }
  }

  @Test fun disconnectAndTimeoutCancelPendingLookups() = runTest {
    val phone = StateObserver(this, connection, report)
    var released = 0
    val capabilities = StateObserver(this, connectedStates(phone.updates()) {
      flow {
        try {
          awaitCancellation()
        } finally {
          released++
        }
      }
    }, report)
    capabilities.read { replies.add(it) }
    runCurrent()
    connection.value = ConnectionState.DISCONNECTED
    runCurrent()
    assertEquals("disconnected", replies.single()?.get("status"))
    connection.value = ConnectionState.CONNECTED
    capabilities.read { replies.add(it) }
    advanceTimeBy(5001)
    assertEquals("timeout", replies.last()?.get("reason"))
    assertEquals(2, released)
    assertEquals(0, connection.subscriptionCount.value)
  }
}
