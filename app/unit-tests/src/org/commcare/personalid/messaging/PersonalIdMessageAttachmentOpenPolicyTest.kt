package org.commcare.personalid.messaging

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalIdMessageAttachmentOpenPolicyTest {
    @Test
    fun `ordinary documents and media can be opened in another app`() {
        val ordinary =
            listOf(
                "application/pdf" to "report.pdf",
                "image/png" to "photo.png",
                "text/plain" to "notes.txt",
                "text/csv" to "visits.csv",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "letter.docx",
                "audio/mpeg" to "note.mp3",
                "application/octet-stream" to "no-extension",
            )
        for ((type, name) in ordinary) {
            assertTrue(type, PersonalIdMessageAttachmentOpenPolicy.canOpenInAnotherApp(type, name))
        }
    }

    @Test
    fun `S17 a script-capable declared type is refused whatever the name`() {
        val scriptCapable =
            listOf(
                "text/html",
                "application/xhtml+xml",
                "image/svg+xml",
                "text/xml",
                "application/xml",
                "application/xslt+xml",
                "text/javascript",
                "application/javascript",
                "application/x-javascript",
                "text/ecmascript",
                "application/ecmascript",
                "text/jscript",
                "message/rfc822",
                "multipart/related",
            )
        for (type in scriptCapable) {
            assertFalse(type, PersonalIdMessageAttachmentOpenPolicy.canOpenInAnotherApp(type, "harmless.pdf"))
        }
    }

    @Test
    fun `S17 any XML type is refused, including harmless ones such as KML`() {
        assertFalse(PersonalIdMessageAttachmentOpenPolicy.canOpenInAnotherApp("application/rss+xml", "feed"))
        assertFalse(PersonalIdMessageAttachmentOpenPolicy.canOpenInAnotherApp("application/vnd.google-earth.kml+xml", "route"))
    }

    @Test
    fun `S17 a script-capable extension is refused whatever the declared type`() {
        val names =
            listOf(
                "index.html",
                "page.HTM",
                "include.shtml",
                "chart.svg",
                "data.xml",
                "transform.xslt",
                "app.js",
                "module.mjs",
                "archive.mhtml",
            )
        for (name in names) {
            assertFalse(name, PersonalIdMessageAttachmentOpenPolicy.canOpenInAnotherApp("application/pdf", name))
        }
    }

    @Test
    fun `S17 type parameters and case do not get around the rule`() {
        assertFalse(PersonalIdMessageAttachmentOpenPolicy.canOpenInAnotherApp("Text/HTML; charset=utf-8", "page"))
        assertFalse(PersonalIdMessageAttachmentOpenPolicy.canOpenInAnotherApp(" image/svg+xml ", "drawing"))
        assertFalse(PersonalIdMessageAttachmentOpenPolicy.canOpenInAnotherApp("Application/X-JavaScript", "code"))
    }
}
