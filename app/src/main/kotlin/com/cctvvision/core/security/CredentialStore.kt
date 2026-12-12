package com.cctvvision.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Abstraction for storing NVR credentials securely without exposing plaintext passwords in preferences or logs.
 */
interface CredentialStore {
  fun savePassword(nvrId: String, password: String)
  fun getPassword(nvrId: String): String
  fun deletePassword(nvrId: String)
}

/**
 * Encrypts NVR passwords using an AES-256-GCM key backed by AndroidKeyStore.
 */
class AndroidKeystoreCredentialStore(context: Context) : CredentialStore {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun savePassword(nvrId: String, password: String) {
    if (password.isEmpty()) {
      deletePassword(nvrId)
      return
    }
    val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
    val iv = cipher.iv
    val cipherBytes = cipher.doFinal(password.toByteArray(StandardCharsets.UTF_8))
    val encoded = "${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(cipherBytes, Base64.NO_WRAP)}"
    prefs.edit().putString(keyFor(nvrId), encoded).apply()
  }

  override fun getPassword(nvrId: String): String {
    val raw = prefs.getString(keyFor(nvrId), null) ?: return ""
    val parts = raw.split(':')
    if (parts.size != 2) return ""
    return runCatching {
      val iv = Base64.decode(parts[0], Base64.NO_WRAP)
      val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
      String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
    }.getOrDefault("")
  }

  override fun deletePassword(nvrId: String) {
    prefs.edit().remove(keyFor(nvrId)).apply()
  }

  private fun getOrCreateSecretKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec = KeyGenParameterSpec.Builder(
      KEY_ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  private fun keyFor(nvrId: String): String = "nvr_pwd_$nvrId"

  private companion object {
    const val PREFS_NAME = "cctv_vision_keystore_creds"
    const val ANDROID_KEYSTORE = "AndroidKeyStore"
    const val KEY_ALIAS = "cctv_vision_nvr_aes_key"
    const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    const val GCM_TAG_BITS = 128
  }
}
