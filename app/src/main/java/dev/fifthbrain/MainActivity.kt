package dev.fifthbrain

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.*

open class StudyApp : android.app.Application() {
    open val database by lazy { StudyDatabase.open(this) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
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
