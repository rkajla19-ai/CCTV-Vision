package com.cctvvision.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.SystemClock
import android.util.Log
import android.view.SurfaceView
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import com.cctvvision.core.model.CameraTileState
import com.cctvvision.core.model.TileStatus
import com.cctvvision.core.rtsp.RtspUrlBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Validated Media3 buffer thresholds for low-latency live RTSP playback.
 * Enforces Media3's [DefaultLoadControl] invariants before player construction.
 */
data class RtspLoadControlConfig(
  val minBufferMs: Int = 500,
  val maxBufferMs: Int = 1_500,
  val bufferForPlaybackMs: Int = 150,
  val bufferForPlaybackAfterRebufferMs: Int = 300,
) {
  init {
    require(bufferForPlaybackMs >= 0) { "bufferForPlaybackMs must be >= 0" }
    require(bufferForPlaybackAfterRebufferMs >= 0) { "bufferForPlaybackAfterRebufferMs must be >= 0" }
    require(minBufferMs >= bufferForPlaybackMs) {
      "minBufferMs ($minBufferMs) cannot be less than bufferForPlaybackMs ($bufferForPlaybackMs)"
    }
    require(minBufferMs >= bufferForPlaybackAfterRebufferMs) {
      "minBufferMs ($minBufferMs) cannot be less than bufferForPlaybackAfterRebufferMs ($bufferForPlaybackAfterRebufferMs)"
    }
    require(maxBufferMs >= minBufferMs) {
      "maxBufferMs ($maxBufferMs) cannot be less than minBufferMs ($minBufferMs)"
    }
  }
}

@OptIn(UnstableApi::class)
internal fun buildRtspLoadControl(
  config: RtspLoadControlConfig = RtspLoadControlConfig(),
): DefaultLoadControl {
  return DefaultLoadControl.Builder()
    .setBufferDurationsMs(
      config.minBufferMs,
      config.maxBufferMs,
      config.bufferForPlaybackMs,
      config.bufferForPlaybackAfterRebufferMs,
    )
    .build()
}

internal sealed interface BoundVideoView<out TV, out SV> {
  data class Texture<TV>(val view: TV) : BoundVideoView<TV, Nothing>
  data class Surface<SV>(val view: SV) : BoundVideoView<Nothing, SV>
}

internal data class AudioPolicyState(
  val trackTypeAudioDisabled: Boolean,
  val volume: Float,
)

/**
 * Separates RTSP audio track preparation ([trackTypeAudioDisabled]) from audible [volume] mute.
 * Grid streams keep audio disabled so Media3 never allocates G.711 decoders or AudioTracks;
 * fullscreen prepares audio at startup with volume=0f when muted so unmuting needs no reconnect.
 */
internal object RtspAudioPolicy {
  fun resolve(
    audioTrackEnabled: Boolean,
    audioMuted: Boolean,
  ): AudioPolicyState {
    val trackDisabled = !audioTrackEnabled
    val volume = if (audioTrackEnabled && !audioMuted) 1f else 0f
    return AudioPolicyState(
      trackTypeAudioDisabled = trackDisabled,
      volume = volume,
    )
  }

  fun shouldReprepareExistingSlot(
    urlChanged: Boolean,
    tcpChanged: Boolean,
    tierChanged: Boolean,
    audioTrackChanged: Boolean,
  ): Boolean {
    return urlChanged || tcpChanged || tierChanged || audioTrackChanged
  }
}

/**
 * Tracks UI-owned video views independently of [ExoPlayer] slot lifetimes so view
 * bindings survive cold-start races, `ON_STOP` -> `ON_START` releases, and slot recreation.
 */
internal class SurfaceBindingRegistry<TV : Any, SV : Any> {
  private val bindings = mutableMapOf<Int, BoundVideoView<TV, SV>>()

