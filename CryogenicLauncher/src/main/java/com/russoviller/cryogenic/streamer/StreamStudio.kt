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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.DefaultSwitch
import com.russoviller.cryogenic.ui.components.IndicatorSlider
import com.russoviller.cryogenic.ui.components.cryoBackground
import com.russoviller.cryogenic.ui.components.cryoGradient
import com.russoviller.cryogenic.ui.components.verticalScrollWithBar
import kotlin.math.min
import kotlin.math.roundToInt

/** Onde a pessoa parou no modo streamer: ajustar a posição fecha o menu, e na volta ela continua no mesmo item. */
internal object Studio {
    var tab by mutableIntStateOf(0)
    var link by mutableIntStateOf(0)
    var image by mutableIntStateOf(0)
    var text by mutableIntStateOf(0)
}

/**
 * Modo streamer do menu do jogo, numa tela só: em cima, Links / Imagens / Textos; na esquerda, o que a pessoa já tem; na direita,
 * tudo do item escolhido: ligar, onde aparece (no celular e na live, ou só na live), posição, recorte, tamanho e estilo.
 */
@Composable
fun StreamerPanel(
    modifier: Modifier,
    onAdjustPositions: () -> Unit,
    onCloseMenu: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") color: Color,
    @Suppress("UNUSED_PARAMETER") contentColor: Color
) {
    LaunchedEffect(Unit) { StreamOverlayStore.ensureLoaded(); StreamExtrasStore.ensureLoaded() }
    val links = StreamOverlayStore.slots; val images = StreamExtrasStore.images; val texts = StreamExtrasStore.texts
    val picker = rememberStreamImagePicker(onImported = { Studio.image = it })
    fun place(crop: Int? = null) {
        when (Studio.tab) {
            0 -> { StreamOverlayStore.cropping = crop; onAdjustPositions() }
            1 -> { StreamExtrasStore.croppingImage = crop; StreamExtrasStore.editing = StreamEditMode.IMAGES; onCloseMenu() }
            else -> { StreamExtrasStore.editing = StreamEditMode.TEXTS; onCloseMenu() }
        }
    }
    val canPlace = when (Studio.tab) {
        0 -> links.any { StreamOverlayStore.shows(it) }
        1 -> images.any { StreamExtrasStore.shows(it) }
        else -> texts.any { StreamExtrasStore.shows(it) }
    }
    Column(modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(CircleShape).background(Color.Black.copy(alpha = 0.32f)).border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.22f), CircleShape).padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            StudioTab(Modifier.weight(1f), R.drawable.ic_link, stringResource(R.string.cryo_stream_tab_links), links.count { it.url.isNotBlank() }, StreamOverlayStore.COUNT, Studio.tab == 0) { Studio.tab = 0 }
            StudioTab(Modifier.weight(1f), R.drawable.ic_image_outlined, stringResource(R.string.cryo_stream_tab_images), images.count { it.hasImage }, StreamExtrasStore.IMAGE_COUNT, Studio.tab == 1) { Studio.tab = 1 }
            StudioTab(Modifier.weight(1f), R.drawable.ic_text_format, stringResource(R.string.cryo_stream_tab_texts), texts.count { it.text.isNotBlank() }, StreamExtrasStore.TEXT_COUNT, Studio.tab == 2) { Studio.tab = 2 }
        }
        StudioTools(onOpenEditor = { StreamFormatEditor.choose(); onCloseMenu() })
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val room = maxWidth
            val list: @Composable (Boolean) -> Unit = { row ->
                when (Studio.tab) { 0 -> LinkList(row); 1 -> ImageList(row, picker); else -> TextList(row) }
            }
            val detail: @Composable () -> Unit = {
                when (Studio.tab) { 0 -> LinkDetail(place = ::place); 1 -> ImageDetail(picker, place = ::place); else -> TextDetail(place = ::place) }
            }
            if (room >= 440.dp) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.width(if (room > 620.dp) 214.dp else 178.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) { list(false) }
                    PlaceButton(canPlace) { place() }
                }
                key(Studio.tab) {
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScrollWithBar(rememberScrollState()).padding(end = 6.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { detail() }
                }
            } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) { list(true) }
                PlaceButton(canPlace) { place() }
                detail()
            }
        }
    }
}

