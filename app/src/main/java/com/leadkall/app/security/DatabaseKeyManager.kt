package com.leadkall.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Generates a random SQLCipher passphrase and stores only its AES-GCM wrapped form.
 * The wrapping key is non-exportable and held by Android Keystore.
 */
object DatabaseKeyManager {
    private const val KEY_ALIAS = "leadkall.database.wrapper.v1"
    private const val KEY_FILE = "leadkall-db-key.bin"
    private const val IV_BYTES = 12

    @Synchronized
    fun getOrCreatePassphrase(context: Context): ByteArray {
        val wrappedFile = File(context.applicationContext.noBackupFilesDir, KEY_FILE)
        val wrappingKey = getOrCreateWrappingKey()

        if (wrappedFile.exists()) {
            val stored = wrappedFile.readBytes()
            require(stored.size > IV_BYTES + 16) { "Database key material is incomplete." }
            val iv = stored.copyOfRange(0, IV_BYTES)
            val ciphertext = stored.copyOfRange(IV_BYTES, stored.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, wrappingKey, GCMParameterSpec(128, iv))
            return cipher.doFinal(ciphertext)
        }

        val passphrase = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey)
        val encrypted = cipher.doFinal(passphrase)
        val wrapped = cipher.iv + encrypted

        val tempFile = File(context.applicationContext.noBackupFilesDir, "$KEY_FILE.tmp")
        FileOutputStream(tempFile).use { stream ->
            stream.write(wrapped)
            stream.fd.sync()
        }
        if (!tempFile.renameTo(wrappedFile)) {
            tempFile.delete()
            passphrase.fill(0)
            error("Unable to securely save the database key.")
        }
        return passphrase
    }

    private fun getOrCreateWrappingKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
