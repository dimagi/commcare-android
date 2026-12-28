package org.commcare.personalid.notifications

import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.ItemPushNotificationBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@Config(application = CommCareTestApplication::class, sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(AndroidJUnit4::class)
class PushNotificationRowLayoutTest {
    @Test
    fun `a single line body is centered on the icon`() {
        val row = layOutRow(lineCount = 1)

        assertEquals(row.ivNotification.top, row.tvNotification.top)
        assertEquals(row.ivNotification.bottom, row.tvNotification.bottom)
    }

    @Test
    fun `a long body starts at the icon top and stays above the time`() {
        for (lineCount in listOf(2, 4, 8)) {
            val row = layOutRow(lineCount)

            assertEquals(lineCount, row.tvNotification.lineCount)
            assertEquals(row.ivNotification.top, row.tvNotification.top)
            assertTrue(row.tvNotification.height >= row.tvNotification.layout.height)
            assertTrue(row.tvNotification.bottom <= row.tvTime.top)
            assertTrue(row.tvTime.bottom <= row.root.height)
        }
    }

    private fun layOutRow(lineCount: Int): ItemPushNotificationBinding {
        val themedContext =
            ContextThemeWrapper(
                ApplicationProvider.getApplicationContext<CommCareTestApplication>(),
                R.style.ConnectTheme,
            )
        return ItemPushNotificationBinding.inflate(LayoutInflater.from(themedContext)).apply {
            tvNotification.text = List(lineCount) { "Line" }.joinToString("\n")
            tvTime.text = "Just now"
            root.measure(
                View.MeasureSpec.makeMeasureSpec(ROW_WIDTH_PX, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        }
    }

    private companion object {
        const val ROW_WIDTH_PX = 400
    }
}
