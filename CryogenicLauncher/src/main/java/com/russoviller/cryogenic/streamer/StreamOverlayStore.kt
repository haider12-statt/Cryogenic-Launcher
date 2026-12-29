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

package com.russoviller.cryogenic.streamer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.russoviller.cryogenic.live.LiveClient
import com.russoviller.cryogenic.setting.AllSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Uma sobreposição do modo streamer (página web transparente: meta de doações, alertas, LivePix...).
 *
 * Funciona como uma fonte de navegador do OBS: a página é montada num tamanho fixo
 * ([pageW] x [pageH]) e nunca muda de layout; na tela aparece só o recorte escolhido
 * ([cropL]..[cropR], [cropT]..[cropB], frações da página), ampliado ou reduzido sem distorcer.
 * Posição ([x], [y]) e largura ([w]) são frações da tela; a altura sai da proporção do recorte.
 */
@Serializable
data class StreamOverlay(
    val url: String = "",
    val enabled: Boolean = false,
    val opacity: Int = 100,
    val x: Float = 0f,
    val y: Float = 0f,
    val w: Float = 0.3f,
    val h: Float = 0.2f,
    val pageW: Int = 1280,
    val pageH: Int = 720,
    val cropL: Float = 0f,
    val cropT: Float = 0f,
    val cropR: Float = 1f,
    val cropB: Float = 1f,
    /** só quem assiste a live vê (ver StreamLiveOnly) */
    val liveOnly: Boolean = false,
    /** o lugar dele na live em pé (frações do vídeo 9:16); [tw] negativo = ainda não foi posto, vai para o lugar inicial */
    val tx: Float = 0f,
    val ty: Float = 0f,
    val tw: Float = -1f,
    /** na live em pé: aparece também na tela da pessoa, no lugar que ele tem deitado (ver StreamLiveOnly.twin) */
    val tallPhone: Boolean = false
) {
    /** Tamanho do recorte, em pixels da página. */
    val cropWidth: Float get() = (cropR - cropL) * pageW
    val cropHeight: Float get() = (cropB - cropT) * pageH

    /** Altura na tela (fração), para a largura [w] numa tela [screenW] x [screenH]. */
    fun heightOn(screenW: Float, screenH: Float): Float =
        if (screenH <= 0f || cropWidth <= 0f) h else w * screenW * cropHeight / cropWidth / screenH
}

/** Estado das sobreposições no processo do jogo (lido e salvo nos ajustes). */
object StreamOverlayStore {
    const val COUNT = 5
    const val MIN_SIZE = 0.06f
    const val MIN_CROP = 0.04f

    /** Tamanhos de página (como a resolução de uma fonte de navegador do OBS). */
    val pageSizes = listOf(1920 to 1080, 1280 to 720, 800 to 600, 800 to 300, 600 to 150)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Posições iniciais: um canto da tela para cada uma, e a última no meio de cima. */
    val defaults = listOf(
        StreamOverlay(x = 0.02f, y = 0.04f, w = 0.30f, h = 0.18f),
        StreamOverlay(x = 0.68f, y = 0.04f, w = 0.30f, h = 0.18f),
        StreamOverlay(x = 0.02f, y = 0.66f, w = 0.30f, h = 0.28f),
        StreamOverlay(x = 0.68f, y = 0.66f, w = 0.30f, h = 0.28f),
        StreamOverlay(x = 0.35f, y = 0.04f, w = 0.30f, h = 0.18f)
    )

    val slots = mutableStateListOf<StreamOverlay>()
    var volume by mutableIntStateOf(100)
        private set

    /**
     * Muda quando o processo das páginas (WebView) morre: as sobreposições são recriadas com ele.
     * Sem tratar isso o Android fecha o jogo junto, sem log nenhum.
     */
    var rendererEpoch by mutableIntStateOf(0)
        private set

    /** Processo das páginas morreu vezes demais: os widgets ficam pausados até reabrir o jogo. */
    var rendererPaused by mutableStateOf(false)
        private set

    private var rendererRestarts = 0
    private var lastRendererGone = 0L

