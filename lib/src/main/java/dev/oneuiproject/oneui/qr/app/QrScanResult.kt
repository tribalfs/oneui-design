package dev.oneuiproject.oneui.qr.app

/**
 * Result returned by [QrScanResultContract].
 *
 * @param content The decoded QR content.
 * @param suggestedTitle A short title derived from [content], or `null` if none could be
 * derived. Depending on the content, this is a Wi-Fi SSID, a bookmark title or the link's host,
 * a contact name, an event summary, an email subject or address, a phone number, or the first
 * line of plain text. Use it to prefill a title field the user can still edit.
 */
data class QrScanResult(
    val content: String,
    val suggestedTitle: String?
)
