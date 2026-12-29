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

import android.content.res.Resources
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.live.LiveClient
import com.russoviller.cryogenic.live.LiveConfigStore
import com.russoviller.cryogenic.live.LiveOrientation
import com.russoviller.cryogenic.live.LiveOverlays
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.cryoBackground
import com.russoviller.cryogenic.ui.components.cryoGradient
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * O editor de Overlay: a live inteira na tela, no formato deitado (16:9) ou em pé (9:16, o padrão do TikTok), com tudo o que a pessoa
 * tem em volta. O mesmo no jogo e no launcher.
 */
object StreamFormatEditor {
    /** escolhendo o formato */
    var choosing by mutableStateOf(false)
        private set
    /** o formato aberto (null = nenhum) */
    var tall by mutableStateOf<Boolean?>(null)
        private set
    val open: Boolean get() = choosing || tall != null

    fun choose() { choosing = true }
    fun edit(tall: Boolean) { this.tall = tall; choosing = false }
    fun close() {
        choosing = false; tall = null
        StreamOverlayStore.cropping = null; StreamExtrasStore.croppingImage = null
    }
}

/** Fica por cima de tudo; não mostra nada com o editor fechado. */
@Composable
fun StreamFormatEditorHost(modifier: Modifier = Modifier) {
    if (!StreamFormatEditor.open) return
    val context = LocalContext.current
    LaunchedEffect(Unit) { LiveConfigStore.reload(context) }
    StreamOverlayStore.ensureLoaded(); StreamExtrasStore.ensureLoaded()
    val tall = StreamFormatEditor.tall
    if (tall == null) FormatChooser(modifier) else FormatEditor(modifier, tall)
}

// ------------------------------------------------------------------------------------------- escolha do formato

@Composable
private fun FormatChooser(modifier: Modifier) {
    val ice = CryoGlassColors.Ice
    Box(modifier.background(Color.Black.copy(alpha = 0.72f)).clickable(indication = null, interactionSource = null) { StreamFormatEditor.close() }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(16.dp).widthIn(max = 560.dp).clip(RoundedCornerShape(26.dp)).background(Brush.verticalGradient(listOf(CryoGlassColors.Navy, CryoGlassColors.Deep)))
                .border(1.dp, ice.copy(alpha = 0.45f), RoundedCornerShape(26.dp)).clickable(indication = null, interactionSource = null) {}.verticalScroll(rememberScrollState()).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(stringResource(R.string.cryo_stream_editor_pick), color = Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FormatCard(Modifier.weight(1f), false, stringResource(R.string.cryo_stream_format_wide), stringResource(R.string.cryo_stream_format_wide_note))
                FormatCard(Modifier.weight(1f), true, stringResource(R.string.cryo_stream_format_tall), stringResource(R.string.cryo_stream_format_tall_note))
            }
        }
    }
}

@Composable
private fun FormatCard(modifier: Modifier, tall: Boolean, title: String, note: String) {
    val ice = CryoGlassColors.Ice; val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(Color.Black.copy(alpha = 0.3f)).border(1.5.dp, ice.copy(alpha = 0.45f), shape).clickable { StreamFormatEditor.edit(tall) }.padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(width = 180.dp, height = 122.dp), contentAlignment = Alignment.Center) {
            //o vídeo com a tela do jogo no lugar dela
            val video = RoundedCornerShape(9.dp)
            if (tall) Box(Modifier.size(width = 68.dp, height = 121.dp).clip(video).background(Color.Black).border(1.5.dp, ice, video), contentAlignment = Alignment.Center) {
                Box(Modifier.align(Alignment.TopCenter).padding(top = 9.dp).size(width = 50.dp, height = 24.dp).clip(CircleShape).background(OnAir.copy(alpha = 0.75f)))
                Box(Modifier.fillMaxWidth().size(width = 68.dp, height = 31.dp).cryoBackground(cryoGradient()))
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp).size(width = 50.dp, height = 24.dp).clip(CircleShape).background(CryoGlassColors.Aurora.copy(alpha = 0.75f)))
            } else Box(Modifier.size(width = 178.dp, height = 100.dp).clip(video).background(Color.Black).border(1.5.dp, ice, video), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 178.dp, height = 80.dp).cryoBackground(cryoGradient()))
                Box(Modifier.align(Alignment.TopStart).padding(start = 9.dp, top = 17.dp).size(width = 46.dp, height = 15.dp).clip(CircleShape).background(OnAir.copy(alpha = 0.85f)))
                Box(Modifier.align(Alignment.BottomEnd).padding(end = 9.dp, bottom = 17.dp).size(width = 38.dp, height = 15.dp).clip(CircleShape).background(CryoGlassColors.Deep.copy(alpha = 0.6f)))
            }
        }
        Text(title, color = Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Text(note, color = CryoGlassColors.Frost.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
    }
}

