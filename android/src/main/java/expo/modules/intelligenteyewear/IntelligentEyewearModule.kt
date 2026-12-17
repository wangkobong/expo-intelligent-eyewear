package expo.modules.intelligenteyewear

import android.os.Build
import android.util.Log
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
import kotlinx.coroutines.cancel

private const val CONNECTION_EVENT = "onConnectionStateChanged"

class IntelligentEyewearModule : Module() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private val observer = ConnectionObserver(scope, connectionStates(), { message, error ->
    Log.w("IntelligentEyewear", message, error)
  }) {
    sendEvent(CONNECTION_EVENT, it)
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
    Events(CONNECTION_EVENT)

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
    OnDestroy {
      observer.close()
      scope.cancel()
    }
  }
}
