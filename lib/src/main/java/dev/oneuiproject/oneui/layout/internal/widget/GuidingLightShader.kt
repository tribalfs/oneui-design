package dev.oneuiproject.oneui.layout.internal.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.annotation.RequiresApi
import androidx.annotation.RestrictTo
import dev.oneuiproject.oneui.design.R
import kotlin.math.max
import kotlin.math.min
import androidx.core.graphics.toColorInt

/**
 * The light and tint shaders that draw the glow behind an AI-styled search view.
 *
 * Ported from Samsung's SESL Visual Effect library.
 * Only the static round-rect configuration of search bar is kept: no light movement and no animation.
 */
@RequiresApi(33)
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class GuidingLightShader(context: Context) {

    private val lightShader = RuntimeShader(LIGHT_SHADER)
    private val tintShader = RuntimeShader(TINT_SHADER)
    private var dark = false
    private var haloScale = 1f

    init {
        val lightMap = lightMap(context)
        val lightMapWidth = lightMap.width.toFloat()
        val lightMapHeight = lightMap.height.toFloat()

        tintShader.apply {
            setInputBuffer("spotLightMapShader", lightMap.toShader())
            setFloatUniform("uLightMapSize", lightMapWidth, lightMapHeight)
            setFloatUniform("uSize", TINT_SIZE, TINT_SIZE)
            setFloatUniform("uBaseColor", BASE_COLOR, BASE_COLOR, BASE_COLOR, BASE_COLOR)
            setIntUniform("uSpotCount", SPOT_COLORS.size)
            setFloatUniform("uSpotEnabled", floatArrayOf(1f, 1f, 1f, 1f, 0f))
            setFloatUniform("uSpotColors", SPOT_COLORS.toRgbaArray())
            setFloatUniform("uSpotPositions", floatArrayOf(0.08f, 0.6f, 0.49f, 0.01f, 1.26f, 1.2f, 1.29f, -0.02f, 0f, 0f))
            setFloatUniform("uSpotScales", floatArrayOf(2.71f, 1.75f, 1.86f, 2.3f, 0f))
        }

        lightShader.apply {
            setInputBuffer("lightMapShader", lightMap.toShader())
            setInputBuffer("lightMapGlowShader", lightMap.toShader())
            setFloatUniform("uLightMapSize", lightMapWidth, lightMapHeight)
            setFloatUniform("uLightMapGlowSize", lightMapWidth, lightMapHeight)
            setFloatUniform("uViewCenter", 0.5f, 0.5f)
            setIntUniform("uRoundRectShape", 1)
            setFloatUniform("uLightPos", 0.5f, 0.5f)
            setFloatUniform("uLightRadius", 3f)
            setFloatUniform("uLightColor", 1f, 1f, 1f, 1f)
            setFloatUniform("uGlowIntensity", 0.2f)
            setFloatUniform("uGlowRadius", 2f)
            setFloatUniform("uReflRadius", 2f)
            setFloatUniform("uReflLightIntensity", 0.85f)
            setFloatUniform("uReflAlbedo", 0.15f)
            setFloatUniform("uSaturation", 1.16f)
            setFloatUniform("uStretch", 1f)
            setFloatUniform("uStretchDirLit", 0f)
            setFloatUniform("uBoundarySmoothWidth", 0.008f)
            setFloatUniform("uDitherVariation", 0f)
            setFloatUniform("uTintShaderSize", TINT_SIZE, TINT_SIZE)
            setInputShader("tintShader", tintShader)
        }
        setDarkTheme(false)
        setActive(false)
    }

    /** Uses the effect's dark theme configuration when [dark] is true. */
    fun setDarkTheme(dark: Boolean) {
        this.dark = dark
        updateOutlineThickness()
        lightShader.setFloatUniform("uGlowSharpness", if (dark) 30f else 20f)
        lightShader.setFloatUniform("uGlobalLuminance", if (dark) 1.15f else 1.1f)
        lightShader.setFloatUniform("uOuterSaturation", if (dark) 0.5f else 0.9f)
    }

    /** Narrows the light around the plate by [scale] (at most 1), for plates smaller than the search bar's. */
    fun setHaloScale(scale: Float) {
        haloScale = scale
        updateOutlineThickness()
    }

    // How far the light reaches around the plate, in pixels.
    private fun updateOutlineThickness() {
        lightShader.setFloatUniform("uOutlineThickness", (if (dark) 20f else 50f) * haloScale)
    }

    /** Brightens the light while the search query is not empty. */
    fun setActive(active: Boolean) {
        lightShader.setFloatUniform("uLightIntensity", if (active) 0.4f else 0.2f)
    }

    /** Sets the size, in pixels, of the lit round rect and its corner radius. */
    fun setSize(width: Float, height: Float, cornerRadius: Float) {
        lightShader.setFloatUniform("uSize", width, height)
        lightShader.setFloatUniform(
            "uCornerRadius",
            cornerRadius.coerceIn(2f, max(2f, min(width, height) / 2f))
        )
    }

    /** Creates a [RenderEffect] that lights its content. It snapshots the current uniforms. */
    fun createRenderEffect(): RenderEffect =
        RenderEffect.createRuntimeShaderEffect(lightShader, "inputShader")

    private companion object {
        const val TINT_SIZE = 200f

        // Premultiplied #60FFFFFF
        const val BASE_COLOR = 0x60 / 255f

        // "Button" color state, in render order
        val SPOT_COLORS = intArrayOf(
            "#C2B2FF".toColorInt(),
            "#8BBDFF".toColorInt(),
            "#F0F488".toColorInt(),
            "#8BE6CA".toColorInt()
        )

        @Volatile
        private var cachedLightMap: Bitmap? = null

        fun lightMap(context: Context): Bitmap = cachedLightMap
            ?: BitmapFactory.decodeResource(context.resources, R.drawable.oui_des_guiding_light_lightmap)
                .also { cachedLightMap = it }

        fun Bitmap.toShader() = BitmapShader(this, Shader.TileMode.DECAL, Shader.TileMode.DECAL)

        /** Straight (not premultiplied) RGBA floats for 5 spots; unused slots stay zero. */
        fun IntArray.toRgbaArray() = FloatArray(5 * 4).also { rgba ->
            forEachIndexed { i, color ->
                rgba[i * 4] = Color.red(color) / 255f
                rgba[i * 4 + 1] = Color.green(color) / 255f
                rgba[i * 4 + 2] = Color.blue(color) / 255f
                rgba[i * 4 + 3] = Color.alpha(color) / 255f
            }
        }
    }
}

