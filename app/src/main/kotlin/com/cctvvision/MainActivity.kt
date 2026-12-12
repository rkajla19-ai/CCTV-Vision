package com.cctvvision

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.cctvvision.ui.theme.CCTVVisionTheme
import com.cctvvision.ui.theme.CctvColors

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    val container = (application as CctvVisionApp).container

    setContent {
      CCTVVisionTheme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = CctvColors.Background,
        ) {
          CctvNavigation(container = container)
        }
      }
    }
  }
}
