package org.commcare.personalid.core.network.parser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.android.database.connect.models.ConnectMessagingChannelRecord
import org.commcare.personalid.messaging.PersonalIdMessagingDatabaseHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class RetrieveChannelEncryptionKeyResponseParserTest {
    private lateinit var parser: RetrieveChannelEncryptionKeyResponseParser<Boolean>
    private lateinit var messagingDatabaseMock: MockedStatic<PersonalIdMessagingDatabaseHelper>
    private lateinit var context: Context
    private lateinit var channel: ConnectMessagingChannelRecord

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        channel = ConnectMessagingChannelRecord()
        parser = RetrieveChannelEncryptionKeyResponseParser(context)
        messagingDatabaseMock = mockStatic(PersonalIdMessagingDatabaseHelper::class.java)
    }

    @After
    fun tearDown() {
        messagingDatabaseMock.close()
    }

    @Test
    fun `valid JSON sets key on channel and returns true`() {
        // Arrange
        val json = """{"key": "abc123-encryption-key"}"""
        val inputStream = ByteArrayInputStream(json.toByteArray())

        // Act
        val result = parser.parse(200, inputStream, channel)

        // Assert
        assertTrue(result)
        assertEquals("abc123-encryption-key", channel.getKey())
    }

    @Test
    fun `empty response leaves channel key unchanged and returns true`() {
        // Arrange
        val inputStream = ByteArrayInputStream(byteArrayOf())

        // Act
        val result = parser.parse(200, inputStream, channel)

        // Assert
        assertTrue(result)
        assertNull(channel.getKey())
    }

    @Test
    fun `empty response does not call storeMessagingChannel`() {
        // Arrange
        val inputStream = ByteArrayInputStream(byteArrayOf())

        // Act
        parser.parse(200, inputStream, channel)

        // Assert — storeMessagingChannel must not be called when response is empty
        messagingDatabaseMock.verify(
            {
                PersonalIdMessagingDatabaseHelper.storeMessagingChannel(
                    org.mockito.ArgumentMatchers.any(),
                    org.mockito.ArgumentMatchers.any(),
                )
            },
            never(),
        )
    }

    @Test
    fun `parse calls storeMessagingChannel exactly once`() {
        // Arrange
        val json = """{"key": "secure-key-value"}"""
        val inputStream = ByteArrayInputStream(json.toByteArray())

        // Act
        parser.parse(200, inputStream, channel)

        // Assert
        messagingDatabaseMock.verify(
            { PersonalIdMessagingDatabaseHelper.storeMessagingChannel(context, channel) },
            times(1),
        )
    }

    @Test(expected = RuntimeException::class)
    fun `invalid JSON throws RuntimeException`() {
        // Arrange
        val inputStream = ByteArrayInputStream("{ invalid json".toByteArray())

        // Act
        parser.parse(200, inputStream, channel)
    }

    @Test(expected = RuntimeException::class)
    fun `missing key field throws RuntimeException`() {
        // Arrange
        val json = """{"other_field": "value"}"""
        val inputStream = ByteArrayInputStream(json.toByteArray())

        // Act
        parser.parse(200, inputStream, channel)
    }

    @Test(expected = NullPointerException::class)
    fun `parse throws NullPointerException when input object is null`() {
        // Arrange
        val json = """{"key": "abc123"}"""
        val inputStream = ByteArrayInputStream(json.toByteArray())

        // Act
        parser.parse(200, inputStream, null)
    }
}
