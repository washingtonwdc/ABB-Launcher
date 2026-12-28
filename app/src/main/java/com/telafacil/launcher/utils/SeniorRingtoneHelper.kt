package com.telafacil.launcher.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import java.util.concurrent.atomic.AtomicInteger

/**
 * Toques próprios do Tela Fácil, sintetizados pelo próprio app em amplitude
 * máxima (bem alto para idosos) — nenhum áudio de terceiros e nenhum arquivo.
 *
 * Respeita o aparelho: não altera o volume do sistema e não toca em modo
 * silencioso/vibrar. O volume final é o volume de toque definido pelo usuário.
 */
object SeniorRingtoneHelper {

    private const val SAMPLE_RATE = 22050

    // Geração de cada reprodução: só a geração atual pode liberar a própria
    // track/mexer em `playing`. Sem isso, a thread antiga (ao sair do loop)
    // liberava a track nova e matava o toque recém-iniciado (corrida ao
    // trocar de toque na prévia ou alerta de queda durante chamada).
    private val generation = AtomicInteger(0)
    @Volatile
    private var playing = false
    private var track: AudioTrack? = null
    private var thread: Thread? = null

    /** Sequência (frequência Hz, duração ms); frequência 0 = pausa. */
    private fun melodyFor(choice: RingtoneChoice): List<Pair<Int, Int>> = when (choice) {
        RingtoneChoice.CLASSIC -> listOf(
            1568 to 280, 0 to 120, 1568 to 280, 0 to 500,
            1568 to 280, 0 to 120, 1568 to 420, 0 to 600
        )
        RingtoneChoice.BELLS -> listOf(
            1047 to 250, 1319 to 250, 1568 to 250, 2093 to 450,
            0 to 350, 1568 to 250, 2093 to 600, 0 to 500
        )
        RingtoneChoice.ALERT -> List(4) { listOf(988 to 220, 1319 to 220) }.flatten() +
            listOf(0 to 500)
    }

    /** Toca o toque escolhido em loop (chamada recebida). */
    fun startRinging(context: Context) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return // silencioso/vibrar do aparelho manda
        }
        if (playing) return // já tocando; não reinicia a cada updateUI
        play(SeniorPrefs.getRingtoneChoice(context), loop = true)
    }

    /** Prévia única nas Configurações / alerta de queda (não entra em loop). */
    fun preview(context: Context, choice: RingtoneChoice) {
        play(choice, loop = false)
    }

    @Synchronized
    private fun play(choice: RingtoneChoice, loop: Boolean) {
        val myGeneration = generation.incrementAndGet()
        releaseTrack()
        val samples = synthesize(melodyFor(choice))
        playing = true
        thread = Thread playback@{
            try {
                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                synchronized(this@SeniorRingtoneHelper) {
                    if (generation.get() != myGeneration) {
                        // Outra reprodução assumiu antes de esta track nascer.
                        try { audioTrack.release() } catch (_: Exception) {}
                        return@playback
                    }
                    track = audioTrack
                }
                audioTrack.write(samples, 0, samples.size)
                if (loop) {
                    audioTrack.setLoopPoints(0, samples.size, -1)
                }
                audioTrack.setVolume(1.0f)
                audioTrack.play()
                // Aguarda o fim (ou o stop) para liberar os recursos
                val durationMs = samples.size * 1000L / SAMPLE_RATE
                var waited = 0L
                while (generation.get() == myGeneration && playing &&
                    (loop || waited < durationMs + 200)) {
                    Thread.sleep(100)
                    waited += 100
                }
            } catch (_: Exception) {
                // Sem áudio disponível: segue sem toque, sem derrubar o app
            } finally {
                synchronized(this@SeniorRingtoneHelper) {
                    if (generation.get() == myGeneration) {
                        releaseTrack()
                        playing = false
                    }
                }
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun stop() {
        generation.incrementAndGet()
        playing = false
        releaseTrack()
        thread = null
    }

    private fun releaseTrack() {
        try {
            track?.stop()
        } catch (_: Exception) {
        }
        try {
            track?.release()
        } catch (_: Exception) {
        }
        track = null
    }

    /** Onda senoidal com harmônicos, normalizada em amplitude máxima. */
    private fun synthesize(melody: List<Pair<Int, Int>>): ShortArray {
        val total = melody.sumOf { SAMPLE_RATE * it.second / 1000 }
        val out = ShortArray(total)
        var index = 0
        for ((freq, durationMs) in melody) {
            val count = SAMPLE_RATE * durationMs / 1000
            for (i in 0 until count) {
                if (freq > 0) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val envelope = min(1.0, i / (SAMPLE_RATE * 0.01)) *
                        min(1.0, (count - i) / (SAMPLE_RATE * 0.03))
                    val value = (sin(2 * PI * freq * t) +
                        0.35 * sin(4 * PI * freq * t) +
                        0.12 * sin(6 * PI * freq * t)) / 1.47
                    out[index] = (Short.MAX_VALUE * 0.95 * envelope * value).toInt().toShort()
                }
                index++
            }
        }
        return out
    }
}
