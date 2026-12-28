package com.telafacil.launcher.utils

import android.content.Context
import android.media.MediaPlayer
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.telafacil.launcher.R
import java.text.Normalizer
import java.util.Locale

/**
 * Configures Android TextToSpeech with the clearest, most natural pt-BR voice
 * available on the device, and plays warm pre-generated neural voice clips
 * from res/raw/ for known static menus, buttons, and prompts.
 */
object SeniorTtsHelper {

    @Volatile
    private var activePlayer: MediaPlayer? = null

    private val PHRASE_RAW_MAP: Map<String, Int> by lazy {
        mapOf(
            "telefone" to R.raw.voice_menu_telefone,
            "favoritos" to R.raw.voice_menu_favoritos,
            "mensagens" to R.raw.voice_menu_mensagens,
            "camera" to R.raw.voice_menu_camera,
            "remedios" to R.raw.voice_menu_remedios,
            "aplicativos" to R.raw.voice_menu_aplicativos,
            "apps" to R.raw.voice_menu_aplicativos,
            "sms" to R.raw.voice_menu_sms,
            "lupa" to R.raw.voice_menu_lupa,
            "lanterna" to R.raw.voice_menu_lanterna,
            "galeria" to R.raw.voice_menu_galeria,
            "configuracoes" to R.raw.voice_menu_configuracoes,
            "adicionar atalho" to R.raw.voice_menu_adicionar_atalho,
            "sos" to R.raw.voice_menu_sos,
            "agenda" to R.raw.voice_menu_agenda,
            "ajustes" to R.raw.voice_menu_ajustes,
            "ligar" to R.raw.voice_menu_ligar,
            "contatos" to R.raw.voice_menu_contatos,
            "whatsapp" to R.raw.voice_menu_whatsapp,
            "pagina 1" to R.raw.voice_page_1,
            "pagina 2" to R.raw.voice_page_2,
            "pagina 3" to R.raw.voice_page_3,
            "pagina 4" to R.raw.voice_page_4,
            "lanterna ligada" to R.raw.voice_flashlight_on,
            "lanterna desligada" to R.raw.voice_flashlight_off,
            "segure para pedir ajuda" to R.raw.voice_sos_hold,
            "assistente do google nao disponivel neste aparelho" to R.raw.voice_assistant_unavailable,
            "apagado" to R.raw.voice_dialer_deleted,
            "numero recuperado" to R.raw.voice_dialer_undone,
            "numero incompleto confira e tente de novo" to R.raw.voice_dialer_invalid,
            "para apagar segure o x por mais de 5 segundos" to R.raw.voice_shortcut_hold_delete,
            "atalho removido" to R.raw.voice_shortcut_deleted,
            "a pagina 3 esta cheia apague um atalho para adicionar outro" to R.raw.voice_shortcut_page_full,
            "desmarcar medicamento" to R.raw.voice_med_undo,
            "0" to R.raw.voice_digit_0,
            "1" to R.raw.voice_digit_1,
            "2" to R.raw.voice_digit_2,
            "3" to R.raw.voice_digit_3,
            "4" to R.raw.voice_digit_4,
            "5" to R.raw.voice_digit_5,
            "6" to R.raw.voice_digit_6,
            "7" to R.raw.voice_digit_7,
            "8" to R.raw.voice_digit_8,
            "9" to R.raw.voice_digit_9,
            "asterisco" to R.raw.voice_digit_star,
            "jogo da velha" to R.raw.voice_digit_hash,
            "mais" to R.raw.voice_digit_plus,
            "pedido de ajuda cancelado" to R.raw.voice_sos_cancelled,
            "teste de emergencia concluido com sucesso nenhuma ligacao real foi feita" to R.raw.voice_sos_test_done
        )
    }

    internal fun normalizePhrase(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun speak(
        context: Context,
        tts: TextToSpeech?,
        isTtsReady: Boolean,
        text: String,
        utteranceId: String = "abb_${System.currentTimeMillis()}"
    ) {
        val key = normalizePhrase(text)
        val rawRes = PHRASE_RAW_MAP[key]
        if (rawRes != null && playRawClip(context, rawRes, tts)) {
            return
        }
        stopRawClip()
        if (isTtsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }
    }

    private fun playRawClip(context: Context, rawRes: Int, tts: TextToSpeech?): Boolean {
        return try {
            tts?.stop()
            stopRawClip()
            val player = MediaPlayer.create(context.applicationContext, rawRes) ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    val rate = SeniorPrefs.getVoiceRate(context).coerceIn(0.75f, 1.25f)
                    player.playbackParams = player.playbackParams.setSpeed(rate)
                } catch (_: Exception) {
                    // Keep default 1.0x speed if device rejects PlaybackParams
                }
            }
            player.setOnCompletionListener { mp ->
                mp.release()
                if (activePlayer === mp) activePlayer = null
            }
            player.setOnErrorListener { mp, _, _ ->
                mp.release()
                if (activePlayer === mp) activePlayer = null
                true
            }
            activePlayer = player
            player.start()
            true
        } catch (_: Exception) {
            stopRawClip()
            false
        }
    }

    fun stopRawClip() {
        try {
            activePlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        } catch (_: Exception) {}
        activePlayer = null
    }

    fun scoreVoiceName(name: String?, localeTag: String?, isNetwork: Boolean, quality: Int): Int {
        val lang = (localeTag ?: "").lowercase(Locale.ROOT)
        if (!lang.startsWith("pt")) return -1

        var score = if (lang == "pt-br" || lang == "pt_br") 100 else 20
        val lower = (name ?: "").lowercase(Locale.ROOT)
        if (lower.contains("neural") || lower.contains("natural") || lower.contains("wavenet")) score += 80
        if (lower.contains("pt-br-x-ptd") || lower.contains("pt-br-x-pte") || lower.contains("pt-br-x-afs")) score += 45
        if (isNetwork) score += 20
        if (quality >= Voice.QUALITY_HIGH) score += 35
        if (lower.contains("espeak") || lower.contains("compact")) score -= 60
        return score
    }

    fun configureBestPortugueseVoice(context: Context, tts: TextToSpeech?): Boolean {
        if (tts == null) return false
        val ptBr = Locale("pt", "BR")
        val langResult = tts.setLanguage(ptBr)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            return false
        }

        try {
            val bestVoice = tts.voices
                ?.map { voice ->
                    val tag = voice.locale?.toLanguageTag() ?: ""
                    voice to scoreVoiceName(voice.name, tag, voice.isNetworkConnectionRequired, voice.quality)
                }
                ?.filter { it.second >= 0 }
                ?.maxByOrNull { it.second }
                ?.first

            if (bestVoice != null) {
                tts.voice = bestVoice
            }
        } catch (_: Exception) {
            // Keep default pt-BR voice if device vendor does not expose voices list
        }

        tts.setPitch(1.0f)
        tts.setSpeechRate(SeniorPrefs.getVoiceRate(context))
        return true
    }
}
