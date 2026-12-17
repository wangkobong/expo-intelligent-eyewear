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
  private val failures = mutableListOf<Throwable>()
  private val report: (String, Throwable) -> Unit = { _, error -> failures.add(error) }
  private val connected = ConnectionState.CONNECTED
  private val disconnected = ConnectionState.DISCONNECTED

  @Test fun sharesReadsAndReleasesAfterLastRead() = runTest {
    val source = MutableSharedFlow<ConnectionState>()
    val observer = ConnectionObserver(this, source, report) { error("No listener") }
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
    val observer = ConnectionObserver(this, source, report) { events.add(it) }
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
    val observer = ConnectionObserver(this, source, report) { events.add(it) }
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
    }, report) {}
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
    val observer = ConnectionObserver(this, flowOf(ConnectionState.OS_VERSION), report) {
      events.add(it)
    }
    observer.setListening(true)
    runCurrent()
    assertEquals("osVersion", events.single()["reason"])
    observer.close()
  }

  @Test fun closingCompletesPendingReadsAndReleasesCollection() = runTest {
    val source = MutableSharedFlow<ConnectionState>()
    val observer = ConnectionObserver(this, source, report) {}
    val replies = mutableListOf<Map<String, Any>?>()
    observer.read { replies.add(it) }
    runCurrent()
    observer.close()
    runCurrent()
    assertNull(replies.single())
    assertEquals(0, source.subscriptionCount.value)
  }

  @Test fun eventFailureDoesNotBlockReadsOrFutureEvents() = runTest {
    val source = MutableSharedFlow<ConnectionState>()
    val events = mutableListOf<String>()
    val observer = ConnectionObserver(this, source, report) {
      if (it["status"] == "connected") error("Bridge failure")
      events.add(it["status"] as String)
    }
    observer.setListening(true)
    val replies = mutableListOf<Map<String, Any>?>()
    observer.read { replies.add(it) }
    runCurrent()
    source.emit(connected)
    assertEquals("connected", replies.single()?.get("status"))
    assertEquals("Bridge failure", failures.single().message)
    source.emit(disconnected)
    assertEquals(listOf("disconnected"), events)
    observer.close()
  }

  @Test fun oneFailedReplyDoesNotBlockOtherReads() = runTest {
    val source = MutableSharedFlow<ConnectionState>()
    val observer = ConnectionObserver(this, source, report) {}
    val replies = mutableListOf<Map<String, Any>?>()
    observer.read { error("Reply failed") }
    observer.read { replies.add(it) }
    runCurrent()
    source.emit(connected)
    runCurrent()
    assertEquals("Reply failed", failures.single().message)
    assertEquals("connected", replies.single()?.get("status"))
    assertEquals(0, source.subscriptionCount.value)
  }

  @Test fun closingBeforeStartRejectsReadsAndPreventsRestart() = runTest {
    val source = MutableSharedFlow<ConnectionState>()
    val observer = ConnectionObserver(this, source, report) { error("Unexpected event") }
    val replies = mutableListOf<Map<String, Any>?>()
    observer.read { replies.add(it) }
    observer.close()
    observer.setListening(true)
    observer.read { replies.add(it) }
    advanceTimeBy(5001)
    assertEquals(listOf(null, null), replies)
    assertEquals(0, source.subscriptionCount.value)
    assertEquals(0, failures.size)
  }

  @Test fun timeoutWithoutListenersReleasesAndCanRestart() = runTest {
    val source = MutableSharedFlow<ConnectionState>()
    val observer = ConnectionObserver(this, source, report) {}
    val replies = mutableListOf<Map<String, Any>?>()
    observer.read { replies.add(it) }
    advanceTimeBy(5001)
    assertEquals("timeout", replies.single()?.get("reason"))
    assertEquals(0, source.subscriptionCount.value)
    observer.read { replies.add(it) }
    runCurrent()
    source.emit(connected)
    assertEquals("connected", replies.last()?.get("status"))
  }
}
