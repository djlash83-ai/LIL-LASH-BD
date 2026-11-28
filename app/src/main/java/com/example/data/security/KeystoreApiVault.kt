package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.vaultDataStore by preferencesDataStore(name = "titanx_api_vault")

data class BrokerCredentials(
    val apiToken: String = "",
    val apiSecret: String = ""
) {
    val hasToken: Boolean get() = apiToken.isNotBlank()

    fun maskedToken(): String {
        val trimmed = apiToken.trim()
        if (trimmed.isBlank()) return "Not configured"
        if (trimmed.length <= 6) return "••••••"
        return "••••••••${trimmed.takeLast(4)}"
    }
}

/**
 * Hardware-backed Android Keystore AES-256-GCM vault for storing broker API tokens and secrets
 * strictly on-device. Raw credentials are never written to Firestore.
 */
class KeystoreApiVault(private val appContext: Context) {

    private val keyAlias = "titanx_broker_vault_aes_key"
    private val gcmIvLength = 12
    private val gcmTagBits = 128

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        if (plaintext.isBlank()) return ""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val buffer = ByteBuffer.allocate(4 + iv.size + ciphertext.size)
        buffer.putInt(iv.size)
        buffer.put(iv)
        buffer.put(ciphertext)
        return Base64.encodeToString(buffer.array(), Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        if (encoded.isBlank()) return ""
        return try {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            val buffer = ByteBuffer.wrap(raw)
            val ivLen = buffer.int
            if (ivLen != gcmIvLength) return ""
            val iv = ByteArray(ivLen)
            buffer.get(iv)
            val ciphertext = ByteArray(buffer.remaining())
            buffer.get(ciphertext)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(gcmTagBits, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    suspend fun saveCredentials(profileId: String, credentials: BrokerCredentials) {
        val tokenKey = stringPreferencesKey("token_$profileId")
        val secretKey = stringPreferencesKey("secret_$profileId")
        val encToken = encrypt(credentials.apiToken.trim())
        val encSecret = encrypt(credentials.apiSecret.trim())
        appContext.vaultDataStore.edit { prefs ->
            if (encToken.isBlank()) prefs.remove(tokenKey) else prefs[tokenKey] = encToken
            if (encSecret.isBlank()) prefs.remove(secretKey) else prefs[secretKey] = encSecret
        }
    }

    suspend fun getCredentials(profileId: String): BrokerCredentials {
        val tokenKey = stringPreferencesKey("token_$profileId")
        val secretKey = stringPreferencesKey("secret_$profileId")
        return appContext.vaultDataStore.data.map { prefs ->
            val token = decrypt(prefs[tokenKey].orEmpty()).ifBlank {
                getBuildConfigBridgeToken()
            }
            val secret = decrypt(prefs[secretKey].orEmpty())
            BrokerCredentials(apiToken = token, apiSecret = secret)
        }.first()
    }

    suspend fun deleteCredentials(profileId: String) {
        val tokenKey = stringPreferencesKey("token_$profileId")
        val secretKey = stringPreferencesKey("secret_$profileId")
        appContext.vaultDataStore.edit { prefs ->
            prefs.remove(tokenKey)
            prefs.remove(secretKey)
        }
    }

    fun getBuildConfigBridgeToken(): String {
        val injected = BuildConfig.BROKER_BRIDGE_API_KEY.trim()
        return if (injected.isBlank() || injected == "YOUR_BROKER_API_KEY") "" else injected
    }
}