/** O interruptor "fora do jogo" e o botão do editor dos dois formatos da live. */
@Composable
private fun StudioTools(onOpenEditor: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val outside = com.russoviller.cryogenic.setting.AllSettings.cryoStreamOutside
    //a pessoa volta das configurações do Android com a permissão dada
    var allowed by remember { mutableStateOf(com.russoviller.cryogenic.live.LiveConfigStore.canDrawOverlays(context)) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { allowed = com.russoviller.cryogenic.live.LiveConfigStore.canDrawOverlays(context) }
    val ask = outside.state && !allowed
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clip(CircleShape).background(Color.Black.copy(alpha = 0.28f)).border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.18f), CircleShape).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f).then(if (ask) Modifier.clickable { runCatching { context.startActivity(com.russoviller.cryogenic.live.LiveConfigStore.overlayPermissionIntent(context)) } } else Modifier)) {
                Text(stringResource(R.string.cryo_stream_outside), color = Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    stringResource(if (ask) R.string.cryo_live_bubble_permission else R.string.cryo_stream_outside_note),
                    Modifier.then(if (ask) Modifier else Modifier.basicMarquee()),
                    color = if (ask) CryoGlassColors.Ice else CryoGlassColors.Frost.copy(alpha = 0.75f), fontWeight = if (ask) FontWeight.Bold else null, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            DefaultSwitch(checked = outside.state, onCheckedChange = { outside.save(it); com.russoviller.cryogenic.live.LiveClient.overlaysChanged() })
        }
        EditorButton(Modifier, onOpenEditor)
    }
}