// ------------------------------------------------------------------------------------------- editor

@Composable
private fun FormatEditor(modifier: Modifier, tall: Boolean) {
    val picker = rememberStreamImagePicker(onImported = { Studio.image = it; Studio.tab = 1 })
    var upright by remember { mutableStateOf(false) }
    fun crop(i: Int?) { if (Studio.tab == 0) StreamOverlayStore.cropping = i else StreamExtrasStore.croppingImage = i }
    Box(modifier.background(Brush.verticalGradient(listOf(CryoGlassColors.Navy, CryoGlassColors.Deep))).clickable(indication = null, interactionSource = null) {}) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            EditorBar(tall, upright) { upright = !upright }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val left = if (maxWidth > 760.dp) 172.dp else 140.dp; val right = if (maxWidth > 760.dp) 288.dp else 236.dp
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.width(left).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        KindTabs()
                        key(Studio.tab) {
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                when (Studio.tab) { 0 -> LinkList(false); 1 -> ImageList(false, picker); else -> TextList(false) }
                            }
                        }
                    }
                    EditorCanvas(Modifier.weight(1f).fillMaxHeight(), tall, upright)
                    key(Studio.tab, tall) {
                        Column(Modifier.width(right).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            when (Studio.tab) { 0 -> LinkDetail(tall, ::crop); 1 -> ImageDetail(picker, tall, ::crop); else -> TextDetail(tall, ::crop) }
                            if (tall && Studio.tab != 0) Text(stringResource(R.string.cryo_stream_tall_note), color = CryoGlassColors.Frost.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        StreamOverlayStore.cropping?.let { OverlayCropEditor(Modifier.fillMaxSize(), it) }
        StreamExtrasStore.croppingImage?.let { ImageCropEditor(Modifier.fillMaxSize(), it) }
    }
}

@Composable
private fun EditorBar(tall: Boolean, upright: Boolean, onUpright: () -> Unit) {
    val context = LocalContext.current; val ice = CryoGlassColors.Ice
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.cryo_stream_editor_title), Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        //a live está no outro formato: o que for montado aqui só apareceria depois de trocar
        val liveTall = StreamLiveOnly.tall
        if (liveTall != tall && !LiveClient.active) BarPill(stringResource(R.string.cryo_stream_editor_use, if (tall) "9:16" else "16:9"), OnAir, false) {
            LiveConfigStore.update(context) { it.copy(orientation = if (tall) LiveOrientation.PORTRAIT else LiveOrientation.LANDSCAPE) }
        }
        BarPill(stringResource(R.string.cryo_stream_editor_upright), ice, upright, onClick = onUpright)
        Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).border(1.dp, ice.copy(alpha = 0.3f), CircleShape).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (t in listOf(false, true)) Row(
                Modifier.clip(CircleShape).then(if (t == tall) Modifier.cryoBackground(cryoGradient()) else Modifier).clickable { StreamFormatEditor.edit(t) }.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val ink = if (t == tall) CryoGlassColors.Deep else Color.White
                Icon(painterResource(R.drawable.ic_cryo_phone), null, Modifier.size(16.dp).rotate(if (t) 0f else 90f), tint = ink)
                Text(if (t) "9:16" else "16:9", color = ink, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
        Text(
            stringResource(R.string.cryo_stream_done),
            Modifier.clip(CircleShape).background(ice).clickable { StreamFormatEditor.close() }.padding(horizontal = 18.dp, vertical = 9.dp),
            color = CryoGlassColors.Deep, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge, maxLines = 1
        )
    }
}

@Composable
private fun BarPill(label: String, tint: Color, on: Boolean, onClick: () -> Unit) {
    Text(
        label, Modifier.clip(CircleShape).background(tint.copy(alpha = if (on) 0.35f else 0.12f)).border(1.dp, tint.copy(alpha = if (on) 1f else 0.55f), CircleShape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, maxLines = 1
    )
}

@Composable
private fun KindTabs() {
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.25f), CircleShape).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(R.drawable.ic_image_outlined to R.string.cryo_stream_tab_images, R.drawable.ic_link to R.string.cryo_stream_tab_links, R.drawable.ic_text_format to R.string.cryo_stream_tab_texts).forEachIndexed { at, (icon, label) ->
            val tab = intArrayOf(1, 0, 2)[at]; val on = Studio.tab == tab
            Box(Modifier.weight(1f).clip(CircleShape).then(if (on) Modifier.cryoBackground(cryoGradient()) else Modifier).clickable { Studio.tab = tab }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), stringResource(label), Modifier.size(20.dp), tint = if (on) CryoGlassColors.Deep else CryoGlassColors.Ice)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------- a live

