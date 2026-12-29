package dev.fifthbrain

import android.database.sqlite.SQLiteException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

@Composable
fun Review(dao: Cards, cards: List<Card>?, exit: () -> Unit) {
    BackHandler(onBack = exit)
    val clock = remember {
        flow {
            while (true) {
                emit(System.currentTimeMillis())
                delay(1000)
            }
        }
    }
    val now by clock.collectAsStateWithLifecycle(initialValue = System.currentTimeMillis())
    val card = cards?.nextDue(now)
    Column(
        Modifier.safeDrawingPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        TextButton(onClick = exit) { Text("Back to library") }
        when {
            cards == null -> CircularProgressIndicator()
            card == null -> Text("All caught up", style = MaterialTheme.typography.headlineMedium)
            else -> key(card.id, card.dueAt) { ReviewCard(dao, card) }
        }
    }
}

@Composable
private fun ReviewCard(dao: Cards, card: Card) {
    var revealed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun submit(grade: Grade) {
        if (saving) return
        saving = true
        scope.launch {
            val next = card.scheduled(grade, System.currentTimeMillis())
            try {
                dao.grade(card.id, card.dueAt, next.dueAt, next.intervalDays)
                // Room invalidation replaces this card and its saving state.
            } catch (e: SQLiteException) {
                saving = false
                error = true
            }
        }
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(card.prompt, style = MaterialTheme.typography.headlineMedium)
        if (!revealed) {
            Button(onClick = { revealed = true }) { Text("Reveal answer") }
        } else {
            Text(card.answer, style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(enabled = !saving, onClick = { submit(Grade.AGAIN) }) {
                    Text("Again")
                }
                Button(enabled = !saving, onClick = { submit(Grade.GOOD) }) { Text("Good") }
            }
            if (error) Text("Couldn’t save review. Try again.")
        }
    }
}
