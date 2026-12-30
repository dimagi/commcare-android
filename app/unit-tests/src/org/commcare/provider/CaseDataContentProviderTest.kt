package org.commcare.provider

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CaseDataContentProviderTest {

    private val caseMetaIndexTable = mapOf(
        CaseDataContentProvider.normalizeSelectionKey(CaseDataAPI.MetadataColumns.CASE_ID) to "index-case-id",
        CaseDataContentProvider.normalizeSelectionKey(CaseDataAPI.MetadataColumns.CASE_TYPE) to "index-case-type",
        CaseDataContentProvider.normalizeSelectionKey(CaseDataAPI.MetadataColumns.STATUS) to "index-status",
        CaseDataContentProvider.normalizeSelectionKey(CaseDataAPI.MetadataColumns.OWNER_ID) to "index-owner-id"
    )

    @Test
    fun `selection on owner_id resolves to the owner index`() {
        val parsed = CaseDataContentProvider.parseCaseMetadataSelection(
            "owner_id = ?", arrayOf("attendant-1"), caseMetaIndexTable
        )

        assertArrayEquals(arrayOf("index-owner-id"), parsed[0])
        assertArrayEquals(arrayOf("attendant-1"), parsed[1])
    }

    @Test
    fun `selection on the documented owner_ID column name also resolves`() {
        val parsed = CaseDataContentProvider.parseCaseMetadataSelection(
            "owner_ID = ?", arrayOf("attendant-1"), caseMetaIndexTable
        )

        assertArrayEquals(arrayOf("index-owner-id"), parsed[0])
    }

    @Test
    fun `selection values keep their case`() {
        val parsed = CaseDataContentProvider.parseCaseMetadataSelection(
            "owner_id = ?", arrayOf("AbC-123"), caseMetaIndexTable
        )

        assertArrayEquals(arrayOf("AbC-123"), parsed[1])
    }

    @Test
    fun `combined selections resolve every key`() {
        val parsed = CaseDataContentProvider.parseCaseMetadataSelection(
            "case_type = ? AND owner_id = ?", arrayOf("person", "attendant-1"), caseMetaIndexTable
        )

        assertArrayEquals(arrayOf("index-case-type", "index-owner-id"), parsed[0])
        assertArrayEquals(arrayOf("person", "attendant-1"), parsed[1])
    }

    @Test
    fun `unknown selection key is rejected`() {
        val exception = assertThrows(RuntimeException::class.java) {
            CaseDataContentProvider.parseCaseMetadataSelection(
                "case_name = ?", arrayOf("x"), caseMetaIndexTable
            )
        }

        assertEquals("Invalid selection key for case metadata: case_name", exception.message)
    }
}