  fun registerTexture(channelNumber: Int, view: TV): List<Int> {
    val evictedChannels = bindings.entries
      .filter { it.key != channelNumber && (it.value as? BoundVideoView.Texture<TV>)?.view === view }
      .map { it.key }
    evictedChannels.forEach { bindings.remove(it) }
    bindings[channelNumber] = BoundVideoView.Texture(view)
    return evictedChannels
  }

  fun unregisterTexture(channelNumber: Int, view: TV): Boolean {
    val existing = bindings[channelNumber] as? BoundVideoView.Texture<TV> ?: return false
    if (existing.view !== view) return false
    bindings.remove(channelNumber)
    return true
  }

  fun registerSurface(channelNumber: Int, view: SV): List<Int> {
    val evictedChannels = bindings.entries
      .filter { it.key != channelNumber && (it.value as? BoundVideoView.Surface<SV>)?.view === view }
      .map { it.key }
    evictedChannels.forEach { bindings.remove(it) }
    bindings[channelNumber] = BoundVideoView.Surface(view)
    return evictedChannels
  }

  fun unregisterSurface(channelNumber: Int, view: SV): Boolean {
    val existing = bindings[channelNumber] as? BoundVideoView.Surface<SV> ?: return false
    if (existing.view !== view) return false
    bindings.remove(channelNumber)
    return true
  }

  fun getBinding(channelNumber: Int): BoundVideoView<TV, SV>? = bindings[channelNumber]

  fun activeBindingCount(): Int = bindings.size
}

/**
 * Maps ExoPlayer playback states and first-frame rendering signals to [TileStatus].
 * Preserves [TileStatus.OFFLINE] and [TileStatus.RECONNECTING] across background retry probes so
 * unavailable channels do not flicker back to CONNECTING/BUFFERING until a real frame renders.
 */
internal object PlaybackStatusPolicy {
  fun statusOnReady(
    hasRenderedFirstFrame: Boolean,
    currentStatus: TileStatus = TileStatus.CONNECTING,
  ): TileStatus {
    if (hasRenderedFirstFrame) return TileStatus.LIVE
    return if (
      currentStatus == TileStatus.OFFLINE ||
      currentStatus == TileStatus.RECONNECTING ||
      currentStatus == TileStatus.STALLED
    ) {
      currentStatus
    } else {
      TileStatus.BUFFERING
    }
  }

  fun statusOnBuffering(
    hasRenderedFirstFrame: Boolean,
    currentStatus: TileStatus = TileStatus.CONNECTING,
  ): TileStatus {
    if (hasRenderedFirstFrame) return TileStatus.BUFFERING
    return if (
      currentStatus == TileStatus.OFFLINE ||
      currentStatus == TileStatus.RECONNECTING ||
      currentStatus == TileStatus.STALLED
    ) {
      currentStatus
    } else {
      TileStatus.CONNECTING
    }
  }
}

/**
 * Staggers concurrent ExoPlayer stream preparation so rapid page/layout transitions do not
 * drop UI frames or overwhelm the NVR with simultaneous RTSP handshakes during teardown.
 */
internal object StreamSyncScheduler {
  const val FULLSCREEN_SETTLE_DELAY_MS = 100L
  const val TEARDOWN_SETTLE_DELAY_MS = 180L
  const val SMALL_GRID_STAGGER_MS = 60L
  const val LARGE_GRID_STAGGER_MS = 120L

  fun computePrepareDelayMs(
    slotIndex: Int,
    totalCount: Int,
    hadReleasedSlots: Boolean,
    hadTierOrUrlChanges: Boolean = false,
  ): Long {
    val safeIndex = slotIndex.coerceAtLeast(0)
    val shouldSettle = hadReleasedSlots || hadTierOrUrlChanges
    if (totalCount <= 1) {
      return if (shouldSettle) FULLSCREEN_SETTLE_DELAY_MS else 0L
    }
    val settleDelay = if (shouldSettle) TEARDOWN_SETTLE_DELAY_MS else 0L
    val stepMs = if (totalCount <= 4) SMALL_GRID_STAGGER_MS else LARGE_GRID_STAGGER_MS
    return settleDelay + safeIndex * stepMs
  }
}

