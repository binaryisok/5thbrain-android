package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
import dev.fifthbrain.theme.DarkColors
import dev.fifthbrain.theme.LightColors
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The device screenshot journey flips [Appearance] to capture every screen in both schemes. The
 * flip must repaint the open screen and the system bar icons without losing what is on it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppearanceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After
    fun restore() {
        Appearance.dark = true
    }

    /** A pixel near the top left of the drawn content, which is the page background. */
    private fun background(): Color =
        ui.runOnIdle {
            val view = ui.activity.findViewById<View>(android.R.id.content)
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            Color(bitmap.getPixel(2, 2))
        }

    private fun lightStatusBar(): Boolean {
        val window = ui.activity.window
        return WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars
    }

    @Test
    fun flippingTheSchemeRepaintsInPlaceAndKeepsTheOpenScreen() {
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Today’s plan").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithContentDescription("Account").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Email").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Email").performTextInput("a@example.invalid")
        assertEquals(DarkColors.bg, background())
        assertEquals(false, lightStatusBar())

        Appearance.dark = false
        ui.waitForIdle()
        assertEquals(LightColors.bg, background())
        assertEquals(true, lightStatusBar())
        ui.onNode(hasText("Email") and hasSetTextAction()).assertTextContains("a@example.invalid")

        Appearance.dark = true
        ui.waitForIdle()
        assertEquals(DarkColors.bg, background())
        assertEquals(false, lightStatusBar())
        ui.onNode(hasText("Email") and hasSetTextAction()).assertTextContains("a@example.invalid")
    }
}
