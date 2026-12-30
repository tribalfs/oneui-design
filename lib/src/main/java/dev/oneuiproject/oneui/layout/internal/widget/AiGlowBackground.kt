package dev.oneuiproject.oneui.layout.internal.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.annotation.RestrictTo
import androidx.core.graphics.toColorInt
import androidx.reflect.DeviceInfo
import dev.oneuiproject.oneui.design.R
import kotlin.math.max
import kotlin.math.min

/**
 * Draws the pastel light glow behind the search plate of an AI-styled search view
 * intended for semantic search.
 *
 * On One UI devices running API 33 or later, this uses the ported [GuidingLightShader],
 * like One UI apps. Elsewhere, it draws a look-alike made of a gradient fill and a soft halo.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class AiGlowBackground(private val context: Context) {

    private val bounds = Rect()
    private val boundsF = RectF()
    private val cornerRadius = context.resources.getDimension(R.dimen.oui_des_home_search_corner_radius)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var active = false
    private var dark = false
    // The halo was tuned for the search plate, whose height is twice its corner radius. Smaller plates get a
    // halo as much smaller, so a chip doesn't wear the search bar's.
    private var haloScale = 1f

    private var useShader = Build.VERSION.SDK_INT >= 33 && DeviceInfo.isOneUI()
    // A LitRenderer on API 33+, untyped so that this class still loads on older APIs.
    private var litRenderer: Any? = null
    private var litRendererDirty = true

    init {
        updateTheme()
    }

    /** Sets the bounds of the search plate, in the coordinates of the canvas drawn on. */
    fun setBounds(left: Int, top: Int, right: Int, bottom: Int) {
        if (bounds.left == left && bounds.top == top && bounds.right == right && bounds.bottom == bottom) return
        bounds.set(left, top, right, bottom)
        boundsF.set(bounds)
        val scale = if (bounds.isEmpty) 1f else min(1f, min(bounds.width(), bounds.height()) / (2 * cornerRadius))
        if (scale != haloScale) {
            haloScale = scale
            updateHalo()
        }
        updateLookAlike()
        litRendererDirty = true
    }

    /** Brightens the glow while the search query is not empty. */
    fun setActive(active: Boolean) {
        if (this.active == active) return
        this.active = active
        updateLookAlike()
        litRendererDirty = true
    }

    fun onConfigurationChanged() {
        updateTheme()
        litRendererDirty = true
    }

    fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        if (useShader && canvas.isHardwareAccelerated && Build.VERSION.SDK_INT >= 33 && drawLit(canvas)) return
        drawLookAlike(canvas)
    }

    @RequiresApi(33)
    private fun drawLit(canvas: Canvas): Boolean {
        val renderer = litRenderer as LitRenderer? ?: try {
            LitRenderer().also { litRenderer = it }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Guiding light shader unavailable; drawing the look-alike instead.", e)
            useShader = false
            return false
        }
        // The renderer discards the recording when the window's hardware resources are
        // released, e.g. once the activity stops.
        if (litRendererDirty || !renderer.node.hasDisplayList()) {
            renderer.update()
            litRendererDirty = false
        }
        canvas.drawRenderNode(renderer.node)
        return true
    }

    @RequiresApi(33)
    private inner class LitRenderer {
        val shader = GuidingLightShader(context)
        val node = RenderNode(TAG).apply {
            // Like the effect view in One UI apps, whose parent does not clip children:
            // the glow may light a few pixels around the plate.
            clipToBounds = false
        }

        fun update() {
            val width = bounds.width()
            val height = bounds.height()
            node.setPosition(bounds)
            node.beginRecording(width, height).drawRoundRect(
                0f, 0f, width.toFloat(), height.toFloat(), cornerRadius, cornerRadius, fillPaint
            )
            node.endRecording()
            shader.setDarkTheme(dark)
            shader.setHaloScale(haloScale)
            shader.setActive(active)
            shader.setSize(width.toFloat(), height.toFloat(), cornerRadius)
            node.setRenderEffect(shader.createRenderEffect())
        }
    }

    private fun drawLookAlike(canvas: Canvas) {
        if (Build.VERSION.SDK_INT >= 28) {
            canvas.drawRoundRect(boundsF, cornerRadius, cornerRadius, haloPaint)
        }
        canvas.drawRoundRect(boundsF, cornerRadius, cornerRadius, glowPaint)
    }

    private fun updateTheme() {
        dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        fillPaint.color = context.getColor(R.color.oui_des_search_ai_bg_color)
        haloPaint.color = if (dark) HALO_DARK else HALO_LIGHT
        updateHalo()
        updateLookAlike()
    }

    private fun updateHalo() {
        val radius = (if (dark) HALO_RADIUS_DARK_DP else HALO_RADIUS_LIGHT_DP) *
                context.resources.displayMetrics.density * haloScale
        // A blur radius of 0 throws.
        haloPaint.maskFilter = BlurMaskFilter(max(radius, MIN_HALO_RADIUS_PX), BlurMaskFilter.Blur.OUTER)
    }

    private fun updateLookAlike() {
        if (bounds.isEmpty) return
        val colors = when {
            dark && active -> DARK_ACTIVE
            dark -> DARK_IDLE
            active -> LIGHT_ACTIVE
            else -> LIGHT_IDLE
        }
        glowPaint.shader = LinearGradient(
            boundsF.left, 0f, boundsF.right, 0f, colors, null, Shader.TileMode.CLAMP
        )
    }

    private companion object {
        const val TAG = "SearchAiBackground"

        // Left, center and right colors of the guiding light shader's output over the plate.
        val LIGHT_IDLE = colors("#F1F0FF", "#E5F2FF", "#EBFEFC")
        val LIGHT_ACTIVE = colors("#E9E8FF", "#D7ECFF", "#DFFFFA")
        val DARK_IDLE = colors("#61617A", "#626F86", "#566A66")
        val DARK_ACTIVE = colors("#8180AB", "#8096BA", "#6E9089")

        // Outer halo of the guiding light shader.
        val HALO_LIGHT = "#8F9BC8FA".toColorInt()
        val HALO_DARK = "#73566F8B".toColorInt()
        const val HALO_RADIUS_LIGHT_DP = 7f
        const val HALO_RADIUS_DARK_DP = 2f
        const val MIN_HALO_RADIUS_PX = 0.5f

        fun colors(vararg colors: String) = IntArray(colors.size) { colors[it].toColorInt() }
    }
}
