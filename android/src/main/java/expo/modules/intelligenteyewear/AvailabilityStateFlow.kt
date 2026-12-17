package expo.modules.intelligenteyewear

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.transformWhile

internal enum class DeviceAvailability(override val status: String) : DeviceState {
  ACTIVE("active"),
  INACTIVE("inactive")
}

// A destroyed XR device cannot be reused. Only a new connection can restart observation.
internal fun availabilityStates(states: Flow<Lifecycle.State>): Flow<DeviceState> =
  states.transformWhile { state ->
    when (state) {
      Lifecycle.State.STARTED -> emit(DeviceAvailability.ACTIVE)
      Lifecycle.State.CREATED -> emit(DeviceAvailability.INACTIVE)
      Lifecycle.State.DESTROYED -> emit(ConnectionState.DISCONNECTED)
      Lifecycle.State.INITIALIZED, Lifecycle.State.RESUMED -> Unit
    }
    state != Lifecycle.State.DESTROYED
  }

// StateObserver collects on Main. Keep lifecycle registration and cleanup on that dispatcher.
// Let setup failures reach StateObserver so the next read can retry without reconnecting.
internal fun observeAvailability(getLifecycle: (CoroutineContext) -> Lifecycle): Flow<DeviceState> =
  availabilityStates(callbackFlow {
    // Tie the SDK service collector to this subscription so it cannot outlive removal.
    val lifecycle = getLifecycle(currentCoroutineContext())
    if (lifecycle.currentState == Lifecycle.State.DESTROYED) {
      trySend(Lifecycle.State.DESTROYED)
      close()
      return@callbackFlow
    }
    val observer = LifecycleEventObserver { _, _ -> trySend(lifecycle.currentState) }
    try {
      lifecycle.addObserver(observer)
      trySend(lifecycle.currentState)
      awaitClose()
    } finally {
      // LifecycleRegistry clears observers on destruction. Projected alpha15 would
      // otherwise attempt an illegal transition from DESTROYED back to INITIALIZED.
      if (lifecycle.currentState != Lifecycle.State.DESTROYED) {
        lifecycle.removeObserver(observer)
      }
    }
  }.conflate())
