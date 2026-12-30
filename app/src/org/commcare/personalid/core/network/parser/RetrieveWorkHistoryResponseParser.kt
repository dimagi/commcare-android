package org.commcare.personalid.core.network.parser

import android.content.Context
import org.commcare.android.database.connect.models.PersonalIdWorkHistory
import org.commcare.personalid.core.db.ConnectAppDatabaseUtil.storeCredentialDataInTable
import org.commcare.personalid.core.network.base.BaseApiResponseParser
import org.json.JSONObject
import java.io.InputStream

/**
 * Parser for retrieving credentials response
 */
class RetrieveWorkHistoryResponseParser<T>(
    private val context: Context,
) : BaseApiResponseParser<T> {
    override fun parse(
        responseCode: Int,
        responseData: InputStream,
        anyInputObject: Any?,
    ): T {
        val jsonText = responseData.bufferedReader().use { it.readText() }
        val jsonObject = JSONObject(jsonText)
        val jsonArray = jsonObject.getJSONArray("credentials")
        val result = PersonalIdWorkHistory.fromJsonArray(jsonArray)
        storeCredentialDataInTable(result)
        return result as T
    }
}
