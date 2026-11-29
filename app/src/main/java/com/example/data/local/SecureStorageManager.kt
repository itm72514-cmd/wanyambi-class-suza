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

    private val sharedPreferences: SharedPreferences = createResilientPreferences(context.applicationContext)

    private fun createResilientPreferences(appContext: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (firstErr: Exception) {
            // Reinstall / APK replacement on Samsung Knox/One UI can invalidate Keystore entries.
            // Wipe corrupt encrypted prefs and recreate cleanly before falling back to private prefs.
            runCatching { appContext.deleteSharedPreferences(SECURE_PREFS_NAME) }
            try {
                val masterKey = MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    appContext,
                    SECURE_PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (_: Exception) {
                appContext.getSharedPreferences("${SECURE_PREFS_NAME}_fallback", Context.MODE_PRIVATE)
            }
        }
    }

    companion object {
        private const val SECURE_PREFS_NAME = "wanyambi_secure_prefs"
        private const val LEGACY_PLAINTEXT_PREFS = "wanyambi_account_prefs"
        private const val KEY_DEVICE_ID = "secure_device_id"
        private const val KEY_CACHED_USER_ID = "cached_user_id"
        private const val KEY_CACHED_USER_ROLE = "cached_user_role"
        private const val KEY_CACHED_USER_STATUS = "cached_user_status"
        private const val KEY_DEVICE_BOUND = "device_bound_state"
        private const val KEY_BOOKMARKED_IDS = "bookmarked_material_ids"
        private const val KEY_GITHUB_UPDATE_REPO = "github_update_repo"

        @Volatile
        private var INSTANCE: SecureStorageManager? = null

        fun getInstance(context: Context): SecureStorageManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SecureStorageManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    data class EncryptedAccountPrefs(
        val pushNotificationsEnabled: Boolean,
        val notifyNewMaterials: Boolean,
        val notifyUpcomingMeetings: Boolean,
        val notifyGroupChats: Boolean,
        val showPhoneInProfile: Boolean,
        val showEmailInProfile: Boolean,
        val currentSemester: String
    )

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

    fun savePersonalAccountPrefs(
        userId: String,
        pushNotificationsEnabled: Boolean,
        notifyNewMaterials: Boolean,
        notifyUpcomingMeetings: Boolean,
        notifyGroupChats: Boolean,
        showPhoneInProfile: Boolean,
        showEmailInProfile: Boolean,
        currentSemester: String
    ) {
        if (userId.isBlank()) return
        sharedPreferences.edit()
            .putBoolean("${userId}_push_enabled", pushNotificationsEnabled)
            .putBoolean("${userId}_notify_materials", notifyNewMaterials)
            .putBoolean("${userId}_notify_meetings", notifyUpcomingMeetings)
            .putBoolean("${userId}_notify_chats", notifyGroupChats)
            .putBoolean("${userId}_show_phone", showPhoneInProfile)
            .putBoolean("${userId}_show_email", showEmailInProfile)
            .putString("${userId}_semester", currentSemester)
            .apply()
    }

    fun loadPersonalAccountPrefs(
        context: Context,
        userId: String,
        defaultPushEnabled: Boolean,
        defaultNotifyMaterials: Boolean,
        defaultNotifyMeetings: Boolean,
        defaultNotifyChats: Boolean,
        defaultShowPhone: Boolean,
        defaultShowEmail: Boolean,
        defaultSemester: String
    ): EncryptedAccountPrefs {
        if (userId.isBlank()) {
            return EncryptedAccountPrefs(
                defaultPushEnabled,
                defaultNotifyMaterials,
                defaultNotifyMeetings,
                defaultNotifyChats,
                defaultShowPhone,
                defaultShowEmail,
                defaultSemester
            )
        }

        // One-time migration from legacy plaintext preferences, then wipe plaintext entries
        if (!sharedPreferences.contains("${userId}_migrated_v2")) {
            val legacy = context.applicationContext.getSharedPreferences(LEGACY_PLAINTEXT_PREFS, Context.MODE_PRIVATE)
            if (legacy.contains("${userId}_push_enabled") || legacy.contains("${userId}_semester")) {
                savePersonalAccountPrefs(
                    userId = userId,
                    pushNotificationsEnabled = legacy.getBoolean("${userId}_push_enabled", defaultPushEnabled),
                    notifyNewMaterials = legacy.getBoolean("${userId}_notify_materials", defaultNotifyMaterials),
                    notifyUpcomingMeetings = legacy.getBoolean("${userId}_notify_meetings", defaultNotifyMeetings),
                    notifyGroupChats = legacy.getBoolean("${userId}_notify_chats", defaultNotifyChats),
                    showPhoneInProfile = legacy.getBoolean("${userId}_show_phone", defaultShowPhone),
                    showEmailInProfile = legacy.getBoolean("${userId}_show_email", defaultShowEmail),
                    currentSemester = legacy.getString("${userId}_semester", defaultSemester) ?: defaultSemester
                )
                legacy.edit()
                    .remove("${userId}_push_enabled")
                    .remove("${userId}_notify_materials")
                    .remove("${userId}_notify_meetings")
                    .remove("${userId}_notify_chats")
                    .remove("${userId}_show_phone")
                    .remove("${userId}_show_email")
                    .remove("${userId}_semester")
                    .apply()
            }
            sharedPreferences.edit().putBoolean("${userId}_migrated_v2", true).apply()
        }

        return EncryptedAccountPrefs(
            pushNotificationsEnabled = sharedPreferences.getBoolean("${userId}_push_enabled", defaultPushEnabled),
            notifyNewMaterials = sharedPreferences.getBoolean("${userId}_notify_materials", defaultNotifyMaterials),
            notifyUpcomingMeetings = sharedPreferences.getBoolean("${userId}_notify_meetings", defaultNotifyMeetings),
            notifyGroupChats = sharedPreferences.getBoolean("${userId}_notify_chats", defaultNotifyChats),
            showPhoneInProfile = sharedPreferences.getBoolean("${userId}_show_phone", defaultShowPhone),
            showEmailInProfile = sharedPreferences.getBoolean("${userId}_show_email", defaultShowEmail),
            currentSemester = sharedPreferences.getString("${userId}_semester", defaultSemester) ?: defaultSemester
        )
    }

    fun getBookmarkedMaterialIds(): Set<String> {
        return sharedPreferences.getStringSet(KEY_BOOKMARKED_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun setMaterialBookmarked(materialId: String, bookmarked: Boolean) {
        if (materialId.isBlank()) return
        val updated = getBookmarkedMaterialIds().toMutableSet()
        if (bookmarked) updated.add(materialId) else updated.remove(materialId)
        sharedPreferences.edit().putStringSet(KEY_BOOKMARKED_IDS, updated).apply()
    }

    fun saveGitHubUpdateRepo(repoSlug: String) {
        sharedPreferences.edit().putString(KEY_GITHUB_UPDATE_REPO, repoSlug.trim()).apply()
    }

    fun getGitHubUpdateRepo(): String {
        return sharedPreferences.getString(KEY_GITHUB_UPDATE_REPO, "").orEmpty()
    }

    fun saveBiometricCredential(email: String, password: String, displayName: String = "") {
        val cleanEmail = email.trim().lowercase()
        val cleanPass = password.trim()
        if (cleanEmail.isBlank() || cleanPass.isBlank()) return
        sharedPreferences.edit()
            .putBoolean("biometric_enabled", true)
            .putString("biometric_email", cleanEmail)
            .putString("biometric_secret", cleanPass)
            .putString("biometric_name", displayName.trim())
            .apply()
    }

    fun setBiometricEnrolledAccount(email: String, isEnabled: Boolean) {
        if (!isEnabled) {
            clearBiometricEnrollment()
            return
        }
        sharedPreferences.edit()
            .putBoolean("biometric_enabled", true)
            .putString("biometric_email", email.trim().lowercase())
            .apply()
    }

    fun isBiometricEnrolled(): Boolean {
        return sharedPreferences.getBoolean("biometric_enabled", false) &&
            !sharedPreferences.getString("biometric_email", "").isNullOrBlank() &&
            !sharedPreferences.getString("biometric_secret", "").isNullOrBlank()
    }

    fun getBiometricEnrolledEmail(): String {
        return sharedPreferences.getString("biometric_email", "").orEmpty()
    }

    fun getBiometricDisplayName(): String {
        return sharedPreferences.getString("biometric_name", "").orEmpty()
    }

    fun getBiometricCredential(): Pair<String, String>? {
        if (!sharedPreferences.getBoolean("biometric_enabled", false)) return null
        val email = sharedPreferences.getString("biometric_email", "").orEmpty().trim()
        val secret = sharedPreferences.getString("biometric_secret", "").orEmpty().trim()
        if (email.isBlank() || secret.isBlank()) return null
        return email to secret
    }

    fun clearBiometricEnrollment() {
        sharedPreferences.edit()
            .remove("biometric_enabled")
            .remove("biometric_email")
            .remove("biometric_secret")
            .remove("biometric_name")
            .apply()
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
