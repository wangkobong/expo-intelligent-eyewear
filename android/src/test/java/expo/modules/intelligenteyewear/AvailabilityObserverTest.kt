package expo.modules.intelligenteyewear

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Lifecycle.Event
import androidx.lifecycle.Lifecycle.State
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AvailabilityObserverTest {
  private val report: (String, Throwable) -> Unit = { _, error -> throw AssertionError(error) }

  @Test fun onlyKnownLifecycleStatesGiveAvailabilityReadings() = runTest {
    val states = flowOf(
      State.INITIALIZED, State.CREATED, State.STARTED, State.RESUMED,
      State.CREATED, State.DESTROYED, State.STARTED
    )
    assertEquals(
      listOf("inactive", "active", "inactive", "disconnected"),
      availabilityStates(states).toList().map { it.status }
    )
  }

  @Test fun destroyedDeviceIsReleasedAndReconnectUsesNewLifecycle() = runTest {
    val connections = MutableSharedFlow<ConnectionState>()
    val first = MutableSharedFlow<State>()
    val second = MutableSharedFlow<State>()
    val devices = listOf(first, second).iterator()
    val events = mutableListOf<String>()
    val phone = StateObserver(this, connections, report) {}
    val availability = StateObserver(this, connectedStates(phone.updates()) {
      availabilityStates(devices.next())
    }, report) { events.add(it["status"] as String) }
    availability.setListening(true)
    runCurrent()
    connections.emit(ConnectionState.CONNECTED)
    runCurrent()
    first.emit(State.STARTED)
    runCurrent()
    first.emit(State.CREATED)
    runCurrent()
    first.emit(State.DESTROYED)
    runCurrent()
    assertEquals(0, first.subscriptionCount.value)
    connections.emit(ConnectionState.DISCONNECTED)
    runCurrent()
    connections.emit(ConnectionState.CONNECTED)
    runCurrent()
    second.emit(State.STARTED)
    runCurrent()
    availability.setListening(false)
    runCurrent()
    assertEquals(0, second.subscriptionCount.value)
    assertEquals(0, connections.subscriptionCount.value)
    assertEquals(listOf("active", "inactive", "disconnected", "active"), events)
  }

  @Test fun initializedDoesNotMeanInactiveAndLateReadingRecovers() = runTest {
    val lifecycle = MutableSharedFlow<State>()
    val results = mutableListOf<Map<String, Any>>()
    val availability = StateObserver(this, availabilityStates(lifecycle), report) { results.add(it) }
    availability.setListening(true)
    runCurrent()
    lifecycle.emit(State.INITIALIZED)
    advanceTimeBy(5001)
    lifecycle.emit(State.STARTED)
    availability.close()
    assertEquals("timeout", results.first()["reason"])
    assertEquals("active", results.last()["status"])
  }

  private class DeviceLifecycle(initial: State) : Lifecycle(), LifecycleOwner {
    override val lifecycle: Lifecycle get() = this
    override var currentState = initial
    val observers = mutableSetOf<LifecycleObserver>()

    override fun addObserver(observer: LifecycleObserver) {
      check(currentState != State.DESTROYED)
      observers.add(observer)
    }

    override fun removeObserver(observer: LifecycleObserver) {
      check(currentState != State.DESTROYED)
      observers.remove(observer)
    }

    fun dispatch(event: Event) {
      currentState = event.targetState
      observers.toList().forEach { (it as LifecycleEventObserver).onStateChanged(this, event) }
      if (currentState == State.DESTROYED) observers.clear()
    }
  }

  @Test fun alreadyDestroyedDeviceIsNeverRegistered() = runTest {
    val device = DeviceLifecycle(State.DESTROYED)
    val results = observeAvailability { device }.toList()
    assertEquals(listOf(ConnectionState.DISCONNECTED), results)
  }

  @Test fun repeatedOneShotReadsLeaveNoLifecycleObservers() = runTest {
    val device = DeviceLifecycle(State.STARTED)
    val results = mutableListOf<Any?>()
    val observer = StateObserver(this, observeAvailability { device }, report) {}
    repeat(3) {
      observer.read { results.add(it?.get("status")) }
      runCurrent()
    }
    assertEquals(listOf("active", "active", "active"), results)
    assertEquals(0, device.observers.size)
  }

  @Test fun eachSubscriptionCancelsItsOwnServiceCollector() = runTest {
    val device = DeviceLifecycle(State.STARTED)
    val services = mutableListOf<Job>()
    val source = observeAvailability { context ->
      services.add(CoroutineScope(context).launch { awaitCancellation() })
      device
    }
    val observer = StateObserver(this, source, report) {}
    repeat(3) {
      observer.setListening(true)
      runCurrent()
      assertEquals(1, services.count { it.isActive })
      observer.setListening(false)
      runCurrent()
      assertEquals(0, device.observers.size)
      assertEquals(true, services.last().isCancelled)
    }
    assertEquals(3, services.size)
  }

  @Test fun lifecycleObserverRemovedOnUnsubscribeAndModuleClose() = runTest {
    val device = DeviceLifecycle(State.INITIALIZED)
    val events = mutableListOf<Any?>()
    val observer = StateObserver(this, observeAvailability { device }, report) {
      events.add(it["status"])
    }
    observer.setListening(true)
    runCurrent()
    assertEquals(1, device.observers.size)
    device.dispatch(Event.ON_CREATE)
    runCurrent()
    device.dispatch(Event.ON_START)
    runCurrent()
    observer.setListening(false)
    runCurrent()
    assertEquals(0, device.observers.size)
    device.dispatch(Event.ON_STOP)
    observer.setListening(true)
    runCurrent()
    observer.close()
    runCurrent()
    assertEquals(0, device.observers.size)
    assertEquals(listOf("inactive", "active", "inactive"), events)
  }

  @Test fun initializationFailureCanBeRetriedWithoutReconnecting() = runTest {
    val phone = StateObserver(this, MutableStateFlow(ConnectionState.CONNECTED), report) {}
    phone.setListening(true)
    val device = DeviceLifecycle(State.STARTED)
    val replies = mutableListOf<Map<String, Any>?>()
    val errors = mutableListOf<Throwable>()
    var attempts = 0
    val source = connectedStates(phone.updates()) {
      observeAvailability {
        if (++attempts == 1) error("Lifecycle unavailable")
        device
      }
    }
    val observer = StateObserver(this, source, { _, error -> errors.add(error) }) {}
    observer.setListening(true)
    observer.read { replies.add(it) }
    advanceTimeBy(10000)
    assertEquals(1, attempts)
    observer.read { replies.add(it) }
    runCurrent()
    observer.close()
    phone.close()
    runCurrent()
    assertEquals(listOf("unknown", "active"), replies.map { it?.get("status") })
    assertEquals("observationFailed", replies.first()?.get("reason"))
    assertEquals(1, errors.size)
    assertEquals(2, attempts)
    assertEquals(0, device.observers.size)
  }

  @Test fun destructionAndOneShotTimeoutBothRemoveObservers() = runTest {
    val phone = StateObserver(this, MutableStateFlow(ConnectionState.CONNECTED), report) {}
    val device = DeviceLifecycle(State.INITIALIZED)
    val source = connectedStates(phone.updates()) { observeAvailability { device } }
    val events = mutableListOf<Any?>()
    val observer = StateObserver(this, source, report) { events.add(it["status"]) }
    val replies = mutableListOf<Any?>()
    observer.read { replies.add(it?.get("reason")) }
    advanceTimeBy(5001)
    assertEquals(listOf("timeout"), replies)
    assertEquals(0, device.observers.size)
    observer.setListening(true)
    runCurrent()
    device.dispatch(Event.ON_CREATE)
    runCurrent()
    device.dispatch(Event.ON_DESTROY)
    runCurrent()
    assertEquals(listOf("inactive", "disconnected"), events)
    assertEquals(0, device.observers.size)
    observer.close()
    phone.close()
  }
}