/** "Abrir editor de Overlay": o mesmo botão no jogo e na tela da live do launcher. */
@Composable
internal fun EditorButton(modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(CircleShape).cryoBackground(cryoGradient()).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        Icon(painterResource(R.drawable.ic_cryo_formats), null, Modifier.size(18.dp), tint = CryoGlassColors.Deep)
        Text(stringResource(R.string.cryo_stream_editor_open), color = CryoGlassColors.Deep, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ------------------------------------------------------------------------------------------- peças

@Composable
internal fun StudioTab(modifier: Modifier, icon: Int, label: String, used: Int, total: Int, selected: Boolean, onClick: () -> Unit) {
    val ink = if (selected) CryoGlassColors.Deep else Color.White
    Row(
        modifier = modifier
            .clip(CircleShape)
            .then(if (selected) Modifier.cryoBackground(cryoGradient()) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = if (selected) ink else CryoGlassColors.Ice)
        Text(label, Modifier.weight(1f, fill = false), color = ink, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$used/$total", color = ink.copy(alpha = 0.7f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun PlaceButton(enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(CryoGlassColors.Ice.copy(alpha = 0.16f))
            .border(1.5.dp, CryoGlassColors.Ice.copy(alpha = 0.8f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        Icon(painterResource(R.drawable.ic_cryo_move), null, Modifier.size(18.dp), tint = CryoGlassColors.Ice)
        Text(stringResource(R.string.cryo_stream_adjust), color = Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium, maxLines = 2, textAlign = TextAlign.Center)
    }
}

/** Um item da lista: [lead] é o quadradinho dele; embaixo do nome, onde ele aparece. */
@Composable
private fun ItemRow(row: Boolean, selected: Boolean, title: String, on: Boolean, liveOnly: Boolean, lead: @Composable () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .then(if (row) Modifier.width(168.dp) else Modifier.fillMaxWidth())
            .clip(shape)
            .background(if (selected) CryoGlassColors.Ice.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.28f))
            .border(if (selected) 2.dp else 1.dp, CryoGlassColors.Ice.copy(alpha = if (selected) 1f else 0.18f), shape)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        lead()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (!on) Color.White.copy(alpha = 0.3f) else if (liveOnly) OnAir else Color(0xFF58E6A0)))
                Text(
                    stringResource(if (!on) R.string.cryo_live_off else if (liveOnly) R.string.cryo_stream_where_live else R.string.cryo_stream_where_both),
                    color = CryoGlassColors.Frost.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** O próximo espaço livre. */
@Composable
private fun AddRow(row: Boolean, selected: Boolean, label: String, onClick: () -> Unit) {
    val ice = CryoGlassColors.Ice
    Row(
        modifier = Modifier
            .then(if (row) Modifier.width(168.dp) else Modifier.fillMaxWidth())
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) ice.copy(alpha = 0.16f) else Color.Transparent)
            .dashed(ice.copy(alpha = if (selected) 1f else 0.5f), 16f)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp), tint = ice)
        Text(label, color = ice, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Contorno tracejado arredondado (espaço vazio). */
private fun Modifier.dashed(color: Color, radius: Float): Modifier = drawBehind {
    val w = 1.5.dp.toPx()
    drawRoundRect(color, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(radius.dp.toPx()), Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
}

/** Nome do item e o interruptor dele. */
@Composable
internal fun DetailHeader(title: String, on: Boolean, enabled: Boolean = true, onSwitch: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        DefaultSwitch(checked = on, onCheckedChange = onSwitch, enabled = enabled)
    }
}

/** O formato da tela aberta: o do editor ou, no menu do jogo, o da live da pessoa. */
private fun studioTall(form: Boolean?): Boolean = form ?: StreamLiveOnly.tall

/** Imagens e textos na live em pé não têm escolha: só quem assiste vê. */
@Composable
private fun OnlyOnLiveNote() = Text(stringResource(R.string.cryo_stream_tall_note), color = CryoGlassColors.Frost.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)

/** Onde aparece: na tela da pessoa e na live, ou só para quem assiste. */
@Composable
private fun WherePicker(liveOnly: Boolean, both: Int = R.string.cryo_stream_where_both_note, onPick: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.cryo_stream_where), color = CryoGlassColors.Ice, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WhereCard(Modifier.weight(1f), R.drawable.ic_cryo_phone, stringResource(R.string.cryo_stream_where_both), Color(0xFF58E6A0), !liveOnly) { onPick(false) }
            WhereCard(Modifier.weight(1f), R.drawable.ic_cryo_on_air, stringResource(R.string.cryo_stream_where_live), OnAir, liveOnly) { onPick(true) }
        }
        Text(
            stringResource(if (liveOnly) R.string.cryo_stream_where_live_note else both),
            color = CryoGlassColors.Frost.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun WhereCard(modifier: Modifier, icon: Int, label: String, accent: Color, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.28f))
            .border(if (selected) 2.dp else 1.dp, accent.copy(alpha = if (selected) 1f else 0.25f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = accent)
        Text(label, Modifier.weight(1f), color = Color.White.copy(alpha = if (selected) 1f else 0.75f), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge, maxLines = 2)
    }
}

private class Act(val icon: Int, val label: Int, val danger: Boolean = false, val enabled: Boolean = true, val run: () -> Unit)

@Composable
private fun Actions(vararg all: Act?) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        for (a in all) {
            if (a == null) continue
            val tint = if (a.danger) Color(0xFFFF6B81) else CryoGlassColors.Ice; val shape = RoundedCornerShape(14.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .alpha(if (a.enabled) 1f else 0.4f)
                    .clip(shape)
                    .background(tint.copy(alpha = 0.10f))
                    .border(1.dp, tint.copy(alpha = 0.45f), shape)
                    .clickable(enabled = a.enabled, onClick = a.run)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(painterResource(a.icon), null, Modifier.size(20.dp), tint = tint)
                Text(stringResource(a.label), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun StudioSlider(label: String, value: Int, range: IntRange, suffix: String, onLive: (Int) -> Unit, onEnd: () -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${v.roundToInt()}$suffix", color = CryoGlassColors.Ice, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge)
        }
        IndicatorSlider(
            modifier = Modifier.fillMaxWidth(), value = v, valueRange = range.first.toFloat()..range.last.toFloat(),
            onValueChange = { v = it; if (it.roundToInt() != value) onLive(it.roundToInt()) }, onValueChangeFinished = onEnd
        )
    }
}

@Composable
internal fun Card(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color.Black.copy(alpha = 0.26f)).border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.16f), shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) { content() }
}

