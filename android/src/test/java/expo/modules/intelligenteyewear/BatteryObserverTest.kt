package expo.modules.intelligenteyewear

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BatteryObserverTest {
  private val connections = MutableSharedFlow<ConnectionState>()
  private val readings = MutableSharedFlow<BatteryReading>()
  private val failures = mutableListOf<Throwable>()
  private val report: (String, Throwable) -> Unit = { _, error -> failures.add(error) }
  private val events = mutableListOf<Map<String, Any>>()
  private val replies = mutableListOf<Map<String, Any>?>()

  @Test fun lateBatteryCallbackFromPreviousConnectionIsIgnored() = runTest {
    val updates = MutableSharedFlow<ConnectionUpdate>()
    val battery = StateObserver(this, updates, report) { events.add(it) }
    battery.setListening(true)
    runCurrent()
    var current = true
    updates.emit(ConnectionUpdate(BatteryReading(72, false)) { current })
    current = false
    battery.read { replies.add(it) }
    updates.emit(ConnectionUpdate(BatteryReading(71, false)) { current })
    updates.emit(ConnectionUpdate(BatteryReading(45, true)) { true })
    runCurrent()
    battery.close()
    assertEquals(listOf(72, 45), events.map { it["batteryLevel"] })
    assertEquals(45, replies.single()?.get("batteryLevel"))
  }

  @Test fun readsInsideConnectionEventsNeverReturnPreviousBatteryState() = runTest {
    lateinit var battery: StateObserver
    val phone = StateObserver(this, connections, report) {
      battery.read { result -> replies.add(result) }
    }
    battery = StateObserver(this, connectedStates(phone.updates()) { readings }, report) {}
    battery.setListening(true)
    phone.setListening(true)
    runCurrent()
    connections.emit(ConnectionState.CONNECTED)
    runCurrent()
    readings.emit(BatteryReading(72, false))
    runCurrent()
    connections.emit(ConnectionState.DISCONNECTED)
    runCurrent()
    connections.emit(ConnectionState.CONNECTED)
    runCurrent()
    readings.emit(BatteryReading(45, true))
    runCurrent()
    battery.close()
    phone.close()
    assertEquals(listOf("available", "disconnected", "available"), replies.map { it?.get("status") })
    assertEquals(listOf(72, null, 45), replies.map { it?.get("batteryLevel") })
  }

  @Test fun initialConnectionAndBatteryShareFiveSecondDeadline() = runTest {
    val phone = StateObserver(this, connections, report) {}
    val battery = StateObserver(this, connectedStates(phone.updates()) { readings }, report) {}
    battery.read { replies.add(it) }
    advanceTimeBy(4900)
    connections.emit(ConnectionState.CONNECTED)
    runCurrent()
    advanceTimeBy(99)
    assertTrue(replies.isEmpty())
    advanceTimeBy(1)
    runCurrent()
    val result = replies.singleOrNull()
    battery.close()
    phone.close()
    assertEquals("timeout", result?.get("reason"))
  }

  @Test fun firstJsListenerReplaysConnectionAlreadyObservedByBatteryOnce() = runTest {
    val phone = StateObserver(this, connections, report) { events.add(it) }
    val battery = StateObserver(this, connectedStates(phone.updates()) { readings }, report) {}
    battery.setListening(true)
    runCurrent()
    connections.emit(ConnectionState.CONNECTED)
    runCurrent()
    phone.setListening(true)
    phone.setListening(true)
    phone.read { replies.add(it) }
    runCurrent()
    battery.close()
    phone.close()
    assertEquals("connected", replies.single()?.get("status"))
    assertEquals(replies, events)
  }

  @Test fun independentSubscriptionsShareOneConnectionStream() = runTest {
    val phone = StateObserver(this, connections, report) {}
    val battery = StateObserver(this, connectedStates(phone.updates()) { readings }, report) { events.add(it) }
    phone.setListening(true)
    battery.setListening(true)
    runCurrent()
    assertEquals(1, connections.subscriptionCount.value)
    connections.emit(ConnectionState.CONNECTED)
    runCurrent()
    phone.setListening(false)
    assertEquals(1, readings.subscriptionCount.value)
    readings.emit(BatteryReading(0, false))
    readings.emit(BatteryReading(0, false))
    readings.emit(BatteryReading(0, true))
    runCurrent()
    assertEquals(listOf(false, true), events.map { it["isCharging"] })
    assertEquals(0, events.last()["batteryLevel"])
    battery.setListening(false)
    runCurrent()
    assertEquals(0, readings.subscriptionCount.value)
    assertEquals(0, connections.subscriptionCount.value)
    assertTrue(failures.isEmpty())
  }

  @Test fun reconnectWaitsForNewReadingAndRecoversAfterTimeout() = runTest {
    val phone = StateObserver(this, connections, report) {}
    val battery = StateObserver(this, connectedStates(phone.updates()) { readings }, report) { events.add(it) }
    battery.setListening(true)
    runCurrent()
    connections.emit(ConnectionState.CONNECTED)
    runCurrent()
    readings.emit(BatteryReading(80, true))
    runCurrent()
    connections.emit(ConnectionState.DISCONNECTED)
    runCurrent()
    assertEquals("disconnected", events.last()["status"])
    assertEquals(0, readings.subscriptionCount.value)
    connections.emit(ConnectionState.CONNECTED)
    runCurrent()
    battery.read { replies.add(it) }
    assertTrue(replies.isEmpty())
    advanceTimeBy(5001)
    assertEquals("timeout", replies.single()?.get("reason"))
    readings.emit(BatteryReading(56, false))
    runCurrent()
    assertEquals(56, events.last()["batteryLevel"])
    battery.close()
    runCurrent()
    assertEquals(0, readings.subscriptionCount.value)
  }

  @Test fun unsupportedDoesNotBindController() = runTest {
    val phone = StateObserver(this, flowOf(ConnectionState.OS_VERSION), report) {}
    val battery = StateObserver(this, connectedStates(phone.updates()) { error("Unexpected bind") }, report) {}
    battery.read { replies.add(it) }
    runCurrent()
    assertEquals("osVersion", replies.single()?.get("reason"))
    assertTrue(failures.isEmpty())
  }

  @Test fun failedControllerDoesNotBreakConnectionMonitoring() = runTest {
    val phone = StateObserver(this, connections, report) { events.add(it) }
    phone.setListening(true)
    val battery = StateObserver(this, connectedStates(phone.updates()) { flow { error("Bind failed") } }, report) {}
    battery.read { replies.add(it) }
    runCurrent()
    connections.emit(ConnectionState.CONNECTED)
    runCurrent()
    assertEquals("observationFailed", replies.single()?.get("reason"))
    connections.emit(ConnectionState.DISCONNECTED)
    runCurrent()
    assertEquals("disconnected", events.last()["status"])
    phone.close()
  }

  @Test fun oneShotReadsReleaseBatteryAndConnection() = runTest {
    val phone = StateObserver(this, connections, report) {}
    val battery = StateObserver(this, connectedStates(phone.updates()) { readings }, report) {}
    repeat(2) { battery.read { replies.add(it) } }
    runCurrent()
    connections.emit(ConnectionState.CONNECTED)
    runCurrent()
    readings.emit(BatteryReading(100, false))
    runCurrent()
    assertEquals(listOf(100, 100), replies.map { it?.get("batteryLevel") })
    assertEquals(0, readings.subscriptionCount.value)
    assertEquals(0, connections.subscriptionCount.value)
  }
}
