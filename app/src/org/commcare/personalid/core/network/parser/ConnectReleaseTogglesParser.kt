package org.commcare.personalid.core.network.parser

import org.commcare.android.database.connect.models.ConnectReleaseToggleRecord
import org.commcare.personalid.core.db.ConnectAppDatabaseUtil
import org.commcare.personalid.core.network.base.BaseApiResponseParser
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.json.JSONObject
import java.io.InputStream

class ConnectReleaseTogglesParser : BaseApiResponseParser<List<ConnectReleaseToggleRecord>> {
    override fun parse(
        responseCode: Int,
        responseData: InputStream,
        anyInputObject: Any?,
    ): List<ConnectReleaseToggleRecord> {
        val responseJsonString = responseData.bufferedReader().use { it.readText() }
        val responseJson = JSONObject(responseJsonString)

        return ConnectReleaseToggleRecord.releaseTogglesFromJson(responseJson).also {
            if (PersonalIdSessionManager.getInstance().isloggedIn()) {
                ConnectAppDatabaseUtil.storeReleaseToggles(it)
            }
        }
    }
}
