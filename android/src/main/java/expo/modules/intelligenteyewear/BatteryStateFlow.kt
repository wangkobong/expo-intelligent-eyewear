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

internal object AwaitingBattery : DeviceState { override val status = "pending" }

internal data class BatteryReading(
  val batteryLevel: Int,
  val isCharging: Boolean
) : DeviceState {
  override val status = "available"
}

// A disconnect cancels the previous controller before any new connection is observed.
@OptIn(ExperimentalCoroutinesApi::class)
internal fun batteryStates(
  connections: Flow<ConnectionUpdate>,
  readings: () -> Flow<BatteryReading>
): Flow<DeviceState> = connections.flatMapLatest { update ->
  if (update.value == ConnectionState.CONNECTED) {
    flow<DeviceState> {
      emit(ConnectionUpdate(AwaitingBattery, update.isCurrent))
      readings().collect { emit(ConnectionUpdate(it, update.isCurrent)) }
    }
  } else {
    flowOf(update)
  }
}.buffer(0)
