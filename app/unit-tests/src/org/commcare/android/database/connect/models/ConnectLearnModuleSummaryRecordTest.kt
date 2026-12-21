package org.commcare.android.database.connect.models

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Date

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class ConnectLearnModuleSummaryRecordTest {
    private fun moduleJson(minutes: Int?) =
        JSONObject().apply {
            put("id", 7)
            put("slug", "module-1")
            put("name", "Module 1")
            put("description", "Description")
            put("time_estimate", 1)
            minutes?.let { put("time_estimate_minutes", it) }
        }

    @Test
    fun `fromJson reads the minutes estimate`() {
        val record = ConnectLearnModuleSummaryRecord.fromJson(moduleJson(10), 0, ConnectJobRecord())

        assertEquals(10, record.timeEstimateMinutes)
    }

    @Test
    fun `fromJson falls back to hours when minutes are missing`() {
        val record = ConnectLearnModuleSummaryRecord.fromJson(moduleJson(null), 0, ConnectJobRecord())

        assertEquals(60, record.timeEstimateMinutes)
    }

    @Test
    fun `fromV31 converts the hours estimate to minutes and keeps the module`() {
        val lastUpdate = Date(1_700_000_000_000)
        val oldRecord =
            ConnectLearnModuleSummaryRecordV31().apply {
                slug = "module-1"
                name = "Module 1"
                description = "Description"
                timeEstimate = 2
                jobId = 3
                moduleIndex = 4
                this.lastUpdate = lastUpdate
                jobUUID = "job-uuid"
                moduleId = 7
            }

        val record = ConnectLearnModuleSummaryRecord.fromV31(oldRecord)

        assertEquals(120, record.timeEstimateMinutes)
        assertEquals(2, record.timeEstimateHours)
        assertEquals("module-1", record.slug)
        assertEquals("Module 1", record.name)
        assertEquals(4, record.moduleIndex)
        assertEquals(7, record.moduleId)
    }

    @Test
    fun `fromV28 leaves the module id unknown`() {
        val record =
            ConnectLearnModuleSummaryRecordV31.fromV28(
                ConnectLearnModuleSummaryRecordV28().apply {
                    slug = "module-1"
                    timeEstimate = 2
                },
            )

        assertEquals(ConnectLearnModuleSummaryRecord.UNKNOWN_MODULE_ID, record.moduleId)
        assertEquals(2, record.timeEstimate)
    }
}