/**
 * Manages pooled Media3 [ExoPlayer] instances for up to 8 concurrent RTSP camera streams.
 * Must be invoked from the main thread for player creation/surface attachment.
 */
@OptIn(UnstableApi::class)
class ExoRtspPlayerPool(
  private val context: Context,
  private val stabilityConfig: RtspStabilityConfig = RtspStabilityConfig(),
) : CameraPlayerEngine {

  private class Slot(
    val channelNumber: Int,
    var request: StreamRequest,
    var forceRtpTcp: Boolean,
    var player: ExoPlayer,
    var listener: Player.Listener,
    var frameMetadataListener: VideoFrameMetadataListener,
    val controller: ChannelStabilityController,
    var isPlayerReleased: Boolean = false,
    var prepareJob: Job? = null,
    var retryJob: Job? = null,
    var textureView: TextureView? = null,
    var surfaceView: SurfaceView? = null,
  )

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val slots = mutableMapOf<Int, Slot>()
  private val viewRegistry = SurfaceBindingRegistry<TextureView, SurfaceView>()
  private var networkCallback: ConnectivityManager.NetworkCallback? = null
  private var networkLostSinceStart = false

  private val _tileStates = MutableStateFlow<Map<Int, CameraTileState>>(emptyMap())
  override val tileStates: StateFlow<Map<Int, CameraTileState>> = _tileStates.asStateFlow()

  override fun syncStreams(requests: List<StreamRequest>, forceRtpTcp: Boolean) {
    val desiredByChannel = requests.associateBy { it.channelNumber }

    // Release unneeded decoders first to free hardware MediaCodec instances on Android TV.
    val toRemove = slots.keys.filter { it !in desiredByChannel }
    val hadReleasedSlots = toRemove.isNotEmpty()
    toRemove.forEach { ch -> releaseSlot(ch) }

    if (requests.isNotEmpty()) {
      ensureNetworkMonitorRegistered()
    }

    var hadTierOrUrlChanges = false
    val pendingPrepares = mutableListOf<Pair<Slot, Boolean>>()
    requests.forEach { req ->
      val existing = slots[req.channelNumber]
      if (existing == null) {
        val created = createSlot(req, forceRtpTcp)
        pendingPrepares += created to true
      } else {
        val urlChanged = existing.request.rtspUrl != req.rtspUrl
        val tcpChanged = existing.forceRtpTcp != forceRtpTcp
        val tierChanged = existing.request.tier != req.tier
        val audioTrackChanged = existing.request.audioEnabled != req.audioEnabled
        val audioMuteChanged = existing.request.audioMuted != req.audioMuted
        existing.request = req
        existing.forceRtpTcp = forceRtpTcp
        if (!existing.isPlayerReleased && (audioTrackChanged || audioMuteChanged)) {
          applyAudioPolicy(
            player = existing.player,
            audioTrackEnabled = req.audioEnabled,
            audioMuted = req.audioMuted,
          )
        }
        updateTileState(req.channelNumber) {
          it.copy(
            activeTier = req.tier,
            isMuted = req.audioMuted,
            videoWidth = if (urlChanged || tierChanged) 0 else it.videoWidth,
            videoHeight = if (urlChanged || tierChanged) 0 else it.videoHeight,
          )
        }
        if (
          RtspAudioPolicy.shouldReprepareExistingSlot(
            urlChanged = urlChanged,
            tcpChanged = tcpChanged,
            tierChanged = tierChanged,
            audioTrackChanged = audioTrackChanged,
          )
        ) {
          hadTierOrUrlChanges = true
          pendingPrepares += existing to true
        }
      }
    }

    val prepareTotal = pendingPrepares.size
    pendingPrepares.forEachIndexed { index, (slot, resetAttempt) ->
      val delayMs = StreamSyncScheduler.computePrepareDelayMs(
        slotIndex = index,
        totalCount = prepareTotal,
        hadReleasedSlots = hadReleasedSlots,
        hadTierOrUrlChanges = hadTierOrUrlChanges,
      )
      prepareStream(slot, resetAttempt = resetAttempt, initialDelayMs = delayMs)
    }
  }

  override fun setAudioMuted(channelNumber: Int, muted: Boolean) {
    val slot = slots[channelNumber] ?: return
    slot.request = slot.request.copy(audioMuted = muted)
    if (!slot.isPlayerReleased) {
      applyAudioPolicy(
        player = slot.player,
        audioTrackEnabled = slot.request.audioEnabled,
        audioMuted = muted,
      )
    }
    updateTileState(channelNumber) { it.copy(isMuted = muted) }
  }

  override fun reconnectChannel(channelNumber: Int) {
    val slot = slots[channelNumber] ?: return
    prepareStream(slot, resetAttempt = true)
  }

  override fun reconnectAll() {
    val activeSlots = slots.values.toList()
    activeSlots.forEachIndexed { index, slot ->
      val delayMs = StreamSyncScheduler.computePrepareDelayMs(
        slotIndex = index,
        totalCount = activeSlots.size,
        hadReleasedSlots = false,
      )
      prepareStream(slot, resetAttempt = true, initialDelayMs = delayMs)
    }
  }

  override fun attachTextureView(channelNumber: Int, textureView: TextureView) {
    val evictedChannels = viewRegistry.registerTexture(channelNumber, textureView)
    evictedChannels.forEach { oldChannel ->
      val oldSlot = slots[oldChannel] ?: return@forEach
      if (oldSlot.textureView === textureView) {
        if (!oldSlot.isPlayerReleased) {
          oldSlot.player.clearVideoTextureView(textureView)
        }
        oldSlot.textureView = null
      }
    }
    slots[channelNumber]?.let { applyRegisteredView(it) }
  }

  override fun detachTextureView(channelNumber: Int, textureView: TextureView) {
    viewRegistry.unregisterTexture(channelNumber, textureView)
    val slot = slots[channelNumber] ?: return
    if (slot.textureView === textureView) {
      if (!slot.isPlayerReleased) {
        slot.player.clearVideoTextureView(textureView)
      }
      slot.textureView = null
    }
  }

  override fun attachSurfaceView(channelNumber: Int, surfaceView: SurfaceView) {
    val evictedChannels = viewRegistry.registerSurface(channelNumber, surfaceView)
    evictedChannels.forEach { oldChannel ->
      val oldSlot = slots[oldChannel] ?: return@forEach
      if (oldSlot.surfaceView === surfaceView) {
        if (!oldSlot.isPlayerReleased) {
          oldSlot.player.clearVideoSurfaceView(surfaceView)
        }
        oldSlot.surfaceView = null
      }
    }
    slots[channelNumber]?.let { applyRegisteredView(it) }
  }

  override fun detachSurfaceView(channelNumber: Int, surfaceView: SurfaceView) {
    viewRegistry.unregisterSurface(channelNumber, surfaceView)
    val slot = slots[channelNumber] ?: return
    if (slot.surfaceView === surfaceView) {
      if (!slot.isPlayerReleased) {
        slot.player.clearVideoSurfaceView(surfaceView)
      }
      slot.surfaceView = null
    }
  }

  private fun applyRegisteredView(slot: Slot) {
    if (slot.isPlayerReleased) return
    when (val binding = viewRegistry.getBinding(slot.channelNumber)) {
      is BoundVideoView.Texture -> {
        if (slot.textureView !== binding.view) {
          slot.surfaceView?.let { slot.player.clearVideoSurfaceView(it) }
          slot.surfaceView = null
          slot.textureView?.let { slot.player.clearVideoTextureView(it) }
          slot.textureView = binding.view
          slot.player.setVideoTextureView(binding.view)
        }
      }
      is BoundVideoView.Surface -> {
        if (slot.surfaceView !== binding.view) {
          slot.textureView?.let { slot.player.clearVideoTextureView(it) }
          slot.textureView = null
          slot.surfaceView?.let { slot.player.clearVideoSurfaceView(it) }
          slot.surfaceView = binding.view
          slot.player.setVideoSurfaceView(binding.view)
        }
      }
      null -> Unit
    }
  }

  override fun releaseAll() {
    unregisterNetworkMonitor()
    slots.keys.toList().forEach { releaseSlot(it) }
  }

  private fun createSlot(request: StreamRequest, forceRtpTcp: Boolean): Slot {
    val channelNumber = request.channelNumber
    lateinit var slot: Slot

    val controller = ChannelStabilityController(
      scope = scope,
      clockMs = SystemClock::elapsedRealtime,
      config = stabilityConfig,
      isPlayerBuffering = {
        val current = slots[channelNumber]
        current != null && !current.isPlayerReleased && current.player.playbackState == Player.STATE_BUFFERING
      },
      isPlayerReadyAndPlaying = {
        val current = slots[channelNumber]
        current != null &&
          !current.isPlayerReleased &&
          current.player.playbackState == Player.STATE_READY &&
          current.player.playWhenReady
      },
      isMainTier = {
        slots[channelNumber]?.request?.tier == com.cctvvision.core.model.StreamTier.MAIN
      },
      onStateUpdated = { status, retryAttempt, errorMessage, lastRenderedFrameMs ->
        updateTileState(channelNumber) {
          it.copy(
            status = status,
            retryAttempt = retryAttempt,
            errorMessage = errorMessage,
            lastRenderedFrameMs = lastRenderedFrameMs,
          )
        }
      },
      onStallWatchdogTimeout = { reason ->
        slots[channelNumber]?.let { activeSlot ->
          scheduleReconnect(activeSlot, reason = reason)
        }
      },
      onVideoFreezeDetected = {
        slots[channelNumber]?.let { activeSlot ->
          recoverStalledChannel(activeSlot)
        }
      },
    )

    val player = buildConfiguredPlayer(
      audioTrackEnabled = request.audioEnabled,
      audioMuted = request.audioMuted,
    )
    val dummyListener = object : Player.Listener {}
    val dummyFrameListener = VideoFrameMetadataListener { _, _, _, _ -> }

    slot = Slot(
      channelNumber = channelNumber,
      request = request,
      forceRtpTcp = forceRtpTcp,
      player = player,
      listener = dummyListener,
      frameMetadataListener = dummyFrameListener,
      controller = controller,
    )

    bindListenersToPlayer(slot, player)
    slots[channelNumber] = slot
    applyRegisteredView(slot)

    _tileStates.update { current ->
      current + (
        channelNumber to CameraTileState(
          channelNumber = channelNumber,
          status = TileStatus.CONNECTING,
          activeTier = request.tier,
          isMuted = request.audioMuted,
        )
      )
    }

    return slot
  }

  private fun buildConfiguredPlayer(
    audioTrackEnabled: Boolean,
    audioMuted: Boolean,
  ): ExoPlayer {
    val loadControl = buildRtspLoadControl()
    return ExoPlayer.Builder(context)
      .setLoadControl(loadControl)
      .build()
      .apply {
        playWhenReady = true
        applyAudioPolicy(
          player = this,
          audioTrackEnabled = audioTrackEnabled,
          audioMuted = audioMuted,
        )
      }
  }

  private fun applyAudioPolicy(
    player: ExoPlayer,
    audioTrackEnabled: Boolean,
    audioMuted: Boolean,
  ) {
    val policy = RtspAudioPolicy.resolve(
      audioTrackEnabled = audioTrackEnabled,
      audioMuted = audioMuted,
    )
    val isCurrentlyDisabled = C.TRACK_TYPE_AUDIO in player.trackSelectionParameters.disabledTrackTypes
    if (isCurrentlyDisabled != policy.trackTypeAudioDisabled) {
      player.trackSelectionParameters = player.trackSelectionParameters
        .buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, policy.trackTypeAudioDisabled)
        .build()
    }
    player.volume = policy.volume
  }

  private fun bindListenersToPlayer(slot: Slot, player: ExoPlayer) {
    val listener = createPlayerListener(slot, player)
    val frameListener = VideoFrameMetadataListener { _, _, _, _ ->
      if (slots[slot.channelNumber] === slot && slot.player === player && !slot.isPlayerReleased) {
        slot.controller.onVideoFrameTimestamp()
      }
    }
    slot.listener = listener
    slot.frameMetadataListener = frameListener
    player.addListener(listener)
    player.setVideoFrameMetadataListener(frameListener)
  }

  private fun ensureActivePlayer(slot: Slot) {
    if (!slot.isPlayerReleased) return
    val newPlayer = buildConfiguredPlayer(
      audioTrackEnabled = slot.request.audioEnabled,
      audioMuted = slot.request.audioMuted,
    )
    slot.player = newPlayer
    slot.isPlayerReleased = false
    bindListenersToPlayer(slot, newPlayer)
    applyRegisteredView(slot)
  }

  private fun prepareStream(
    slot: Slot,
    resetAttempt: Boolean,
    initialDelayMs: Long = 0L,
  ) {
    slot.prepareJob?.cancel()
    slot.prepareJob = null
    slot.retryJob?.cancel()
    slot.retryJob = null

    ensureActivePlayer(slot)
    // Stop any previous stream immediately so outgoing higher-resolution decoders do not keep
    // pushing frames onto a newly attached grid TextureView during stagger delay.
    slot.player.stop()
    slot.player.clearMediaItems()
    slot.controller.beginPrepare(
      resetAttempt = resetAttempt,
      delayPending = initialDelayMs > 0L,
    )

    if (slot.request.rtspUrl.isBlank()) {
      slot.controller.onInvalidUrl()
      return
    }

    slot.prepareJob = scope.launch {
      if (initialDelayMs > 0L) {
        delay(initialDelayMs)
      }
      if (slots[slot.channelNumber] !== slot) return@launch

      ensureActivePlayer(slot)
      applyRegisteredView(slot)
      applyAudioPolicy(
        player = slot.player,
        audioTrackEnabled = slot.request.audioEnabled,
        audioMuted = slot.request.audioMuted,
      )
      slot.controller.onPrepareStarted()

      val endpoint = RtspUrlBuilder.describeEndpoint(slot.request.rtspUrl)
      val transport = if (slot.forceRtpTcp) "TCP" else "UDP"
      Log.i(TAG, "CAM ${slot.channelNumber} connecting to $endpoint (${slot.request.tier.label}, $transport)")

      val mediaSource = RtspMediaSource.Factory()
        .setForceUseRtpTcp(slot.forceRtpTcp)
        .setTimeoutMs(6_000L)
        .createMediaSource(MediaItem.fromUri(slot.request.rtspUrl))

      slot.player.setMediaSource(mediaSource)
      slot.player.prepare()
      slot.player.playWhenReady = true
    }
  }

  private fun createPlayerListener(slot: Slot, boundPlayer: ExoPlayer): Player.Listener {
    return object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        if (slots[slot.channelNumber] !== slot || slot.player !== boundPlayer || slot.isPlayerReleased) {
          return
        }
        when (playbackState) {
          Player.STATE_READY -> slot.controller.onPlaybackReady()
          Player.STATE_BUFFERING -> slot.controller.onPlaybackBuffering()
          Player.STATE_ENDED -> {
            slot.controller.onStreamEnded()
            scheduleReconnect(slot, reason = "Stream ended")
          }
          Player.STATE_IDLE -> Unit
        }
      }

      override fun onRenderedFirstFrame() {
        if (slots[slot.channelNumber] !== slot || slot.player !== boundPlayer || slot.isPlayerReleased) {
          return
        }
        Log.i(TAG, "CAM ${slot.channelNumber} rendered first frame (${slot.request.tier.label})")
        slot.controller.onRenderedFirstFrame()
      }

      override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (slots[slot.channelNumber] !== slot || slot.player !== boundPlayer || slot.isPlayerReleased) {
          return
        }
        if (videoSize.width > 0 && videoSize.height > 0) {
          updateTileState(slot.channelNumber) {
            it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
          }
        }
      }

      override fun onPlayerError(error: PlaybackException) {
        if (slots[slot.channelNumber] !== slot || slot.player !== boundPlayer || slot.isPlayerReleased) {
          return
        }
        val endpoint = RtspUrlBuilder.describeEndpoint(slot.request.rtspUrl)
        val rootCause = generateSequence(error as Throwable) { it.cause }.lastOrNull() ?: error
        val causeName = rootCause.javaClass.simpleName
        val rawDetail = error.cause?.message ?: error.message ?: "Stream error"
        val detail = RtspUrlBuilder.sanitizeDiagnosticText(rawDetail)
        Log.w(TAG, "CAM ${slot.channelNumber} player error [$endpoint, $causeName]: $detail")
        if (StreamWatchdog.isAuthFailure(detail)) {
          slot.retryJob?.cancel()
          slot.retryJob = null
          slot.player.stop()
          slot.player.clearMediaItems()
          slot.controller.onAuthFailure()
        } else {
          val reasonWithEndpoint = if (endpoint != "unknown-endpoint") "$detail ($endpoint)" else detail
          scheduleReconnect(
            slot = slot,
            reason = reasonWithEndpoint,
            permanentError = StreamWatchdog.isPermanentChannelError(detail),
          )
        }
      }
    }
  }

  private fun recoverStalledChannel(slot: Slot) {
    if (slots[slot.channelNumber] !== slot) return
    if (slot.retryJob?.isActive == true) return

    slot.prepareJob?.cancel()
    slot.prepareJob = null

    val nextAttempt = slot.controller.retryAttempt + 1
    Log.w(TAG, "CAM ${slot.channelNumber} STALLED (no video frame progress); isolating decoder recovery attempt #$nextAttempt")

    // Release ONLY the stalled channel's ExoPlayer & MediaCodec while keeping other cameras running.
    releasePlayerFromSlot(slot)

    if (!StreamWatchdog.shouldContinueRetrying(nextAttempt)) {
      Log.w(TAG, "CAM ${slot.channelNumber} recovery retries exhausted -> OFFLINE")
      slot.controller.onReconnectScheduled(
        nextAttempt = nextAttempt,
        reason = "Video frame stalled",
        permanentError = false,
        exhausted = true,
      )
      return
    }

    val backoffMs = StreamWatchdog.computeBackoffMs(nextAttempt)
    val settleDelayMs = 400L.coerceAtMost(backoffMs)
    val remainingDelayMs = (backoffMs - settleDelayMs).coerceAtLeast(0L)

    slot.retryJob = scope.launch {
      delay(settleDelayMs)
      if (slots[slot.channelNumber] !== slot) return@launch
      slot.controller.markTransitioningToReconnecting(nextAttempt, "Recovering frozen decoder")

      if (remainingDelayMs > 0L) {
        delay(remainingDelayMs)
      }
      if (slots[slot.channelNumber] !== slot) return@launch

      ensureActivePlayer(slot)
      prepareStream(slot, resetAttempt = false)
    }
  }

  private fun scheduleReconnect(
    slot: Slot,
    reason: String,
    permanentError: Boolean = false,
  ) {
    if (slots[slot.channelNumber] !== slot) return

    slot.prepareJob?.cancel()
    slot.prepareJob = null
    slot.retryJob?.cancel()
    slot.retryJob = null

    // Release active RTSP socket during backoff or offline state so hung channels do not saturate NVR slots.
    if (!slot.isPlayerReleased) {
      slot.player.stop()
      slot.player.clearMediaItems()
    }

    val nextAttempt = if (permanentError) {
      StreamWatchdog.MAX_RETRY_ATTEMPTS
    } else {
      slot.controller.retryAttempt + 1
    }
    val exhausted = permanentError || !StreamWatchdog.shouldContinueRetrying(nextAttempt)

    slot.controller.onReconnectScheduled(
      nextAttempt = nextAttempt,
      reason = reason,
      permanentError = permanentError,
      exhausted = exhausted,
    )

    if (exhausted) {
      return
    }

    val delayMs = StreamWatchdog.computeBackoffMs(nextAttempt)
    val endpoint = RtspUrlBuilder.describeEndpoint(slot.request.rtspUrl)
    Log.w(TAG, "CAM ${slot.channelNumber} scheduling reconnect #$nextAttempt in ${delayMs}ms [$endpoint] ($reason)")
    slot.retryJob = scope.launch {
      delay(delayMs)
      if (slots[slot.channelNumber] === slot) {
        prepareStream(slot, resetAttempt = false)
      }
    }
  }

  private fun ensureNetworkMonitorRegistered() {
    if (networkCallback != null) return
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onLost(network: Network) {
        scope.launch { networkLostSinceStart = true }
      }

      override fun onAvailable(network: Network) {
        scope.launch {
          if (!networkLostSinceStart) return@launch
          networkLostSinceStart = false
          val offlineSlots = slots.values.filter { slot ->
            val status = _tileStates.value[slot.channelNumber]?.status
            status == TileStatus.OFFLINE || status == TileStatus.RECONNECTING
          }
          offlineSlots.forEachIndexed { index, slot ->
            val delayMs = StreamSyncScheduler.computePrepareDelayMs(
              slotIndex = index,
              totalCount = offlineSlots.size,
              hadReleasedSlots = false,
            )
            prepareStream(slot, resetAttempt = true, initialDelayMs = delayMs)
          }
        }
      }
    }
    runCatching {
      cm.registerDefaultNetworkCallback(callback)
      networkCallback = callback
    }
  }

  private fun unregisterNetworkMonitor() {
    val callback = networkCallback ?: return
    networkCallback = null
    networkLostSinceStart = false
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
    runCatching { cm.unregisterNetworkCallback(callback) }
  }

  private fun releasePlayerFromSlot(slot: Slot) {
    if (slot.isPlayerReleased) return
    slot.isPlayerReleased = true
    slot.textureView?.let { slot.player.clearVideoTextureView(it) }
    slot.textureView = null
    slot.surfaceView?.let { slot.player.clearVideoSurfaceView(it) }
    slot.surfaceView = null
    slot.player.removeListener(slot.listener)
    slot.player.clearVideoFrameMetadataListener(slot.frameMetadataListener)
    slot.player.stop()
    slot.player.clearMediaItems()
    slot.player.release()
  }

  private fun releaseSlot(channelNumber: Int) {
    val slot = slots.remove(channelNumber) ?: return
    slot.prepareJob?.cancel()
    slot.prepareJob = null
    slot.retryJob?.cancel()
    slot.retryJob = null
    slot.controller.markReleased()
    releasePlayerFromSlot(slot)
    _tileStates.update { it - channelNumber }
  }

  private fun updateTileState(
    channelNumber: Int,
    transform: (CameraTileState) -> CameraTileState,
  ) {
    _tileStates.update { map ->
      val current = map[channelNumber] ?: CameraTileState(channelNumber = channelNumber)
      map + (channelNumber to transform(current))
    }
  }

  private companion object {
    const val TAG = "ExoRtspPlayerPool"
  }
}
