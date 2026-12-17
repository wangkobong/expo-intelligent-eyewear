package expo.modules.intelligenteyewear

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionObserverTest {
  private val connected = ConnectionState("connected")
  private val disconnected = ConnectionState("disconnected")

  @Test fun sharesReadsAndReleasesAfterLastRead() = runTest {
    val source = MutableSharedFlow<ConnectionState>()
    val observer = ConnectionObserver(this, source) { error("No listener") }
    val replies = mutableListOf<Map<String, Any>?>()
    repeat(2) { observer.read { replies.add(it) } }
    runCurrent()
    assertEquals(1, source.subscriptionCount.value)
    source.emit(connected)
    runCurrent()
    assertEquals(2, replies.size)
    assertEquals(replies.first(), replies.last())
    assertEquals(0, source.subscriptionCount.value)
  }

  @Test fun filtersDuplicatesAndKeepsRevisionAcrossSubscriptions() = runTest {
    val source = MutableSharedFlow<ConnectionState>()
    val events = mutableListOf<Map<String, Any>>()
    val observer = ConnectionObserver(this, source) { events.add(it) }
    observer.setListening(true)
    runCurrent()
    listOf(disconnected, disconnected, connected, disconnected, connected).forEach { source.emit(it) }
    observer.read { assertEquals(events.last(), it) }
    observer.setListening(false)
    runCurrent()
    assertEquals(0, source.subscriptionCount.value)
    observer.setListening(true)
    runCurrent()
    source.emit(connected)
    assertEquals(listOf(1L, 2L, 3L, 4L, 5L), events.map { it["revision"] })
    observer.close()
  }

  @Test fun timeoutDoesNotStopAnActiveListener() = runTest {
    val source = MutableSharedFlow<ConnectionState>()
    val events = mutableListOf<Map<String, Any>>()
    val observer = ConnectionObserver(this, source) { events.add(it) }
    observer.setListening(true)
    observer.read { assertEquals("timeout", it?.get("reason")) }
    advanceTimeBy(5001)
    source.emit(connected)
    assertEquals(listOf("unknown", "connected"), events.map { it["status"] })
    observer.close()
  }

  @Test fun failureCanBeRetried() = runTest {
    var attempts = 0
    val observer = ConnectionObserver(this, flow {
      if (++attempts == 1) error("Service failed")
      emit(connected)
    }) {}
    val replies = mutableListOf<Map<String, Any>?>()
    repeat(2) {
      observer.read { replies.add(it) }
      runCurrent()
    }
    assertEquals("observationFailed", replies.first()?.get("reason"))
    assertEquals("connected", replies.last()?.get("status"))
  }

  @Test fun unsupportedDoesNotTurnIntoObservationFailure() = runTest {
    val events = mutableListOf<Map<String, Any>>()
    val observer = ConnectionObserver(this, flowOf(ConnectionState("unsupported", "osVersion"))) {
      events.add(it)
    }
    observer.setListening(true)
    runCurrent()
    assertEquals("osVersion", events.single()["reason"])
    observer.close()
  }

  @Test fun closingCompletesPendingReadsAndReleasesCollection() = runTest {
    val source = MutableSharedFlow<ConnectionState>()
    val observer = ConnectionObserver(this, source) {}
    val replies = mutableListOf<Map<String, Any>?>()
    observer.read { replies.add(it) }
    runCurrent()
    observer.close()
    runCurrent()
    assertNull(replies.single())
    assertEquals(0, source.subscriptionCount.value)
  }
}
