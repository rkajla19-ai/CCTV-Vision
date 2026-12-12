package com.cctvvision.ui.live

import android.view.SurfaceView
import android.view.TextureView
import com.cctvvision.core.model.CameraChannel
import com.cctvvision.core.model.CameraTileState
import com.cctvvision.core.model.GridLayoutMode
import com.cctvvision.core.model.MonitorPreferences
import com.cctvvision.core.model.NvrConfig
import com.cctvvision.core.model.StreamQualityMode
import com.cctvvision.core.model.StreamTier
import com.cctvvision.data.repository.NvrRepository
import com.cctvvision.data.repository.NvrSnapshot
import com.cctvvision.player.CameraPlayerEngine
import com.cctvvision.player.StreamRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveMonitorViewModelTest {

  private val dispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun gridAndFullscreenSyncsSubThenMainStreamsAndReleasesOnBackground() = runTest(dispatcher) {
    val repo = FakeNvrRepository(
      NvrSnapshot(
        config = NvrConfig(host = "192.168.1.50", channelCount = 8),
        channels = NvrConfig.defaultChannels(8),
        preferences = MonitorPreferences(layoutMode = GridLayoutMode.GRID_2X2),
        password = "secret",
      ),
    )
    val engine = FakeCameraPlayerEngine()
    val vm = LiveMonitorViewModel(repo, engine)

    val collectJob = launch { vm.uiState.collect {} }
    advanceUntilIdle()

    // Grid 2x2 requests 4 SUB streams.
    assertEquals(4, engine.lastRequests.size)
    assertTrue(engine.lastRequests.all { it.tier == StreamTier.SUB })

    // Switching to 8-camera layout syncs 8 SUB streams.
    vm.selectLayout(GridLayoutMode.GRID_4X2)
    advanceUntilIdle()
    assertEquals(8, engine.lastRequests.size)

    // Opening fullscreen on CH 3 switches to 1 MAIN stream.
    vm.setFullscreenChannel(3)
    advanceUntilIdle()
    assertEquals(1, engine.lastRequests.size)
    assertEquals(3, engine.lastRequests.first().channelNumber)
    assertEquals(StreamTier.MAIN, engine.lastRequests.first().tier)

    // Backgrounding (ON_STOP) releases all hardware decoders.
    vm.onForegroundChanged(false)
    advanceUntilIdle()
    assertTrue(engine.releasedCount > 0)

    // Returning to foreground (ON_START) while in fullscreen re-syncs CH 3 MAIN stream.
    vm.onForegroundChanged(true)
    advanceUntilIdle()
    assertEquals(1, engine.lastRequests.size)
    assertEquals(StreamTier.MAIN, engine.lastRequests.first().tier)

    // Exiting fullscreen returns to 8-camera SUB grid with audio disabled again.
    vm.setFullscreenChannel(null)
    advanceUntilIdle()
    assertEquals(8, engine.lastRequests.size)
    assertTrue(engine.lastRequests.all { it.tier == StreamTier.SUB && !it.audioEnabled && it.audioMuted })

    collectJob.cancel()
  }

  @Test
  fun gridDisablesAudioAndFullscreenAudioToggleUpdatesMuteWithoutResyncingStreams() = runTest(dispatcher) {
    val repo = FakeNvrRepository(
      NvrSnapshot(
        config = NvrConfig(host = "192.168.1.10", channelCount = 4),
        channels = NvrConfig.defaultChannels(4),
        preferences = MonitorPreferences(layoutMode = GridLayoutMode.GRID_2X2),
        password = "secret",
      ),
    )
    val engine = FakeCameraPlayerEngine()
    val vm = LiveMonitorViewModel(repo, engine)

    val collectJob = launch { vm.uiState.collect {} }
    advanceUntilIdle()

    // Grid mode disables audio decoding on all 4 cameras.
    assertEquals(4, engine.lastRequests.size)
    assertTrue(engine.lastRequests.none { it.audioEnabled })
    assertTrue(engine.lastRequests.all { it.audioMuted })
    val syncCountAfterGrid = engine.syncCount

    // Opening fullscreen on CAM04 prepares RTSP audio track from the beginning while starting muted.
    vm.setFullscreenChannel(4)
    advanceUntilIdle()
    assertEquals(1, engine.lastRequests.size)
    assertEquals(4, engine.lastRequests.first().channelNumber)
    assertEquals(true, engine.lastRequests.first().audioEnabled)
    assertEquals(true, engine.lastRequests.first().audioMuted)
    val syncCountAfterFullscreen = engine.syncCount

    vm.setAudioMuted(4, false)
    advanceUntilIdle()
    assertEquals(Pair(4, false), engine.lastMuteCall)
    assertEquals(syncCountAfterFullscreen, engine.syncCount)

    vm.setAudioMuted(4, true)
    advanceUntilIdle()
    assertEquals(Pair(4, true), engine.lastMuteCall)
    assertEquals(syncCountAfterFullscreen, engine.syncCount)

    // Repeated fullscreen -> grid -> fullscreen across CAM01..CAM04 (AVC & HEVC channels)
    // requests MAIN tier with audioEnabled=true & audioMuted=true initially, then disables audio on grid return.
    for (ch in 1..4) {
      vm.setFullscreenChannel(ch)
      advanceUntilIdle()
      assertEquals(1, engine.lastRequests.size)
      assertEquals(ch, engine.lastRequests.first().channelNumber)
      assertEquals(StreamTier.MAIN, engine.lastRequests.first().tier)
      assertEquals(true, engine.lastRequests.first().audioEnabled)
      assertEquals(true, engine.lastRequests.first().audioMuted)
      assertTrue(engine.lastRequests.first().rtspUrl.contains("channel=$ch&subtype=0"))

      vm.setFullscreenChannel(null)
      advanceUntilIdle()
      assertEquals(4, engine.lastRequests.size)
      assertTrue(engine.lastRequests.all { it.tier == StreamTier.SUB && !it.audioEnabled && it.audioMuted })
    }

    // Cold relaunch simulation after force-stop / releaseAll: a fresh VM re-syncs all 4 cameras.
    vm.onForegroundChanged(false)
    advanceUntilIdle()
    assertEquals(1, engine.releasedCount)

    val relaunchedEngine = FakeCameraPlayerEngine()
    val relaunchedVm = LiveMonitorViewModel(repo, relaunchedEngine)
    val relaunchCollectJob = launch { relaunchedVm.uiState.collect {} }
    advanceUntilIdle()
    assertEquals(4, relaunchedEngine.lastRequests.size)
    assertTrue(syncCountAfterFullscreen > syncCountAfterGrid)

    collectJob.cancel()
    relaunchCollectJob.cancel()
  }

  @Test
  fun fullscreenChannelSwitchingAndLifecyclePreserveChosenMutePreferenceAndResetOnGrid() = runTest(dispatcher) {
    val repo = FakeNvrRepository(
      NvrSnapshot(
        config = NvrConfig(host = "192.168.1.10", channelCount = 4),
        channels = NvrConfig.defaultChannels(4),
        preferences = MonitorPreferences(layoutMode = GridLayoutMode.GRID_2X2),
        password = "secret",
      ),
    )
    val engine = FakeCameraPlayerEngine()
    val vm = LiveMonitorViewModel(repo, engine)

    val collectJob = launch { vm.uiState.collect {} }
    advanceUntilIdle()

    // Enter fullscreen on CAM01: starts muted with RTSP audio track enabled.
    vm.setFullscreenChannel(1)
    advanceUntilIdle()
    assertEquals(1, engine.lastRequests.first().channelNumber)
    assertEquals(true, engine.lastRequests.first().audioEnabled)
    assertEquals(true, engine.lastRequests.first().audioMuted)

    // Unmute CAM01 in fullscreen, then switch Next -> CAM02, Next -> CAM03, Prev -> CAM02:
    // chosen unmuted preference persists across Next/Prev and background/foreground resume.
    vm.setAudioMuted(1, false)
    vm.setFullscreenChannel(2)
    advanceUntilIdle()
    assertEquals(2, engine.lastRequests.first().channelNumber)
    assertEquals(true, engine.lastRequests.first().audioEnabled)
    assertEquals(false, engine.lastRequests.first().audioMuted)

    vm.onForegroundChanged(false)
    advanceUntilIdle()
    vm.onForegroundChanged(true)
    advanceUntilIdle()
    assertEquals(2, engine.lastRequests.first().channelNumber)
    assertEquals(true, engine.lastRequests.first().audioEnabled)
    assertEquals(false, engine.lastRequests.first().audioMuted)

    // Mute on CAM02, then switch to CAM03: muted preference persists while audioEnabled stays true.
    vm.setAudioMuted(2, true)
    vm.setFullscreenChannel(3)
    advanceUntilIdle()
    assertEquals(3, engine.lastRequests.first().channelNumber)
    assertEquals(true, engine.lastRequests.first().audioEnabled)
    assertEquals(true, engine.lastRequests.first().audioMuted)

    // Exit to Grid -> disables RTSP audio tracks across all 4 slots, and resets fullscreen preference to muted.
    vm.setAudioMuted(3, false)
    vm.setFullscreenChannel(null)
    advanceUntilIdle()
    assertEquals(4, engine.lastRequests.size)
    assertTrue(engine.lastRequests.all { !it.audioEnabled && it.audioMuted })

    // Re-entering fullscreen starts muted again while keeping RTSP audio track enabled.
    vm.setFullscreenChannel(4)
    advanceUntilIdle()
    assertEquals(4, engine.lastRequests.first().channelNumber)
    assertEquals(true, engine.lastRequests.first().audioEnabled)
    assertEquals(true, engine.lastRequests.first().audioMuted)

    collectJob.cancel()
  }

  @Test
  fun defaultConfigUsesFourChannelsWhilePreservingMultiChannelCompatibility() {
    val defaultConfig = NvrConfig()
    val defaultSnapshot = NvrSnapshot()

    assertEquals(4, defaultConfig.channelCount)
    assertEquals(4, defaultSnapshot.channels.size)
    assertEquals(6, NvrConfig.defaultChannels(6).size)
    assertEquals(8, NvrConfig.defaultChannels(8).size)
    assertEquals(10, NvrConfig.defaultChannels(10).size)
    assertEquals(16, NvrConfig.defaultChannels(16).size)
  }
}