/** Enche uma das faixas da live em pé, ou o fundo inteiro, com a imagem. */
@Composable
private fun FillRow(onPick: ((StreamImage) -> StreamImage) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.cryo_stream_fill), color = CryoGlassColors.Ice, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            val pill: @Composable (Int, (StreamImage) -> StreamImage) -> Unit = { label, how ->
                Text(
                    stringResource(label),
                    Modifier.weight(1f).clip(CircleShape).background(CryoGlassColors.Ice.copy(alpha = 0.12f)).border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.55f), CircleShape).clickable { onPick(how) }.padding(horizontal = 6.dp, vertical = 9.dp),
                    color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            pill(R.string.cryo_stream_fill_top) { it.fillHalf(true) }
            pill(R.string.cryo_stream_fill_bottom) { it.fillHalf(false) }
            pill(R.string.cryo_stream_fill_all) { it.fillAll() }
        }
    }
}

@Composable
private fun RoundAct(icon: Int, label: String?, filled: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).then(if (filled) Modifier.background(CryoGlassColors.Ice) else Modifier).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(painterResource(icon), label, Modifier.size(18.dp), tint = if (filled) CryoGlassColors.Deep else CryoGlassColors.Ice) }
}

// ------------------------------------------------------------------------------------------- links

internal object WidgetSites {
    private val known = listOf("livepix" to "LivePix", "pixgg" to "PixGG", "streamelements" to "StreamElements", "streamlabs" to "Streamlabs", "tikfinity" to "TikFinity", "donationalerts" to "DonationAlerts",
        "ko-fi" to "Ko-fi", "own3d" to "OWN3D", "botrix" to "BotRix", "streamloots" to "Streamloots", "tipeeestream" to "TipeeeStream", "socialstream" to "Social Stream", "youtube" to "YouTube", "twitch" to "Twitch", "tiktok" to "TikTok", "kick.com" to "Kick")

    fun host(url: String): String = url.trim().substringAfter("://").substringBefore('/').substringBefore('?').substringAfterLast('@').lowercase()
    /** O nome do serviço, para a pessoa reconhecer o widget sem ler o link. */
    fun name(url: String): String? {
        val h = host(url).ifEmpty { return null }
        return known.firstOrNull { it.first in h }?.second ?: h.removePrefix("www.")
    }

    /** O link com tudo depois do site escondido: ele costuma levar a chave da pessoa, e o menu aparece na live. */
    fun hidden(url: String): String {
        val from = url.indexOf("://").let { if (it < 0) 0 else it + 3 }; val cut = url.indexOfAny(charArrayOf('/', '?'), from)
        return if (cut < 0 || cut >= url.length - 1) url else url.substring(0, cut + 1) + "•".repeat(url.length - cut - 1)
    }
}

@Composable
internal fun LinkList(row: Boolean) {
    val slots = StreamOverlayStore.slots
    val free = slots.indexOfFirst { it.url.isBlank() }
    slots.forEachIndexed { i, o ->
        if (o.url.isBlank()) return@forEachIndexed
        ItemRow(row, Studio.link == i, WidgetSites.name(o.url) ?: stringResource(R.string.cryo_stream_overlay_n, i + 1), o.enabled, StreamLiveOnly.hidden(o, studioTall(StreamFormatEditor.tall)), lead = { NumberTile(i + 1, o.enabled) }) { Studio.link = i }
    }
    if (free >= 0) AddRow(row, slots.getOrNull(Studio.link)?.url?.isBlank() != false, stringResource(R.string.cryo_stream_add_link)) { Studio.link = free }
}

@Composable
private fun NumberTile(n: Int, on: Boolean) {
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).then(if (on) Modifier.cryoBackground(cryoGradient()) else Modifier.background(Color.White.copy(alpha = 0.10f))),
        contentAlignment = Alignment.Center
    ) { Text("$n", color = if (on) CryoGlassColors.Deep else Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall) }
}

