package org.commcare.l10n

import android.os.Bundle
import androidx.navigation.fragment.NavHostFragment
import androidx.test.core.app.ApplicationProvider
import org.commcare.CommCareTestApplication
import org.commcare.dalvik.R
import org.commcare.personalid.messaging.PersonalIdMessagingActivity
import org.commcare.personalid.messaging.PersonalIdMessagingDatabaseHelper
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

@Config(application = CommCareTestApplication::class, sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(ParameterizedRobolectricTestRunner::class)
class ChannelMessagesScreenshotTest(
    target: ScreenshotTarget,
) : BaseConnectScreenshotTest(target) {
    @Before
    fun seedMessaging() {
        val context = ApplicationProvider.getApplicationContext<CommCareTestApplication>()
        ConnectScreenshotData.buildChannels().forEach { PersonalIdMessagingDatabaseHelper.storeMessagingChannel(context, it) }
        ConnectScreenshotData.buildMessages().forEach { PersonalIdMessagingDatabaseHelper.storeMessagingMessage(context, it) }
    }

    @Test
    fun channelMessages() {
        val controller =
            Robolectric
                .buildActivity(PersonalIdMessagingActivity::class.java)
                .create()
                .postCreate(null)
                .start()
                .resume()
        val navHost =
            controller.get().supportFragmentManager.findFragmentById(R.id.nav_host_fragment_connect_messaging) as NavHostFragment
        navHost.navController.navigate(
            R.id.connectMessageFragment,
            Bundle().apply { putString(PersonalIdMessagingActivity.CHANNEL_ID, ConnectScreenshotData.CONVERSATION_CHANNEL_ID) },
        )
        ShadowLooper.idleMainLooper()
        L10nScreenshots.capture(controller, target, "31_connect_channel_messages")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun locales() = L10nScreenshots.parameters()
    }
}