/** A live como ela vai sair: o vídeo no formato escolhido, a tela do celular no meio e os overlays no lugar. */
@Composable
private fun EditorCanvas(modifier: Modifier, tall: Boolean, upright: Boolean) {
    val context = LocalContext.current; val density = LocalDensity.current
    val screen = remember { LiveOverlays.screenSize(context) }
    val long = maxOf(screen.x, screen.y).coerceAtLeast(16); val short = minOf(screen.x, screen.y).coerceAtLeast(9)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val ratio = if (tall) 1f / TALL_RATIO else TALL_RATIO
        val vw = minOf(constraints.maxWidth.toFloat(), constraints.maxHeight * ratio); val vh = vw / ratio
        fun px(v: Float) = with(density) { v.toDp() }
        //a tela inteira cabe no meio do vídeo, como o Android faz
        fun fit(r: Float): Pair<Float, Float> = if (r >= ratio) vw to vw / r else vh * r to vh
        val lying = long.toFloat() / short
        val (pw, ph) = fit(if (upright) 1f / lying else lying)
        //deitada, as posições são as da tela do celular; em pé, as do vídeo inteiro
        val (aw, ah) = if (tall) vw to vh else fit(lying)
        val area = Modifier.size(px(aw), px(ah)); val full = if (tall) short else long
        Box(Modifier.size(px(vw), px(vh)).clip(RoundedCornerShape(12.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
            if (tall) Shrunk(area, full) { ExtraItems(Modifier.fillMaxSize(), tall = true, withTexts = false) { true } }
            PhoneScreen(Modifier.size(px(pw), px(ph)), upright)
            Shrunk(area, full) {
                OverlayItems(Modifier.fillMaxSize(), tall = tall, mute = true) { true }
                ExtraItems(Modifier.fillMaxSize(), tall = tall, withImages = !tall) { true }
            }
            Box(area) { Handles(tall, aw, ah, full) }
        }
        Box(Modifier.size(px(vw), px(vh)).border(1.5.dp, CryoGlassColors.Ice.copy(alpha = 0.55f), RoundedCornerShape(12.dp)))
    }
}

@Composable
private fun PhoneScreen(modifier: Modifier, upright: Boolean) {
    Column(
        modifier.background(Brush.verticalGradient(listOf(Color(0xFF4D86B8), Color(0xFF7FB2D6), Color(0xFF4F7E4A)))),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Icon(painterResource(R.drawable.ic_cryo_phone), null, Modifier.size(26.dp).rotate(if (upright) 0f else 90f), tint = Color.White)
        Text(stringResource(if (upright) R.string.cryo_stream_editor_phone else R.string.cryo_stream_editor_game), color = Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
}

/** Monta o conteúdo do tamanho que ele tem no celular ([full] de largura) e encolhe: letras e páginas saem iguais às da live. */
@Composable
private fun Shrunk(modifier: Modifier, full: Int, content: @Composable () -> Unit) {
    Box(modifier.clipToBounds()) {
        PhoneDensity {
            Layout(content = { Box(Modifier.fillMaxSize()) { content() } }, modifier = Modifier.fillMaxSize()) { items, room ->
                val k = room.maxWidth / full.toFloat()
                val inside = items.first().measure(Constraints.fixed(full, (room.maxHeight / k).roundToInt().coerceAtLeast(1)))
                layout(room.maxWidth, room.maxHeight) { inside.placeWithLayer(0, 0) { scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 0f) } }
            }
        }
    }
}

/** A densidade do aparelho, que é a do serviço da live (o app pode estar usando outra na interface dele). */
@Composable
private fun PhoneDensity(content: @Composable () -> Unit) {
    val now = LocalDensity.current; val real = Resources.getSystem().displayMetrics.density
    //quem mede o espaço de fora usa a densidade da tela; só o que está dentro muda
    CompositionLocalProvider(LocalDensity provides Density(if (real > 0f) real else now.density, now.fontScale), content = content)
}

/** As molduras: tocar escolhe, arrastar move, a alça ou dois dedos mudam o tamanho. A escolhida fica por cima. */
@Composable
private fun Handles(tall: Boolean, aw: Float, ah: Float, full: Int) {
    val textSize = remember(tall) { mutableStateMapOf<Int, IntSize>() }
    val texts = StreamExtrasStore.texts; val images = StreamExtrasStore.images; val links = StreamOverlayStore.slots
    data class One(val tab: Int, val index: Int)
    val all = buildList {
        val order = if (tall) images.backToFront() else images.indices.toList()
        order.forEach { if (StreamExtrasStore.shows(images[it])) add(One(1, it)) }
        links.forEachIndexed { i, o -> if (StreamOverlayStore.shows(o)) add(One(0, i)) }
        texts.forEachIndexed { i, t -> if (StreamExtrasStore.shows(t)) add(One(2, i)) }
    }
    val picked = One(Studio.tab, when (Studio.tab) { 0 -> Studio.link; 1 -> Studio.image; else -> Studio.text })
    for (one in all.filter { it != picked } + all.filter { it == picked }) key(one.tab, one.index, tall) {
        val i = one.index
        val box: FloatArray = when (one.tab) {
            0 -> StreamOverlayStore.fitToScreen(links[i].on(tall, i), aw, ah).let { floatArrayOf(it.x * aw, it.y * ah, it.w * aw, it.h * ah) }
            1 -> images[i].on(tall, i).let { if (tall) it else StreamExtrasStore.fitToScreen(it, aw, ah) }.let { floatArrayOf(it.x * aw, it.y * ah, it.w * aw, it.heightOn(aw, ah) * ah) }
            else -> texts[i].on(tall, i).let { floatArrayOf(it.x * aw, it.y * ah, (textSize[i]?.width ?: 0).toFloat(), (textSize[i]?.height ?: 0).toFloat()) }
        }
        if (one.tab == 2) TextRoom(texts[i].on(tall, i), full, aw) { textSize[i] = it }
        val pull = remember { floatArrayOf(0f) }
        fun move(by: Offset) = when (one.tab) {
            0 -> StreamOverlayStore.update(i, save = false) { val a = it.on(tall, i); it.put(tall, StreamOverlayStore.fitToScreen(a.copy(x = a.x + by.x / aw, y = a.y + by.y / ah), aw, ah)) }
            1 -> StreamExtrasStore.updateImage(i, save = false) { val a = it.on(tall, i).let { o -> o.copy(x = o.x + by.x / aw, y = o.y + by.y / ah) }; it.put(tall, if (tall) a.loose() else StreamExtrasStore.fitToScreen(a, aw, ah)) }
            else -> StreamExtrasStore.updateText(i, save = false) {
                val a = it.on(tall, i); val s = textSize[i] ?: IntSize.Zero
                it.put(tall, a.copy(x = (a.x + by.x / aw).coerceIn(0f, (1f - s.width / aw).coerceAtLeast(0f)), y = (a.y + by.y / ah).coerceIn(0f, (1f - s.height / ah).coerceAtLeast(0f))))
            }
        }
        /** [times] = quantas vezes maior */
        fun scale(times: Float) { when (one.tab) {
            0 -> StreamOverlayStore.update(i, save = false) { val a = it.on(tall, i); it.put(tall, StreamOverlayStore.fitToScreen(a.copy(w = (a.w * times).coerceIn(StreamOverlayStore.MIN_SIZE, (1f - a.x).coerceAtLeast(StreamOverlayStore.MIN_SIZE))), aw, ah)) }
            1 -> StreamExtrasStore.updateImage(i, save = false) {
                val a = it.on(tall, i)
                it.put(tall, if (tall) a.copy(w = a.w * times).loose() else StreamExtrasStore.fitToScreen(a.copy(w = (a.w * times).coerceIn(StreamExtrasStore.MIN_SIZE, (1f - a.x).coerceAtLeast(StreamExtrasStore.MIN_SIZE))), aw, ah))
            }
            else -> {
                //a letra muda de 1 em 1: o que sobra fica guardado para o próximo movimento
                val now = texts[i].on(tall, i).size; pull[0] += now * (times - 1f); val steps = pull[0].toInt()
                if (steps != 0) { pull[0] -= steps; StreamExtrasStore.updateText(i, save = false) { val a = it.on(tall, i); it.put(tall, a.copy(size = (a.size + steps).coerceIn(StreamExtrasStore.TEXT_MIN, StreamExtrasStore.TEXT_MAX))) } }
            }
        } }
        fun save() { pull[0] = 0f; when (one.tab) { 0 -> StreamOverlayStore.save(); 1 -> StreamExtrasStore.saveImages(); else -> StreamExtrasStore.saveTexts() } }
        Handle(
            box, aw, ah, selected = one == picked, number = i + 1, label = if (one.tab == 0) WidgetSites.name(links[i].url) else null,
            onPick = { Studio.tab = one.tab; when (one.tab) { 0 -> Studio.link = i; 1 -> Studio.image = i; else -> Studio.text = i } },
            onMove = ::move, onScale = ::scale, onEnd = ::save
        )
    }
}

/** Mede um texto como ele sai na live, já encolhido, sem desenhar nada. */
@Composable
private fun TextRoom(text: StreamText, full: Int, aw: Float, onSize: (IntSize) -> Unit) {
    val k = aw / full
    PhoneDensity {
        Layout(content = { StreamTextView(item = text) }, modifier = Modifier.onSizeChanged(onSize)) { items, _ ->
            val p = items.first().measure(Constraints(maxWidth = full))
            layout((p.width * k).roundToInt(), (p.height * k).roundToInt()) {}
        }
    }
}

@Composable
private fun Handle(box: FloatArray, aw: Float, ah: Float, selected: Boolean, number: Int, label: String?, onPick: () -> Unit, onMove: (Offset) -> Unit, onScale: (Float) -> Unit, onEnd: () -> Unit) {
    val density = LocalDensity.current; val ice = CryoGlassColors.Ice
    val pick by rememberUpdatedState(onPick); val move by rememberUpdatedState(onMove); val scale by rememberUpdatedState(onScale); val end by rememberUpdatedState(onEnd)
    val size by rememberUpdatedState(Offset(box[2].coerceAtLeast(1f), box[3].coerceAtLeast(1f)))
    val line by animateFloatAsState(if (selected) 1f else 0.4f, tween(140), label = "frame")
    fun px(v: Float) = with(density) { v.coerceAtLeast(1f).toDp() }
    Box(
        Modifier.offset { IntOffset(box[0].roundToInt(), box[1].roundToInt()) }
            .wrapContentSize(Alignment.TopStart, unbounded = true)
            .exactly(box[2], box[3])
            .border(if (selected) 2.dp else 1.dp, ice.copy(alpha = line), RoundedCornerShape(8.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false); pick()
                    var moved = false
                    do {
                        val e = awaitPointerEvent(); val zoom = e.calculateZoom(); val pan = e.calculatePan()
                        if (zoom != 1f) { scale(zoom); moved = true }
                        if (pan != Offset.Zero) { move(pan); moved = true }
                        e.changes.forEach { if (it.positionChanged()) it.consume() }
                    } while (e.changes.any { it.pressed })
                    if (moved) end()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        //a página de um alerta fica vazia até ele tocar: o nome diz de quem é a moldura
        if (label != null) Text(label, color = Color.White.copy(alpha = 0.75f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (!selected) return
    //o número e a alça ficam sempre à vista, mesmo com a imagem passando da borda
    val tag = with(density) { 22.dp.toPx() }; val grip = with(density) { 30.dp.toPx() }
    //numa coisa pequena os dois ficam do lado de fora, para não tapar ela
    val tiny = box[3] < grip * 1.6f; val out = if (tiny) tag else 0f; val far = if (tiny) grip * 0.1f else grip / 2f
    Box(
        Modifier.offset { IntOffset((box[0] - out).coerceIn(0f, aw - tag).roundToInt(), (box[1] - out).coerceIn(0f, ah - tag).roundToInt()) }.size(px(tag)).clip(CircleShape).background(CryoGlassColors.Deep.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center
    ) { Text("$number", color = ice, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelSmall) }
    Box(
        Modifier.offset { IntOffset((box[0] + box[2] - far).coerceIn(0f, aw - grip).roundToInt(), (box[1] + box[3] - far).coerceIn(0f, ah - grip).roundToInt()) }
            .size(px(grip)).clip(CircleShape).background(ice)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).consume()
                    var moved = false
                    do {
                        val e = awaitPointerEvent(); val pan = e.calculatePan()
                        //o maior movimento decide quanto cresce ou encolhe
                        val by = if (abs(pan.x / size.x) >= abs(pan.y / size.y)) pan.x / size.x else pan.y / size.y
                        if (by != 0f) { scale((1f + by).coerceIn(0.5f, 2f)); moved = true }
                        e.changes.forEach { it.consume() }
                    } while (e.changes.any { it.pressed })
                    if (moved) end()
                }
            },
        contentAlignment = Alignment.Center
    ) { Text("⤡", color = CryoGlassColors.Deep, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium) }
}

/** Exatamente deste tamanho, mesmo maior que o espaço. */
private fun Modifier.exactly(w: Float, h: Float): Modifier = layout { item, _ ->
    val iw = w.roundToInt().coerceAtLeast(1); val ih = h.roundToInt().coerceAtLeast(1)
    val p = item.measure(Constraints.fixed(iw, ih))
    layout(iw, ih) { p.place(0, 0) }
}
