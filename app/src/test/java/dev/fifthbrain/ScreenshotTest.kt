package dev.fifthbrain

import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every [Screen] in the dark and light schemes with native graphics at mdpi (1 dp = 1 px,
 * 400 × 800 px) and fails when a render drifts from its golden PNG. See [Golden] for the tolerance
 * and for recording.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = SHOT_QUALIFIERS, application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest(private val name: String, private val theme: String) {
    @get:Rule val ui = createComposeRule()

    @Test
    fun matchesGolden() {
        ShotScene(ui, theme == "dark").use { scene ->
            val screen = Screen.valueOf(name)
            screen.setup(scene)
            Golden.verify(goldenName(screen, theme), scene.capture())
        }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}_{1}")
        fun shots(): List<Array<Any>> =
            Screen.entries.flatMap { s -> THEMES.map { arrayOf<Any>(s.name, it) } }
    }
}

internal const val SHOT_QUALIFIERS = "en-rUS-w400dp-h800dp-mdpi"
internal val THEMES = listOf("dark", "light")

internal fun goldenName(screen: Screen, theme: String) = "${screen.name}_$theme"
