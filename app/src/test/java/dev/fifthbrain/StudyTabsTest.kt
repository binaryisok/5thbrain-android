package dev.fifthbrain

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudyTabsTest {
    @get:Rule val ui = createComposeRule()

    @Test
    fun everyLabelFitsAt320dp() {
        ui.setContent {
            dev.fifthbrain.theme.StudyTheme {
                Box(Modifier.width(320.dp)) { StudyTabs(Page.Assessment, true) {} }
            }
        }
        for (page in Page.entries) {
            ui.onNodeWithText(page.name).assertHasClickAction()
            val label = ui.onNodeWithText(page.name, useUnmergedTree = true).assertIsDisplayed()
            val layouts = mutableListOf<TextLayoutResult>()
            label.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertFalse(page.name, layout.isLineEllipsized(0))
            assertEquals(page.name, page.name.length, layout.getLineEnd(0))
            assertTrue(page.name, layout.multiParagraph.maxIntrinsicWidth <= layout.size.width)
            assertEquals(page.name, 1, layout.lineCount)
            val bounds = label.fetchSemanticsNode().boundsInRoot
            assertTrue(page.name, bounds.left >= 0 && bounds.right <= 320)
            assertEquals(page.name, layout.size.width.toFloat(), bounds.width, 0.5f)
            assertEquals(page.name, layout.size.height.toFloat(), bounds.height, 0.5f)
        }
    }
}
