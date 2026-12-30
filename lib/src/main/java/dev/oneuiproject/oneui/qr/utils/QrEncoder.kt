package dev.oneuiproject.oneui.qr.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.Px
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.ByteMatrix
import com.google.zxing.qrcode.encoder.Encoder
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.dpToPxFactor
import kotlin.math.roundToInt
import java.util.Hashtable
import androidx.core.graphics.withTranslation

/**
 * A utility class for generating QR codes with various customization options.
 *
 * QR generation does not require the optional ML Kit or CameraX scanning dependencies.
 *
 * This class allows you to:
 * - Set the content (data) to be encoded in the QR code.
 * - Customize the size of the QR code.
 * - Add an icon to the center of the QR code.
 * - Set the foreground and background colors.
 * - Apply a rounded frame around the QR code.
 * - Tint the anchor points and border of the QR code.
 *
 * Example usage:
 * ```kotlin
 * val qrEncoder = QrEncoder(context, "https://example.com")
 *     .setSize(300)
 *     .setIcon(R.drawable.my_icon)
 *     .setBackgroundColor(Color.WHITE)
 *     .setForegroundColor(Color.BLUE, true, true)
 *     .roundedFrame(true)
 * val qrBitmap = qrEncoder.generate()
 *
 * myImageView.setImageBitmap(qrBitmap)
 * ```
 *
 * @property context The Android [android.content.Context] used for resource access and density calculations.
 * @property content The string content to be encoded in the QR code.
 * @see dev.oneuiproject.oneui.qr.widget.QrImageView
 */
open class QrEncoder(private val context: Context, private val content: String) {

    private val dpToPx = context.dpToPxFactor

    private var qrSize = (200 * dpToPx).toInt()
    private var qrIcon: Drawable? = null
    private val qrIconSize = (48 * dpToPx).toInt()
    private var qrFrame = true

    private var qrFGColor = Color.BLACK
    private var qrBGColor = "#fcfcfc".toColorInt()
    private var qrTintAnchor = false
    private var qrTintBorder = false
    private var borderWidth = (12 * dpToPx).toInt()
    private var borderRadius = (32 * dpToPx).toInt()

    // Content is immutable; styling changes can reuse its matrix without re-encoding.
    private val encodedMatrix: ByteMatrix by lazy {
        val hints = Hashtable<EncodeHintType, String>()
        hints[EncodeHintType.CHARACTER_SET] = "utf-8"
        Encoder.encode(content, ErrorCorrectionLevel.H, hints).matrix
    }

    /**
     * Sets the size of the QR code.
     *
     * @param size The size in pixels.
     * @return The current [QrEncoder] instance for chaining.
     */
    fun setSize(@Px size: Int) = apply { this.qrSize = size }

    /**
     * Sets the icon to be placed at the center of the QR code.
     *
     * @param id The drawable resource ID of the icon.
     * @return The current [QrEncoder] instance for chaining.
     */
    fun setIcon(@DrawableRes id: Int) = apply { setIcon(getDrawable(id)) }

    /**
     * Sets the icon to be placed at the center of the QR code.
     *
     * @param icon The drawable icon.
     * @return The current [QrEncoder] instance for chaining.
     */
    fun setIcon(icon: Drawable?) = apply { this.qrIcon = icon }

    /**
     * Sets the background color of the QR code.
     *
     * @param color The color int.
     * @return The current [QrEncoder] instance for chaining.
     */
    fun setBackgroundColor(@ColorInt color: Int) = apply { this.qrBGColor = color }

    /**
     * Sets whether to add a rounded border around the QR code.
     *
     * @param apply True to add a rounded border, false otherwise.
     * @return The current [QrEncoder] instance for chaining.
     */
    fun roundedFrame(apply: Boolean) = apply { this.qrFrame = apply }

    /**
     * Sets the width of the border (frame) around the QR code.
     *
     * @param width The border width in pixels. Value must be non-negative.
     * @return The current [QrEncoder] instance for chaining.
     */
    fun setBorderWidth(@Px width: Int) = apply {
        if (width < 0) {
            this.borderWidth = 0
        } else {
            this.borderWidth = width
        }
    }

    /**
     * Sets the corner radius for the QR code's frame.
     *
     * @param radius The radius in pixels. Value must be non-negative.
     * @return The current [QrEncoder] instance for chaining.
     */
    fun setBorderRadius(@Px radius: Int) = apply {
        if (radius < 0) {
            this.borderRadius = 0
        } else {
            this.borderRadius = radius
        }
    }

    /**
     * Sets the foreground color of the QR code, with options to tint anchor and border.
     *
     * @param color The color int.
     * @param tintAnchor True to tint anchor points, false otherwise.
     * @param tintBorder True to tint the border, false otherwise.
     * @return The current [QrEncoder] instance for chaining.
     */
    fun setForegroundColor(color: Int, tintAnchor: Boolean, tintBorder: Boolean) = apply {
        this.qrFGColor = color
        this.qrTintAnchor = tintAnchor
        this.qrTintBorder = tintBorder
    }

