package com.cctvvision.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cctvvision.core.model.CameraChannel
import com.cctvvision.core.model.GridLayoutMode
import com.cctvvision.core.model.MonitorPreferences
import com.cctvvision.core.model.NvrConfig
import com.cctvvision.core.model.StreamQualityMode
import com.cctvvision.core.security.CredentialStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.nvrDataStore: DataStore<Preferences> by preferencesDataStore(name = "cctv_vision_prefs")

data class NvrSnapshot(
  val config: NvrConfig = NvrConfig(),
  val channels: List<CameraChannel> = NvrConfig.defaultChannels(NvrConfig.DEFAULT_CHANNEL_COUNT),
  val preferences: MonitorPreferences = MonitorPreferences(),
  val password: String = "",
)

interface NvrRepository {
  val snapshotFlow: Flow<NvrSnapshot>
  suspend fun saveNvrSetup(config: NvrConfig, password: String, channels: List<CameraChannel>)
  suspend fun updateLayoutMode(layoutMode: GridLayoutMode)
  suspend fun updateQualityMode(qualityMode: StreamQualityMode)
  suspend fun updateCurrentPage(page: Int)
  suspend fun updateFeaturedChannel(channelNumber: Int?)
}

class DataStoreNvrRepository(
  private val context: Context,
  private val credentialStore: CredentialStore,
) : NvrRepository {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  override val snapshotFlow: Flow<NvrSnapshot> = context.nvrDataStore.data.map { prefs ->
    val config = prefs[KEY_NVR_CONFIG]?.let { raw ->
      runCatching { json.decodeFromString<NvrConfig>(raw) }.getOrNull()
    } ?: NvrConfig()

    val channels = prefs[KEY_CHANNELS]?.let { raw ->
      runCatching { json.decodeFromString<List<CameraChannel>>(raw) }.getOrNull()
    } ?: NvrConfig.defaultChannels(config.channelCount)

    val monitorPrefs = prefs[KEY_MONITOR_PREFS]?.let { raw ->
      runCatching { json.decodeFromString<MonitorPreferences>(raw) }.getOrNull()
    } ?: MonitorPreferences()

    NvrSnapshot(
      config = config,
      channels = channels,
      preferences = monitorPrefs,
      password = credentialStore.getPassword(config.id),
    )
  }.flowOn(Dispatchers.IO)

  override suspend fun saveNvrSetup(
    config: NvrConfig,
    password: String,
    channels: List<CameraChannel>,
  ) {
    credentialStore.savePassword(config.id, password)
    val normalizedChannels = normalizeChannelList(config.channelCount, channels)
    context.nvrDataStore.edit { prefs ->
      prefs[KEY_NVR_CONFIG] = json.encodeToString(config)
      prefs[KEY_CHANNELS] = json.encodeToString(normalizedChannels)
    }
  }

  override suspend fun updateLayoutMode(layoutMode: GridLayoutMode) {
    updateMonitorPrefs { it.copy(layoutMode = layoutMode, currentPage = 0) }
  }

  override suspend fun updateQualityMode(qualityMode: StreamQualityMode) {
    updateMonitorPrefs { it.copy(qualityMode = qualityMode) }
  }

  override suspend fun updateCurrentPage(page: Int) {
    updateMonitorPrefs { it.copy(currentPage = page.coerceAtLeast(0)) }
  }

  override suspend fun updateFeaturedChannel(channelNumber: Int?) {
    updateMonitorPrefs { it.copy(featuredChannelNumber = channelNumber) }
  }

  private suspend fun updateMonitorPrefs(transform: (MonitorPreferences) -> MonitorPreferences) {
    context.nvrDataStore.edit { prefs ->
      val current = prefs[KEY_MONITOR_PREFS]?.let { raw ->
        runCatching { json.decodeFromString<MonitorPreferences>(raw) }.getOrNull()
      } ?: MonitorPreferences()
      prefs[KEY_MONITOR_PREFS] = json.encodeToString(transform(current))
    }
  }

  private fun normalizeChannelList(
    channelCount: Int,
    channels: List<CameraChannel>,
  ): List<CameraChannel> {
    val existingByNum = channels.associateBy { it.channelNumber }
    return (1..channelCount.coerceIn(1, 16)).map { num ->
      existingByNum[num] ?: CameraChannel(
        channelNumber = num,
        label = "CAM ${num.toString().padStart(2, '0')}",
      )
    }
  }

  private companion object {
    val KEY_NVR_CONFIG = stringPreferencesKey("nvr_config_json")
    val KEY_CHANNELS = stringPreferencesKey("channels_json")
    val KEY_MONITOR_PREFS = stringPreferencesKey("monitor_prefs_json")
  }
}
