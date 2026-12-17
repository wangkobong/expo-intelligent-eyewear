package expo.modules.intelligenteyewear

import android.os.Build
import androidx.xr.projected.ProjectedContext
import androidx.xr.projected.experimental.ExperimentalProjectedApi
import androidx.xr.runtime.XrDevice
import expo.modules.kotlin.Promise
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

private const val CONNECTION_EVENT = "onConnectionStateChanged"

class IntelligentEyewearModule : Module() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private val observer = ConnectionObserver(scope, connectionStates()) {
    sendEvent(CONNECTION_EVENT, it)
  }

  @OptIn(ExperimentalProjectedApi::class)
  private fun connectionStates() = flow {
    if (Build.VERSION.SDK_INT < 36) {
      emit(ConnectionState("unsupported", "osVersion"))
      return@flow
    }
    val context = checkNotNull(appContext.reactContext).applicationContext
    if (!XrDevice.isProjectedServiceAvailable(context)) {
      emit(ConnectionState("unsupported", "serviceUnavailable"))
      return@flow
    }
    ProjectedContext.isProjectedDeviceConnected(context, currentCoroutineContext()).collect {
      emit(ConnectionState(if (it) "connected" else "disconnected"))
    }
  }

  override fun definition() = ModuleDefinition {
    Name("IntelligentEyewear")
    Events(CONNECTION_EVENT)

    AsyncFunction("getConnectionStateAsync") { promise: Promise ->
      scope.launch {
        observer.read { result ->
          if (result != null) promise.resolve(result)
          else promise.reject("ERR_MODULE_DESTROYED", "The module was destroyed.", null)
        }
      }
      Unit
    }

    OnStartObserving(CONNECTION_EVENT) {
      scope.launch { observer.setListening(true) }
    }
    OnStopObserving(CONNECTION_EVENT) {
      scope.launch { observer.setListening(false) }
    }
    OnDestroy {
      scope.launch { observer.close() }
    }
  }
}
