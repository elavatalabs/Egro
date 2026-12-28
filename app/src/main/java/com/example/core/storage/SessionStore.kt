package com.example.core.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.format.AppLocale
import com.example.data.model.ActiveRole
import com.example.data.model.AuthSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.ergoPrefsDataStore by preferencesDataStore(name = "ergo_preferences")

interface StorageCipher {
    fun encrypt(plainText: String): String
    fun decrypt(cipherText: String): String?
}

/**
 * Hardware-backed Android Keystore AES/GCM cipher so persisted Supabase session tokens
 * are never stored in plaintext on disk.
 */
class AndroidKeystoreCipher(
    private val keyAlias: String = "ergo_session_aes_key"
) : StorageCipher {

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    override fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$ivB64:$dataB64"
    }

    override fun decrypt(cipherText: String): String? {
        return try {
            val parts = cipherText.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }
}

interface SessionStorage {
    fun loadSession(): AuthSession?
    fun saveSession(session: AuthSession)
    fun clearSession()
}

class EncryptedSessionStorage(
    context: Context,
    private val cipher: StorageCipher = AndroidKeystoreCipher()
) : SessionStorage {
    private val prefs = context.getSharedPreferences("ergo_secure_session", Context.MODE_PRIVATE)

    override fun loadSession(): AuthSession? {
        val raw = prefs.getString(KEY_PAYLOAD, null) ?: return null
        val decrypted = cipher.decrypt(raw) ?: return null
        val parts = decrypted.split("\n")
        if (parts.size < 5) return null
        val expiresAt = parts[2].toLongOrNull() ?: return null
        return AuthSession(
            accessToken = parts[0],
            refreshToken = parts[1],
            expiresAtEpochSeconds = expiresAt,
            userId = parts[3],
            email = parts[4]
        )
    }

    override fun saveSession(session: AuthSession) {
        val encoded = listOf(
            session.accessToken,
            session.refreshToken,
            session.expiresAtEpochSeconds.toString(),
            session.userId,
            session.email
        ).joinToString("\n")
        val encrypted = cipher.encrypt(encoded)
        prefs.edit().putString(KEY_PAYLOAD, encrypted).apply()
    }

    override fun clearSession() {
        prefs.edit().remove(KEY_PAYLOAD).apply()
    }

    companion object {
        private const val KEY_PAYLOAD = "encrypted_supabase_session_v1"
    }
}

interface PreferencesStorage {
    val localeFlow: Flow<AppLocale>
    val lastRoleFlow: Flow<ActiveRole?>
    suspend fun setLocale(locale: AppLocale)
    suspend fun setLastRole(role: ActiveRole?)
    suspend fun getLocale(): AppLocale
    suspend fun getLastRole(): ActiveRole?
}

class DataStorePreferencesStorage(
    private val context: Context
) : PreferencesStorage {
    private val keyLocale = stringPreferencesKey("preferred_locale")
    private val keyLastRole = stringPreferencesKey("last_active_role")

    override val localeFlow: Flow<AppLocale> = context.ergoPrefsDataStore.data.map { prefs ->
        AppLocale.fromTag(prefs[keyLocale])
    }

    override val lastRoleFlow: Flow<ActiveRole?> = context.ergoPrefsDataStore.data.map { prefs ->
        when (prefs[keyLastRole]) {
            ActiveRole.PROVIDER.wireValue -> ActiveRole.PROVIDER
            ActiveRole.CUSTOMER.wireValue -> ActiveRole.CUSTOMER
            else -> null
        }
    }

    override suspend fun setLocale(locale: AppLocale) {
        context.ergoPrefsDataStore.edit { prefs ->
            prefs[keyLocale] = locale.languageTag
        }
    }

    override suspend fun setLastRole(role: ActiveRole?) {
        context.ergoPrefsDataStore.edit { prefs ->
            if (role == null) prefs.remove(keyLastRole) else prefs[keyLastRole] = role.wireValue
        }
    }

    override suspend fun getLocale(): AppLocale = localeFlow.first()
    override suspend fun getLastRole(): ActiveRole? = lastRoleFlow.first()
}
