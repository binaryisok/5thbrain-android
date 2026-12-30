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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.fifthbrain.theme.*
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

private class MemoryAudio(private val bytes: ByteArray) : MediaDataSource() {
    override fun close() = Unit

    override fun getSize() = bytes.size.toLong()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position !in 0 until getSize()) return -1
        val n = minOf(size, bytes.size - position.toInt())
        bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + n)
        return n
    }
}

private suspend fun playOpus(bytes: ByteArray) =
    withContext(Dispatchers.IO) {
        val player = MediaPlayer()
        try {
            val done = CompletableDeferred<Unit>()
            player.setDataSource(MemoryAudio(bytes))
            player.setOnCompletionListener { done.complete(Unit) }
            player.setOnErrorListener { _, _, _ ->
                done.completeExceptionally(IllegalStateException())
                true
            }
            player.prepare()
            player.start()
            done.await()
        } finally {
            player.release()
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

/**
 * The tutor conversation. [startVoice] asks to record a voice question as soon as the screen opens,
 * as the shell's mic FAB does, and calls [voiceStarted] so the request runs once. With [cards], a
 * finished answer offers Make flashcard; with [newChat], the app bar menu offers New chat.
 */
@Composable
fun Tutor(
    connection: TutorConnection,
    initial: String = "",
    sessions: SavedSessions? = null,
    startVoice: Boolean = false,
    voiceStarted: () -> Unit = {},
    cards: Cards? = null,
    newChat: (() -> Unit)? = null,
) {
    val localId = remember(connection) { UUID.randomUUID().toString() }
    var complete by remember(connection) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val questions = remember(connection) { Channel<Question>(1) }
    var draft by remember { mutableStateOf(initial) }
    // Keep turn boundaries separately so pasted text cannot impersonate a new turn.
    val turns = remember(connection) { mutableStateListOf<TurnBoundary>() }
    // Turn indexes whose answer was saved as a flashcard.
    val carded = remember(connection) { mutableStateListOf<Int>() }
    var transcript by remember(connection) { mutableStateOf("") }
    var preview by remember { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var disconnected by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var reference by remember { mutableStateOf("") }
    // The last question sent, so a failed turn can be sent again.
    var last by remember(connection) { mutableStateOf<Pair<Question, String>?>(null) }
    var canRetry by remember { mutableStateOf(false) }
    // Questions typed while disconnected; see TutorOutbox.
    val outbox = remember(connection) { TutorOutbox() }
    var offline by remember(connection) { mutableStateOf(false) }
    var attempts by remember(connection) { mutableIntStateOf(0) }
    // After a failed turn the queue waits for the student instead of sending into the same error.
    var held by remember(connection) { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var media by remember { mutableStateOf<Job?>(null) }
    val audio = remember { ByteArrayOutputStream() }
    var opus by remember { mutableStateOf(false) }
    var playback by remember { mutableStateOf<ByteArray?>(null) }
    val scope = rememberCoroutineScope()
    fun submit(q: Question, label: String, queued: Boolean = false) {
        // A waiting receiver can deliver Done inline during trySend.
        val previous = transcript
        if (!queued) held = false
        busy = true
        message = ""
        reference = ""
        canRetry = false
        transcript += "\nYou · $label\n"
        turns.add(TurnBoundary(label, previous.length, transcript.length, q is VoiceTurn))
        audio.reset()
        opus = false
        playback = null
        if (!queued) draft = ""
        val wasComplete = complete
        complete = false
        val lastBefore = last
        last = q to label
        if (questions.trySend(q).isFailure) {
            complete = wasComplete
            last = lastBefore
            turns.removeAt(turns.lastIndex)
            transcript = previous
            busy = false
            if (queued) outbox.putBack(q as TextTurn)
            else {
                message = "Couldn’t queue the question. Try again."
                if (q is TextTurn) draft = q.text
            }
        } else {
            saved = false
        }
    }
    // Drops the last turn and its partial answer, so a resend does not repeat the question.
    fun dropLastTurn() {
        val turn = turns.removeLastOrNull() ?: return
        carded.remove(turns.size)
        transcript = transcript.substring(0, turn.start)
        preview = ""
    }
    fun retryTurn() {
        val (q, label) = last ?: return
        dropLastTurn()
        submit(q.again(), label)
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
    LaunchedEffect(startVoice) {
        if (!startVoice) return@LaunchedEffect
        voiceStarted()
        if (!busy && !saving && media == null && !recording)
            permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(connection, retry) {
        disconnected = false
        try {
            connection.stream(questions) { reply ->
                attempts = 0
                when (reply) {
                    is Delta -> preview += reply.data
                    is FinalText -> preview = reply.text
                    is Transcript -> transcript += "${reply.data}\n"
                    is Audio,
                    is VoiceChunk -> {
                        val data =
                            if (reply is VoiceChunk) {
                                opus = reply.codec == "opus_ogg"
                                reply.encoded
                            } else (reply as Audio).data
                        val chunk = Base64.getDecoder().decode(data)
                        if (audio.size() + chunk.size <= 16000000) audio.write(chunk)
                        else message = "Audio reply too long."
                        if (reply is VoiceChunk && reply.last) playback = audio.toByteArray()
                    }
                    is Done -> {
                        complete = true
                        transcript += preview
                        preview = ""
                        busy = false
                        if (audio.size() > 0) playback = audio.toByteArray()
                    }
                    is Failed -> {
                        transcript += preview
                        preview = ""
                        busy = false
                        held = true
                        message = failedTurn.message
                        canRetry = last != null
                    }
                    is TutorError -> {
                        val problem = reply.problem()
                        val turn = last?.takeIf { busy }
                        busy = false
                        held = true
                        message = problem.message
                        reference = problem.reference
                        canRetry = problem.retry && turn != null
                        if (reply.code == "BAD_REQUEST" && turn != null) {
                            dropLastTurn()
                            (turn.first as? TextTurn)?.let { draft = it.text }
                        }
                    }
                    else -> Unit
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            offline = isOffline(e)
            message = connectionProblem(e, busy || !outbox.isEmpty())
            reference = ""
            canRetry = false
        }
        disconnected = true
    }
    // While offline with something to send, reconnect on a backoff instead of waiting for a tap.
    val waiting = busy || !outbox.isEmpty()
    LaunchedEffect(connection, disconnected, offline, waiting) {
        if (disconnected && offline && waiting) {
            delay(reconnectDelayMs(attempts))
            attempts++
            retry++
        }
    }
    // Hands queued questions to the connection one at a time, oldest first.
    val free = !disconnected && !busy && !held && !saving && media == null && !recording
    LaunchedEffect(connection, free, outbox.size) {
        if (free) outbox.next()?.let { submit(it, it.text, queued = true) }
    }
    // The answer text of turn [index], between its question and the next one.
    fun answerOf(index: Int): String {
        val end = turns.getOrNull(index + 1)?.start ?: transcript.length
        return transcript.substring(turns[index].answerStart, end)
    }
    val scroll = rememberScrollState()

    val colors = MaterialTheme.colorScheme
    val dark = LocalStudyDark.current
    val border = if (dark) BorderStroke(1.dp, colors.outlineVariant) else null
    val ready = !busy && !saving && media == null && !recording && !disconnected
    fun ask(text: String) {
        val turn = TextTurn(text, UUID.randomUUID().toString())
        if (!disconnected && outbox.isEmpty()) return submit(turn, text)
        if (outbox.add(turn)) {
            draft = ""
            held = false
            if (disconnected && offline) message = OFFLINE_WAITING
        } else message = "You can queue up to ${outbox.limit} questions while offline."
    }
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Column(
        Modifier.fillMaxSize().imePadding().padding(Spacing.s4),
        verticalArrangement = Arrangement.spacedBy(Spacing.s3),
    ) {
        TutorBar(tutorContext(turns.firstOrNull()?.question), ready && turns.isNotEmpty(), newChat)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(Spacing.s3),
        ) {
            if (turns.isEmpty()) TutorStarters(dark, ready, ::ask)
            turns.forEachIndexed { index, turn ->
                QuestionBubble(turn.question)
                val answer = answerOf(index) + if (index == turns.lastIndex) preview else ""
                if (answer.isNotBlank()) AnswerCard(answer, Modifier.testTag("tutor-answer"))
                val finished = index < turns.lastIndex || complete
                if (cards != null && finished && !turn.voice && answer.isNotBlank())
                    AnswerActions(index in carded, !saving) {
                        val card = Card.draft(turn.question, answer.trim()) ?: return@AnswerActions
                        carded.add(index)
                        scope.launch {
                            attempt({
                                carded.remove(index)
                                message = "Couldn’t save the flashcard."
                            }) {
                                cards.add(card)
                            }
                        }
                    }
            }
            if (complete && sessions != null) {
                Text(
                    "Saved text is available to anyone using this device until sign-out.",
                    style = StudyType.bodySm,
                    color = colors.onSurfaceVariant,
                )
                OutlinedButton(
                    modifier = Modifier.heightIn(min = Spacing.s12),
                    shape = Shape.md,
                    enabled = !saving && !saved,
                    onClick = {
                        val thread =
                            turns.mapIndexed { i, turn ->
                                SavedTurn(turn.question, answerOf(i).trim())
                            }
                        val row =
                            SavedSession(localId, encodeThread(thread), System.currentTimeMillis())
                        saving = true
                        scope.launch {
                            try {
                                attempt({ message = "Couldn’t save this session." }) {
                                    sessions.save(row)
                                    saved = true
                                }
                            } finally {
                                saving = false
                            }
                        }
                    },
                ) {
                    Text(if (saved) "Session saved" else "Save session")
                }
            }
            playback?.let { bytes ->
                OutlinedButton(
                    modifier = Modifier.heightIn(min = Spacing.s12),
                    shape = Shape.md,
                    enabled = media == null,
                    onClick = {
                        media =
                            scope.launch {
                                try {
                                    if (opus) playOpus(bytes) else play(bytes)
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

            outbox.turns.forEach { turn ->
                Column(
                    Modifier.align(Alignment.End).fillMaxWidth(0.8f).testTag("tutor-queued"),
                    horizontalAlignment = Alignment.End,
                ) {
                    Surface(
                        shape = Shape.lg,
                        color = colors.surfaceContainer,
                        contentColor = colors.onSurface,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Text(turn.text, Modifier.padding(Spacing.s3))
                    }
                    Text(
                        "Waiting to send",
                        Modifier.padding(top = Spacing.s1),
                        style = StudyType.caption,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            if (busy) LinearProgressIndicator()
            if (message.isNotBlank())
                TutorProblem(message, reference, if (canRetry && ready) ::retryTurn else null)
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.s2),
        ) {
            if (complete && turns.isNotEmpty()) TutorFollowUps(ready, ::ask)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    Modifier.weight(1f),
                    shape = Shape.xl,
                    color = colors.surfaceContainer,
                    border = border,
                    shadowElevation = if (dark) 1.dp else 3.dp,
                ) {
                    ComposerField(
                        draft,
                        { if (it.length <= 6000) draft = it },
                        recording,
                        if (dark) DarkColors.text3 else LightColors.text3,
                        Modifier.fillMaxWidth().testTag("tutor-composer"),
                    )
                }
                when {
                    disconnected && draft.isEmpty() ->
                        TextButton({
                            attempts = 0
                            retry++
                        }) {
                            Text("Reconnect")
                        }
                    recording ->
                        Button(
                            { recording = false },
                            shape = Shape.md,
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = colors.secondary,
                                    contentColor = colors.onSecondary,
                                ),
                        ) {
                            Text("Finish and send")
                        }
                    draft.isEmpty() ->
                        FilledIconButton(
                            modifier = Modifier.size(Spacing.s12),
                            enabled = !busy && !saving && media == null,
                            onClick = { permission.launch(Manifest.permission.RECORD_AUDIO) },
                        ) {
                            Icon(
                                androidx.compose.ui.res.painterResource(R.drawable.mic),
                                "Record and send (60 s max)",
                            )
                        }
                    else ->
                        Button(
                            enabled =
                                (disconnected || !busy) &&
                                    !saving &&
                                    media == null &&
                                    draft.isNotBlank(),
                            shape = Shape.md,
                            modifier = Modifier.heightIn(min = Spacing.s12),
                            contentPadding = PaddingValues(horizontal = Spacing.s4),
                            onClick = { ask(draft) },
                        ) {
                            Text("Send")
                        }
                }
            }
        }
    }
}

private data class TurnBoundary(
    val question: String,
    val start: Int,
    val answerStart: Int,
    val voice: Boolean = false,
)
