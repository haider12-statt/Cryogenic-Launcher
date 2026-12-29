/*
 * Cryogenic Launcher
 * Copyright (C) 2026 RussoViller
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 *
 * Additional terms under Section 7 of the License: see RVCLapk1.2.md, Section 3.
 */

package com.russoviller.cryogenic.assistant.voice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.icu.util.ULocale
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.assistant.Lang
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * O ouvido dela: a pessoa fala, o texto aparece na hora e, quando ela para de falar ([HearingPace]), a mensagem vai sozinha.
 *
 * Quem entende a fala é o reconhecimento de voz do próprio aparelho. Muitos deles encerram a escuta antes da hora, numa pausa curta;
 * aí ela volta a ouvir e junta os pedaços, e só o nosso relógio decide quando acabou. Se o serviço padrão não funcionar, tenta os
 * outros do sistema. Tudo aqui roda na thread principal, como o Android exige.
 */
object HyokaEar {
    private const val TAG = "HyokaEar"
    /** faltando menos que isto não vale a pena abrir a escuta de novo */
    private const val REOPEN_MIN = 450L
    /** quanto espera pelo texto final depois de fechar o microfone */
    private const val LAST_WORDS = 1_000L

    var listening by mutableStateOf(false); private set
    /** o que ela entendeu até agora */
    var text by mutableStateOf(""); private set
    /** volume da voz, de 0 a 1 */
    var level by mutableFloatStateOf(0f); private set
    /** de 1 a 0: quanto falta para enviar, depois que a pessoa parou de falar */
    var left by mutableFloatStateOf(1f); private set

