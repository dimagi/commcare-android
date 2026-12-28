package org.commcare.connect.delivery

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.navigation.fragment.NavHostFragment
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.commcare.CommCareTestApplication
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.connect.core.ui.ConnectActivity
import org.commcare.connect.opportunity.opportunityHomeSurface
import org.commcare.dalvik.R
import org.commcare.personalid.core.db.ConnectDatabaseHelper
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

@Config(application = CommCareTestApplication::class, sdk = [Build.VERSION_CODES.Q])
@RunWith(AndroidJUnit4::class)
class ConnectJobFragmentRestoreTest : BaseConnectDeliveryTabTest() {
    private var restoredController: ActivityController<ConnectActivity>? = null

    @After
    fun destroyRestoredActivity() {
        restoredController?.destroy()
    }

    @Test
    fun `restoring the delivery tabs keeps the opportunity when its job still exists`() {
        val savedState = saveStateOnDeliveryTabs()

        val restored = restoreConnectActivity(savedState).start().resume().get()
        ShadowLooper.idleMainLooper()

        assertFalse(restored.isFinishing)
        assertEquals(job.jobUUID, restored.activeJob?.jobUUID)
        val restoredNavHost =
            restored.supportFragmentManager.findFragmentById(R.id.nav_host_fragment_connect) as NavHostFragment
        assertNotNull(restoredNavHost.opportunityHomeSurface<ConnectDeliveryHomeFragment>().view)
    }

    @Test
    fun `restoring the delivery tabs after their job was removed opens the opportunities list`() {
        val savedState = saveStateOnDeliveryTabs()
        removeSavedJob()

        val restored = restoreConnectActivity(savedState).get()

        assertTrue(restored.isFinishing)
        assertEquals(
            appContext.getString(R.string.connect_opportunity_no_longer_available),
            ShadowToast.getTextOfLatestToast(),
        )
        val listIntent = shadowOf(restored).nextStartedActivity
        assertEquals(ConnectActivity::class.java.name, listIntent.component?.className)
        assertTrue(listIntent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
    }

    @Test
    fun `restoring after the job was removed restarts Connect for a logged-in user without the Connect access flag`() {
        val savedState = saveStateOnDeliveryTabs()
        removeSavedJob()
        ConnectUserDatabaseUtil.storeUser(ConnectUserDatabaseUtil.getUser().apply { setHasConnectAccess(false) })

        val restored = restoreConnectActivity(savedState).get()

        assertTrue(restored.isFinishing)
        assertEquals(
            ConnectActivity::class.java.name,
            shadowOf(restored).nextStartedActivity?.component?.className,
        )
    }

    private fun saveStateOnDeliveryTabs(): Bundle {
        launchDeliveryTab(
            ConnectDeliveryHomeFragment.TAB_DASHBOARD,
            ConnectDeliveryDashboardFragment::class.java,
            """{"deliveries": []}""",
        )
        val savedState = Bundle()
        InstrumentationRegistry.getInstrumentation().callActivityOnSaveInstanceState(activity, savedState)
        return savedState
    }

    private fun removeSavedJob() {
        ConnectDatabaseHelper.getConnectStorage(ConnectJobRecord::class.java).remove(job.id)
    }

    private fun restoreConnectActivity(savedState: Bundle): ActivityController<ConnectActivity> {
        val controller =
            Robolectric
                .buildActivity(ConnectActivity::class.java)
                .create(savedState)
        restoredController = controller
        ShadowLooper.idleMainLooper()
        return controller
    }
}
