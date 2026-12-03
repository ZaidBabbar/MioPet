package com.miopet.app.util

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.core.content.FileProvider
import com.miopet.app.core.VoiceNoteName
import java.io.File

data class VoiceNote(val file: File, val createdMs: Long, val durationMs: Long)

/** Voice notes live on this phone only (the free Firebase plan has no file storage). */
object VoiceNoteStore {
    private fun dir(ctx: Context, petId: String): File =
        File(ctx.filesDir, "voicenotes/${VoiceNoteName.safeId(petId)}").apply { mkdirs() }

    fun tempFile(ctx: Context, petId: String): File = File(dir(ctx, petId), "recording.tmp")

    /** Turns a finished temp recording into a named note. Returns null (and deletes it) if too short. */
    fun finish(ctx: Context, petId: String, temp: File, durationMs: Long): VoiceNote? {
        if (!temp.exists()) return null
        if (durationMs < VoiceNoteName.MIN_MS) { temp.delete(); return null }
        val created = System.currentTimeMillis()
        val target = File(dir(ctx, petId), VoiceNoteName.make(created, durationMs))
        return if (temp.renameTo(target)) VoiceNote(target, created, durationMs) else { temp.delete(); null }
    }

    fun list(ctx: Context, petId: String): List<VoiceNote> =
        dir(ctx, petId).listFiles().orEmpty().mapNotNull { f ->
            VoiceNoteName.parse(f.name)?.let { (c, d) -> VoiceNote(f, c, d) }
        }.sortedByDescending { it.createdMs }

    fun delete(note: VoiceNote) { note.file.delete() }

    fun deleteAll(ctx: Context, petId: String) {
        File(ctx.filesDir, "voicenotes/${VoiceNoteName.safeId(petId)}").deleteRecursively()
    }

    fun share(ctx: Context, note: VoiceNote) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", note.file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "audio/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Send voice note").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Records AAC audio (.m4a) with the platform MediaRecorder. */
class VoiceRecorder(private val ctx: Context) {
    private var rec: MediaRecorder? = null
    private var startedAt = 0L
    var file: File? = null
        private set

    val isRecording: Boolean get() = rec != null

    fun start(target: File): Boolean {
        stopQuietly()
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(44_100)
            r.setAudioEncodingBitRate(64_000)
            r.setMaxDuration(VoiceNoteName.MAX_MS.toInt())
            r.setOutputFile(target.absolutePath)
            r.prepare()
            r.start()
            rec = r
            file = target
            startedAt = SystemClock.elapsedRealtime()
            true
        } catch (e: Exception) {
            try { r.release() } catch (_: Exception) {}
            target.delete()
            false
        }
    }

    fun elapsedMs(): Long = if (rec == null) 0L else SystemClock.elapsedRealtime() - startedAt

    /** Stops and returns the length in ms, or null if the recorder failed (the temp file is then deleted). */
    fun stop(): Long? {
        val r = rec ?: return null
        rec = null
        val dur = SystemClock.elapsedRealtime() - startedAt
        return try {
            r.stop()
            r.release()
            dur
        } catch (e: RuntimeException) {
            try { r.release() } catch (_: Exception) {}
            file?.delete()
            null
        }
    }

    private fun stopQuietly() { try { stop() } catch (_: Exception) {} }
}

/** One note plays at a time. */
class NotePlayer {
    private var mp: MediaPlayer? = null
    var playingPath: String? = null
        private set

    fun play(note: VoiceNote, onDone: () -> Unit): Boolean {
        stop()
        return try {
            val p = MediaPlayer()
            p.setDataSource(note.file.absolutePath)
            p.setOnCompletionListener { stop(); onDone() }
            p.prepare()
            p.start()
            mp = p
            playingPath = note.file.absolutePath
            true
        } catch (e: Exception) {
            stop()
            false
        }
    }

    fun stop() {
        try { mp?.release() } catch (_: Exception) {}
        mp = null
        playingPath = null
    }
}
