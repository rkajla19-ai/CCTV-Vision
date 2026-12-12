package com.cctvvision.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cctvvision.core.model.CameraChannel
import com.cctvvision.core.model.NvrConfig
import com.cctvvision.core.model.NvrPreset
import com.cctvvision.core.model.StreamTier
import com.cctvvision.core.rtsp.RtspUrlBuilder
import com.cctvvision.data.repository.NvrRepository
import com.cctvvision.player.RtspConnectionTester
import com.cctvvision.player.RtspProbeResult
import com.cctvvision.ui.live.TvPillButton
import com.cctvvision.ui.theme.CctvColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NvrSetupScreen(
  repository: NvrRepository,
  onFinished: () -> Unit,
) {
  val snapshot by repository.snapshotFlow.collectAsStateWithLifecycle(initialValue = null)
  val scope = rememberCoroutineScope()
  val scrollState = rememberScrollState()

  var initialized by remember { mutableStateOf(false) }
  var nvrName by remember { mutableStateOf("A1+ NVR") }
  var host by remember { mutableStateOf("") }
  var portText by remember { mutableStateOf("554") }
  var username by remember { mutableStateOf("admin") }
  var password by remember { mutableStateOf("") }
  var selectedPreset by remember { mutableStateOf(NvrPreset.A1_PLUS_DAHUA) }
  var customMainTemplate by remember {
    mutableStateOf("rtsp://{user}:{pass}@{host}:{port}/cam/realmonitor?channel={ch}&subtype=0")
  }
  var customSubTemplate by remember {
    mutableStateOf("rtsp://{user}:{pass}@{host}:{port}/cam/realmonitor?channel={ch}&subtype=1")
  }
  var channelCount by remember { mutableIntStateOf(8) }
  var forceRtpTcp by remember { mutableStateOf(true) }
  var channels by remember { mutableStateOf(NvrConfig.defaultChannels(8)) }

  var testResultMessage by remember { mutableStateOf<String?>(null) }
  var isTesting by remember { mutableStateOf(false) }
  var validationError by remember { mutableStateOf<String?>(null) }
  var showChannelLabels by remember { mutableStateOf(false) }

  LaunchedEffect(snapshot) {
    val snap = snapshot ?: return@LaunchedEffect
    if (!initialized) {
      nvrName = snap.config.name
      host = snap.config.host
      portText = snap.config.rtspPort.toString()
      username = snap.config.username
      password = snap.password
      selectedPreset = snap.config.preset
      customMainTemplate = snap.config.customMainTemplate
      customSubTemplate = snap.config.customSubTemplate
      channelCount = snap.config.channelCount
      forceRtpTcp = snap.config.forceRtpTcp
      channels = snap.channels
      initialized = true
    }
  }

  fun currentDraftConfig(): NvrConfig {
    return NvrConfig(
      id = snapshot?.config?.id ?: NvrConfig.DEFAULT_NVR_ID,
      name = nvrName.trim().ifEmpty { "A1+ NVR" },
      host = host.trim(),
      rtspPort = portText.toIntOrNull()?.coerceIn(1, 65535) ?: NvrConfig.DEFAULT_RTSP_PORT,
      username = username.trim(),
      preset = selectedPreset,
      customMainTemplate = customMainTemplate.trim(),
      customSubTemplate = customSubTemplate.trim(),
      channelCount = channelCount,
      forceRtpTcp = forceRtpTcp,
    )
  }

  fun resizedChannels(targetCount: Int, existing: List<CameraChannel>): List<CameraChannel> {
    val byNum = existing.associateBy { it.channelNumber }
    return (1..targetCount).map { num ->
      byNum[num] ?: CameraChannel(
        channelNumber = num,
        label = "CAM ${num.toString().padStart(2, '0')}",
      )
    }
  }

  if (!initialized) {
    Column(
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .fillMaxSize()
        .background(CctvColors.Background),
    ) {
      Text(
        text = "Loading NVR configuration...",
        style = MaterialTheme.typography.titleMedium,
        color = CctvColors.TextMuted,
      )
    }
    return
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = Modifier
      .fillMaxSize()
      .background(CctvColors.Background)
      .verticalScroll(scrollState)
      .padding(horizontal = 40.dp, vertical = 28.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text(
          text = "A1+ NVR Configuration",
          style = MaterialTheme.typography.headlineMedium,
          color = CctvColors.TextPrimary,
        )
        Text(
          text = "Configure your NVR RTSP endpoint, stream preset, and 4–8+ camera channels.",
          style = MaterialTheme.typography.bodyLarge,
          color = CctvColors.TextMuted,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (snapshot?.config?.isConfigured == true) {
          TvPillButton(label = "Cancel", selected = false, onClick = onFinished)
        }
        TvPillButton(
          label = "Save & Start Monitoring",
          selected = true,
          onClick = {
            val draft = currentDraftConfig()
            if (draft.host.isBlank()) {
              validationError = "Please enter the NVR IP address or hostname."
              return@TvPillButton
            }
            validationError = null
            scope.launch {
              repository.saveNvrSetup(
                config = draft,
                password = password,
                channels = resizedChannels(channelCount, channels),
              )
              onFinished()
            }
          },
        )
      }
    }

    if (validationError != null) {
      Text(
        text = validationError.orEmpty(),
        style = MaterialTheme.typography.labelMedium,
        color = CctvColors.StatusError,
      )
    }

    // Connection settings card
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(CctvColors.Surface)
        .border(1.dp, CctvColors.BorderSubtle, RoundedCornerShape(12.dp))
        .padding(18.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        NvrTextField(
          label = "NVR Name",
          value = nvrName,
          onValueChange = { nvrName = it },
          modifier = Modifier.weight(1f),
        )
        NvrTextField(
          label = "NVR IP / Hostname",
          value = host,
          onValueChange = { host = it },
          placeholder = "192.168.1.100",
          modifier = Modifier.weight(1.4f),
        )
        NvrTextField(
          label = "RTSP Port",
          value = portText,
          onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
          keyboardType = KeyboardType.Number,
          modifier = Modifier.weight(0.6f),
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        NvrTextField(
          label = "Username",
          value = username,
          onValueChange = { username = it },
          modifier = Modifier.weight(1f),
        )
        NvrTextField(
          label = "Password",
          value = password,
          onValueChange = { password = it },
          isPassword = true,
          modifier = Modifier.weight(1f),
        )
      }

      Text(
        text = "A1+ RTSP Stream Format Preset",
        style = MaterialTheme.typography.labelMedium,
        color = CctvColors.TextMuted,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        NvrPreset.entries.forEach { preset ->
          TvPillButton(
            label = preset.displayName,
            selected = selectedPreset == preset,
            onClick = { selectedPreset = preset },
          )
        }
      }

      if (selectedPreset == NvrPreset.CUSTOM_TEMPLATE) {
        NvrTextField(
          label = "Custom Main Stream Template",
          value = customMainTemplate,
          onValueChange = { customMainTemplate = it },
          modifier = Modifier.fillMaxWidth(),
        )
        NvrTextField(
          label = "Custom Sub Stream Template",
          value = customSubTemplate,
          onValueChange = { customSubTemplate = it },
          modifier = Modifier.fillMaxWidth(),
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Channels:",
          style = MaterialTheme.typography.labelMedium,
          color = CctvColors.TextMuted,
        )
        listOf(4, 6, 8, 10, 16).forEach { count ->
          TvPillButton(
            label = if (count == NvrConfig.DEFAULT_CHANNEL_COUNT) "$count CH (Recommended)" else "$count CH",
            selected = channelCount == count,
            onClick = {
              channelCount = count
              channels = resizedChannels(count, channels)
            },
          )
        }
        Spacer(modifier = Modifier.width(12.dp))
        TvPillButton(
          label = if (forceRtpTcp) "Transport: RTSP over TCP (Recommended)" else "Transport: UDP Auto",
          selected = forceRtpTcp,
          onClick = { forceRtpTcp = !forceRtpTcp },
        )
      }

      val draft = currentDraftConfig()
      val ch1 = channels.firstOrNull() ?: CameraChannel(1, "CAM 01")
      val ch1MainPreview = RtspUrlBuilder.redactPassword(
        RtspUrlBuilder.buildUrl(draft, password, ch1, StreamTier.MAIN),
      )
      val ch1SubPreview = RtspUrlBuilder.redactPassword(
        RtspUrlBuilder.buildUrl(draft, password, ch1, StreamTier.SUB),
      )

      Text(
        text = "CH 01 Main: $ch1MainPreview\nCH 01 Sub:  $ch1SubPreview",
        style = MaterialTheme.typography.labelSmall,
        color = CctvColors.TextMuted,
      )

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        TvPillButton(
          label = if (isTesting) "Testing..." else "Test Channel 1 Connection",
          selected = false,
          onClick = {
            if (isTesting) return@TvPillButton
            val testDraft = currentDraftConfig()
            val url = RtspUrlBuilder.buildUrl(testDraft, password, ch1, StreamTier.SUB)
            isTesting = true
            testResultMessage = null
            scope.launch {
              val result = RtspConnectionTester.probe(testDraft.host, testDraft.rtspPort, url)
              testResultMessage = when (result) {
                is RtspProbeResult.Reachable ->
                  if (result.authRequired) {
                    "Reachable (${result.statusLine}) — Digest/Basic auth active"
                  } else {
                    "Success: ${result.statusLine}"
                  }
                is RtspProbeResult.Unreachable -> "Unreachable: ${result.reason}"
              }
              isTesting = false
            }
          },
        )
        if (testResultMessage != null) {
          Text(
            text = testResultMessage.orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            color = if (testResultMessage?.startsWith("Unreachable") == true) {
              CctvColors.StatusError
            } else {
              CctvColors.StatusLive
            },
          )
        }
      }
    }

    // Channel Labels Editor (collapsed by default to keep TV setup responsive)
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(CctvColors.Surface)
        .border(1.dp, CctvColors.BorderSubtle, RoundedCornerShape(12.dp))
        .padding(18.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Camera Channel Labels ($channelCount channels)",
          style = MaterialTheme.typography.titleMedium,
          color = CctvColors.TextPrimary,
        )
        TvPillButton(
          label = if (showChannelLabels) "Hide Channel Labels" else "Edit Channel Labels",
          selected = showChannelLabels,
          onClick = { showChannelLabels = !showChannelLabels },
        )
      }

      if (showChannelLabels) {
        val activeList = resizedChannels(channelCount, channels)
        activeList.chunked(2).forEach { pair ->
          Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            pair.forEach { channel ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                NvrTextField(
                  label = "CH ${channel.channelNumber.toString().padStart(2, '0')}",
                  value = channel.label,
                  onValueChange = { updatedLabel ->
                    channels = activeList.map {
                      if (it.channelNumber == channel.channelNumber) {
                        it.copy(label = updatedLabel)
                      } else {
                        it
                      }
                    }
                  },
                  modifier = Modifier.weight(1f),
                )
                TvPillButton(
                  label = if (channel.enabled) "ON" else "OFF",
                  selected = channel.enabled,
                  onClick = {
                    channels = activeList.map {
                      if (it.channelNumber == channel.channelNumber) {
                        it.copy(enabled = !it.enabled)
                      } else {
                        it
                      }
                    }
                  },
                )
              }
            }
            if (pair.size == 1) {
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(16.dp))
  }
}

@Composable
private fun NvrTextField(
  label: String,
  value: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  placeholder: String = "",
  isPassword: Boolean = false,
  keyboardType: KeyboardType = KeyboardType.Text,
) {
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    label = { Text(label) },
    placeholder = if (placeholder.isNotEmpty()) {
      { Text(placeholder) }
    } else {
      null
    },
    singleLine = true,
    visualTransformation = if (isPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    colors = OutlinedTextFieldDefaults.colors(
      focusedTextColor = CctvColors.TextPrimary,
      unfocusedTextColor = CctvColors.TextPrimary,
      focusedBorderColor = CctvColors.FocusAccent,
      unfocusedBorderColor = CctvColors.BorderSubtle,
      focusedLabelColor = CctvColors.FocusAccent,
      unfocusedLabelColor = CctvColors.TextMuted,
      cursorColor = CctvColors.FocusAccent,
    ),
    modifier = modifier,
  )
}
