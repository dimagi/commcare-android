package org.commcare.models.encryption

import java.io.File
import java.io.FileInputStream
import java.security.Key
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Describes an encrypted file that failed to read back, to tell the likely causes apart:
 * - firstBlock=unexpected: the file was encrypted with a different key, or isn't the expected file
 * - firstBlock=expected, fullDecrypt=failed: the key is right but the file is truncated
 * - firstBlock=expected, fullDecrypt=ok: the file decrypts but its content is damaged
 *
 * The first block can be checked on its own because the default "AES" cipher is ECB.
 */
object EncryptedFileDiagnostics {
    private const val AES_BLOCK_SIZE = 16

    @JvmStatic
    fun describe(
        file: File,
        key: SecretKeySpec?,
        expectedStart: ByteArray,
    ): String {
        val length = file.length()
        val summary = "length=$length blockAligned=${length % AES_BLOCK_SIZE == 0L}"
        if (key == null) {
            return "$summary unencrypted"
        }
        return "$summary firstBlock=${checkFirstBlock(file, key, expectedStart)}" +
            " fullDecrypt=${checkFullDecrypt(file, key)}"
    }

    private fun checkFirstBlock(
        file: File,
        key: SecretKeySpec,
        expectedStart: ByteArray,
    ): String =
        try {
            val plain = decryptFirstBlock(file, key)
            when {
                plain == null -> "short-file"
                plain.copyOf(expectedStart.size).contentEquals(expectedStart) -> "expected"
                else -> "unexpected"
            }
        } catch (e: Exception) {
            "check-failed:${e.javaClass.simpleName}"
        }

    /**
     * @return the decrypted first block of a file written by EncryptionIO with the default
     * "AES" cipher, or null if the file is shorter than one block
     */
    @JvmStatic
    fun decryptFirstBlock(
        file: File,
        key: Key,
    ): ByteArray? {
        val block = ByteArray(AES_BLOCK_SIZE)
        if (FileInputStream(file).use { it.read(block) } != AES_BLOCK_SIZE) {
            return null
        }
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key)
        return cipher.doFinal(block)
    }

    private fun checkFullDecrypt(
        file: File,
        key: SecretKeySpec,
    ): String =
        try {
            EncryptionIO.getFileInputStream(file.path, key).use { input ->
                val buffer = ByteArray(8192)
                while (input.read(buffer) != -1) {
                    // read to the end so the padding of the last block is checked
                }
            }
            "ok"
        } catch (e: Exception) {
            "failed:${(e.cause ?: e).javaClass.simpleName}"
        }
}
