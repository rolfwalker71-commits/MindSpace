package ch.rolfwalker.mindspace.system

import android.content.Context
import android.media.MediaRecorder
import java.io.File

/** Records a voice note as AAC in an m4a file in the cache; Capture.addVoice moves it into app storage. */
class VoiceRecorder(private val ctx: Context) {
    private var rec: MediaRecorder? = null
    private val file = File(ctx.cacheDir, "voice-${System.currentTimeMillis()}.m4a")

    /** Returns an error text, or null when recording started. */
    fun start(): String? = runCatching {
        rec = MediaRecorder(ctx).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(64_000)
            setAudioSamplingRate(16_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        null
    }.getOrElse {
        release()
        "Aufnahme konnte nicht gestartet werden."
    }

    /** Stops and returns the recording, or null if nothing usable was recorded. */
    fun stop(): File? {
        val r = rec ?: return null
        val ok = runCatching { r.stop() }.isSuccess
        release()
        return if (ok && file.exists()) file else { file.delete(); null }
    }

    fun cancel() {
        if (rec == null) return
        release()
        file.delete()
    }

    private fun release() {
        runCatching { rec?.release() }
        rec = null
    }
}
