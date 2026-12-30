package dev.oneuiproject.oneui.qr.app.internal

import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import dev.oneuiproject.oneui.qr.utils.QrEncoder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** Decodes real QR images so titles are checked against ML Kit's own content parsing. */
@RunWith(AndroidJUnit4::class)
class QrTitleSuggesterTest {
    private val scanner: BarcodeScanner = BarcodeScanning.getClient()

    @After fun closeScanner() = scanner.close()

    private fun decode(content: String): Barcode {
        val bitmap = QrEncoder(InstrumentationRegistry.getInstrumentation().targetContext, content)
            .setSize(512).setBackgroundColor(Color.WHITE).generate()!!
        try {
            val barcode = Tasks.await(scanner.process(InputImage.fromBitmap(bitmap, 0)), 20, TimeUnit.SECONDS)
                .firstOrNull()
            assertNotNull("No QR decoded for: $content", barcode)
            return barcode!!
        } finally {
            bitmap.recycle()
        }
    }

    private fun assertTitle(expected: String?, content: String, expectedType: Int) {
        val barcode = decode(content)
        assertEquals("valueType for: $content", expectedType, barcode.valueType)
        assertEquals("title for: $content", expected, barcode.suggestedTitle())
    }

    @Test fun wifiUsesSsid() =
        assertTitle("HomeNet", "WIFI:S:HomeNet;T:WPA;P:secret;;", Barcode.TYPE_WIFI)

    @Test fun bookmarkUsesTitle() = assertTitle(
        "OneUI Design",
        "MEBKM:TITLE:OneUI Design;URL:https://github.com/tribalfs/oneui-design;;",
        Barcode.TYPE_URL
    )

    @Test fun urlUsesHost() = assertTitle(
        "github.com", "https://www.github.com/tribalfs/oneui-design?tab=readme", Barcode.TYPE_URL
    )

    @Test fun vCardUsesFormattedName() = assertTitle(
        "John Doe",
        "BEGIN:VCARD\nVERSION:3.0\nN:Doe;John\nFN:John Doe\nORG:Acme\nEND:VCARD",
        Barcode.TYPE_CONTACT_INFO
    )

    @Test fun meCardUsesName() = assertTitle(
        "John Doe", "MECARD:N:Doe,John;TEL:+15551234567;;", Barcode.TYPE_CONTACT_INFO
    )

    @Test fun calendarEventUsesSummary() = assertTitle(
        "Team sync",
        "BEGIN:VEVENT\nSUMMARY:Team sync\nDTSTART:20261026T090000Z\nDTEND:20261026T100000Z\nEND:VEVENT",
        Barcode.TYPE_CALENDAR_EVENT
    )

    @Test fun emailUsesSubjectThenAddress() {
        assertTitle("Hello there", "MATMSG:TO:dev@example.com;SUB:Hello there;BODY:Hi;;", Barcode.TYPE_EMAIL)
        assertTitle("dev@example.com", "mailto:dev@example.com", Barcode.TYPE_EMAIL)
    }

    @Test fun phoneAndSmsUseNumber() {
        assertTitle("+15551234567", "tel:+15551234567", Barcode.TYPE_PHONE)
        assertTitle("+15551234567", "SMSTO:+15551234567:Hi", Barcode.TYPE_SMS)
    }

    @Test fun textUsesFirstLine() =
        assertTitle("Grocery list", "Grocery list\nmilk\neggs", Barcode.TYPE_TEXT)
}
