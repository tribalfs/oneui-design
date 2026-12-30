package dev.oneuiproject.oneui.qr.app.internal

import com.google.mlkit.vision.barcode.common.Barcode
import dev.oneuiproject.oneui.qr.app.internal.QrTitleText.nonBlank

/**
 * Suggests a short, human-readable title for this decoded QR code.
 *
 * Uses the structured data ML Kit parsed from the content: a Wi-Fi SSID, a bookmark title or
 * the link's host, a contact name, an event summary, an email subject or address, or a phone
 * number. Plain text uses its first line. Returns `null` for structured content with no usable
 * field, rather than exposing its raw payload syntax.
 */
internal fun Barcode.suggestedTitle(): String? {
    val title = when (valueType) {
        Barcode.TYPE_WIFI -> wifi?.ssid
        Barcode.TYPE_URL -> url?.title.nonBlank()
            ?: QrTitleText.hostOf(url?.url)
            ?: QrTitleText.hostOf(rawValue)
        Barcode.TYPE_CONTACT_INFO -> contactInfo?.let { contact ->
            val name = contact.name
            name?.formattedName.nonBlank()
                ?: listOfNotNull(name?.first.nonBlank(), name?.middle.nonBlank(), name?.last.nonBlank())
                    .joinToString(" ").nonBlank()
                ?: contact.organization
        }
        Barcode.TYPE_CALENDAR_EVENT -> calendarEvent?.summary
        Barcode.TYPE_EMAIL -> email?.subject.nonBlank() ?: email?.address
        Barcode.TYPE_PHONE -> phone?.number
        Barcode.TYPE_SMS -> sms?.phoneNumber
        Barcode.TYPE_TEXT, Barcode.TYPE_UNKNOWN -> rawValue
        else -> null
    }
    return QrTitleText.toTitle(title)
}