private class FakeNvrRepository(initial: NvrSnapshot) : NvrRepository {
  private val state = MutableStateFlow(initial)
  override val snapshotFlow: Flow<NvrSnapshot> = state

  override suspend fun saveNvrSetup(config: NvrConfig, password: String, channels: List<CameraChannel>) {
    state.update { it.copy(config = config, password = password, channels = channels) }
  }

  override suspend fun updateLayoutMode(layoutMode: GridLayoutMode) {
    state.update { it.copy(preferences = it.preferences.copy(layoutMode = layoutMode, currentPage = 0)) }
  }

  override suspend fun updateQualityMode(qualityMode: StreamQualityMode) {
    state.update { it.copy(preferences = it.preferences.copy(qualityMode = qualityMode)) }
  }

  override suspend fun updateCurrentPage(page: Int) {
    state.update { it.copy(preferences = it.preferences.copy(currentPage = page)) }
  }

  override suspend fun updateFeaturedChannel(channelNumber: Int?) {
    state.update { it.copy(preferences = it.preferences.copy(featuredChannelNumber = channelNumber)) }
  }
}

private class FakeCameraPlayerEngine : CameraPlayerEngine {
  private val _tileStates = MutableStateFlow<Map<Int, CameraTileState>>(emptyMap())
  override val tileStates: StateFlow<Map<Int, CameraTileState>> = _tileStates.asStateFlow()

  var lastRequests: List<StreamRequest> = emptyList()
  var syncCount: Int = 0
  var lastMuteCall: Pair<Int, Boolean>? = null
  var releasedCount: Int = 0

  override fun syncStreams(requests: List<StreamRequest>, forceRtpTcp: Boolean) {
    lastRequests = requests
    syncCount++
  }

  override fun setAudioMuted(channelNumber: Int, muted: Boolean) {
    lastMuteCall = channelNumber to muted
  }
  override fun reconnectChannel(channelNumber: Int) = Unit
  override fun reconnectAll() = Unit
  override fun attachTextureView(channelNumber: Int, textureView: TextureView) = Unit
  override fun detachTextureView(channelNumber: Int, textureView: TextureView) = Unit
  override fun attachSurfaceView(channelNumber: Int, surfaceView: SurfaceView) = Unit
  override fun detachSurfaceView(channelNumber: Int, surfaceView: SurfaceView) = Unit

  override fun releaseAll() {
    releasedCount++
  }
}
