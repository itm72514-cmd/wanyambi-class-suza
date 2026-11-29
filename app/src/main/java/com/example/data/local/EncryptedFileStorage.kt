package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.data.security.AppSecurityGuard
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * EncryptedFileStorage
 * Implements hardware-backed AES-256-GCM authenticated encryption for downloaded
 * academic study materials (lecture notes, past papers, whiteboard diagrams).
 *
 * Files are encrypted on disk inside a canonically confined directory and only
 * decrypted in-memory inside the internal app document viewer.
 */
class EncryptedFileStorage(private val context: Context) {

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "wanyambi_academic_file_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH = 128
        private const val ENCRYPTED_DIR = "encrypted_materials"
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) {
            val existing = runCatching {
                (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
            }.getOrNull()
            if (existing != null) return existing
            runCatching { keyStore.deleteEntry(KEY_ALIAS) }
        }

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
        return keyGenerator.generateKey()
    }

    private fun getStorageDir(): File {
        val dir = File(context.filesDir, ENCRYPTED_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun resolveTargetFile(materialId: String): File {
        val safeId = AppSecurityGuard.sanitizeIdentifier(materialId)
        return AppSecurityGuard.resolveConfinedFile(getStorageDir(), "$safeId.enc")
    }

    /**
     * Encrypts plaintext bytes and stores the result as an encrypted file.
     * The GCM IV is prepended to the ciphertext.
     */
    fun saveEncryptedFile(materialId: String, plaintextBytes: ByteArray): String {
        val targetFile = resolveTargetFile(materialId)
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv

        val ciphertext = cipher.doFinal(plaintextBytes)

        FileOutputStream(targetFile).use { fos ->
            fos.write(iv)
            fos.write(ciphertext)
        }

        return targetFile.absolutePath
    }

    /**
     * Reads and decrypts an encrypted file in-memory.
     * Returns null safely if the file is missing or its authentication tag fails after key rotation.
     */
    fun readDecryptedFile(materialId: String): ByteArray? {
        return runCatching {
            val targetFile = resolveTargetFile(materialId)
            if (!targetFile.exists()) return null

            val secretKey = getOrCreateSecretKey()
            val fileBytes = FileInputStream(targetFile).use { it.readBytes() }

            if (fileBytes.size < GCM_IV_LENGTH) return null

            val iv = fileBytes.copyOfRange(0, GCM_IV_LENGTH)
            val ciphertext = fileBytes.copyOfRange(GCM_IV_LENGTH, fileBytes.size)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)

            cipher.doFinal(ciphertext)
        }.getOrNull()
    }

    fun isFileCached(materialId: String): Boolean {
        val targetFile = runCatching { resolveTargetFile(materialId) }.getOrNull() ?: return false
        return targetFile.exists() && targetFile.length() > 0
    }

    fun deleteCachedFile(materialId: String): Boolean {
        val targetFile = runCatching { resolveTargetFile(materialId) }.getOrNull() ?: return false
        return if (targetFile.exists()) targetFile.delete() else false
    }

    /**
     * Securely deletes all downloaded encrypted materials.
     * Invoked during logout, account blocking, or device binding invalidation.
     */
    fun wipeAllCache() {
        val dir = getStorageDir()
        if (dir.exists()) {
            dir.listFiles()?.forEach { it.delete() }
        }
    }
}
