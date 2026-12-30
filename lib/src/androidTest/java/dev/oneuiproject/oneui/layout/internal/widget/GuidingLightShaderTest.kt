package dev.oneuiproject.oneui.layout.internal.widget

import android.annotation.SuppressLint
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** AGSL compile errors and unknown uniform or child names only surface at runtime. */
@RunWith(AndroidJUnit4::class)
class GuidingLightShaderTest {

    @SuppressLint("NewApi")
    @Test fun shadersCompileAndAcceptTheirUniforms() {
        assumeTrue(Build.VERSION.SDK_INT >= 33)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val shader = GuidingLightShader(context)
        for (dark in listOf(false, true)) {
            shader.setDarkTheme(dark)
            shader.setActive(dark)
            shader.setSize(1020f, 156f, 78f)
            assertNotNull(shader.createRenderEffect())
        }
    }
}
