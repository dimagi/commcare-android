package org.commcare.models.connect

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectDeliveryDetailsTest {
    @Test
    fun `a positive max total is a limit`() {
        assertTrue(createDeliveryDetails(maxTotal = 1).hasLimit)
    }

    @Test
    fun `a max total of zero means there is no limit`() {
        assertFalse(createDeliveryDetails(maxTotal = 0).hasLimit)
    }

    @Test
    fun `a negative max total means there is no limit`() {
        assertFalse(createDeliveryDetails(maxTotal = -1).hasLimit)
    }

    private fun createDeliveryDetails(maxTotal: Int) =
        ConnectDeliveryDetails(
            unitUUID = "unit-1",
            deliveryName = "Unit 1",
            approvedCount = 0,
            maxTotal = maxTotal,
            isLimitReached = false,
        )
}
