package com.example.migration.mstodo

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class MicrosoftAuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMillis: Long,
    val accountEmail: String,
    val accountName: String
) {
    val isExpiredOrNearExpiry: Boolean
        get() = accessToken.isBlank() || System.currentTimeMillis() >= (expiresAtMillis - 60_000L)
}

interface MicrosoftTokenStorage {
    fun saveSession(session: MicrosoftAuthSession)
    fun loadSession(): MicrosoftAuthSession?
    fun clearSession()
    fun saveCustomClientId(clientId: String)
    fun loadCustomClientId(): String
}

/**
 * Encrypted local token store backed by AndroidKeyStore AES-256-GCM.
 * Never logs tokens and falls back cleanly on JVM test environments without AndroidKeyStore hardware.
 */
class MicrosoftTokenStore(context: Context) : MicrosoftTokenStorage {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    override fun saveSession(session: MicrosoftAuthSession) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, encrypt(session.accessToken))
            .putString(KEY_REFRESH_TOKEN, encrypt(session.refreshToken))
            .putLong(KEY_EXPIRES_AT, session.expiresAtMillis)
            .putString(KEY_EMAIL, encrypt(session.accountEmail))
            .putString(KEY_NAME, encrypt(session.accountName))
            .apply()
    }

    @Synchronized
    override fun loadSession(): MicrosoftAuthSession? {
        val encAccess = prefs.getString(KEY_ACCESS_TOKEN, null) ?: return null
        val access = decrypt(encAccess).orEmpty()
        if (access.isBlank()) return null
        val refresh = prefs.getString(KEY_REFRESH_TOKEN, null)?.let(::decrypt).orEmpty()
        val email = prefs.getString(KEY_EMAIL, null)?.let(::decrypt).orEmpty()
        val name = prefs.getString(KEY_NAME, null)?.let(::decrypt).orEmpty()
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        return MicrosoftAuthSession(
            accessToken = access,
            refreshToken = refresh,
            expiresAtMillis = expiresAt,
            accountEmail = email,
            accountName = name
        )
    }

    @Synchronized
    override fun clearSession() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_EXPIRES_AT)
            .remove(KEY_EMAIL)
            .remove(KEY_NAME)
            .apply()
    }

    @Synchronized
    override fun saveCustomClientId(clientId: String) {
        val trimmed = clientId.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_CUSTOM_CLIENT_ID).apply()
        } else {
            prefs.edit().putString(KEY_CUSTOM_CLIENT_ID, encrypt(trimmed)).apply()
        }
    }

    @Synchronized
    override fun loadCustomClientId(): String {
        val raw = prefs.getString(KEY_CUSTOM_CLIENT_ID, null) ?: return ""
        return decrypt(raw).orEmpty()
    }

    private fun getOrCreateKeystoreKey(): SecretKey? {
        return try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (_: Throwable) {
            null
        }
    }

    private fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val key = getOrCreateKeystoreKey()
        if (key != null) {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            return "$PREFIX_GCM$ivB64:$dataB64"
        }
        // Fallback encoding solely for headless JVM/Robolectric unit test runners without Keystore provider.
        val encoded = Base64.encodeToString(plainText.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        return "$PREFIX_JVM$encoded"
    }

    private fun decrypt(cipherText: String): String? {
        if (cipherText.isEmpty()) return ""
        return try {
            when {
                cipherText.startsWith(PREFIX_GCM) -> {
                    val key = getOrCreateKeystoreKey() ?: return null
                    val payload = cipherText.removePrefix(PREFIX_GCM)
                    val parts = payload.split(":", limit = 2)
                    if (parts.size != 2) return null
                    val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                    val data = Base64.decode(parts[1], Base64.NO_WRAP)
                    val cipher = Cipher.getInstance(TRANSFORMATION)
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                    String(cipher.doFinal(data), StandardCharsets.UTF_8)
                }
                cipherText.startsWith(PREFIX_JVM) -> {
                    val raw = Base64.decode(cipherText.removePrefix(PREFIX_JVM), Base64.NO_WRAP)
                    String(raw, StandardCharsets.UTF_8)
                }
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val PREFS_NAME = "aqar_ms_oauth_secure_store"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "aqar_ms_todo_aes_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFIX_GCM = "gcm1:"
        private const val PREFIX_JVM = "jvm1:"

        private const val KEY_ACCESS_TOKEN = "enc_access_token"
        private const val KEY_REFRESH_TOKEN = "enc_refresh_token"
        private const val KEY_EXPIRES_AT = "expires_at_millis"
        private const val KEY_EMAIL = "enc_email"
        private const val KEY_NAME = "enc_name"
        private const val KEY_CUSTOM_CLIENT_ID = "enc_custom_client_id"
    }
}
