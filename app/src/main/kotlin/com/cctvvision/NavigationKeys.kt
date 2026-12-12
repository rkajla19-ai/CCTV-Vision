package com.cctvvision

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object LiveMonitorRoute : NavKey

@Serializable data class FullscreenCameraRoute(val channelNumber: Int) : NavKey

@Serializable data object NvrSetupRoute : NavKey
