package org.commcare.l10n

import androidx.test.core.app.ApplicationProvider
import org.commcare.CommCareTestApplication
import org.commcare.personalid.messaging.PersonalIdMessagingActivity
import org.commcare.personalid.messaging.PersonalIdMessagingDatabaseHelper
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@Config(application = CommCareTestApplication::class, sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(ParameterizedRobolectricTestRunner::class)
class ChannelListScreenshotTest(
    target: ScreenshotTarget,
) : BaseConnectScreenshotTest(target) {
    @Before
    fun seedMessaging() {
        val context = ApplicationProvider.getApplicationContext<CommCareTestApplication>()
        ConnectScreenshotData.buildChannels().forEach { PersonalIdMessagingDatabaseHelper.storeMessagingChannel(context, it) }
        ConnectScreenshotData.buildMessages().forEach { PersonalIdMessagingDatabaseHelper.storeMessagingMessage(context, it) }
    }

    @Test
    fun channelList() {
        val controller =
            Robolectric
                .buildActivity(PersonalIdMessagingActivity::class.java)
                .create()
                .postCreate(null)
                .start()
                .resume()
        L10nScreenshots.capture(controller, target, "30_connect_channel_list")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun locales() = L10nScreenshots.parameters()
    }
}
