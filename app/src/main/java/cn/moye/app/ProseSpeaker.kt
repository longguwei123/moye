package cn.moye.app

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Zero-dependency offline audio proofreader using Android's native TextToSpeech.
 * Reading a chapter aloud is the fastest way real novelists catch awkward phrasing,
 * missing words, and repetitive sentence rhythms.
 */
class ProseSpeaker(
    context: Context,
    private val onStateChanged: (speaking: Boolean, error: String?) -> Unit
) {
    private var tts: TextToSpeech? = null
    @Volatile
    private var ready = false
    private var pendingText: String? = null
    private var speechRate: Float = 1.1f

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts
                val langRes = engine?.setLanguage(Locale.CHINA)
                if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine?.setLanguage(Locale.CHINESE)
                }
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        onStateChanged(true, null)
                    }

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == "moye_tts_last") {
                            onStateChanged(false, null)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        onStateChanged(false, "语音朗读中断")
                    }
                })
                ready = true
                pendingText?.let {
                    pendingText = null
                    speakInternal(it)
                }
            } else {
                ready = false
                onStateChanged(false, "本机未安装或未启用中文语音引擎（TTS）")
            }
        }
    }

    fun setRate(rate: Float) {
        speechRate = rate.coerceIn(0.75f, 1.8f)
        tts?.setSpeechRate(speechRate)
    }

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            onStateChanged(false, "当前没有可朗读的正文")
            return
        }
        if (!ready) {
            pendingText = clean
            return
        }
        speakInternal(clean)
    }

    private fun speakInternal(clean: String) {
        val engine = tts ?: return
        engine.stop()
        engine.setSpeechRate(speechRate)
        // Chunk by paragraphs / 300-char segments so TTS respects TextToSpeech.getMaxSpeechInputLength()
        val chunks = chunkForTts(clean, 300)
        chunks.forEachIndexed { idx, chunk ->
            val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val id = if (idx == chunks.lastIndex) "moye_tts_last" else "moye_tts_$idx"
            engine.speak(chunk, mode, null, id)
        }
        onStateChanged(true, null)
    }

    fun stop() {
        pendingText = null
        tts?.stop()
        onStateChanged(false, null)
    }

    fun release() {
        pendingText = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
    }

    companion object {
        fun chunkForTts(text: String, maxChunkLen: Int = 300): List<String> {
            val out = mutableListOf<String>()
            val paragraphs = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            val current = StringBuilder()
            for (p in paragraphs) {
                if (p.length > maxChunkLen) {
                    if (current.isNotEmpty()) {
                        out += current.toString()
                        current.clear()
                    }
                    var i = 0
                    while (i < p.length) {
                        val end = (i + maxChunkLen).coerceAtMost(p.length)
                        out += p.substring(i, end)
                        i = end
                    }
                } else if (current.length + p.length + 1 > maxChunkLen) {
                    out += current.toString()
                    current.clear()
                    current.append(p)
                } else {
                    if (current.isNotEmpty()) current.append('\n')
                    current.append(p)
                }
            }
            if (current.isNotEmpty()) out += current.toString()
            return out
        }
    }
}
