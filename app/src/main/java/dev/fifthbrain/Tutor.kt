package dev.fifthbrain

import android.Manifest
import android.media.MediaPlayer
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel

@Suppress("DEPRECATION")
private class VoiceNote(private val directory: File) {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var file: File? = null

    fun record() {
        clear()
        val output = File.createTempFile("note", ".m4a", directory)
        file = output
        val device = MediaRecorder()
        recorder = device
        device.setAudioSource(MediaRecorder.AudioSource.MIC)
        device.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        device.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        device.setOutputFile(output.absolutePath)
        device.prepare()
        device.start()
    }

    fun finish() {
        requireNotNull(recorder).stop()
        recorder?.release()
        recorder = null
    }

    fun play(done: () -> Unit) {
        val device = MediaPlayer()
        player = device
        device.setDataSource(requireNotNull(file).absolutePath)
        device.setOnCompletionListener {
            stopPlaying()
            done()
        }
        device.setOnErrorListener { _, _, _ ->
            stopPlaying()
            done()
            true
        }
        device.prepare()
        device.start()
    }

    fun stopPlaying() {
        player?.release()
        player = null
    }

    fun clear() {
        stopPlaying()
        recorder?.release()
        recorder = null
        file?.delete()
        file = null
    }
}

@Composable
fun Tutor(connection: TutorConnection? = null) {
    val context = LocalContext.current
    val note = remember { VoiceNote(context.cacheDir) }
    var recording by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    fun reset() {
        note.clear()
        ready = false
        recording = false
        playing = false
    }
    LifecycleStartEffect(note) { onStopOrDispose { reset() } }
    fun audio(block: () -> Unit) {
        message = ""
        try {
            block()
        } catch (e: Exception) {
            reset()
            message = "Audio unavailable. Try again."
        }
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it)
                audio {
                    note.record()
                    ready = false
                    recording = true
                }
            else message = "Microphone permission is needed to record."
        }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Tutor", style = MaterialTheme.typography.headlineMedium)
        if (connection != null) Conversation(connection)
        else
            Text(
                "Tutor connection unavailable. Record and replay a practice question locally. Leaving this screen discards the recording."
            )
        Button(
            enabled = !playing,
            onClick = {
                if (recording)
                    audio {
                        note.finish()
                        recording = false
                        ready = true
                    }
                else permission.launch(Manifest.permission.RECORD_AUDIO)
            },
        ) {
            Text(if (recording) "Finish recording" else "Record question")
        }
        if (ready) {
            OutlinedButton({
                audio {
                    if (playing) {
                        note.stopPlaying()
                        playing = false
                    } else {
                        playing = true
                        note.play { playing = false }
                    }
                }
            }) {
                Text(if (playing) "Stop playback" else "Play question")
            }
            TextButton({ reset() }) { Text("Discard") }
        }
        Text(message)
    }
}

fun interface TutorConnection {
    suspend fun stream(questions: ReceiveChannel<Question>, append: (String) -> Unit)
}

@Composable
private fun Conversation(connection: TutorConnection) {
    val questions = remember(connection) { Channel<Question>(8) }
    var draft by remember { mutableStateOf("") }
    var transcript by remember(connection) { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var disconnected by remember { mutableStateOf(false) }
    LaunchedEffect(connection, retry) {
        disconnected = false
        try {
            connection.stream(questions) { transcript += it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            disconnected = true
        }
        disconnected = true
    }
    Text(transcript)
    OutlinedTextField(draft, { draft = it }, label = { Text("Ask a question") })
    if (disconnected) Button({ retry++ }) { Text("Reconnect") }
    else
        Button(
            enabled = draft.isNotBlank(),
            onClick = {
                if (questions.trySend(Question(draft)).isSuccess) {
                    transcript += "\nYou · $draft\n"
                    draft = ""
                }
            },
        ) {
            Text("Send")
        }
}
