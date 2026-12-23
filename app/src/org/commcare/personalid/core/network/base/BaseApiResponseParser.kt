package org.commcare.personalid.core.network.base

import org.json.JSONException
import java.io.IOException
import java.io.InputStream

/**
 * Base interface for PersonalID and Connect API response parsers.
 */
interface BaseApiResponseParser<T> {
    @Throws(IOException::class, JSONException::class)
    fun parse(
        responseCode: Int,
        responseData: InputStream,
        anyInputObject: Any? = null,
    ): T
}