@Composable
internal fun LinkDetail(form: Boolean? = null, place: (Int?) -> Unit) {
    //um espaço vazio escolhido é sempre o próximo livre
    val i = Studio.link.coerceIn(0, StreamOverlayStore.COUNT - 1).let { p -> if (StreamOverlayStore.slots.getOrNull(p)?.url.isNullOrBlank()) StreamOverlayStore.slots.indexOfFirst { it.url.isBlank() }.coerceAtLeast(0) else p }
    val o = StreamOverlayStore.slots.getOrNull(i) ?: return
    val filled = o.url.isNotBlank()
    key(i) {
        Card {
            DetailHeader(stringResource(R.string.cryo_stream_overlay_n, i + 1) + (WidgetSites.name(o.url)?.let { "  ·  $it" } ?: ""), o.enabled && filled, enabled = filled) { on -> StreamOverlayStore.update(i) { it.copy(enabled = on) } }
            LinkField(o.url) { url -> StreamOverlayStore.update(i) { it.copy(url = url, enabled = if (url.isBlank()) false else if (it.url.isBlank()) true else it.enabled) }; Studio.link = i }
            if (!filled) Text(stringResource(R.string.cryo_stream_link_help), color = CryoGlassColors.Frost.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
        }
        if (filled) {
            //cada formato guarda a sua escolha; no 9:16 só os links podem ir para a tela da pessoa
            Card {
                if (studioTall(form)) WherePicker(!o.tallPhone, both = R.string.cryo_stream_where_both_tall_note) { v -> StreamOverlayStore.update(i) { it.copy(tallPhone = !v) } }
                else WherePicker(o.liveOnly) { v -> StreamOverlayStore.update(i) { it.copy(liveOnly = v) } }
            }
            Actions(
                Act(R.drawable.ic_cryo_move, R.string.cryo_stream_place, enabled = StreamOverlayStore.shows(o)) { place(null) }.takeIf { form == null },
                Act(R.drawable.ic_cryo_crop, R.string.cryo_stream_crop, enabled = StreamOverlayStore.shows(o)) { place(i) },
                Act(R.drawable.ic_refresh, R.string.cryo_stream_reload, enabled = StreamOverlayStore.shows(o)) { StreamOverlayStore.reload(i) },
                Act(R.drawable.ic_delete_outlined, R.string.cryo_stream_remove, danger = true) { StreamOverlayStore.clear(i) }
            )
            Card {
                StudioSlider(stringResource(R.string.cryo_stream_size), (o.on(form == true, i).w * 100f).roundToInt(), 6..100, "%", { v -> StreamOverlayStore.update(i, save = false) { it.put(form == true, it.on(form == true, i).copy(w = v / 100f)) } }) { StreamOverlayStore.save() }
                StudioSlider(stringResource(R.string.cryo_stream_opacity), o.opacity, 0..100, "%", { v -> StreamOverlayStore.update(i, save = false) { it.copy(opacity = v) } }) { StreamOverlayStore.save() }
                StudioSlider(stringResource(R.string.cryo_stream_volume), StreamOverlayStore.volume, 0..100, "%", { StreamOverlayStore.changeVolume(it) }) {}
            }
        }
    }
}

/** O link: vale quando a pessoa confirma, cola ou sai do campo (a página não recarrega a cada letra). */
@Composable
private fun LinkField(url: String, onApply: (String) -> Unit) {
    val ice = CryoGlassColors.Ice; val focus = LocalFocusManager.current; val clip = LocalClipboardManager.current
    var text by remember(url) { mutableStateOf(url) }
    var typing by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    fun apply() { if (text.trim() != url.trim()) onApply(text.trim()) }
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(shape).background(Color.Black.copy(alpha = 0.4f)).border(if (typing) 2.dp else 1.dp, ice.copy(alpha = if (typing) 1f else 0.4f), shape).padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(painterResource(R.drawable.ic_link), null, Modifier.size(18.dp), tint = ice)
        Box(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            if (text.isEmpty()) Text(stringResource(R.string.cryo_stream_url_hint), color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                modifier = Modifier.fillMaxWidth().onFocusChanged { if (typing && !it.isFocused) apply(); typing = it.isFocused },
                value = text,
                onValueChange = { text = it.replace("\n", "") },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                cursorBrush = SolidColor(ice),
                visualTransformation = { t -> TransformedText(if (typing || shown) t else AnnotatedString(WidgetSites.hidden(t.text)), OffsetMapping.Identity) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { apply(); focus.clearFocus() })
            )
        }
        if (text.trim() != url.trim()) RoundAct(R.drawable.ic_check, null, filled = true) { apply(); focus.clearFocus() }
        else if (text.isEmpty()) Row(
            Modifier.clip(CircleShape).background(ice).clickable { clip.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let { text = it.replace("\n", ""); apply() } }.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(painterResource(R.drawable.ic_cryo_paste), null, Modifier.size(15.dp), tint = CryoGlassColors.Deep)
            Text(stringResource(R.string.cryo_stream_paste), color = CryoGlassColors.Deep, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium)
        }
        else RoundAct(if (shown) R.drawable.ic_visibility_off_outlined else R.drawable.ic_visibility_outlined, null) { shown = !shown }
    }
}

