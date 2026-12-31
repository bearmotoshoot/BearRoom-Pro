package id.web.bearroom.pro.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class CloudflareCredentials(
    val accountId: String = "",
    val apiToken: String = ""
) {
    val isValid: Boolean get() = accountId.isNotBlank() && apiToken.isNotBlank()
}

data class AiKeyConfig(
    val mode: AiEngineMode = AiEngineMode.OFFLINE,
    val geminiKey1: String = "",
    val geminiKey2: String = "",
    val cfAccount1: String = "",
    val cfToken1: String = "",
    val cfAccount2: String = "",
    val cfToken2: String = ""
) {
    fun activeGeminiKeys(): List<String> =
        listOf(geminiKey1.trim(), geminiKey2.trim()).filter { it.isNotEmpty() }

    fun activeCloudflareSlots(): List<CloudflareCredentials> =
        listOf(
            CloudflareCredentials(cfAccount1.trim(), cfToken1.trim()),
            CloudflareCredentials(cfAccount2.trim(), cfToken2.trim())
        ).filter { it.isValid }
}

/**
 * Penyimpanan lokal terenkripsi AndroidKeyStore (AES-256-GCM) untuk API Key Gemini & Cloudflare.
 * Kunci tidak pernah disimpan dalam bentuk plaintext atau hardcoded di kode sumber.
 */
object AiKeyVault {
    private const val KEY_ALIAS = "bearroom_ai_vault_aes_v1"
    private const val PREF_NAME = "bearroom_ai_vault_prefs"
    private const val PREF_PAYLOAD = "encrypted_ai_config"
    private const val GCM_TAG_BITS = 128

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun save(context: Context, config: AiKeyConfig) {
        val json = JSONObject().apply {
            put("mode", config.mode.name)
            put("geminiKey1", config.geminiKey1.trim())
            put("geminiKey2", config.geminiKey2.trim())
            put("cfAccount1", config.cfAccount1.trim())
            put("cfToken1", config.cfToken1.trim())
            put("cfAccount2", config.cfAccount2.trim())
            put("cfToken2", config.cfToken2.trim())
        }.toString()

        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val encrypted = runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(json.toByteArray(StandardCharsets.UTF_8))
            Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        }.getOrNull()

        if (encrypted != null) {
            prefs.edit().putString(PREF_PAYLOAD, encrypted).apply()
        }
    }

    fun load(context: Context): AiKeyConfig {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(PREF_PAYLOAD, null) ?: return AiKeyConfig()
        val parts = raw.split(":", limit = 2)
        if (parts.size != 2) return AiKeyConfig()

        val plain = runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        }.getOrNull() ?: return AiKeyConfig()

        return runCatching {
            val obj = JSONObject(plain)
            val modeName = obj.optString("mode", AiEngineMode.OFFLINE.name)
            val mode = runCatching { AiEngineMode.valueOf(modeName) }.getOrDefault(AiEngineMode.OFFLINE)
            AiKeyConfig(
                mode = mode,
                geminiKey1 = obj.optString("geminiKey1", ""),
                geminiKey2 = obj.optString("geminiKey2", ""),
                cfAccount1 = obj.optString("cfAccount1", ""),
                cfToken1 = obj.optString("cfToken1", ""),
                cfAccount2 = obj.optString("cfAccount2", ""),
                cfToken2 = obj.optString("cfToken2", "")
            )
        }.getOrDefault(AiKeyConfig())
    }
}