private val LIGHT_SHADER = """

uniform shader tintShader;
uniform half2 uTintShaderSize;
// TODO possible for any transforming with mat3 for trs, but currently just for flipping since there's no requirements at least now.
uniform half2 uTintFlipDirection; 

half useTint() {
    return step(0.01, abs(uTintShaderSize.x * uTintShaderSize.y)); 
}
    
half4 texTint(half2 uv) {
    uv = mix(uv, half2(1 - uv.x, uv.y), step(0.5, uTintFlipDirection.x));
    return tintShader.eval(uv * uTintShaderSize);
}

// get tint color aligned center
half3 getTintColor(half2 uv, half2 resolution) {
    half2 guv = uv;
    half asp = resolution.x / resolution.y;
    if (asp > 1) {
        guv.y /= asp;
        guv.y += 0.5 * (1 - 1 / asp);
    } else {
        guv.x *= asp;
        guv.x += 0.5 * (1 - asp);
    }
    return clamp(texTint(guv).rgb, half3(0), half3(1));
}

// get tint color aligned center
half4 getTintColorAlpha(half2 uv, half2 resolution) {
    half2 guv = uv;
    half asp = resolution.x / resolution.y;
    if (asp > 1) {
        guv.y /= asp;
        guv.y += 0.5 * (1 - 1 / asp);
    } else {
        guv.x *= asp;
        guv.x += 0.5 * (1 - asp);
    }
    half4 tint = texTint(guv);
    return clamp(tint, half4(0), half4(1));
}
        
uniform shader inputShader;
uniform shader lightMapShader;
uniform shader lightMapGlowShader;

uniform float2 uSize;
uniform float uProgress;

uniform float2 uLightMapSize;
uniform float2 uLightMapGlowSize;

uniform float uDitherVariation;

// for view shape
uniform float2 uViewCenter; // normalized value
uniform float uViewAlpha;
uniform int uRoundRectShape;
uniform float uCornerRadius;
uniform float uOutlineThickness;
uniform float2 uRoundRectDirection;
uniform float uCircleRadius;
uniform float2 uBorderWidth; // inset

// directional light 
uniform float2 uLightPos;
uniform float uLightRadius;
uniform float4 uLightColor;
uniform float uLightIntensity;

// glow light
uniform float uGlowIntensity;
uniform float uGlowRadius;
uniform float uGlowSharpness;

// reflection light
uniform float uReflRadius;
uniform float uReflLightIntensity;
uniform float uReflAlbedo;

uniform float uGlobalLuminance;
uniform float uOuterSaturation;
uniform float uSaturation;

uniform float uStretch;
uniform float uStretchDirLit;

uniform float uBoundarySmoothWidth;

// get relative uv based on longer length among width and height of the view.
float2 relativeUv(float2 uv, float2 pos, float scale, float stretch) {
    float asp = uSize.x / uSize.y;
    asp = stretch >= 0.01 ? stretch : asp;

    if (asp > 1) {
    pos.y /= asp;
    uv.y /= asp;
    } else {
    pos.x *= asp;
    uv.x *= asp;
    }
    pos /= scale;
    uv /= scale;
    uv -= pos - float2(0.5);// translate
    return uv;
}

float4 texView(float2 uv) {
    float4 c = inputShader.eval(uv * uSize);
    c.rgb *= c.a;
    return c;
}

float rand(float2 uv) {
    return fract(sin(dot(uv, float2(12.9898, 78.233))) * 43758.5453);
}

float dither(float2 uv, float variation) {
    return 1 + variation * 2 * (rand(uv * 10.0) - 0.5);
}

float sdRoundRect(vec2 fragCoord, float2 center, float2 size, float radius) {
    return length(max(abs(fragCoord - center) - size + radius, 0.0)) - radius;
}

float lightmap(float2 uv, float2 pos, float scale, float intensity, float stretch) {
    uv = relativeUv(uv, pos, scale, stretch);
    return length(lightMapShader.eval(uv * uLightMapSize).rgb) / sqrt(3) * intensity;
}

float lightmapGlow(float2 uv, float2 pos, float scale, float intensity, float stretch) {
    uv = relativeUv(uv, pos, scale, stretch);
    return length(lightMapGlowShader.eval(uv * uLightMapGlowSize).rgb) / sqrt(3) * intensity;
}

float getRadius(float2 halfViewSize, bool useDirection, bool isCornerDirection) {
    if (uRoundRectShape == 0) { // circle
        return uCircleRadius;
    }
    
    if (!useDirection || isCornerDirection) {
        return min(min(halfViewSize.x, halfViewSize.y), uCornerRadius);
    }

    return 0.01;
}

float sdf(vec2 fragCoord, float2 halfViewSize) {
    // detect rounded direction
    vec2 signedQuadrant = fragCoord - uViewCenter * uSize;
    vec2 dv = uRoundRectDirection * signedQuadrant;
    bool useDirection = length(uRoundRectDirection) >= 0.1;
    bool isCornerDirection = dv.x + dv.y >= 1.;
    float radius = getRadius(halfViewSize, useDirection, isCornerDirection);

    float dist = sdRoundRect(fragCoord, uViewCenter * uSize, halfViewSize, radius);
    float attenuation = uOutlineThickness;

    return dist / attenuation;
}

float4 main(vec2 fragCoord) {
    vec2 uv = fragCoord / uSize;

    float4 view = texView(uv);
    float2 halfViewSize = 0.5 * uSize - uBorderWidth;
    float ratioByY = uSize.x / uSize.y;
    float minSizeLength = ratioByY >= 1. ? uSize.y : uSize.x;

    // use proper sdf by primitive type of the view.
    float dist = sdf(fragCoord, halfViewSize);

    // smooth transition factor for inner/outer boundary (0.0 = inner, 1.0 = outer)
    float outFactor = smoothstep(-uBoundarySmoothWidth, uBoundarySmoothWidth, dist);

    // compute light
    float lit = lightmap(uv, uLightPos, uLightRadius, uLightIntensity, uStretchDirLit);

    // compute glow
    // Note that RoundedRect using direction should have disabled the glow light because of limitation of the sdf.
    float useDirection = step(0.1, length(uRoundRectDirection));
    float glowLit = lightmapGlow(uv, uLightPos, uGlowRadius, uGlowIntensity, uStretch);
    float glow = (1 - useDirection) * smoothstep(glowLit, 0, abs(dist));
    glow = pow(glow, uGlowSharpness);

    // compute fakey light reflection by sdf
    float reflLit = lightmapGlow(uv, uLightPos, uReflRadius, uReflLightIntensity, uStretch);
    float distForOut = clamp(dist, 0.0, 0.99);
    float outerReflLit = reflLit * clamp(pow(1 - distForOut, 4.5) + 0.1 * (1 - distForOut), 0, 1);
    float innerReflLit = uReflAlbedo * reflLit;
    reflLit = mix(innerReflLit, outerReflLit, outFactor);
    float refl = smoothstep(uReflRadius, 0, dist);

    // build lights
    float luminance = max(glow * glowLit, refl * reflLit);
    // add directional light on the view (smoothly blended at boundary)
    luminance += mix(lit, 0.0, outFactor);
    float alpha = mix(luminance * uGlobalLuminance, view.a, view.a);
    const float epsilon = 0.0001;
    if (alpha < epsilon) {
    return float4(0, 0, 0, 0);
    }
    luminance = clamp(luminance, 0, 1);

    float4 litColor = float4(0.0);
    litColor.rgb += luminance * uLightColor.rgb;
    litColor.rgb *= dither(fract(uv * uProgress), uDitherVariation);
    litColor.rgb = clamp(litColor.rgb, float3(0), float3(1));

    // apply color tint
    float4 tintColor = getTintColorAlpha(uv, uSize);
    litColor.rgb = mix(litColor.rgb, litColor.rgb * tintColor.rgb, useTint()) * uSaturation;
    // smooth transition for outer saturation at boundary
    litColor.rgb = mix(litColor.rgb, litColor.rgb * uOuterSaturation, outFactor);
    luminance *= tintColor.a;
    litColor.a = luminance * uGlobalLuminance;

    float3 color = litColor.rgb * uGlobalLuminance + view.rgb * view.a * (1 - litColor.a);
    // use premult as default btw lighting and view
    return float4(color, alpha);
}
""".trimIndent()