// ------------------------------------------------------------------------------------------- imagens

@Composable
internal fun ImageList(row: Boolean, picker: StreamImagePicker) {
    val images = StreamExtrasStore.images
    val filled = images.indices.filter { images[it].hasImage }; val free = images.indexOfFirst { !it.hasImage }
    val tiles = filled + if (free >= 0) listOf(-1) else emptyList()
    val tile: @Composable (Int, Modifier) -> Unit = { i, m ->
        if (i < 0) AddTile(m, picker.loading >= 0) { picker.pick(free) } else ImageTile(m, images[i], Studio.image == i, picker.loading == i) { Studio.image = i }
    }
    if (row) tiles.forEach { tile(it, Modifier.size(76.dp)) }
    else tiles.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            pair.forEach { tile(it, Modifier.weight(1f).aspectRatio(1f)) }
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
}

@Composable
private fun AddTile(modifier: Modifier, loading: Boolean, onClick: () -> Unit) {
    val ice = CryoGlassColors.Ice
    Column(modifier.clip(RoundedCornerShape(16.dp)).dashed(ice.copy(alpha = 0.6f), 16f).clickable(enabled = !loading, onClick = onClick), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = ice, strokeWidth = 2.dp)
        else Icon(painterResource(R.drawable.ic_add), stringResource(R.string.cryo_stream_pick_image), Modifier.size(28.dp), tint = ice)
    }
}

@Composable
private fun ImageTile(modifier: Modifier, img: StreamImage, selected: Boolean, loading: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.clip(shape).background(Color.Black.copy(alpha = 0.32f)).border(if (selected) 2.5.dp else 1.dp, CryoGlassColors.Ice.copy(alpha = if (selected) 1f else 0.22f), shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Thumb(img, Modifier.fillMaxSize().padding(8.dp).alpha(if (img.enabled) 1f else 0.35f))
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = CryoGlassColors.Ice, strokeWidth = 2.dp)
        if (img.enabled && img.liveOnly && !studioTall(StreamFormatEditor.tall)) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(22.dp).clip(CircleShape).background(OnAir), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_cryo_on_air), stringResource(R.string.cryo_stream_where_live), Modifier.size(14.dp), tint = Color.White)
        }
    }
}

/** A imagem já recortada, inteira dentro do espaço. */
@Composable
private fun Thumb(img: StreamImage, modifier: Modifier) {
    val bmp by produceState(initialValue = StreamImageCache.get(img.file), img.file) { value = StreamImageCache.get(img.file) ?: StreamImageCache.load(img.file) }
    val b = bmp ?: return
    Canvas(modifier) {
        val l = (img.cropL * b.width).roundToInt().coerceIn(0, b.width - 1); val t = (img.cropT * b.height).roundToInt().coerceIn(0, b.height - 1)
        val r = (img.cropR * b.width).roundToInt().coerceIn(l + 1, b.width); val e = (img.cropB * b.height).roundToInt().coerceIn(t + 1, b.height)
        val s = min(size.width / (r - l), size.height / (e - t))
        val w = ((r - l) * s).roundToInt().coerceAtLeast(1); val h = ((e - t) * s).roundToInt().coerceAtLeast(1)
        drawImage(b, IntOffset(l, t), IntSize(r - l, e - t), IntOffset(((size.width - w) / 2f).roundToInt(), ((size.height - h) / 2f).roundToInt()), IntSize(w, h), filterQuality = FilterQuality.Medium)
    }
}

