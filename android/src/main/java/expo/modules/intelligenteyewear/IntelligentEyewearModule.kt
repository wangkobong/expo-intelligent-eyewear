package expo.modules.intelligenteyewear

import android.os.Build
import android.util.Log
import androidx.xr.projected.BatteryState
import androidx.xr.projected.ProjectedContext
import androidx.xr.projected.ProjectedDeviceController
import androidx.xr.projected.experimental.ExperimentalProjectedApi
import androidx.xr.runtime.XrDevice
import expo.modules.kotlin.Promise
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow

private const val CONNECTION_EVENT = "onConnectionStateChanged"
private const val BATTERY_EVENT = "onBatteryStateChanged"
private const val AVAILABILITY_EVENT = "onAvailabilityChanged"

class IntelligentEyewearModule : Module() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private fun report(message: String, error: Throwable) {
    Log.w("IntelligentEyewear", message, error)
  }

  private val observer = StateObserver(scope, connectionStates(), ::report) {
    sendEvent(CONNECTION_EVENT, it)
  }

  private val battery = StateObserver(scope, connectedStates(observer.updates(), ::batteryReadings), ::report) {
    sendEvent(BATTERY_EVENT, it)
  }

  private val availability = StateObserver(scope, connectedStates(observer.updates(), ::availabilityReadings), ::report) {
    sendEvent(AVAILABILITY_EVENT, it)
  }

  // Capabilities are constant for a given device. Share concurrent reads only.
  private val capabilities = StateObserver(
    scope, connectedStates(observer.updates(), ::capabilityReading), ::report
  )

  @OptIn(ExperimentalProjectedApi::class)
  private fun capabilityReading() = flow {
    check(Build.VERSION.SDK_INT >= 36)
    val context = checkNotNull(appContext.reactContext).applicationContext
    val reading = ProjectedDeviceController.create(context).use { controller ->
      CapabilityReading(controller.capabilities)
    }
    emit(reading)
  }

  @OptIn(ExperimentalProjectedApi::class)
  private fun availabilityReadings() = observeAvailability { subscription ->
    check(Build.VERSION.SDK_INT >= 36)
    val context = checkNotNull(appContext.reactContext).applicationContext
    val glasses = ProjectedContext.createProjectedDeviceContext(context)
    XrDevice.getCurrentDevice(glasses, subscription).getLifecycle()
  }

  @OptIn(ExperimentalProjectedApi::class)
  private fun batteryReadings() = callbackFlow {
    check(Build.VERSION.SDK_INT >= 36)
    val context = checkNotNull(appContext.reactContext).applicationContext
    val controller = ProjectedDeviceController.create(context)
    val listener: (BatteryState) -> Unit = { state ->
      if (state.batteryLevel in 0..100) {
        trySend(BatteryReading(state.batteryLevel, state.isCharging))
      }
    }
    try {
      controller.addBatteryStateChangedListener(currentCoroutineContext(), listener)
      awaitClose()
    } finally {
      controller.close()
    }
  }

  @OptIn(ExperimentalProjectedApi::class)
  private fun connectionStates() = flow {
    if (Build.VERSION.SDK_INT < 36) {
      emit(ConnectionState.OS_VERSION)
      return@flow
    }
    val context = checkNotNull(appContext.reactContext).applicationContext
    if (!XrDevice.isProjectedServiceAvailable(context)) {
      emit(ConnectionState.SERVICE_UNAVAILABLE)
      return@flow
    }
    ProjectedContext.isProjectedDeviceConnected(context, currentCoroutineContext()).collect {
      emit(if (it) ConnectionState.CONNECTED else ConnectionState.DISCONNECTED)
    }
  }

  override fun definition() = ModuleDefinition {
    Name("IntelligentEyewear")
    Events(CONNECTION_EVENT, BATTERY_EVENT, AVAILABILITY_EVENT)

    AsyncFunction("getConnectionStateAsync") { promise: Promise ->
      observer.read { result ->
        if (result != null) promise.resolve(result)
        else promise.reject("ERR_MODULE_DESTROYED", "The module was destroyed.", null)
      }
    }

    OnStartObserving(CONNECTION_EVENT) {
      observer.setListening(true)
    }
    OnStopObserving(CONNECTION_EVENT) {
      observer.setListening(false)
    }
    AsyncFunction("getBatteryStateAsync") { promise: Promise ->
      battery.read { result ->
        if (result != null) promise.resolve(result)
        else promise.reject("ERR_MODULE_DESTROYED", "The module was destroyed.", null)
      }
    }
    OnStartObserving(BATTERY_EVENT) {
      battery.setListening(true)
    }
    OnStopObserving(BATTERY_EVENT) {
      battery.setListening(false)
    }
    AsyncFunction("getCapabilitiesAsync") { promise: Promise ->
      capabilities.read { result ->
        if (result != null) promise.resolve(result)
        else promise.reject("ERR_MODULE_DESTROYED", "The module was destroyed.", null)
      }
    }
    AsyncFunction("getAvailabilityAsync") { promise: Promise ->
      availability.read { result ->
        if (result != null) promise.resolve(result)
        else promise.reject("ERR_MODULE_DESTROYED", "The module was destroyed.", null)
      }
    }
    OnStartObserving(AVAILABILITY_EVENT) {
      availability.setListening(true)
    }
    OnStopObserving(AVAILABILITY_EVENT) {
      availability.setListening(false)
    }
    OnDestroy {
      capabilities.close()
      availability.close()
      battery.close()
      observer.close()
      scope.cancel()
    }
  }
}
