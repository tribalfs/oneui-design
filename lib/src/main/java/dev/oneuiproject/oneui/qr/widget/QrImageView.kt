package dev.oneuiproject.oneui.qr.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.widget.ImageView
import android.widget.RemoteViews.RemoteView
import androidx.annotation.ColorInt
import androidx.annotation.IntRange
import androidx.annotation.Px
import androidx.core.content.withStyledAttributes
import androidx.core.graphics.toColorInt
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.dpToPxFactor
import dev.oneuiproject.oneui.qr.utils.QrEncoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable

/**
 * An [ImageView] subclass that displays a QR code.
 *
 * Generating and displaying QR codes does not require the optional ML Kit or CameraX scanning dependencies.
 *
 * This view renders a QR code based on the provided content and allows for
 * customization of its appearance.
 * - `qrContent`: The content to be encoded in the QR code.
 * - `qrBackgroundColor`: The background color of the QR code.
 * - `qrForegroundColor`: The foreground color of the QR code.
 * - `qrIcon`: An icon to be displayed at the center of the QR code.
 * - `qrRoundedFrame`: Whether the QR code should have a rounded frame.
 * - `qrSize`: The size of the QR code in pixels.
 * - `qrTintAnchor`: Whether the anchor points of the QR code should be tinted with the foreground color.
 * - `qrTintFrame`: Whether the frame of the QR code should be tinted with the foreground color.
 * - `qrBorderWidth`: The width of the QR code's border in pixels.
 * - `qrBorderRadius`: The corner radius of the QR code's border in pixels.
 *
 * **Important:** To apply changes made to these properties programmatically after the
 * view has been initially displayed, you must call [invalidate] to show the changes.
 * If `qrSize` is changed, calling [requestLayout] before [invalidate] may also be necessary
 * to ensure the view's dimensions are correctly updated
 *
 * Generation runs on a worker by default. Set [isAsyncGenerationEnabled] to false (or XML
 * `app:qrAsyncGeneration="false"`) for synchronous rendering. In asynchronous mode the
 * previous image remains visible until the latest request completes; detached views cancel pending
 * publication and retry on attachment. Call setters and [invalidate] on the main thread.
 * Styling changes reuse
 * the encoded matrix for the current content; changing the content replaces that cache. Ordinary
 * invalidation without pending changes reuses the displayed bitmap.
 * # Example usage:
 * **1. XML Layout:**
 * ```xml
 * <dev.oneuiproject.oneui.qr.widget.QrImageView
 *    android:id="@+id/qr_image_1"
 *    android:layout_width="wrap_content"
 *    android:layout_height="wrap_content"
 *    app:qrIcon="@mipmap/ic_launcher"
 *    app:qrContent="https://github.com/tribalfs/sesl-androidx"/>
 * ```
 * **2. Programmatically:**
 * ```kotlin
 * // In your Activity or Fragment
 * // Instantiate a QrImageView
 * val qrImageView = QrImageView(context).apply {
 *      layoutParams = ViewGroup.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
 *      // Set mandatory content equivalent to app:qrContent
 *      setContent("Hello, OneUI!")
 *      // Customize size equivalent to app:qrSize
 *      setSize(300)
 *      // Equivalent to app:qrForegroundColor
 *      setForegroundColor(Color.parseColor("#3DDC84"))
 *      // Equivalent to app:qrBackgroundColor
 *      setBackgroundColor(Color.WHITE)
 *      // Equivalent to app:qrIcon
 *      setIcon(ContextCompat.getDrawable(context, R.drawable.my_icon))
 *      // Equivalent to app:qrRoundedFrame
 *      setRoundedFrame(true)
 *      // Equivalent to app:qrTintAnchor
 *      tintAnchor(false)
 *  }
 *
 *  // Add to your layout
 *  yourLinearLayout.addView(qrImageView)
 *
 *  // To update content later:
 *  qrImageView.setContent("New QR Data")
 *  qrImageView.invalidate()
 *  ```
 * @param context The Context the view is running in, through which it can access the
 * current theme, resources, etc.
 * @param attrs (Optional) The attributes of the XML tag that is inflating the view.
 * @param defStyleAttr (Optional) An attribute in the current theme that contains a
 * reference to a style resource that supplies default values for the view.
 * @param defStyleRes (Optional) A resource identifier of a style resource that
 * supplies default values for the view, used only if defStyleAttr is not provided
 * or cannot be found in the theme.
 */
