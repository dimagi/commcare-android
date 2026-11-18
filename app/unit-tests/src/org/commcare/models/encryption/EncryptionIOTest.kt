package org.commcare.models.encryption

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import javax.crypto.spec.SecretKeySpec

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class EncryptionIOTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val key = SecretKeySpec(ByteArray(16) { it.toByte() }, "AES")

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
}
