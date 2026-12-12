package com.sour.duoremote.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.UUID

/**
 * Encrypted local storage for signing material and session credentials.
 * Never log values from this class.
 *
 * Startup must not open EncryptedSharedPreferences: building the MasterKey and decrypting
 * the file costs enough to delay the first frame of both panels. Presence flags live in a
 * tiny plain preference file; the encrypted store is only opened when a value is actually
 * read or written (always off the main thread).
 */
class SecureStore(context: Context) {

    private val appContext = context.applicationContext

    private val flags: SharedPreferences by lazy {
        appContext.getSharedPreferences(FLAGS_FILE, Context.MODE_PRIVATE)
    }

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            "duo_secure",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun hasSigningKey(): Boolean = cachedFlag(KEY_SIGNING_PRESENT) { prefs.contains(KEY_SIGNING) }

    fun hasToken(): Boolean = cachedFlag(KEY_TOKEN_PRESENT) { prefs.contains(KEY_TOKEN) }

    /** First launch after upgrading resolves once from the encrypted store, then is cached. */
    private fun cachedFlag(key: String, resolve: () -> Boolean): Boolean {
        flags.getString(key, null)?.let { return it == "1" }
        val value = resolve()
        flags.edit().putString(key, if (value) "1" else "0").apply()
        return value
    }

    fun saveSigningKey(key: ByteArray) {
        prefs.edit().putString(KEY_SIGNING, Base64.encodeToString(key, Base64.NO_WRAP)).apply()
        flags.edit().putString(KEY_SIGNING_PRESENT, "1").apply()
    }

    fun signingKey(): ByteArray? {
        val encoded = prefs.getString(KEY_SIGNING, null) ?: return null
        return runCatching { Base64.decode(encoded, Base64.NO_WRAP) }.getOrNull()
    }

    fun clearSigningKey() {
        prefs.edit().remove(KEY_SIGNING).apply()
        flags.edit().putString(KEY_SIGNING_PRESENT, "0").apply()
    }

    fun saveToken(token: String) {
        prefs.edit().putString(KEY_TOKEN, token).apply()
        flags.edit().putString(KEY_TOKEN_PRESENT, "1").apply()
    }

    fun token(): String? = prefs.getString(KEY_TOKEN, null)

    fun saveUserId(userId: String) {
        prefs.edit().putString(KEY_USER_ID, userId).apply()
    }

    fun userId(): String? = prefs.getString(KEY_USER_ID, null)

    fun saveDeviceId(deviceId: String) {
        prefs.edit().putString(KEY_DEVICE_ID, deviceId).apply()
    }

    fun deviceId(): String? = prefs.getString(KEY_DEVICE_ID, null)

    fun getOrCreateClientId(): String {
        prefs.getString(KEY_CLIENT_ID, null)?.let { return it }
        val id = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_CLIENT_ID, id).apply()
        return id
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_USER_ID)
            .remove(KEY_DEVICE_ID)
            .apply()
        flags.edit().putString(KEY_TOKEN_PRESENT, "0").apply()
    }

    private companion object {
        const val FLAGS_FILE = "duo_secure_flags"
        const val KEY_SIGNING = "signing_key_v1"
        const val KEY_TOKEN = "token_v1"
        const val KEY_USER_ID = "user_id_v1"
        const val KEY_DEVICE_ID = "device_id_v1"
        const val KEY_CLIENT_ID = "client_id_v1"
        const val KEY_SIGNING_PRESENT = "signing_present_v1"
        const val KEY_TOKEN_PRESENT = "token_present_v1"
    }
}
