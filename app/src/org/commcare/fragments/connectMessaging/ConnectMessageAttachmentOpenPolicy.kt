package org.commcare.fragments.connectMessaging

import java.util.Locale

/**
 * Decides whether a downloaded attachment may be handed to another app to open.
 *
 * Files that can run script (HTML, SVG and other XML, JavaScript, saved web pages) never are:
 * another app, typically a browser, would run them with full network access and none of the card
 * sandbox (invariant S17). Both the sender's declared type and the extension of the sender's file
 * name are checked, since either can be what the receiving app goes by. Types are matched by
 * pattern, so variants such as application/x-javascript or application/xslt+xml are caught too;
 * this also refuses harmless XML formats such as KML.
 */
object ConnectMessageAttachmentOpenPolicy {
    private val SCRIPT_CAPABLE_TYPES = setOf("text/html", "message/rfc822", "multipart/related")
    private val SCRIPT_TYPE_MARKERS = listOf("javascript", "ecmascript", "jscript")
    private val XML_TYPE_SUFFIXES = listOf("/xml", "+xml")

    private val SCRIPT_CAPABLE_EXTENSIONS =
        setOf(
            "html",
            "htm",
            "shtml",
            "xhtml",
            "xht",
            "svg",
            "svgz",
            "xml",
            "xsl",
            "xslt",
            "js",
            "mjs",
            "mht",
            "mhtml",
        )

    @JvmStatic
    fun canOpenInAnotherApp(
        mimeType: String,
        name: String,
    ): Boolean {
        val type = mimeType.substringBefore(';').trim().lowercase(Locale.ROOT)
        val extension = name.substringAfterLast('.', "").trim().lowercase(Locale.ROOT)
        return !isScriptCapableType(type) && extension !in SCRIPT_CAPABLE_EXTENSIONS
    }

    private fun isScriptCapableType(type: String): Boolean =
        type in SCRIPT_CAPABLE_TYPES ||
            XML_TYPE_SUFFIXES.any { type.endsWith(it) } ||
            SCRIPT_TYPE_MARKERS.any { it in type }
}