    /**
     * Generates a new bitmap with the current styling.
     * Returns `null` if the content cannot be encoded.
     * The caller owns the returned bitmap.
     */
    fun generate(): Bitmap? {
        var output: Bitmap? = null
        try {
            val matrix = encodedMatrix
            val border = if (qrFrame) borderWidth else 0
            val size = qrSize + border * 2
            output = createBitmap(size, size)
            val canvas = Canvas(output)

            if (qrFrame) {
                canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()),
                    borderRadius.toFloat(), borderRadius.toFloat(), paint)
            }

            canvas.withTranslation(border.toFloat(), border.toFloat()) {
                canvas.clipRect(0, 0, qrSize, qrSize)
                canvas.drawColor(qrBGColor)
                drawQrImage(canvas, matrix)
                drawAnchor(canvas, matrix)
                if (qrIcon != null) drawIcon(canvas)
            }

            if (qrFrame) {
                val framePaint = paint.apply {
                    color = if (qrTintBorder) qrFGColor else "#d0d0d0".toColorInt()
                    strokeWidth = 2f
                    style = Paint.Style.STROKE
                }
                canvas.drawRoundRect(RectF(1f, 1f, (size - 1).toFloat(), (size - 1).toFloat()),
                    borderRadius.toFloat(), borderRadius.toFloat(), framePaint)
            }

            return output.also { output = null }
        } catch (e: WriterException) {
            Log.e("QREncoder", "Exception in encoding QR code", e)
            return null
        } finally {
            output?.recycle()
        }
    }

    private fun drawQrImage(canvas: Canvas, byteMatrix: ByteMatrix) {
        val paint = paint
        paint.color = qrFGColor
        val width = (qrSize * 1.0f) / byteMatrix.width
        val radius = 0.382f * width
        val offset = width / 2.0f
        for (i in 0 until byteMatrix.height) {
            for (i2 in 0 until byteMatrix.width) {
                if (byteMatrix[i2, i].toInt() == 1) {
                    canvas.drawCircle((i2 * width) + offset, (i * width) + offset, radius, paint)
                }
            }
        }
    }

    private fun drawAnchor(canvas: Canvas, byteMatrix: ByteMatrix) {
        val anchor = getDrawable(R.drawable.oui_des_qr_code_anchor)!!.mutate()
        val anchorWidth = getAnchorWidth(byteMatrix) * (qrSize.toFloat() / byteMatrix.width)
        val far = qrSize - anchorWidth
        val background = paint

        canvas.drawRect(0f, 0f, anchorWidth, anchorWidth, background)
        canvas.drawRect(far, 0f, qrSize.toFloat(), anchorWidth, background)
        canvas.drawRect(0f, far, anchorWidth, qrSize.toFloat(), background)

        if (qrTintAnchor) anchor.colorFilter = PorterDuffColorFilter(qrFGColor, PorterDuff.Mode.SRC_IN)

        val size = anchorWidth.roundToInt().coerceAtLeast(1)
        anchor.setBounds(0, 0, size, size)

        fun drawAt(x: Float, y: Float) {
            canvas.withTranslation(x, y) { anchor.draw(canvas) }
        }

        drawAt(0f, 0f)
        drawAt(far, 0f)
        drawAt(0f, far)
    }

    private fun getAnchorWidth(byteMatrix: ByteMatrix): Int {
        var i = 0
        while (i < byteMatrix.width && byteMatrix[i, 0].toInt() == 1) {
            i++
        }
        return i
    }

    private fun drawIcon(canvas: Canvas) {
        val height = qrIconSize
        val width = qrIconSize

        val iconTop = (qrSize / 2) - (height / 2)
        val iconLeft = (qrSize / 2) - (width / 2)
        val iconRadius = qrIconSize/2
        val iconPadding = (5f * dpToPx).toInt()

        val paint = paint
        val rectF = RectF(
            ((iconLeft - iconPadding).toFloat()),
            ((iconTop - iconPadding).toFloat()),
            ((width + iconLeft + iconPadding).toFloat()),
            ((height + iconTop + iconPadding).toFloat())
        )
        canvas.drawRoundRect(rectF, iconRadius.toFloat(), iconRadius.toFloat(), paint)
        qrIcon!!.setBounds(iconLeft, iconTop, iconLeft + width, iconTop + height)
        qrIcon!!.draw(canvas)
    }

    private val paint: Paint
        get() {
            val paint = Paint()
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
            paint.color = qrBGColor
            return paint
        }

    private fun getDrawable(@DrawableRes id: Int): Drawable? {
        return AppCompatResources.getDrawable(context, id)
    }
}
