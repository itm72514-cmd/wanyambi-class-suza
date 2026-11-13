package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.UUID

/**
 * SecureStorageManager
 * Uses Android Keystore backed EncryptedSharedPreferences (AES256-GCM / AES256-SIV)
 * to securely generate and persist device identity, cached token metadata, and session markers.
 *
 * INVARIANT: Never stores user passwords or private authentication secrets.
 */
class SecureStorageManager(context: Context) {

    private val masterKey: MasterKey = MasterKey.Builder(context.applicationContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val sharedPreferences: SharedPreferences = EncryptedSharedPreferences.create(
        context.applicationContext,
        SECURE_PREFS_NAME,
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    companion object {
        private const val SECURE_PREFS_NAME = "wanyambi_secure_prefs"
        private const val KEY_DEVICE_ID = "secure_device_id"
        private const val KEY_CACHED_USER_ID = "cached_user_id"
        private const val KEY_CACHED_USER_ROLE = "cached_user_role"
        private const val KEY_CACHED_USER_STATUS = "cached_user_status"
        private const val KEY_DEVICE_BOUND = "device_bound_state"

        @Volatile
        private var INSTANCE: SecureStorageManager? = null

        fun getInstance(context: Context): SecureStorageManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SecureStorageManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    /**
     * Retrieves or generates a secure, random persistent UUID for this physical installation.
     * Prevents predictable device spoofing.
     */
    fun getOrCreateDeviceId(): String {
        var deviceId = sharedPreferences.getString(KEY_DEVICE_ID, null)
        if (deviceId.isNullOrBlank()) {
            deviceId = UUID.randomUUID().toString()
            sharedPreferences.edit().putString(KEY_DEVICE_ID, deviceId).apply()
        }
        return deviceId
    }

    fun saveUserSession(userId: String, role: String, status: String) {
        sharedPreferences.edit()
            .putString(KEY_CACHED_USER_ID, userId)
            .putString(KEY_CACHED_USER_ROLE, role)
            .putString(KEY_CACHED_USER_STATUS, status)
            .apply()
    }

    fun setDeviceBound(isBound: Boolean) {
        sharedPreferences.edit().putBoolean(KEY_DEVICE_BOUND, isBound).apply()
    }

    fun isDeviceBound(): Boolean {
        return sharedPreferences.getBoolean(KEY_DEVICE_BOUND, false)
    }

    fun getCachedUserId(): String? {
        return sharedPreferences.getString(KEY_CACHED_USER_ID, null)
    }

    fun getCachedUserRole(): String? {
        return sharedPreferences.getString(KEY_CACHED_USER_ROLE, "student")
    }

    fun getCachedUserStatus(): String? {
        return sharedPreferences.getString(KEY_CACHED_USER_STATUS, "pending")
    }

    /**
     * Wipes all cached session data on logout or when an account is blocked.
     * Keeps the physical device UUID persistent so binding verification continues to work.
     */
    fun clearSession() {
        val currentDeviceId = sharedPreferences.getString(KEY_DEVICE_ID, null)
        sharedPreferences.edit()
            .remove(KEY_CACHED_USER_ID)
            .remove(KEY_CACHED_USER_ROLE)
            .remove(KEY_CACHED_USER_STATUS)
            .remove(KEY_DEVICE_BOUND)
            .apply()

        // Preserve hardware device UUID
        if (!currentDeviceId.isNullOrBlank()) {
            sharedPreferences.edit().putString(KEY_DEVICE_ID, currentDeviceId).apply()
        }
    }
}
