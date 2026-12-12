package com.cctvvision.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.darkColorScheme as tvDarkColorScheme

private val AppDarkColorScheme = darkColorScheme(
  primary = CctvColors.Primary,
  onPrimary = CctvColors.OnPrimary,
  primaryContainer = CctvColors.FocusContainer,
  secondary = CctvColors.Secondary,
  background = CctvColors.Background,
  surface = CctvColors.Surface,
  surfaceVariant = CctvColors.SurfaceElevated,
  onBackground = CctvColors.TextPrimary,
  onSurface = CctvColors.TextPrimary,
  onSurfaceVariant = CctvColors.TextMuted,
  outline = CctvColors.BorderSubtle,
  error = CctvColors.StatusError,
)

private val AppTvDarkColorScheme = tvDarkColorScheme(
  primary = CctvColors.Primary,
  onPrimary = CctvColors.OnPrimary,
  primaryContainer = CctvColors.FocusContainer,
  secondary = CctvColors.Secondary,
  background = CctvColors.Background,
  surface = CctvColors.Surface,
  surfaceVariant = CctvColors.SurfaceElevated,
  onBackground = CctvColors.TextPrimary,
  onSurface = CctvColors.TextPrimary,
  onSurfaceVariant = CctvColors.TextMuted,
  border = CctvColors.BorderSubtle,
  error = CctvColors.StatusError,
)

@Composable
fun CCTVVisionTheme(
  content: @Composable () -> Unit,
) {
  TvMaterialTheme(colorScheme = AppTvDarkColorScheme) {
    MaterialTheme(
      colorScheme = AppDarkColorScheme,
      typography = Typography,
      content = content,
    )
  }
}
