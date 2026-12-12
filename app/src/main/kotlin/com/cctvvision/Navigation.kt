package com.cctvvision

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.cctvvision.ui.fullscreen.FullscreenCameraScreen
import com.cctvvision.ui.live.LiveMonitorScreen
import com.cctvvision.ui.live.LiveMonitorViewModel
import com.cctvvision.ui.setup.NvrSetupScreen

@Composable
fun CctvNavigation(container: AppContainer) {
  val backStack = rememberNavBackStack(LiveMonitorRoute)
  val monitorViewModel: LiveMonitorViewModel = viewModel(
    factory = LiveMonitorViewModel.Factory(
      repository = container.nvrRepository,
      playerEngine = container.playerEngine,
    ),
  )
  val activityLifecycleOwner = LocalLifecycleOwner.current

  // Observe Activity-level lifecycle (not per-NavDisplay entry) so navigating between
  // grid and fullscreen does not falsely fire ON_STOP and release active players.
  DisposableEffect(activityLifecycleOwner, monitorViewModel) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> monitorViewModel.onForegroundChanged(true)
        Lifecycle.Event.ON_STOP -> monitorViewModel.onForegroundChanged(false)
        else -> Unit
      }
    }
    activityLifecycleOwner.lifecycle.addObserver(observer)
    onDispose { activityLifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(backStack.lastOrNull()) {
    monitorViewModel.onSetupOpenChanged(backStack.lastOrNull() is NvrSetupRoute)
  }

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider = entryProvider {
      entry<LiveMonitorRoute> {
        LiveMonitorScreen(
          viewModel = monitorViewModel,
          onOpenFullscreen = { channelNumber ->
            backStack.add(FullscreenCameraRoute(channelNumber))
          },
          onOpenSetup = {
            backStack.add(NvrSetupRoute)
          },
        )
      }

      entry<FullscreenCameraRoute> { route ->
        FullscreenCameraScreen(
          initialChannelNumber = route.channelNumber,
          viewModel = monitorViewModel,
          onBackToGrid = { backStack.removeLastOrNull() },
        )
      }

      entry<NvrSetupRoute> {
        NvrSetupScreen(
          repository = container.nvrRepository,
          onFinished = { backStack.removeLastOrNull() },
        )
      }
    },
  )
}