private val TINT_SHADER = """

const int MaxSpots = 5;
    
uniform shader spotLightMapShader;
uniform half2 uLightMapSize;

uniform half2 uSize;
uniform half uTime;

uniform half4 uBaseColor;
uniform int uSpotCount;

uniform half uSpotEnabled[MaxSpots];
uniform half4 uSpotColors[MaxSpots];
uniform half2 uSpotPositions[MaxSpots];
uniform half uSpotScales[MaxSpots];

const half QPI = 3.141592 * 0.25;

half4 spotData(half2 uv, half4 color, half2 pos, half scale) {
    half asp = uSize.x / uSize.y;
    
    pos.x *= asp;
    pos /= scale;
    pos -= half2(0.5, 0.5);
    uv.x *= asp;
    uv /= scale; // scale by radius
    uv -= pos; // translate
    half4 spot = spotLightMapShader.eval(uv * uLightMapSize);
    half alpha = color.a * length(spot.rgb) / sqrt(3); // TODO use actual alpha channel in future.
    return half4(color.a * spot.rgb * color.rgb, alpha);
}

half4 main(vec2 fragCoord) {
    vec2 uv = fragCoord / uSize;
    half4 spots = uBaseColor;
    for (int i = 0; i < MaxSpots; i++) { // AGSL not support conditional loop with uniform at least now
        if (uSpotCount == i) {
            break;
        }
        if (uSpotEnabled[i] > 0) {
            half4 s = spotData(uv, uSpotColors[i], uSpotPositions[i], uSpotScales[i]);
            spots.rgb = s.rgb + spots.rgb * (1 - s.a); // using premult
            spots.a += s.a * (1 - spots.a);
        }
    }
    return spots;
}
        
""".trimIndent()
