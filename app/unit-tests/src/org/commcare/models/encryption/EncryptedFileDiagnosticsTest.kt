package org.commcare.models.encryption

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile
import javax.crypto.spec.SecretKeySpec

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class EncryptedFileDiagnosticsTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val key = SecretKeySpec(ByteArray(16) { it.toByte() }, "AES")
    private val otherKey = SecretKeySpec(ByteArray(16) { (it + 1).toByte() }, "AES")
    private val xmlStart = "<?xml".toByteArray()

    // 96 bytes, so the encrypted file is 112 bytes (7 blocks)
    private val instance = "<?xml version='1.0' ?><data xmlns=\"http://example.org/form\"><q>answer</q></data>".padEnd(96)

    @Test
    fun `an intact file decrypts fully`() {
        val file = encrypt(instance)

        assertEquals(
            "length=112 blockAligned=true firstBlock=expected fullDecrypt=ok",
            EncryptedFileDiagnostics.describe(file, key, xmlStart),
        )
    }

    @Test
    fun `a file encrypted with another key fails the first block check`() {
        val file = encrypt(instance, otherKey)

        assertEquals(
            "length=112 blockAligned=true firstBlock=unexpected fullDecrypt=failed:BadPaddingException",
            EncryptedFileDiagnostics.describe(file, key, xmlStart),
        )
    }

    @Test
    fun `a file missing its last block fails the full decrypt`() {
        val file = encrypt(instance)
        RandomAccessFile(file, "rw").use { it.setLength(it.length() - 16) }

        assertEquals(
            "length=96 blockAligned=true firstBlock=expected fullDecrypt=failed:BadPaddingException",
            EncryptedFileDiagnostics.describe(file, key, xmlStart),
        )
    }

    @Test
    fun `a damaged block in the middle still decrypts fully`() {
        val file = encrypt(instance)
        RandomAccessFile(file, "rw").use {
            it.seek(16)
            it.write(ByteArray(16))
        }

        assertEquals(
            "length=112 blockAligned=true firstBlock=expected fullDecrypt=ok",
            EncryptedFileDiagnostics.describe(file, key, xmlStart),
        )
    }

    @Test
    fun `an unencrypted file is only measured`() {
        val file = tempFolder.newFile().apply { writeText(instance) }

        assertEquals(
            "length=96 blockAligned=true unencrypted",
            EncryptedFileDiagnostics.describe(file, null, xmlStart),
        )
    }

    private fun encrypt(
        content: String,
        withKey: SecretKeySpec = key,
    ): File {
        val file = tempFolder.newFile()
        EncryptionIO.createFileOutputStream(file.path, withKey).use { it.write(content.toByteArray()) }
        return file
    }
}
