package dev.fifthbrain

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme

class StudyApp : android.app.Application() {
    val database by lazy { StudyDatabase.open(this) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Library((application as StudyApp).database.cards()) } }
    }
}
