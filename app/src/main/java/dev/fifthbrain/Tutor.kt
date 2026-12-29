package dev.fifthbrain

import android.Manifest
import android.annotation.SuppressLint
import android.media.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

@SuppressLint("MissingPermission")
private suspend fun capture(remaining: () -> Boolean): ByteArray =
    withContext(Dispatchers.IO) {
        val mono = AudioFormat.CHANNEL_IN_MONO
        val pcm = AudioFormat.ENCODING_PCM_16BIT
        val input =
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                16000,
                mono,
                pcm,
                maxOf(8192, AudioRecord.getMinBufferSize(16000, mono, pcm)),
            )
        try {
            input.startRecording()
            val buffer = ByteArray(3200)
            val output = ByteArrayOutputStream()
            while (remaining() && output.size() < 1920000) {
                ensureActive()
                val n = input.read(buffer, 0, minOf(buffer.size, 1920000 - output.size()))
                check(n > 0)
                output.write(buffer, 0, n)
            }
            output.toByteArray()
        } finally {
            input.release()
        }
    }

private suspend fun play(bytes: ByteArray) =
    withContext(Dispatchers.IO) {
        val output =
            AudioTrack.Builder()
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(24000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(
                    maxOf(
                        12000,
                        AudioTrack.getMinBufferSize(
                            24000,
                            AudioFormat.CHANNEL_OUT_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                        ),
                    )
                )
                .build()
        try {
            output.play()
            var offset = 0
            while (offset < bytes.size) {
                ensureActive()
                val n = output.write(bytes, offset, minOf(4800, bytes.size - offset))
                check(n > 0)
                offset += n
            }
            while (output.playbackHeadPosition < offset / 2) delay(30)
        } finally {
            output.release()
        }
    }

@Composable
fun Tutor(connection: TutorConnection, initial: String = "") {
    val questions = remember(connection) { Channel<Question>(1) }
    var draft by remember { mutableStateOf(initial) }
    var transcript by remember(connection) { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var disconnected by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var media by remember { mutableStateOf<Job?>(null) }
    val audio = remember { ByteArrayOutputStream() }
    var playback by remember { mutableStateOf<ByteArray?>(null) }
    val scope = rememberCoroutineScope()
    fun submit(q: Question, label: String) {
        if (questions.trySend(q).isSuccess) {
            busy = true
            message = ""
            transcript += "\nYou · $label\n"
            audio.reset()
            playback = null
            draft = ""
        }
    }
    LifecycleStartEffect(connection) {
        onStopOrDispose {
            media?.cancel()
            recording = false
        }
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
            if (!allowed) message = "Microphone permission is needed to record."
            else {
                recording = true
                media =
                    scope.launch {
                        try {
                            val bytes = capture { recording }
                            if (bytes.isNotEmpty())
                                submit(
                                    VoiceTurn(
                                        Base64.getEncoder().encodeToString(bytes),
                                        UUID.randomUUID().toString(),
                                    ),
                                    "Voice question",
                                )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            message = "Recording failed."
                        } finally {
                            recording = false
                            media = null
                        }
                    }
            }
        }
    LaunchedEffect(connection, retry) {
        disconnected = false
        try {
            connection.stream(questions) { reply ->
                when (reply) {
                    is Delta -> transcript += reply.data
                    is Transcript -> transcript += "${reply.data}\n"
                    is Audio -> {
                        val chunk = Base64.getDecoder().decode(reply.data)
                        if (audio.size() + chunk.size <= 16000000) audio.write(chunk)
                        else message = "Audio reply too long."
                    }
                    is Done -> {
                        busy = false
                        if (audio.size() > 0) playback = audio.toByteArray()
                    }
                    is Failed -> {
                        busy = false
                        message = "Tutor turn failed."
                    }
                    is TutorError -> {
                        busy = false
                        message = "${reply.code} · ${reply.request_id}"
                    }
                    else -> Unit
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            message = "Connection lost. Reconnect or sign in again."
        }
        disconnected = true
    }
    val scroll = rememberScrollState()
    LaunchedEffect(transcript) { scroll.scrollTo(scroll.maxValue) }
    Column(
        Modifier.verticalScroll(scroll).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Tutor", style = MaterialTheme.typography.headlineMedium)
        Text(transcript)
        OutlinedTextField(
            draft,
            { if (it.length <= 6000) draft = it },
            label = { Text("Ask a question") },
        )
        if (disconnected) Button({ retry++ }) { Text("Reconnect") }
        else {
            Button(
                enabled = !busy && media == null && draft.isNotBlank(),
                onClick = { submit(TextTurn(draft, UUID.randomUUID().toString()), draft) },
            ) {
                Text("Send")
            }
            OutlinedButton(
                enabled = !busy && (recording || (media == null && draft.isEmpty())),
                onClick = {
                    if (recording) recording = false
                    else permission.launch(Manifest.permission.RECORD_AUDIO)
                },
            ) {
                Text(if (recording) "Finish and send" else "Record and send (60 s max)")
            }
        }
        playback?.let { bytes ->
            OutlinedButton(
                enabled = media == null,
                onClick = {
                    media =
                        scope.launch {
                            try {
                                play(bytes)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                message = "Playback failed."
                            } finally {
                                media = null
                            }
                        }
                },
            ) {
                Text("Play reply")
            }
        }
        if (busy) LinearProgressIndicator()
        Text(message)
    }
}
