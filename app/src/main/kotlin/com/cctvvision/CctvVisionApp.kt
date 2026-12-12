package com.cctvvision

import android.app.Application
import com.cctvvision.core.security.AndroidKeystoreCredentialStore
import com.cctvvision.core.security.CredentialStore
import com.cctvvision.data.repository.DataStoreNvrRepository
import com.cctvvision.data.repository.NvrRepository
import com.cctvvision.player.CameraPlayerEngine
import com.cctvvision.player.ExoRtspPlayerPool

class AppContainer(application: Application) {
  val credentialStore: CredentialStore by lazy {
    AndroidKeystoreCredentialStore(application)
  }

  val nvrRepository: NvrRepository by lazy {
    DataStoreNvrRepository(application, credentialStore)
  }

  val playerEngine: CameraPlayerEngine by lazy {
    ExoRtspPlayerPool(application)
  }
}

class CctvVisionApp : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
  }
}
