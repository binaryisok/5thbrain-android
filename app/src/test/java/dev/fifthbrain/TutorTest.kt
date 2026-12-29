package dev.fifthbrain

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TutorTest {
    @get:Rule val ui = createComposeRule()

    @Test
    fun streamsTextAndCancelsOnExit() {
        val stopped = CompletableDeferred<Unit>()
        val visible = androidx.compose.runtime.mutableStateOf(true)
        val stream = TutorConnection { questions, append ->
            try {
                val q = questions.receive()
                append(q.text)
                append(" = ma")
                awaitCancellation()
            } finally {
                stopped.complete(Unit)
            }
        }
        ui.setContent { if (visible.value) Tutor(stream) }
        ui.onNodeWithText("Ask a question").performTextInput("Force")
        ui.onNodeWithText("Send").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Force = ma", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        ui.runOnIdle { visible.value = false }
        ui.waitUntil(5000) { stopped.isCompleted }
    }
}