    /** Chamado (na thread principal) quando o processo das páginas morreu. */
    fun onRendererGone(context: android.content.Context) {
        val now = android.os.SystemClock.uptimeMillis()
        //todas as páginas avisam da mesma queda: conta uma vez só
        if (now - lastRendererGone < 1500L) return
        lastRendererGone = now
        if (rendererRestarts >= 2) {
            if (!rendererPaused) {
                rendererPaused = true
                runCatching {
                    com.russoviller.cryogenic.utils.CryoToast.makeText(context, context.getString(com.russoviller.cryogenic.R.string.cryo_stream_widgets_paused), android.widget.Toast.LENGTH_LONG).show()
                }
            }
            return
        }
        rendererRestarts++
        //dá um tempo para a memória se recuperar antes de abrir as páginas de novo
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ rendererEpoch++ }, 2500L)
    }

    /** Tela de ajuste de posição aberta. */
    var editing by mutableStateOf(false)

    /** Sobreposição sendo recortada (null = nenhuma). */
    var cropping by mutableStateOf<Int?>(null)

    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val saved = runCatching {
            json.decodeFromString<List<StreamOverlay>>(AllSettings.cryoStreamOverlays.getValue())
        }.getOrNull().orEmpty()
        slots.put((0 until COUNT).map { i -> saved.getOrNull(i)?.let(::sanitize) ?: defaults[i] })
        volume = runCatching { AllSettings.cryoStreamOverlayVolume.getValue() }.getOrDefault(100).coerceIn(0, 100)
    }

    /** Lê de novo o que está guardado: outro processo (jogo, launcher ou o serviço da live) pode ter mudado. */
    fun refresh() { if (loaded) { loaded = false; ensureLoaded() } }

    private fun sanitize(o: StreamOverlay): StreamOverlay {
        val w = o.w.coerceIn(MIN_SIZE, 1f)
        val l = o.cropL.coerceIn(0f, 1f - MIN_CROP)
        val t = o.cropT.coerceIn(0f, 1f - MIN_CROP)
        return o.copy(
            opacity = o.opacity.coerceIn(0, 100),
            w = w,
            x = o.x.coerceIn(0f, 1f - w),
            y = o.y.coerceIn(0f, 0.98f),
            pageW = o.pageW.coerceIn(200, 2560),
            pageH = o.pageH.coerceIn(100, 1600),
            cropL = l,
            cropT = t,
            cropR = o.cropR.coerceIn(l + MIN_CROP, 1f),
            cropB = o.cropB.coerceIn(t + MIN_CROP, 1f),
            tw = if (o.tw < 0f) -1f else o.tw.coerceIn(MIN_SIZE, 1f)
        )
    }

    /** Mantém a sobreposição inteira dentro da tela (a altura depende da tela). */
    fun fitToScreen(o: StreamOverlay, screenW: Float, screenH: Float): StreamOverlay {
        var w = o.w
        var h = o.copy(w = w).heightOn(screenW, screenH)
        if (h > 1f) {
            w *= 1f / h
            h = 1f
        }
        return o.copy(w = w, h = h, x = o.x.coerceIn(0f, 1f - w), y = o.y.coerceIn(0f, (1f - h).coerceAtLeast(0f)))
    }

    fun update(index: Int, save: Boolean = true, change: (StreamOverlay) -> StreamOverlay) {
        ensureLoaded()
        slots[index] = sanitize(change(slots[index]))
        if (save) save()
    }

    /** Está ligado e tem um link que dá para abrir. */
    fun shows(o: StreamOverlay): Boolean = o.enabled && normalizeUrl(o.url) != null

    /** Esvazia o widget (o lugar dele na tela continua guardado). */
    fun clear(index: Int) = update(index) { StreamOverlay(x = it.x, y = it.y, w = it.w, tx = it.tx, ty = it.ty, tw = it.tw) }

    /** Abre a página de novo (ela travou, ou a pessoa mudou alguma coisa no site). */
    fun reload(index: Int) { reloadHere(index); LiveClient.overlaysChanged(index) }
    internal fun reloadHere(index: Int) { reloads[index] = (reloads[index] ?: 0) + 1 }
    val reloads = androidx.compose.runtime.mutableStateMapOf<Int, Int>()

    fun changeVolume(value: Int) {
        volume = value.coerceIn(0, 100)
        AllSettings.cryoStreamOverlayVolume.save(volume)
        LiveClient.overlaysChanged()
    }

    fun resetPositions() {
        for (i in 0 until COUNT) {
            val d = defaults[i]
            slots[i] = slots[i].copy(x = d.x, y = d.y, w = d.w)
        }
        save()
    }

    fun save() {
        AllSettings.cryoStreamOverlays.save(json.encodeToString(slots.toList()))
        LiveClient.overlaysChanged()
    }

    /** Link utilizável (com https:// quando faltar), ou null se estiver vazio/inválido. */
    fun normalizeUrl(raw: String): String? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        val withScheme = if (s.startsWith("http://", true) || s.startsWith("https://", true)) s else "https://$s"
        return withScheme.takeIf { android.util.Patterns.WEB_URL.matcher(it).find() }
    }
}

/** Troca só o que mudou (o que ficou igual não é montado de novo). */
internal fun <T> androidx.compose.runtime.snapshots.SnapshotStateList<T>.put(all: List<T>) {
    if (size != all.size) { clear(); addAll(all) } else all.forEachIndexed { i, v -> if (this[i] != v) this[i] = v }
}
