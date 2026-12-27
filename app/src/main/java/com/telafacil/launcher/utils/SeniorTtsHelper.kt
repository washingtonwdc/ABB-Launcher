package com.telafacil.launcher.utils

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/**
 * Configures Android TextToSpeech with the clearest, most natural pt-BR voice
 * available on the device and applies the user's preferred speech rate.
 */
object SeniorTtsHelper {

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
