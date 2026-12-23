package org.commcare.connect.core.network.parser

import org.commcare.android.database.connect.models.ConnectJobDeliveryRecord
import org.commcare.android.database.connect.models.ConnectJobPaymentRecord
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.android.database.connect.models.ConnectTaskRecord
import org.commcare.connect.core.network.models.DeliveryAppProgressResponseModel
import org.commcare.personalid.core.network.base.BaseApiResponseParser
import org.javarosa.core.io.StreamsUtil
import org.javarosa.core.model.utils.DateUtils
import org.json.JSONException
import org.json.JSONObject
import java.io.InputStream
import java.util.Date

class DeliveryAppProgressResponseParser<T> : BaseApiResponseParser<T> {
    override fun parse(
        responseCode: Int,
        responseData: InputStream,
        anyInputObject: Any?,
    ): T {
        val job = anyInputObject as ConnectJobRecord

        var maxVisits: Int? = null
        var projectEndDate: Date? = null
        var paymentAccrued: Int? = null
        var isUserSuspended: Boolean? = null
        var hasDeliveries = false
        var hasPayment = false
        val tasks: MutableList<ConnectTaskRecord> = mutableListOf()

        responseData.use { `in` ->

            try {
                val responseAsString = String(StreamsUtil.inputStreamToByteArray(`in`))
                if (responseAsString.length > 0) {
                    val json = JSONObject(responseAsString)

                    if (json.has("max_payments")) {
                        maxVisits = json.getInt("max_payments")
                        job.maxVisits = maxVisits
                    }

                    if (json.has("end_date")) {
                        projectEndDate =
                            DateUtils.parseDate(
                                json.getString("end_date"),
                            )
                        job.projectEndDate = projectEndDate
                    }

                    if (json.has("payment_accrued")) {
                        paymentAccrued = json.getInt("payment_accrued")
                        job.paymentAccrued = paymentAccrued
                    }

                    if (json.has("is_user_suspended")) {
                        isUserSuspended = json.getBoolean("is_user_suspended")
                        job.isUserSuspended = isUserSuspended
                    }

                    if (maxVisits != null || projectEndDate != null || paymentAccrued != null || isUserSuspended != null) {
                        job.lastDeliveryUpdate = Date()
                    }

                    val deliveries: MutableList<ConnectJobDeliveryRecord> =
                        ArrayList(json.length())

                    if (json.has("deliveries")) {
                        hasDeliveries = true
                        val array = json.getJSONArray("deliveries")
                        for (i in 0 until array.length()) {
                            val obj = array[i] as JSONObject
                            deliveries.add(ConnectJobDeliveryRecord.fromJson(obj, job))
                        }

                        job.deliveries = deliveries
                    }

                    val payments: MutableList<ConnectJobPaymentRecord> = ArrayList()

                    if (json.has("payments")) {
                        hasPayment = true
                        val array = json.getJSONArray("payments")
                        for (i in 0 until array.length()) {
                            val obj = array[i] as JSONObject
                            payments.add(ConnectJobPaymentRecord.fromJson(obj, job))
                        }

                        job.payments = payments
                    }

                    if (json.has("assigned_tasks")) {
                        val array = json.getJSONArray("assigned_tasks")
                        for (i in 0 until array.length()) {
                            val obj = array[i] as JSONObject
                            tasks.add(ConnectTaskRecord.fromJson(obj, job))
                        }
                    }
                }
            } catch (e: JSONException) {
                throw RuntimeException(e)
            }
        }

        return DeliveryAppProgressResponseModel(
            hasDeliveries = hasDeliveries,
            hasPayment = hasPayment,
            tasks = tasks,
            maxVisits = maxVisits,
            projectEndDate = projectEndDate,
            paymentAccrued = paymentAccrued,
            isUserSuspended = isUserSuspended,
        ) as T
    }
}
