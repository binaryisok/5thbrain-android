package dev.fifthbrain

import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The golden comparison itself: what counts as drift, and that the golden set is complete. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = SHOT_QUALIFIERS, application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GoldenTest {
    @get:Rule val ui = createComposeRule()

    private fun image(w: Int = 400, h: Int = 800, argb: Int = 0xFF12161C.toInt()) =
        Pixels(w, h, argb)

    @Test
    fun identicalImagesPass() {
        val diff = Golden.Diff(image(), image())
        assertEquals(0, diff.changed)
        assertTrue(diff.passes)
    }

    @Test
    fun channelNoiseWithinToleranceIsNotDrift() {
        val shifted = image(argb = 0xFF14181E.toInt()) // every channel +2
        assertEquals(0, Golden.Diff(image(), shifted).changed)
    }

    @Test
    fun aSmallTokenShiftAcrossTheScreenIsDrift() {
        val shifted = image(argb = 0xFF15191F.toInt()) // every channel +3
        val diff = Golden.Diff(image(), shifted)
        assertEquals(400 * 800, diff.changed)
        assertFalse(diff.passes)
    }

    @Test
    fun aRecolouredOneDpCardBorderIsDrift() {
        val actual = image()
        // The outline of a 368 × 120 dp card in the 16 dp gutter.
        for (x in 16 until 384) {
            actual[x, 100] = 0xFFFF0000.toInt()
            actual[x, 219] = 0xFFFF0000.toInt()
        }
        for (y in 100 until 220) {
            actual[16, y] = 0xFFFF0000.toInt()
            actual[383, y] = 0xFFFF0000.toInt()
        }
        val diff = Golden.Diff(image(), actual)
        assertTrue(diff.changed > 64)
        assertFalse(diff.passes)
        assertEquals(0xFFFF0000.toInt(), diff.image!![16, 150])
    }

    @Test
    fun aFewAntialiasedPixelsAreTolerated() {
        val actual = image()
        for (x in 0 until 64) actual[x, 0] = 0xFFFFFFFF.toInt()
        assertTrue(Golden.Diff(image(), actual).passes)
        actual[64, 0] = 0xFFFFFFFF.toInt()
        assertFalse(Golden.Diff(image(), actual).passes)
    }

    @Test
    fun aSizeChangeIsDrift() {
        val diff = Golden.Diff(image(), image(h = 801))
        assertFalse(diff.sameSize)
        assertFalse(diff.passes)
    }

    @Test
    fun everyScreenHasAGoldenInBothThemesAndNoGoldenIsStale() {
        assumeFalse("Goldens are being recorded", Golden.recording)
        val expected =
            Screen.entries.flatMap { s -> THEMES.map { "${goldenName(s, it)}.png" } }.toSortedSet()
        val present = Golden.goldens.list().orEmpty().filter { it.endsWith(".png") }.toSortedSet()
        assertEquals(expected, present)
    }

    /** A real screen in the other scheme must not match its golden. */
    @Test
    fun aRealScreenInTheWrongSchemeFailsItsGolden() {
        assumeFalse("Goldens are being recorded", Golden.recording)
        val golden = requireNotNull(Golden.read(goldenName(Screen.Library, "dark")))
        val light =
            ShotScene(ui, dark = false).use { scene ->
                Screen.Library.setup(scene)
                scene.capture()
            }
        assertFalse(Golden.Diff(golden, light).passes)
    }
}
