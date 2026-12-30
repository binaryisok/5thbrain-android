package dev.fifthbrain

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import dev.fifthbrain.theme.StudyTheme
import kotlinx.coroutines.*

open class StudyApp : android.app.Application() {
    open val database by lazy { StudyDatabase.open(this) }
}

/**
 * The colour scheme the activity draws. Dark is the product default and there is no user setting;
 * device journeys flip [dark] in place to capture each screen in the light scheme too, which keeps
 * the composition and so the open screen, sign-in and typed text.
 */
internal object Appearance {
    var dark by mutableStateOf(true)
}

private fun systemBars(dark: Boolean) =
    if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    else
        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        systemBars(Appearance.dark).let { enableEdgeToEdge(it, it) }
        setContent {
            val dark = Appearance.dark
            // Match the status and navigation bar icons to the scheme when it changes.
            LaunchedEffect(dark) { systemBars(dark).let { enableEdgeToEdge(it, it) } }
            StudyTheme(dark) {
                val result by
                    produceState<Result<StudyDatabase>?>(null) {
                        value =
                            withContext(Dispatchers.IO) {
                                runCatching { (application as StudyApp).database }
                            }
                    }
                val db = result?.getOrNull()
                if (db != null) Study(db)
                else if (result?.isFailure == true)
                    Text("Could not open encrypted study data. Restart the app to retry.")
            }
        }
    }
}
