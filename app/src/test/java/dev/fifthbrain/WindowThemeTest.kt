package dev.fifthbrain

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.DarkColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Before the first Compose frame the window shows the manifest theme. It must paint the dark bg
 * token, and on API 31+ the system splash must use it too, so cold start never flashes light (audit
 * A-04).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestStudyApp::class)
class WindowThemeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun manifestTheme() =
        context.packageManager.getApplicationInfo(context.packageName, 0).theme

    private fun color(attr: Int): Int {
        val theme = context.resources.newTheme().apply { applyStyle(manifestTheme(), true) }
        val value = TypedValue()
        check(theme.resolveAttribute(attr, value, true)) { "unresolved attribute $attr" }
        return value.data
    }

    @Test
    fun manifestThemeIsDarkWithTheBgTokenAsWindowAndSplashBackground() {
        assertEquals(R.style.Theme_FifthBrain, manifestTheme())
        val bg = DarkColors.bg.toArgb()
        assertEquals(bg, color(android.R.attr.windowBackground))
        assertEquals(bg, color(android.R.attr.colorBackground))
        assertEquals(bg, color(android.R.attr.windowSplashScreenBackground))
        val light = TypedValue()
        val theme = context.resources.newTheme().apply { applyStyle(manifestTheme(), true) }
        theme.resolveAttribute(android.R.attr.isLightTheme, light, true)
        assertEquals(0, light.data)
    }

    @Test
    fun activityWindowPaintsTheBgTokenBeforeContent() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        val background = activity.window.decorView.background
        assertFalse(background == null)
        assertEquals(DarkColors.bg.toArgb(), (background as ColorDrawable).color)
    }
}
