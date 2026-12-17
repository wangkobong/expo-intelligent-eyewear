package expo.modules.intelligenteyewear

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

internal class ConnectionUpdate(
  val value: DeviceState,
  val isCurrent: () -> Boolean
) : DeviceState by value

internal object AwaitingReading : DeviceState { override val status = "pending" }

internal data class BatteryReading(
  val batteryLevel: Int,
  val isCharging: Boolean
) : DeviceState {
  override val status = "available"
}

// A disconnect cancels the previous observation before any new connection is observed.
@OptIn(ExperimentalCoroutinesApi::class)
internal fun connectedStates(
  connections: Flow<ConnectionUpdate>,
  readings: () -> Flow<DeviceState>
): Flow<DeviceState> = connections.flatMapLatest { update ->
  if (update.value == ConnectionState.CONNECTED) {
    flow<DeviceState> {
      emit(ConnectionUpdate(AwaitingReading, update.isCurrent))
      readings().collect { emit(ConnectionUpdate(it, update.isCurrent)) }
    }
  } else {
    flowOf(update)
  }
}.buffer(0)
