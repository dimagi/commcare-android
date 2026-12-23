package org.commcare.personalid.core.network.parser

import android.content.Context
import org.commcare.android.database.connect.models.ConnectLinkedAppRecord
import org.commcare.personalid.core.db.ConnectAppDatabaseUtil
import org.commcare.personalid.core.network.base.BaseApiResponseParser
import java.io.InputStream

class LinkHqWorkerResponseParser<T>(
    val context: Context,
) : BaseApiResponseParser<T> {
    override fun parse(
        responseCode: Int,
        responseData: InputStream,
        anyInputObject: Any?,
    ): T {
        val appRecord: ConnectLinkedAppRecord = anyInputObject as ConnectLinkedAppRecord
        appRecord.setWorkerLinked(true)
        ConnectAppDatabaseUtil.storeApp(appRecord)
        return true as T
    }
}
