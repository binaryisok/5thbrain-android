package dev.fifthbrain

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.*
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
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
    fun permissionDenialLeavesTextAvailable() {
        val owner =
            object : ActivityResultRegistryOwner {
                override val activityResultRegistry =
                    object : ActivityResultRegistry() {
                        override fun <I, O> onLaunch(
                            requestCode: Int,
                            contract: ActivityResultContract<I, O>,
                            input: I,
                            options: ActivityOptionsCompat?,
                        ) {
                            dispatchResult(requestCode, false)
                        }
                    }
            }
        val stream = TutorConnection { _, _ -> awaitCancellation() }
        ui.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                Tutor(stream)
            }
        }
        ui.onNodeWithContentDescription("Record and send", substring = true).performClick()
        ui.onNodeWithText("Microphone permission is needed to record.").assertExists()
        ui.onNodeWithText("Ask a question").performTextInput("Force")
        ui.onNodeWithText("Send").assertIsEnabled()
    }

    @Test
    fun streamsTextAndCancelsOnExit() {
        val stopped = CompletableDeferred<Unit>()
        val visible = androidx.compose.runtime.mutableStateOf(true)
        val stream = TutorConnection { questions, append ->
            try {
                val q = questions.receive()
                append(Delta(1, q.client_message_id, (q as TextTurn).text))
                append(Delta(2, q.client_message_id, " = ma"))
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
