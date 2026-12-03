package com.miopet.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import com.miopet.app.core.VoiceNoteName
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.Banner
import com.miopet.app.ui.ConfirmDialog
import com.miopet.app.ui.EmptyState
import com.miopet.app.ui.MioCard
import com.miopet.app.ui.MioColors
import com.miopet.app.ui.Routes
import com.miopet.app.ui.Screen
import com.miopet.app.ui.SectionHeader
import com.miopet.app.ui.dateTimeShort
import com.miopet.app.util.NotePlayer
import com.miopet.app.util.VoiceNote
import com.miopet.app.util.VoiceNoteStore
import com.miopet.app.util.VoiceRecorder
import kotlinx.coroutines.delay

@Composable
fun VoiceNotesScreen(vm: AppViewModel, nav: NavHostController) {
    val ctx = LocalContext.current
    val pet by vm.selectedPet.collectAsState()
    val petId = pet?.id

    val recorder = remember { VoiceRecorder(ctx) }
    val player = remember { NotePlayer() }

    var notes by remember { mutableStateOf<List<VoiceNote>>(emptyList()) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<VoiceNote?>(null) }

    fun reload() { notes = petId?.let { VoiceNoteStore.list(ctx, it) }.orEmpty() }

    LaunchedEffect(petId) { reload() }

    fun stopRecording() {
        val id = petId ?: return
        val temp = recorder.file
        val dur = recorder.stop()
        recording = false
        elapsed = 0L
        if (temp != null && dur != null) {
            val saved = VoiceNoteStore.finish(ctx, id, temp, dur)
            if (saved == null) vm.messages.tryEmit("Too short. Hold on a little longer while you speak.")
            else vm.messages.tryEmit("Voice note saved")
        } else {
            vm.messages.tryEmit("The recording did not work. Please try again.")
        }
        reload()
    }

    fun startRecording() {
        val id = petId ?: return
        player.stop(); playing = null
        if (recorder.start(VoiceNoteStore.tempFile(ctx, id))) {
            recording = true
        } else {
            vm.messages.tryEmit("Could not start the microphone. Is another app using it?")
        }
    }

    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording()
        else vm.messages.tryEmit("Microphone permission is needed to record. You can allow it in the phone Settings > Apps > MioPet.")
    }

    fun toggleRecord() {
        if (recording) stopRecording()
        else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording()
        else askPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    // timer + automatic stop at the 5 minute limit
    LaunchedEffect(recording) {
        while (recording) {
            elapsed = recorder.elapsedMs()
            if (elapsed >= VoiceNoteName.MAX_MS - 300) { stopRecording(); break }
            delay(200)
        }
    }

    // leaving the screen keeps what was recorded and stops playback
    DisposableEffect(Unit) {
        onDispose {
            player.stop()
            val temp = recorder.file
            val id = petId
            if (recorder.isRecording && temp != null && id != null) {
                recorder.stop()?.let { VoiceNoteStore.finish(ctx, id, temp, it) }
            }
        }
    }

    Screen("Voice Notes", onBack = { nav.popBackStack() }) {
        if (pet == null) {
            EmptyState("🐾", "No pet selected", "Add a pet first, then you can record voice notes for it.", "Add pet") { nav.navigate(Routes.petForm()) }
            return@Screen
        }
        Text(
            "Record a quick voice message about ${pet?.name} (a symptom, how the vet visit went, a reminder to yourself) and send it to family or your vet.",
            color = MioColors.Muted, style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(10.dp))
        Banner("Voice notes are saved only on this phone, not in the cloud, so other Care Circle members cannot hear them. Use Send to share one, for example on WhatsApp.")

        Column(Modifier.fillMaxWidth().padding(vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(92.dp).clip(CircleShape)
                    .background(if (recording) Color(0xFFDC2626) else MioColors.Green)
                    .clickable { toggleRecord() },
                contentAlignment = Alignment.Center
            ) { Text(if (recording) "⏹" else "🎤", fontSize = 36.sp, color = Color.White) }
            Spacer(Modifier.height(10.dp))
            Text(
                if (recording) VoiceNoteName.duration(elapsed) else "Tap to record",
                style = MaterialTheme.typography.titleLarge, color = if (recording) Color(0xFFDC2626) else MioColors.Ink
            )
            Text(
                if (recording) "Recording... tap the square to stop and save" else "Up to 5 minutes. Tap again to stop.",
                style = MaterialTheme.typography.bodySmall, color = MioColors.Muted, textAlign = TextAlign.Center
            )
        }

        SectionHeader("Saved voice notes")
        if (notes.isEmpty()) {
            MioCard { Text("No voice notes yet for ${pet?.name}.", color = MioColors.Muted) }
        }
        notes.forEach { n ->
            val isPlaying = playing == n.file.absolutePath
            MioCard(Modifier.padding(bottom = 8.dp), padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).background(MioColors.Green).clickable {
                            if (isPlaying) { player.stop(); playing = null }
                            else {
                                val ok = player.play(n) { playing = null }
                                if (ok) playing = n.file.absolutePath else vm.messages.tryEmit("Could not play this note.")
                            }
                        },
                        contentAlignment = Alignment.Center
                    ) { Text(if (isPlaying) "⏸" else "▶", color = Color.White, fontSize = 18.sp) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Voice note", style = MaterialTheme.typography.titleSmall)
                        Text(
                            dateTimeShort(n.createdMs) + "  ·  " + VoiceNoteName.duration(n.durationMs),
                            style = MaterialTheme.typography.bodySmall, color = MioColors.Muted
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { VoiceNoteStore.share(ctx, n) }) { Text("Send", color = MioColors.Green) }
                    TextButton(onClick = { deleting = n }) { Text("Delete", color = Color(0xFFDC2626)) }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    deleting?.let { n ->
        ConfirmDialog(
            "Delete this voice note?", "It will be removed from this phone and cannot be recovered.", "Delete", danger = true,
            onConfirm = {
                if (playing == n.file.absolutePath) { player.stop(); playing = null }
                VoiceNoteStore.delete(n); deleting = null; reload()
            },
            onDismiss = { deleting = null }
        )
    }
}
