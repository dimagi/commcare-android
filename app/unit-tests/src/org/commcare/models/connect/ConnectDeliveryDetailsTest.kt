package org.commcare.models.connect

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectDeliveryDetailsTest {
    @Test
    fun `a positive max total is a limit`() {
        assertTrue(createDeliveryDetails(approvedCount = 0, maxTotal = 1).hasLimit)
    }

    @Test
    fun `a max total of zero means there is no limit`() {
        assertFalse(createDeliveryDetails(approvedCount = 0, maxTotal = 0).hasLimit)
    }

    @Test
    fun `a negative max total means there is no limit`() {
        assertFalse(createDeliveryDetails(approvedCount = 0, maxTotal = -1).hasLimit)
    }

    @Test
    fun `a payment unit below its limit has not reached it`() {
        assertFalse(createDeliveryDetails(approvedCount = 4, maxTotal = 5).isLimitReached)
    }

    @Test
    fun `a payment unit at its limit has reached it`() {
        assertTrue(createDeliveryDetails(approvedCount = 5, maxTotal = 5).isLimitReached)
    }

    @Test
    fun `a payment unit past its limit has reached it`() {
        assertTrue(createDeliveryDetails(approvedCount = 6, maxTotal = 5).isLimitReached)
    }

    @Test
    fun `a payment unit without a limit never reaches one`() {
        assertFalse(createDeliveryDetails(approvedCount = 10, maxTotal = 0).isLimitReached)
    }

    private fun createDeliveryDetails(
        approvedCount: Int,
        maxTotal: Int,
    ) = ConnectDeliveryDetails(
        unitUUID = "unit-1",
        deliveryName = "Unit 1",
        approvedCount = approvedCount,
        maxTotal = maxTotal,
    )
}
