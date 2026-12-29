package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.fifthbrain.theme.DarkColors
import dev.fifthbrain.theme.LightColors
import dev.fifthbrain.theme.StudyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * StudyCard is the design-system Card (audit A-16): surface, a 1 dp border and the 10 dp md radius,
 * in both schemes, for the static and the tappable card.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudyCardTest {
    @get:Rule val ui = createComposeRule()
    private lateinit var view: View
    private var card = Rect.Zero

    private fun render(dark: Boolean, content: @Composable () -> Unit) {
        ui.setContent {
            view = LocalView.current
            StudyTheme(dark) {
                // The theme surface passes its full-size constraints on, so wrap the card in a Box
                // that does not, and measure the card at its own height.
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier.padding(20.dp).width(300.dp).onGloballyPositioned {
                            card = it.boundsInRoot()
                        }
                    ) {
                        content()
                    }
                }
            }
        }
    }

    private fun bitmap(): Bitmap =
        ui.runOnIdle {
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }

    private fun assertLevelOne(bg: Color, surface: Color, border: Color) {
        val pixels = bitmap()
        val left = card.left.toInt()
        val top = card.top.toInt()
        val y = card.center.y.toInt()
        assertEquals("gutter", bg.toArgb(), pixels.getPixel(left - 1, y))
        assertEquals("left border", border.toArgb(), pixels.getPixel(left, y))
        assertEquals("fill", surface.toArgb(), pixels.getPixel(left + 8, y))
        assertEquals("top border", border.toArgb(), pixels.getPixel(left + 40, top))
        // 5 px in from the corner lies inside a 10 dp radius but outside the old 14 dp one.
        assertEquals("md corner", surface.toArgb(), pixels.getPixel(left + 5, top + 5))
        assertEquals("corner cut", bg.toArgb(), pixels.getPixel(left, top))
    }

    @Test
    fun staticCardIsLevelOneInDark() {
        render(true) { StudyCard { Text("Card") } }
        assertLevelOne(DarkColors.bg, DarkColors.surface, DarkColors.border)
    }

    @Test
    fun staticCardIsLevelOneInLight() {
        render(false) { StudyCard { Text("Card") } }
        assertLevelOne(LightColors.bg, LightColors.surface, LightColors.border)
    }

    @Test
    fun tappableCardIsLevelOneAndClickable() {
        var taps = 0
        render(true) { StudyCard({ taps++ }) { Text("Open") } }
        assertLevelOne(DarkColors.bg, DarkColors.surface, DarkColors.border)
        ui.onNodeWithText("Open").performClick()
        ui.runOnIdle { assertEquals(1, taps) }
    }

    @Test
    fun emptyCardKeepsTheOutline() {
        render(false) { EmptyCard("Nothing yet") }
        assertLevelOne(LightColors.bg, LightColors.surface, LightColors.border)
        assertTrue(card.height >= 48f)
    }
}
