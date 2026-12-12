package com.cctvvision.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cctvvision.core.model.CameraChannel
import com.cctvvision.core.model.CameraTileState
import com.cctvvision.core.model.GridLayoutMode
import com.cctvvision.core.model.NvrConfig
import com.cctvvision.core.model.StreamQualityMode
import com.cctvvision.core.rtsp.GridPagination
import com.cctvvision.core.rtsp.RtspUrlBuilder
import com.cctvvision.data.repository.NvrRepository
import com.cctvvision.data.repository.NvrSnapshot
import com.cctvvision.player.CameraPlayerEngine
import com.cctvvision.player.StreamRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LiveMonitorUiState(
  val isLoaded: Boolean = false,
  val nvrConfig: NvrConfig = NvrConfig(),
  val layoutMode: GridLayoutMode = GridLayoutMode.GRID_2X2,
  val qualityMode: StreamQualityMode = StreamQualityMode.AUTO,
  val currentPage: Int = 0,
  val totalPages: Int = 1,
  val visibleChannels: List<CameraChannel> = emptyList(),
  val allEnabledChannels: List<CameraChannel> = emptyList(),
  val tileStates: Map<Int, CameraTileState> = emptyMap(),
  val activePassword: String = "",
)

class LiveMonitorViewModel(
  private val repository: NvrRepository,
  val playerEngine: CameraPlayerEngine,
) : ViewModel() {

  private val isForeground = MutableStateFlow(true)
  private val isSetupOpen = MutableStateFlow(false)
  private val fullscreenChannel = MutableStateFlow<Int?>(null)
  private var fullscreenAudioMuted: Boolean = true

  val uiState: StateFlow<LiveMonitorUiState> = combine(
    repository.snapshotFlow,
    playerEngine.tileStates,
  ) { snapshot, states ->
    buildUiState(snapshot, states)
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = LiveMonitorUiState(),
  )

  init {
    viewModelScope.launch {
      combine(
        repository.snapshotFlow,
        isForeground,
        isSetupOpen,
        fullscreenChannel,
      ) { snapshot, foreground, setupOpen, activeFullscreen ->
        Quadruple(snapshot, foreground, setupOpen, activeFullscreen)
      }.distinctUntilChanged().collect { (snapshot, foreground, setupOpen, activeFullscreen) ->
        if (!foreground || setupOpen || !snapshot.config.isConfigured) {
          playerEngine.releaseAll()
          return@collect
        }

        val enabled = snapshot.channels.filter { it.enabled }.sortedBy { it.channelNumber }
        if (activeFullscreen != null) {
          val target = enabled.firstOrNull { it.channelNumber == activeFullscreen }
          if (target != null) {
            val tier = RtspUrlBuilder.resolveTier(
              qualityMode = snapshot.preferences.qualityMode,
              isFullscreen = true,
            )
            val url = RtspUrlBuilder.buildUrl(snapshot.config, snapshot.password, target, tier)
            playerEngine.syncStreams(
              requests = listOf(
                StreamRequest(
                  channelNumber = target.channelNumber,
                  rtspUrl = url,
                  tier = tier,
                  audioEnabled = true,
                  audioMuted = fullscreenAudioMuted,
                ),
              ),
              forceRtpTcp = snapshot.config.forceRtpTcp,
            )
            return@collect
          }
        }

        val pageChannels = GridPagination.channelsForPage(
          allChannels = snapshot.channels,
          layout = snapshot.preferences.layoutMode,
          page = snapshot.preferences.currentPage,
          featuredChannelNumber = snapshot.preferences.featuredChannelNumber,
        )
        val gridTier = RtspUrlBuilder.resolveTier(
          qualityMode = snapshot.preferences.qualityMode,
          isFullscreen = false,
        )
        val requests = pageChannels.map { channel ->
          StreamRequest(
            channelNumber = channel.channelNumber,
            rtspUrl = RtspUrlBuilder.buildUrl(snapshot.config, snapshot.password, channel, gridTier),
            tier = gridTier,
            audioEnabled = false,
            audioMuted = true,
          )
        }
        playerEngine.syncStreams(requests, forceRtpTcp = snapshot.config.forceRtpTcp)
      }
    }
  }

  fun onForegroundChanged(foreground: Boolean) {
    isForeground.value = foreground
  }

  fun onSetupOpenChanged(setupOpen: Boolean) {
    isSetupOpen.value = setupOpen
  }

  fun setFullscreenChannel(channelNumber: Int?) {
    if (channelNumber == null) {
      fullscreenAudioMuted = true
    } else if (fullscreenChannel.value == null) {
      fullscreenAudioMuted = true
    }
    fullscreenChannel.value = channelNumber
  }

  fun selectLayout(layoutMode: GridLayoutMode) {
    viewModelScope.launch { repository.updateLayoutMode(layoutMode) }
  }

  fun cycleQualityMode() {
    val current = uiState.value.qualityMode
    val next = when (current) {
      StreamQualityMode.AUTO -> StreamQualityMode.FORCE_SUB
      StreamQualityMode.FORCE_SUB -> StreamQualityMode.FORCE_MAIN
      StreamQualityMode.FORCE_MAIN -> StreamQualityMode.AUTO
    }
    viewModelScope.launch { repository.updateQualityMode(next) }
  }

  fun nextPage() {
    val state = uiState.value
    if (state.totalPages <= 1) return
    val next = (state.currentPage + 1) % state.totalPages
    viewModelScope.launch { repository.updateCurrentPage(next) }
  }

  fun previousPage() {
    val state = uiState.value
    if (state.totalPages <= 1) return
    val prev = if (state.currentPage == 0) state.totalPages - 1 else state.currentPage - 1
    viewModelScope.launch { repository.updateCurrentPage(prev) }
  }

  fun setAudioMuted(channelNumber: Int, muted: Boolean) {
    if (fullscreenChannel.value != null) {
      fullscreenAudioMuted = muted
    }
    playerEngine.setAudioMuted(channelNumber, muted)
  }

  fun reconnectChannel(channelNumber: Int) {
    playerEngine.reconnectChannel(channelNumber)
  }

  fun reconnectAll() {
    playerEngine.reconnectAll()
  }

  override fun onCleared() {
    playerEngine.releaseAll()
    super.onCleared()
  }

  private fun buildUiState(
    snapshot: NvrSnapshot,
    states: Map<Int, CameraTileState>,
  ): LiveMonitorUiState {
    val enabled = snapshot.channels.filter { it.enabled }.sortedBy { it.channelNumber }
    val layout = snapshot.preferences.layoutMode
    val totalPages = GridPagination.totalPages(enabled.size, layout)
    val clampedPage = GridPagination.clampPage(snapshot.preferences.currentPage, enabled.size, layout)
    val visible = GridPagination.channelsForPage(
      allChannels = snapshot.channels,
      layout = layout,
      page = clampedPage,
      featuredChannelNumber = snapshot.preferences.featuredChannelNumber,
    )
    return LiveMonitorUiState(
      isLoaded = true,
      nvrConfig = snapshot.config,
      layoutMode = layout,
      qualityMode = snapshot.preferences.qualityMode,
      currentPage = clampedPage,
      totalPages = totalPages,
      visibleChannels = visible,
      allEnabledChannels = enabled,
      tileStates = states,
      activePassword = snapshot.password,
    )
  }

  private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
  )

  class Factory(
    private val repository: NvrRepository,
    private val playerEngine: CameraPlayerEngine,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return LiveMonitorViewModel(repository, playerEngine) as T
    }
  }
}