@RemoteView
open class QrImageView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
    defStyleAttr: Int = 0, defStyleRes: Int = 0
) : ImageView(context, attrs, defStyleAttr, defStyleRes) {

    private var content: String? = null

    @ColorInt
    private var bgColor: Int = -1

    @ColorInt
    private var fgColor: Int = -1
    private var icon: Drawable? = null
    private var roundedFrame: Boolean = true
    private var size: Int = -1
    private var tintAnchor = false
    private var tintFrame = false
    private var regenerate = false
    private var cachedEncoder: QrEncoder? = null
    private var encodedContent: String? = null
    // Each cache has a single owner: serialized workers or the main thread.
    private var cachedSyncEncoder: QrEncoder? = null
    private var syncEncodedContent: String? = null
    private val renderMutex = Mutex()
    private var renderJob: Job? = null
    private var renderGeneration = 0L
    private var pendingRender = false
    private val renderScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }

    /** Background generation is enabled by default; changes take effect on the next [invalidate]. */
    var isAsyncGenerationEnabled: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            if (pendingRender) cancelRender()
            pendingRender = false
            regenerate = true
        }

    /** True when the displayed QR image matches the applied properties and no render is pending. */
    val isQrImageReady: Boolean get() = !regenerate && !pendingRender && drawable != null

    /** Main-thread notification when rendering starts, completes, fails, or is canceled. */
    var onQrImageReadyChanged: ((Boolean) -> Unit)? = null

    private fun cancelRender() {
        renderGeneration++
        renderJob?.cancel()
        renderJob = null
    }

    private data class RenderRequest(
        val content: String, val size: Int,
        val icon: Drawable?, val roundedFrame: Boolean,
        val background: Int, val foreground: Int,
        val tintAnchor: Boolean, val tintFrame: Boolean,
        val borderWidth: Int, val borderRadius: Int
    )

    private val dpToPx = context.dpToPxFactor

    private var borderWidth = (12 * dpToPx).toInt()
    private var borderRadius = (32 * dpToPx).toInt()

    init {
        attrs?.let {
            context.withStyledAttributes(
                attrs,
                R.styleable.QrImageView,
                defStyleAttr,
                defStyleRes
            ) {
                content = getString(R.styleable.QrImageView_qrContent)
                bgColor =
                    getColor(R.styleable.QrImageView_qrBackgroundColor, "#fcfcfc".toColorInt())
                fgColor = getColor(R.styleable.QrImageView_qrForegroundColor, Color.BLACK)
                icon = getDrawable(R.styleable.QrImageView_qrIcon)
                roundedFrame = getBoolean(R.styleable.QrImageView_qrRoundedFrame, true)
                size = getDimensionPixelSize(R.styleable.QrImageView_qrSize, -1)
                tintAnchor = getBoolean(R.styleable.QrImageView_qrTintAnchor, false)
                tintFrame = getBoolean(R.styleable.QrImageView_qrTintFrame, false)
                borderWidth = getDimensionPixelSize(R.styleable.QrImageView_qrBorderWidth, borderWidth)
                borderRadius = getDimensionPixelSize(R.styleable.QrImageView_qrBorderRadius, borderRadius)
                isAsyncGenerationEnabled = getBoolean(R.styleable.QrImageView_qrAsyncGeneration, true)
                updateImage()
            }
        }
    }

    private fun updateImage() {
        if (pendingRender) cancelRender()
        pendingRender = false
        val currentContent = content ?: run {
            regenerate = false
            setImageDrawable(null)
            onQrImageReadyChanged?.invoke(false)
            return
        }
        // Drawables can be shared with other views. Snapshot a small icon on main, restoring bounds,
        // so the worker never changes the bounds/state of a caller-owned drawable.
        val iconBitmap = if (isAsyncGenerationEnabled) icon?.let { drawable ->
            val side = (48 * dpToPx).toInt().coerceAtLeast(1)
            val bitmap = createBitmap(side, side)
            val originalBounds = android.graphics.Rect(drawable.bounds)
            try {
                drawable.setBounds(0, 0, side, side)
                drawable.draw(Canvas(bitmap))
            } catch (error: Exception) {
                bitmap.recycle()
                throw error
            } finally {
                drawable.bounds = originalBounds
            }
            bitmap
        } else null

        val request = RenderRequest(
            currentContent,
            if (size == -1) (200 * dpToPx).toInt() else size,
            iconBitmap?.toDrawable(resources) ?: icon,
            roundedFrame,
            bgColor,
            fgColor,
            tintAnchor,
            tintFrame,
            borderWidth,
            borderRadius
        )

        regenerate = false

        if (isAsyncGenerationEnabled && !isInEditMode) {
            pendingRender = true
            val token = renderGeneration
            renderJob = renderScope.launch(start = CoroutineStart.UNDISPATCHED) {
                var bitmap: Bitmap? = null
                var published = false
                try {
                    withContext(Dispatchers.Default) {
                        // Waiting for another render is cancellable, so obsolete requests never
                        // block worker threads or begin encoding after acquiring the mutex.
                        renderMutex.withLock {
                            ensureActive()
                            bitmap = render(request, asynchronous = true)
                        }
                    }

                    ensureActive()
                    if (token == renderGeneration) {
                        pendingRender = false
                        published = true
                        setImageBitmap(bitmap)
                        onQrImageReadyChanged?.invoke(isQrImageReady)
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e

                    ensureActive()
                    if (token == renderGeneration) {
                        pendingRender = false
                        setImageDrawable(null)
                        onQrImageReadyChanged?.invoke(false)
                    }
                } finally {
                    if (!published) bitmap?.recycle()
                    iconBitmap?.recycle()
                }
            }
            onQrImageReadyChanged?.invoke(false)
        } else {
            try {
                setImageBitmap(render(request, asynchronous = false))
                onQrImageReadyChanged?.invoke(isQrImageReady)
            } finally { iconBitmap?.recycle() }
        }
    }

    private fun render(request: RenderRequest, asynchronous: Boolean): Bitmap? {
        val encoder = if (asynchronous) {
            cachedEncoder?.takeIf { encodedContent == request.content }
                ?: QrEncoder(context, request.content)
                    .also { cachedEncoder = it; encodedContent = request.content }
        } else {
            cachedSyncEncoder?.takeIf { syncEncodedContent == request.content }
                ?: QrEncoder(context, request.content)
                    .also { cachedSyncEncoder = it; syncEncodedContent = request.content }
        }

        try {
            return encoder
                .setSize(request.size)
                .setIcon(request.icon)
                .roundedFrame(request.roundedFrame)
                .setBackgroundColor(request.background)
                .setForegroundColor(request.foreground, request.tintAnchor, request.tintFrame)
                .setBorderWidth(request.borderWidth)
                .setBorderRadius(request.borderRadius)
                .generate()
        } finally {
            encoder.setIcon(null)
        }
    }

    override fun onDetachedFromWindow() {
        if (pendingRender) {
            regenerate = true
            cancelRender()
        }
        pendingRender = false
        onQrImageReadyChanged?.invoke(isQrImageReady)
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (regenerate) updateImage()
    }

    /**
     * Sets the new content to be encoded in the QR code.
     *
     * Call [invalidate] to apply the changes.
     *
     * @param content The new content to encode in the QR code. Can be null.
     */
    fun setContent(content: String?) {
        if (this.content != content) {
            this.content = content
            regenerate = true
        }
    }

    /**
     * Sets a new icon to be displayed at the center of the QR code.
     *
     * Call [invalidate] to apply the changes.
     *
     * @param icon The new [Drawable] icon to display. Can be null.
     */
    fun setIcon(icon: Drawable?) {
        if (this.icon != icon) {
            this.icon = icon
            regenerate = true
        }
    }

    /**
     * Updates the size of the QR code.
     *
     * Sets a new size for the QR code.
     *
     * Call [invalidate] to apply the changes.
     *
     * @param size The new size in pixels. Must be non-negative.
     */
    fun setSize(@Px @IntRange(from = 0) size: Int) {
        if (this.size != size) {
            this.size = size
            regenerate = true
        }
    }

    /**
     * Sets whether the QR code should have a rounded frame.
     *
     * Call [invalidate] to apply the changes.
     *
     * @param roundedFrame True to enable a rounded frame, false otherwise.
     */
    fun setRoundedFrame(roundedFrame: Boolean) {
        if (this.roundedFrame != roundedFrame) {
            this.roundedFrame = roundedFrame
            regenerate = true
        }
    }

    /**
     * Sets a new foreground color for the QR code.
     * This color will also be applied to the anchor points and frame if tinting is enabled.
     *
     * Call [invalidate] to apply the changes.
     *
     * @param fgColor The new foreground color as an integer color value.
     */
    fun setForegroundColor(@ColorInt fgColor: Int) {
        if (this.fgColor != fgColor) {
            this.fgColor = fgColor
            regenerate = true
        }
    }

    /**
     * Sets whether the anchor points of the QR code should be tinted with the foreground color.
     *
     * Call [invalidate] to apply the changes.
     *
     * @param tint True to enable tinting of the anchor points, false otherwise.
     */
    fun tintAnchor(tint: Boolean) {
        if (this.tintAnchor != tint) {
            this.tintAnchor = tint
            regenerate = true
        }
    }


    /**
     * Sets whether the frame of the QR code should be tinted with the foreground color.
     *
     * Call [invalidate] to apply the changes.
     *
     * @param tint True to enable tinting of the frame, false otherwise.
     */
    fun tintFrame(tint: Boolean) {
        if (this.tintFrame != tint) {
            this.tintFrame = tint
            regenerate = true
        }
    }

    /**
     * Sets a new background color for the QR code.
     *
     * Call [invalidate] to apply the changes.
     *
     * @param bgColor The new background color as an integer color value.
     */
    override fun setBackgroundColor(@ColorInt bgColor: Int) {
        if (this.bgColor != bgColor) {
            this.bgColor = bgColor
            regenerate = true
        }
    }

    /**
     * Sets the width of the border around the QR code.
     *
     * Call [invalidate] to apply the changes.
     *
     * @param width The new border width in pixels. Negative values are treated as zero.
     */
    fun setBorderWidth(@Px width: Int) = apply {
        val newWidth = width.coerceAtLeast(0)
        if (borderWidth != newWidth) {
            borderWidth = newWidth
            regenerate = true
        }
    }

    /**
     * Sets the corner radius for the QR code's border.
     *
     * Call [invalidate] to apply the changes.
     *
     * @param radius The new radius in pixels. Negative values are treated as zero.
     */
    fun setBorderRadius(@Px radius: Int) = apply {
        val newRadius = radius.coerceAtLeast(0)
        if (borderRadius != newRadius) {
            borderRadius = newRadius
            regenerate = true
        }
    }

    /**
     * Invalidates the view. This is required to be invoked when any properties of the QR code have been changed
     * (e.g., content, icon, size, colors) to reflect the changes visually.
     */
    override fun invalidate() {
        if (regenerate) {
            updateImage()
        } else {
            super.invalidate()
        }
    }
}
