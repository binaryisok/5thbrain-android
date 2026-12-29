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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent {
            StudyTheme {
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
