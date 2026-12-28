package org.commcare.personalid.notifications

import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.android.database.connect.models.PushNotificationRecord
import org.commcare.connect.core.utils.ConnectConstants
import org.commcare.dalvik.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PushNotificationAdapterTest {
    private val adapter =
        PushNotificationAdapter(
            object : PushNotificationAdapter.OnNotificationClickListener {
                override fun onNotificationClick(notificationRecord: PushNotificationRecord) = Unit
            },
        )

    @Test
    fun `a row reused for a notification with no action drops the previous icon and arrow`() {
        adapter.submitList(listOf(getNotification("1", ConnectConstants.CCC_DEST_PAYMENTS), getNotification("2", "")))
        val holder = createViewHolder()

        adapter.onBindViewHolder(holder, 0)
        assertNotNull(holder.binding.ivNotification.drawable)
        assertEquals(View.VISIBLE, holder.binding.ivForwardArrow.visibility)
        assertTrue(holder.binding.clMain.isClickable)

        adapter.onBindViewHolder(holder, 1)
        assertNull(holder.binding.ivNotification.drawable)
        assertEquals(View.GONE, holder.binding.ivForwardArrow.visibility)
        assertFalse(holder.binding.clMain.isClickable)
    }

    @Test
    fun `a payment phone number notification shows no arrow because it opens nothing`() {
        adapter.submitList(listOf(getNotification("1", ConnectConstants.CCC_PAYMENT_INFO_CONFIRMATION)))
        val holder = createViewHolder()

        adapter.onBindViewHolder(holder, 0)

        assertEquals(View.GONE, holder.binding.ivForwardArrow.visibility)
    }

    private fun createViewHolder(): PushNotificationAdapter.PushNotificationViewHolder {
        val context =
            ContextThemeWrapper(
                ApplicationProvider.getApplicationContext<CommCareTestApplication>(),
                R.style.ConnectTheme,
            )
        return adapter.onCreateViewHolder(FrameLayout(context), 0)
    }

    private fun getNotification(
        id: String,
        notificationAction: String,
    ) = PushNotificationRecord().apply {
        notificationId = id
        action = notificationAction
        body = "body $id"
    }
}
