package org.commcare.android.database.connect.models

import org.commcare.android.database.connect.models.ConnectPaymentUnitRecord.META_AMOUNT
import org.commcare.android.database.connect.models.ConnectPaymentUnitRecord.META_DAILY
import org.commcare.android.database.connect.models.ConnectPaymentUnitRecord.META_JOB_ID
import org.commcare.android.database.connect.models.ConnectPaymentUnitRecord.META_JOB_UUID
import org.commcare.android.database.connect.models.ConnectPaymentUnitRecord.META_NAME
import org.commcare.android.database.connect.models.ConnectPaymentUnitRecord.META_PAYMENT_UNIT_UUID
import org.commcare.android.database.connect.models.ConnectPaymentUnitRecord.META_TOTAL
import org.commcare.android.database.connect.models.ConnectPaymentUnitRecord.META_UNIT_ID
import org.commcare.android.storage.framework.Persisted
import org.commcare.models.framework.Persisting
import org.commcare.modern.database.Table
import org.commcare.modern.models.MetaField
import java.io.Serializable

@Table(ConnectPaymentUnitRecordV31.STORAGE_KEY)
class ConnectPaymentUnitRecordV31 :
    Persisted(),
    Serializable {
    @Persisting(1)
    @MetaField(META_JOB_ID)
    var jobId = 0

    @Persisting(2)
    @MetaField(META_UNIT_ID)
    var unitId = 0

    @Persisting(3)
    @MetaField(META_NAME)
    var name: String? = null

    @Persisting(4)
    @MetaField(META_TOTAL)
    var maxTotal = 0

    @Persisting(5)
    @MetaField(META_DAILY)
    var maxDaily = 0

    @Persisting(6)
    @MetaField(META_AMOUNT)
    var amount = 0

    @Persisting(7)
    @MetaField(META_JOB_UUID)
    var jobUUID: String? = null

    @Persisting(8)
    @MetaField(META_PAYMENT_UNIT_UUID)
    var unitUUID: String? = null

    companion object {
        const val STORAGE_KEY = ConnectPaymentUnitRecord.STORAGE_KEY

        @JvmStatic
        fun fromV21(oldRecord: ConnectPaymentUnitRecordV21): ConnectPaymentUnitRecordV31 =
            ConnectPaymentUnitRecordV31().apply {
                jobId = oldRecord.jobId
                jobUUID = oldRecord.jobId.toString()
                unitId = oldRecord.unitId
                unitUUID = oldRecord.unitId.toString()
                name = oldRecord.name
                maxTotal = oldRecord.maxTotal
                maxDaily = oldRecord.maxDaily
                amount = oldRecord.amount
            }
    }
}
