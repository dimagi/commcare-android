package org.commcare.personalid.messaging

/**
 * The message `format` values this app can show (design decision D33). Any other value gets the
 * "update the app" notice rather than a guessed layout, because a format this app predates may
 * depend on its files being shown a particular way, as `card-html` does.
 *
 * The exception is the `media-` prefix: those formats lay out the same attachments in different
 * ways, so an app that does not know one falls back to the attachment list (the gallery).
 */
object PersonalIdMessagingFormat {
    const val CARD_HTML = "card-html"
    const val MEDIA_GALLERY = "media-gallery"

    private const val MEDIA_PREFIX = "media-"

    /**
     * "attachment" is what PersonalID sets when a sender attaches files and names no format;
     * "gallery" is the format's name before the media- prefix.
     */
    private val GALLERY_ALIASES = setOf("attachment", "gallery")

    /** Whether this app can show a message in [format]; null or empty means none was given. */
    @JvmStatic
    fun canShow(format: String?): Boolean = format == CARD_HTML || isShownAsGallery(format)

    /** Whether [format] is shown as the attachment list, with the message text below. */
    @JvmStatic
    fun isShownAsGallery(format: String?): Boolean = format.isNullOrEmpty() || format in GALLERY_ALIASES || format.startsWith(MEDIA_PREFIX)
}