@Composable
internal fun ImageDetail(picker: StreamImagePicker, form: Boolean? = null, place: (Int?) -> Unit) {
    val images = StreamExtrasStore.images
    val i = if (images.getOrNull(Studio.image)?.hasImage == true) Studio.image else images.indexOfFirst { it.hasImage }
    val img = images.getOrNull(i)
    if (img == null) {
        Card {
            Text(stringResource(R.string.cryo_stream_images_summary), color = CryoGlassColors.Frost.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).cryoBackground(cryoGradient()).clickable(enabled = picker.loading < 0) { picker.pick(0) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                Icon(painterResource(R.drawable.ic_photo_library_outlined), null, Modifier.size(20.dp), tint = CryoGlassColors.Deep)
                Text(stringResource(R.string.cryo_stream_pick_image), color = CryoGlassColors.Deep, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge)
            }
        }
        return
    }
    key(i) {
        Card {
            DetailHeader(stringResource(R.string.cryo_stream_image_n, i + 1), img.enabled) { on -> StreamExtrasStore.updateImage(i) { it.copy(enabled = on) } }
            if (form == true) FillRow { how -> StreamExtrasStore.updateImage(i) { it.put(true, how(it)) } }
            else if (studioTall(form)) OnlyOnLiveNote()
            else WherePicker(img.liveOnly) { v -> StreamExtrasStore.updateImage(i) { it.copy(liveOnly = v) } }
        }
        Actions(
            Act(R.drawable.ic_cryo_move, R.string.cryo_stream_place, enabled = img.enabled) { place(null) }.takeIf { form == null },
            Act(R.drawable.ic_cryo_crop, R.string.cryo_stream_crop, enabled = img.enabled) { place(i) },
            Act(R.drawable.ic_photo_library_outlined, R.string.cryo_stream_swap) { picker.pick(i) },
            Act(R.drawable.ic_delete_outlined, R.string.cryo_stream_remove, danger = true) { StreamExtrasStore.removeImage(i) }
        )
        Card {
            StudioSlider(stringResource(R.string.cryo_stream_size), (img.on(form == true, i).w * 100f).roundToInt(), 3..(if (form == true) 300 else 100), "%", { v -> StreamExtrasStore.updateImage(i, save = false) { it.put(form == true, it.on(form == true, i).copy(w = v / 100f)) } }) { StreamExtrasStore.saveImages() }
            StudioSlider(stringResource(R.string.cryo_stream_opacity), img.opacity, 0..100, "%", { v -> StreamExtrasStore.updateImage(i, save = false) { it.copy(opacity = v) } }) { StreamExtrasStore.saveImages() }
        }
    }
}

// ------------------------------------------------------------------------------------------- textos

@Composable
internal fun TextList(row: Boolean) {
    val texts = StreamExtrasStore.texts; val free = texts.indexOfFirst { it.text.isBlank() }
    texts.forEachIndexed { i, t ->
        if (t.text.isBlank()) return@forEachIndexed
        ItemRow(row, Studio.text == i, t.text.replace('\n', ' ').trim(), t.enabled, StreamLiveOnly.hidden(t.liveOnly, studioTall(StreamFormatEditor.tall)), lead = {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(if (t.bg) Color(t.bgColor) else Color.White.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
                Text("Aa", color = Color(t.color), fontWeight = if (t.bold) FontWeight.Black else FontWeight.Normal, style = MaterialTheme.typography.titleSmall)
            }
        }) { Studio.text = i }
    }
    if (free >= 0) AddRow(row, texts.getOrNull(Studio.text)?.text?.isBlank() != false, stringResource(R.string.cryo_stream_add_text)) { Studio.text = free }
}

