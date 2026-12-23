package org.commcare.connect.core.db

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.android.util.ConnectTestUtils
import org.commcare.personalid.core.db.ConnectDatabaseHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class JobStoreManagerTest {
    @Before
    fun setUp() {
        ConnectTestUtils.signInToPersonalId(hasConnectAccess = true)
        refreshOpportunities()
    }

    @After
    fun tearDown() {
        ConnectDatabaseHelper.teardown()
    }

    @Test
    fun `an opportunities refresh keeps the stored accrued payment`() {
        storeAccrued(500)

        refreshOpportunities()

        assertEquals(500, storedJob().paymentAccrued)
    }

    @Test
    fun `an accrued payment of zero replaces the stored one`() {
        storeAccrued(500)

        storeAccrued(0)

        assertEquals(0, storedJob().paymentAccrued)
    }

    @Test
    fun `an opportunity with no accrued payment yet stays at zero after a refresh`() {
        refreshOpportunities()

        assertEquals(0, storedJob().paymentAccrued)
    }

    private fun refreshOpportunities() {
        ConnectJobUtils.storeJobs(ApplicationProvider.getApplicationContext(), listOf(ConnectJobTestData.job()), true)
    }

    private fun storeAccrued(amount: Int) {
        ConnectJobUtils.upsertJob(storedJob().apply { paymentAccrued = amount })
    }

    private fun storedJob() = ConnectJobUtils.getCompositeJob(ConnectJobTestData.JOB_UUID)!!
}
