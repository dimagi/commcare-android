package org.commcare.connect.learn

import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class LearnTimeEstimateFormatterTest {
    private val resources: Resources = ApplicationProvider.getApplicationContext<CommCareTestApplication>().resources

    private fun format(minutes: Int) = LearnTimeEstimateFormatter.formatEstimatedTime(resources, minutes)

    @Test
    fun `under an hour shows minutes only`() {
        assertEquals("Estimated time: 1 minute", format(1))
        assertEquals("Estimated time: 10 minutes", format(10))
    }

    @Test
    fun `whole hours show hours only`() {
        assertEquals("Estimated time: 1 hour", format(60))
        assertEquals("Estimated time: 2 hours", format(120))
    }

    @Test
    fun `hours and minutes show both`() {
        assertEquals("Estimated time: 1 hour 1 minute", format(61))
        assertEquals("Estimated time: 2 hours 30 minutes", format(150))
    }

    @Test
    fun `zero shows zero minutes`() {
        assertEquals("Estimated time: 0 minutes", format(0))
    }
}