@Composable
internal fun TextDetail(form: Boolean? = null, place: (Int?) -> Unit) {
    val i = Studio.text.coerceIn(0, StreamExtrasStore.TEXT_COUNT - 1); val t = StreamExtrasStore.texts.getOrNull(i) ?: return
    val ice = CryoGlassColors.Ice; val filled = t.text.isNotBlank()
    fun edit(save: Boolean = true, change: (StreamText) -> StreamText) = StreamExtrasStore.updateText(i, save, change)
    key(i) {
        Card {
            DetailHeader(stringResource(R.string.cryo_stream_text_n, i + 1), t.enabled && filled, enabled = filled) { on -> edit { it.copy(enabled = on) } }
            val shape = RoundedCornerShape(14.dp)
            Box(Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(shape).background(Color.Black.copy(alpha = 0.4f)).border(1.dp, ice.copy(alpha = 0.45f), shape).padding(horizontal = 12.dp, vertical = 12.dp)) {
                if (t.text.isEmpty()) Text(stringResource(R.string.cryo_stream_text_hint), color = Color.White.copy(alpha = 0.45f), fontSize = 14.sp)
                BasicTextField(
                    modifier = Modifier.fillMaxWidth(), value = t.text, maxLines = 4, textStyle = TextStyle(color = Color.White, fontSize = 14.sp), cursorBrush = SolidColor(ice),
                    //o primeiro texto já aparece ligado
                    onValueChange = { v -> edit { it.copy(text = v.take(300), enabled = if (it.text.isBlank() && v.isNotBlank()) true else it.enabled) } }
                )
            }
            if (filled) Box(Modifier.fillMaxWidth().clip(shape).background(Color(0xFF2B3A4A)).horizontalScroll(rememberScrollState()).padding(10.dp)) {
                StreamTextView(item = t.copy(size = t.size.coerceAtMost(40)))
            }
        }
        if (filled) {
            if (form != true) Card { if (studioTall(form)) OnlyOnLiveNote() else WherePicker(t.liveOnly) { v -> edit { it.copy(liveOnly = v) } } }
            Actions(
                Act(R.drawable.ic_cryo_move, R.string.cryo_stream_place, enabled = t.enabled) { place(null) }.takeIf { form == null },
                Act(R.drawable.ic_delete_outlined, R.string.cryo_stream_remove, danger = true) { StreamExtrasStore.removeText(i) }
            )
            Card {
                StudioSlider(stringResource(R.string.cryo_stream_size), t.on(form == true, i).size, StreamExtrasStore.TEXT_MIN..StreamExtrasStore.TEXT_MAX, "sp", { v -> edit(false) { it.put(form == true, it.on(form == true, i).copy(size = v)) } }) { StreamExtrasStore.saveTexts() }
                ColorRow(stringResource(R.string.cryo_stream_text_color), Color(t.color)) { c -> edit { it.copy(color = c.toArgb()) } }
                Toggle(stringResource(R.string.cryo_stream_bold), t.bold) { v -> edit { it.copy(bold = v) } }
                StudioSlider(stringResource(R.string.cryo_stream_glow), t.glow, 0..100, "%", { v -> edit(false) { it.copy(glow = v) } }) { StreamExtrasStore.saveTexts() }
                StudioSlider(stringResource(R.string.cryo_stream_opacity), t.opacity, 0..100, "%", { v -> edit(false) { it.copy(opacity = v) } }) { StreamExtrasStore.saveTexts() }
            }
            Card {
                Toggle(stringResource(R.string.cryo_stream_bg), t.bg) { v -> edit { it.copy(bg = v) } }
                if (t.bg) {
                    ColorRow(stringResource(R.string.cryo_stream_bg_color), Color(t.bgColor)) { c -> edit { it.copy(bgColor = c.copy(alpha = 1f).toArgb()) } }
                    StudioSlider(stringResource(R.string.cryo_stream_bg_opacity), t.bgOpacity, 0..100, "%", { v -> edit(false) { it.copy(bgOpacity = v) } }) { StreamExtrasStore.saveTexts() }
                    StudioSlider(stringResource(R.string.cryo_stream_bg_round), t.bgRound, 0..40, "dp", { v -> edit(false) { it.copy(bgRound = v) } }) { StreamExtrasStore.saveTexts() }
                }
            }
        }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, onSwitch: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        DefaultSwitch(checked = on, onCheckedChange = onSwitch)
    }
}