    private class Engine(val service: ComponentName?, val offline: Boolean = false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val pace = HearingPace()
    private var app: Context? = null
    private var recognizer: SpeechRecognizer? = null
    private var engines: List<Engine> = emptyList()
    private var engine = 0
    private var tries = 0
    private var session = 0
    private var open = false
    private var closingAt = 0L
    private var done = ""
    private var partial = ""
    private var loud = 0f
    private var clock: Job? = null
    private var reopen: Job? = null
    private var onDone: ((String) -> Unit)? = null
    private var onFail: ((Int) -> Unit)? = null

    /** [onDone]: a pessoa terminou de falar (em branco = não falou nada). [onFail]: não deu para ouvir, com o motivo em texto. */
    fun start(context: Context, onDone: (String) -> Unit, onFail: (Int) -> Unit) {
        stop()
        val c = context.applicationContext; app = c
        engines = runCatching { engines(c) }.onFailure { Logger.warning(TAG, "Speech services unavailable", it) }.getOrDefault(emptyList())
        if (engines.isEmpty()) { onFail(R.string.cryo_ear_none); return }
        this.onDone = onDone; this.onFail = onFail
        engine = 0; tries = 0; done = ""; partial = ""; text = ""; loud = 0f; level = 0f; left = 1f; closingAt = 0L
        pace.start(now()); listening = true
        listen(fresh = true)
        clock = scope.launch { while (listening) { delay(50); tick() } }
    }

    /** Para de ouvir sem enviar; o que já foi entendido continua em [text]. */
    fun stop() {
        session++; open = false; listening = false; closingAt = 0L
        clock?.cancel(); clock = null; reopen?.cancel(); reopen = null; onDone = null; onFail = null
        close(); level = 0f; left = 1f
    }

    /** Envia agora, sem esperar o silêncio. */
    fun sendNow() { if (listening && closingAt == 0L) lastWords() }

    private fun now() = SystemClock.elapsedRealtime()
    private fun close() { recognizer?.let { r -> runCatching { r.cancel() }; runCatching { r.destroy() } }; recognizer = null }

    private fun tick() {
        val t = now()
        level += (loud - level) * 0.35f
        left = if (closingAt != 0L) 0f else pace.left(t)
        when {
            closingAt != 0L -> if (t - closingAt > LAST_WORDS) { keep(partial); finish() }
            pace.finished(t) -> lastWords()
            pace.nobody(t) -> finish()
        }
    }

    /** fecha o microfone e espera um instante pelo texto final */
    private fun lastWords() {
        reopen?.cancel(); reopen = null
        if (!open) { finish(); return }
        closingAt = now()
        runCatching { recognizer?.stopListening() }.onFailure { keep(partial); finish() }
    }

    private fun finish() { val said = text.trim(); val tell = onDone; stop(); tell?.invoke(said) }
    private fun fail(@StringRes why: Int) { val tell = onFail; stop(); tell?.invoke(why) }

    /** guarda o que esta escuta entendeu */
    private fun keep(heard: String) { done = join(done, heard); partial = ""; show() }
    private fun show() { text = join(done, partial); pace.heard(text, now()) }
    private fun join(a: String, b: String) = if (a.isBlank()) b.trim() else if (b.isBlank()) a else a + (if (Lang.now == Lang.ZH) "" else " ") + b.trim()

    /** O serviço encerrou a escuta: continua ouvindo enquanto a pessoa ainda pode falar. */
    private fun next() {
        open = false
        if (closingAt != 0L) { finish(); return }
        if (pace.talked && pace.remaining(now()) < REOPEN_MIN) return
        again(60L, fresh = false)
    }
    private fun again(wait: Long, fresh: Boolean) { reopen?.cancel(); reopen = scope.launch { delay(wait); if (listening && closingAt == 0L) listen(fresh) } }

    private fun listen(fresh: Boolean) {
        val c = app ?: return; val mine = ++session
        try {
            if (fresh || recognizer == null) { close(); recognizer = create(c, engines[engine]) }
            val r = recognizer ?: return
            r.setRecognitionListener(Listener(mine)); r.startListening(request(c)); open = true
        } catch (e: Exception) { Logger.warning(TAG, "Could not start listening", e); trouble(SpeechRecognizer.ERROR_CLIENT) }
    }

    private fun create(c: Context, e: Engine): SpeechRecognizer = when {
        e.offline && Build.VERSION.SDK_INT >= 31 -> SpeechRecognizer.createOnDeviceSpeechRecognizer(c)
        e.service != null -> SpeechRecognizer.createSpeechRecognizer(c, e.service)
        else -> SpeechRecognizer.createSpeechRecognizer(c)
    }

    private fun request(c: Context) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag(Lang.localized(c).resources.configuration.locales[0]))
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, c.packageName)
        //nem todo serviço obedece; os que obedecem não cortam a pessoa no meio de uma pausa
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, HearingPace.SILENCE)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, HearingPace.SILENCE)
    }

    /** O serviço quer língua e país ("pt" sozinho não basta): completa com o país mais comum daquela língua. */
    internal fun tag(locale: Locale): String {
        val full = ULocale.addLikelySubtags(ULocale.forLocale(locale))
        val country = locale.country.ifEmpty { full.country }
        return Locale.Builder().setLanguage(full.language).setRegion(country).build().toLanguageTag()
    }

    /** O padrão do aparelho, depois os outros serviços do sistema (os do Google primeiro) e, por último, o que funciona sem internet. */
    private fun engines(c: Context): List<Engine> {
        val pm = c.packageManager
        val found = pm.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0).mapNotNull { it.serviceInfo }
        val chosen = runCatching { android.provider.Settings.Secure.getString(c.contentResolver, "voice_recognition_service") }.getOrNull()?.let { ComponentName.unflattenFromString(it) }
        //só os que vieram com o aparelho: a voz da pessoa não vai para um app qualquer
        val others = found.filter { it.exported && it.enabled && systemApp(pm, it.packageName) }.map { ComponentName(it.packageName, it.name) }.filter { it != chosen }.sortedBy { if (it.packageName.startsWith("com.google.")) 0 else 1 }
        return buildList {
            if (SpeechRecognizer.isRecognitionAvailable(c)) add(Engine(null))
            others.forEach { add(Engine(it)) }
            if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(c)) add(Engine(null, offline = true))
        }
    }
    private fun systemApp(pm: PackageManager, name: String): Boolean = runCatching {
        pm.getApplicationInfo(name, 0).flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    }.getOrDefault(false)

    private fun trouble(code: Int) {
        open = false
        if (closingAt != 0L) { keep(partial); finish(); return }
        when (code) {
            //pausa ou silêncio: não é erro, continua ouvindo
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> { keep(partial); next(); return }
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> if (app?.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { fail(R.string.cryo_ear_permission); return }
        }
        Logger.warning(TAG, "Speech recognition error $code (service $engine of ${engines.size})")
        //já entendeu alguma coisa: não perde, e envia quando o silêncio acabar
        keep(partial)
        if (pace.talked) { if (tries++ < 2) again(250L, fresh = true); return }
        val net = code == SpeechRecognizer.ERROR_NETWORK || code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || code == SpeechRecognizer.ERROR_SERVER
        val passing = code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || code == SpeechRecognizer.ERROR_CLIENT || code == SpeechRecognizer.ERROR_AUDIO
        when {
            passing && tries < 1 -> { tries++; again(300L, fresh = true) }
            engine < engines.lastIndex -> { engine++; tries = 0; pace.start(now()); again(80L, fresh = true) }
            net -> fail(R.string.cryo_ear_network)
            code == SpeechRecognizer.ERROR_AUDIO -> fail(R.string.cryo_ear_busy)
            else -> fail(R.string.cryo_ear_none)
        }
    }

    private class Listener(private val mine: Int) : RecognitionListener {
        private val now get() = mine == session && listening
        private fun best(b: Bundle?): String = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        override fun onReadyForSpeech(params: Bundle?) { if (now) tries = 0 }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) { if (now) loud = ((rmsdB + 1f) / 11f).coerceIn(0f, 1f) }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { if (now) loud = 0f }
        override fun onPartialResults(partialResults: Bundle?) { if (!now) return; val b = best(partialResults); if (b.isNotBlank()) { partial = b; show() } }
        override fun onResults(results: Bundle?) { if (!now) return; keep(best(results).ifBlank { partial }); next() }
        override fun onError(error: Int) { if (now) trouble(error) }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
