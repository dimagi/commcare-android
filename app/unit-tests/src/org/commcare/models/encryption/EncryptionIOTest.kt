package org.commcare.models.encryption

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import javax.crypto.spec.SecretKeySpec

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class EncryptionIOTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val key = SecretKeySpec(ByteArray(16) { it.toByte() }, "AES")

    @Test
    fun `encrypted file decrypts back to the source and leaves no temp file`() {
        val content = ByteArray(10_000) { (it % 251).toByte() }
        val source = tempFolder.newFile("photo.jpg").apply { writeBytes(content) }
        val dest = File(tempFolder.root, "photo.jpg.aes")

        EncryptionIO.encryptFile(source.path, dest.path, key)

        val decrypted = EncryptionIO.getFileInputStream(dest.path, key).use { it.readBytes() }
        assertArrayEquals(content, decrypted)
        assertEquals(listOf("photo.jpg", "photo.jpg.aes"), tempFolder.root.list()!!.sorted())
    }

    @Test
    fun `a stale temp file from an interrupted write is replaced`() {
        val content = "fresh".toByteArray()
        val source = tempFolder.newFile("photo.jpg").apply { writeBytes(content) }
        val dest = File(tempFolder.root, "photo.jpg.aes")
        File(dest.path + ".tmp").writeBytes(ByteArray(7))

        EncryptionIO.encryptFile(source.path, dest.path, key)

        val decrypted = EncryptionIO.getFileInputStream(dest.path, key).use { it.readBytes() }
        assertArrayEquals(content, decrypted)
        assertFalse(File(dest.path + ".tmp").exists())
    }

    @Test
    fun `a missing source creates no files`() {
        val dest = File(tempFolder.root, "photo.jpg.aes")

        val thrown =
            runCatching {
                EncryptionIO.encryptFile(File(tempFolder.root, "missing.jpg").path, dest.path, key)
            }.exceptionOrNull()

        assertTrue(thrown is IOException)
        assertTrue(tempFolder.root.list()!!.isEmpty())
    }

    @Test
    fun `encrypted files round-trip for sizes around a block boundary`() {
        for (size in listOf(0, 15, 16, 17, 8192, 2_317_520)) {
            val content = ByteArray(size) { (it % 251).toByte() }
            val source = tempFolder.newFile().apply { writeBytes(content) }
            val dest = File(tempFolder.root, "$size.aes")

            EncryptionIO.encryptFile(source.path, dest.path, key)

            val decrypted = EncryptionIO.getFileInputStream(dest.path, key).use { it.readBytes() }
            assertArrayEquals("size $size", content, decrypted)
        }
    }

    @Test(expected = IOException::class)
    fun `an encrypted file missing its final block is rejected`() {
        val source = tempFolder.newFile().apply { writeBytes(ByteArray(2_317_520)) }
        val dest = File(tempFolder.root, "truncated.aes")
        EncryptionIO.encryptFile(source.path, dest.path, key)
        RandomAccessFile(dest, "rw").use { it.setLength(it.length() - 16) }

        EncryptionIO.verifyEncryptedLength(source.length(), dest)
    }
}
