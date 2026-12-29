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

package com.russoviller.cryogenic.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.screens.game.BootText
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/*
 * A barra lateral: a marca em cima e, embaixo, os botões como placas de gelo dentro de um painel de vidro. A placa acesa é uma só e
 * desliza até o botão escolhido. Nada aqui se mexe sozinho (fora a logo): a barra está em todas as telas e não pode custar quadros.
 */

class CryoNavEntry(
    val icon: Painter,
    val label: String,
    val selected: Boolean,
    /** false: imagem colorida (ícone de CryoMod), desenhada sem tinta e recortada */
    val tintIcon: Boolean = true,
    val onClick: () -> Unit
)

/** Botões por página da barra lateral. */
const val SIDEBAR_PAGE_SIZE = 5

/** Limite de páginas da barra lateral (a primeira é a dos botões principais). */
const val SIDEBAR_MAX_PAGES = 50

private val PlateRadius = 14.dp
private val PlateShape = RoundedCornerShape(PlateRadius)
private val TileShape = RoundedCornerShape(10.dp)
private val PanelRadius = 22.dp

@Composable
fun CryoSidebar(
    entries: List<CryoNavEntry>,
    bottomEntries: List<CryoNavEntry>,
    footer: String,
    modifier: Modifier = Modifier,
    /**
     * Botões das próximas páginas (funções extras e botões de CryoMods), 5 por página. As
     * páginas aparecem como números ("1 2 3...") no lugar do antigo botão "Mais".
     */
    moreEntries: List<CryoNavEntry> = emptyList(),
    /** Barra presa do lado direito da tela (o respiro fica do lado de fora). */
    onRight: Boolean = false
) {
    Column(
        modifier = modifier
            .width(172.dp)
            .fillMaxHeight()
            .padding(start = if (onRight) 0.dp else 10.dp, end = if (onRight) 10.dp else 0.dp, top = 6.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BrandPlate(version = footer)
        val slab = remember { IceSlab() }
        slab.Animate()
        val slabColors = CryoTheme.spec.gradient ?: listOf(CryoGlassColors.IceSoft, CryoGlassColors.Ice, CryoGlassColors.Aurora)
        //a cada 5 botões surge uma página nova, até o limite de páginas
        val pages = remember(entries, moreEntries) {
            (listOf(entries) + moreEntries.chunked(SIDEBAR_PAGE_SIZE)).take(SIDEBAR_MAX_PAGES)
        }
        //abre na página onde está a tela atual
        val selectedPage = pages.indexOfFirst { page -> page.any { it.selected } }
        var page by remember { mutableIntStateOf(selectedPage.coerceAtLeast(0)) }
        LaunchedEffect(selectedPage) { if (selectedPage >= 0) page = selectedPage }
        if (page > pages.lastIndex) page = pages.lastIndex
        val pageEntries = pages[page]
        //entrada da página: só transforma a camada (não mexe no layout nem na posição da placa acesa)
        val enter = remember(page) { Animatable(if (pages.size <= 1) 1f else 0f) }
        var lastPage by remember { mutableIntStateOf(page) }
        val direction = if (page >= lastPage) 1f else -1f
        LaunchedEffect(page) {
            enter.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
            lastPage = page
        }
        val pageLayer = Modifier.graphicsLayer {
            val t = enter.value
            alpha = t
            translationX = (1f - t) * 22.dp.toPx() * direction
        }
        //sem item selecionado nesta página, a placa some (não aponta para um botão de outra página)
        val showSlab = pageEntries.any { it.selected } || bottomEntries.any { it.selected }
        val pageCount = pages.size
        val swipeStep = with(LocalDensity.current) { 44.dp.toPx() }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(if (cryoLiquid) Modifier.cryoSmokedGlass(PanelRadius, depth = 0.62f) else Modifier.cryoGlass(shape = cryoGlassShape(PanelRadius), cornerRadius = PanelRadius).coldShade(PanelRadius, 0.36f, 0.50f))
                //deslizar para o lado troca de página (a rolagem para cima/baixo continua igual)
                .pointerInput(pageCount) {
                    if (pageCount <= 1) return@pointerInput
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            when {
                                total <= -swipeStep && page < pageCount - 1 -> page += 1
                                total >= swipeStep && page > 0 -> page -= 1
                            }
                        }
                    ) { change, amount ->
                        total += amount
                        change.consume()
                    }
                }
                .verticalScroll(rememberScrollState())
                .padding(8.dp)
                .then(if (showSlab) Modifier.alone(SlabPainter(slab, slabColors, CryoGlassColors.Ice, CryoGlassColors.Deep, cryoLiquid)) else Modifier),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            pageEntries.forEach { NavPlate(it, slab, pageLayer) }
            if (pages.size > 1) SidebarPager(count = pages.size, page = page, onPage = { page = it })
            if (bottomEntries.isNotEmpty()) {
                if (pages.size <= 1) Seam()
                bottomEntries.forEach { NavPlate(it, slab) }
            }
        }
    }
}

/** Escurece o vidro por baixo do que está escrito: dá para ler por cima de qualquer wallpaper. */
private fun Modifier.coldShade(radius: Dp, top: Float, bottom: Float): Modifier = drawWithCache {
    val deep = CryoGlassColors.Deep
    val fill = Brush.verticalGradient(listOf(lerp(CryoGlassColors.Navy, deep, 0.45f).copy(alpha = top), deep.copy(alpha = bottom)))
    val inset = 1.5.dp.toPx(); val round = CornerRadius(radius.toPx() - inset)
    onDrawBehind { drawRoundRect(fill, Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), round) }
}

// ------------------------------------------------------------------ a marca

/** A logo dentro de uma mira de gelo, o nome e a versão, numa placa com cristais no canto. */
@Composable
private fun BrandPlate(version: String) {
    val ice = CryoGlassColors.Ice; val soft = CryoGlassColors.IceSoft; val aurora = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .then(if (cryoLiquid) Modifier.cryoSmokedGlass(PanelRadius, depth = 0.95f) else Modifier.cryoGlass(shape = cryoGlassShape(PanelRadius), glow = true, cornerRadius = PanelRadius).coldShade(PanelRadius, 0.62f, 0.74f))
            .drawWithCache {
                //cristais crescendo do canto de baixo, atrás do nome
                fun shard(x: Float, tall: Float, wide: Float, lean: Float) = Path().apply { moveTo(x - wide, size.height); lineTo(x + lean - wide * 0.55f, size.height - tall * 0.72f); lineTo(x + lean, size.height - tall); lineTo(x + lean + wide * 0.6f, size.height - tall * 0.60f); lineTo(x + wide, size.height); close() }
                fun side(x: Float, tall: Float, wide: Float, lean: Float) = Path().apply { moveTo(x + wide * 0.1f, size.height); lineTo(x + lean, size.height - tall); lineTo(x + lean + wide * 0.6f, size.height - tall * 0.60f); lineTo(x + wide, size.height); close() }
                val u = size.height; val w = size.width
                val spots = listOf(floatArrayOf(w * 0.93f, u * 0.86f, u * 0.13f, u * 0.10f), floatArrayOf(w * 0.82f, u * 0.56f, u * 0.10f, -u * 0.05f), floatArrayOf(w * 0.72f, u * 0.34f, u * 0.07f, u * 0.05f))
                val shards = spots.map { shard(it[0], it[1], it[2], it[3]) to side(it[0], it[1], it[2], it[3]) }
                val fill = Brush.verticalGradient(listOf(ice.copy(alpha = 0.44f), aurora.copy(alpha = 0.07f)))
                onDrawBehind { for ((all, dark) in shards) { drawPath(all, fill); drawPath(dark, deep.copy(alpha = 0.24f)) } }
            }
            .padding(start = 7.dp, end = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .drawWithCache {
                    val r = size.minDimension / 2f; val ring = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round); val inset = ring.width / 2f; val box = Size(size.width - ring.width, size.height - ring.width)
                    val shade = Brush.linearGradient(listOf(Color.White, ice, aurora)); val halo = safeRadialGradient(listOf(ice.copy(alpha = 0.50f), ice.copy(alpha = 0.10f), Color.Transparent), Offset(size.width / 2f, size.height / 2f), r * 1.35f)
                    onDrawBehind {
                        drawCircle(halo, r * 1.35f); drawCircle(deep.copy(alpha = 0.80f), r)
                        for (i in 0 until 3) drawArc(shade, -78f + i * 120f, 84f, false, Offset(inset, inset), box, style = ring)
                    }
                }
                .padding(5.dp),
            contentAlignment = Alignment.Center
        ) { CryoAnimatedLogo(modifier = Modifier.fillMaxSize()) }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Box {
                BootText("CRYOGENIC", 17.5.sp, lerp(soft, aurora, 0.5f), Modifier.graphicsLayer { translationX = 1.1.dp.toPx(); translationY = 1.1.dp.toPx(); alpha = 0.55f }, italic = true, fit = 11.sp)
                BootText("CRYOGENIC", 17.5.sp, Color.White, italic = true, fit = 11.sp, brush = Brush.verticalGradient(listOf(Color.White, lerp(Color.White, ice, 0.45f), ice)))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BootText("LAUNCHER", 7.5.sp, CryoGlassColors.Frost, Modifier.weight(1f, fill = false), spacing = 1.2.sp, fit = 5.sp)
                Box(Modifier.clip(CircleShape).background(Brush.horizontalGradient(listOf(ice, aurora))).padding(horizontal = 7.dp, vertical = 1.5.dp)) { BootText(version, 10.sp, deep) }
            }
        }
    }
}

// ------------------------------------------------------------------ os botões

/** Um botão: o ícone numa pastilha, o nome e, na ponta, a luzinha que vira floco quando ele é o escolhido. */
@Composable
private fun NavPlate(entry: CryoNavEntry, slab: IceSlab, layer: Modifier = Modifier) {
    val on by animateFloatAsState(if (entry.selected) 1f else 0f, tween(220), label = "plate"); val liquid = cryoLiquid
    //Liquid Glass: a pastilha do ícone é uma gota acesa, como as da barra de cima
    val gem = liquid && entry.tintIcon
    val interaction = remember { MutableInteractionSource() }
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep; val frost = CryoGlassColors.Frost
    Row(
        modifier = Modifier
            .then(if (entry.selected) Modifier.onGloballyPositioned { slab.moveTo(it.positionInParent(), it.size.width, it.size.height) } else Modifier)
            .then(layer)
            .fillMaxWidth()
            .height(40.dp)
            .cryoLiquidPress(interaction)
            .then(if (liquid) Modifier.cryoGlassTile(PlateRadius, fade = { 1f - on }) else Modifier.clip(PlateShape).drawWithCache {
                val sw = 1.dp.toPx(); val round = CornerRadius(PlateRadius.toPx()); val edge = CornerRadius(PlateRadius.toPx() - sw / 2f)
                val fill = Brush.verticalGradient(listOf(lerp(deep, ice, 0.10f).copy(alpha = 0.50f), deep.copy(alpha = 0.62f)))
                val rim = Brush.verticalGradient(listOf(lerp(ice, Color.White, 0.35f).copy(alpha = 0.42f), ice.copy(alpha = 0.12f)))
                //a placa apagada some enquanto a acesa chega por baixo
                onDrawBehind {
                    val a = 1f - on; if (a <= 0.01f) return@onDrawBehind
                    drawRoundRect(fill, cornerRadius = round, alpha = a)
                    drawRoundRect(rim, Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), edge, alpha = a, style = Stroke(sw))
                }
            })
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = entry.onClick)
            .padding(start = 5.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(TileShape)
                .then(if (gem) Modifier.cryoGlassGem(10.dp, fade = { 1f - on }) else Modifier)
                .drawWithCache {
                    val sw = 1.dp.toPx(); val r = 10.dp.toPx(); val edge = CornerRadius(r - sw / 2f)
                    val cold = Brush.linearGradient(listOf(ice.copy(alpha = 0.38f), aurora.copy(alpha = 0.13f))); val rim = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), ice.copy(alpha = 0.20f)))
                    onDrawBehind {
                        if (!gem) drawRect(cold, alpha = 1f - on)
                        drawRect(deep.copy(alpha = 0.90f), alpha = on)
                        drawRoundRect(rim, Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), edge, style = Stroke(sw))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (entry.tintIcon) Icon(entry.icon, null, Modifier.size(18.dp), tint = lerp(if (gem) deep else Color.White, ice, on))
            else Image(entry.icon, null, Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
        }
        val style = MaterialTheme.typography.labelLarge
        Text(
            text = entry.label,
            modifier = Modifier.weight(1f).graphicsLayer { translationX = 2.dp.toPx() * on },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            //nome comprido (os dos CryoMods são de quem fez o mod): diminui antes de cortar
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
            style = if (entry.selected) style.copy(shadow = null) else style,
            fontWeight = if (entry.selected) FontWeight.Black else FontWeight.Bold,
            color = lerp(lerp(Color.White, frost, 0.5f), deep, on)
        )
        Box(Modifier.width(14.dp), contentAlignment = Alignment.CenterEnd) {
            if (on < 0.99f && !liquid) Box(Modifier.size(4.dp, 14.dp).graphicsLayer { alpha = 1f - on }.clip(CircleShape).background(Brush.verticalGradient(listOf(ice.copy(alpha = 0.75f), aurora.copy(alpha = 0.30f)))))
            if (on > 0.01f) Icon(painterResource(R.drawable.ic_cryo_snowflake), null, Modifier.size(14.dp).graphicsLayer { alpha = on; rotationZ = -120f * (1f - on); scaleX = on; scaleY = on }, tint = deep.copy(alpha = 0.85f))
        }
    }
}

/** Linha entre os dois grupos de botões. */
@Composable
private fun Seam() {
    val ice = CryoGlassColors.Ice
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.weight(1f).height(1.5.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, ice.copy(alpha = 0.6f)))))
        Icon(painterResource(R.drawable.ic_cryo_snowflake), null, Modifier.size(10.dp), tint = ice)
        Box(Modifier.weight(1f).height(1.5.dp).background(Brush.horizontalGradient(listOf(ice.copy(alpha = 0.6f), Color.Transparent))))
    }
}

/**
 * Números das páginas da barra lateral (no lugar do antigo "Mais"): rola para o lado quando há
 * muitas páginas, e a página atual fica em destaque e visível.
 */
@Composable
private fun SidebarPager(count: Int, page: Int, onPage: (Int) -> Unit) {
    val state = rememberLazyListState(); val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep
    //mantém a página atual no meio da faixa de números
    LaunchedEffect(page, count) { state.animateScrollToItem((page - 1).coerceAtLeast(0)) }
    Row(modifier = Modifier.fillMaxWidth().height(32.dp).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        PagerArrow(left = true, enabled = page > 0) { onPage(page - 1) }
        LazyRow(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            state = state,
            contentPadding = PaddingValues(horizontal = 1.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(count) { index ->
                val selected = index == page
                val width by animateDpAsState(if (selected) 36.dp else 24.dp, tween(200), label = "pageW")
                val interaction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .width(width)
                        .height(24.dp)
                        .cryoLiquidPress(interaction)
                        .then(if (selected) Modifier.cryoGlassGem(12.dp) else if (cryoLiquid) Modifier.cryoGlassTile(12.dp) else Modifier.clip(CircleShape).background(deep.copy(alpha = 0.55f)))
                        .clickable(interactionSource = interaction, indication = LocalIndication.current) { onPage(index) },
                    contentAlignment = Alignment.Center
                ) { BootText("${index + 1}", 13.sp, if (selected) deep else Color.White.copy(alpha = 0.85f)) }
            }
        }
        PagerArrow(left = false, enabled = page < count - 1) { onPage(page + 1) }
    }
}

@Composable
private fun PagerArrow(left: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val ice = CryoGlassColors.Ice
    Box(
        modifier = Modifier
            .size(28.dp)
            .then(if (cryoLiquid) Modifier.cryoGlassTile(10.dp, active = enabled) else Modifier.clip(TileShape).background(Brush.linearGradient(listOf(ice.copy(alpha = if (enabled) 0.40f else 0.10f), CryoGlassColors.Deep.copy(alpha = 0.55f)))))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(if (left) R.drawable.ic_keyboard_arrow_left else R.drawable.ic_keyboard_arrow_right),
            contentDescription = null,
            modifier = Modifier.size(19.dp),
            tint = Color.White.copy(alpha = if (enabled) 1f else 0.30f)
        )
    }
}

// ------------------------------------------------------------------ a placa acesa

/** Onde a placa acesa está: a ponta da frente sai antes, a de trás vem depois, e uma luz atravessa ela quando chega. */
@Stable
internal class IceSlab {
    private val top = Animatable(0f); private val bottom = Animatable(0f); private val shine = Animatable(1f)
    private var left by mutableFloatStateOf(0f); private var right by mutableFloatStateOf(0f)
    private var ready by mutableStateOf(false); private var target by mutableStateOf<Pair<Float, Float>?>(null)
    private val body = Path()

    fun moveTo(at: Offset, width: Int, height: Int) {
        left = at.x; right = at.x + width
        val to = at.y to at.y + height; if (target != to) target = to
    }

    @Composable
    fun Animate() {
        val to = target
        LaunchedEffect(to) {
            if (to == null) return@LaunchedEffect
            if (!ready) { top.snapTo(to.first); bottom.snapTo(to.second); ready = true; return@LaunchedEffect }
            val down = to.first > top.value
            val fast = spring<Float>(dampingRatio = 0.78f, stiffness = 640f); val slow = spring<Float>(dampingRatio = 0.66f, stiffness = 260f)
            coroutineScope {
                launch { top.animateTo(to.first, if (down) slow else fast) }
                launch { bottom.animateTo(to.second, if (down) fast else slow) }
                launch { shine.snapTo(0f); shine.animateTo(1f, tween(720, 90, FastOutSlowInEasing)) }
            }
        }
    }

    /** [liquid] = uma gota de vidro lisa, com o brilho em cima, em vez das faces do cristal */
    fun DrawScope.draw(colors: List<Color>, glow: Color, deep: Color, liquid: Boolean) {
        if (!ready) return
        val a = minOf(top.value, bottom.value); val h = maxOf(top.value, bottom.value) - a; val out = 2.dp.toPx(); val x = left - out; val w = right - left + out * 2
        if (w <= 0f || h <= 0f) return
        val r = PlateRadius.toPx(); val round = CornerRadius(minOf(r, h / 2f))
        for (i in 1..4) { val g = i * 1.8.dp.toPx(); drawRoundRect(glow.copy(alpha = 0.20f / i), Offset(x - g, a - g), Size(w + g * 2, h + g * 2), CornerRadius(round.x + g), style = Stroke(2.dp.toPx())) }
        body.rewind(); body.addRoundRect(RoundRect(Rect(x, a, x + w, a + h), round))
        drawPath(body, Brush.linearGradient(colors, Offset(x, a), Offset(x + w, a + h * 0.5f)))
        clipPath(body) {
            fun face(alpha: Float, color: Color, vararg p: Float) = drawPath(Path().apply { moveTo(x + w * p[0], a + h * p[1]); for (i in 2 until p.size step 2) lineTo(x + w * p[i], a + h * p[i + 1]); close() }, color.copy(alpha = alpha))
            if (liquid) drawPath(body, Brush.verticalGradient(0f to Color.White.copy(alpha = 0.62f), 0.42f to Color.White.copy(alpha = 0.10f), 0.70f to Color.Transparent, 1f to Color.White.copy(alpha = 0.26f), startY = a, endY = a + h))
            else {
            //as faces do cristal
            face(0.22f, Color.White, 0f, 0f, 0.27f, 0f, 0.14f, 1f, 0f, 1f)
            face(0.15f, Color.White, 0.50f, 0f, 0.63f, 0f, 0.49f, 1f, 0.36f, 1f)
            face(0.30f, Color.White, 0.78f, 0f, 1f, 0f, 1f, 0.62f)
            face(0.12f, deep, 0.70f, 1f, 1f, 0.62f, 1f, 1f)
            }
            val s = shine.value
            if (s < 1f) { val cx = x - w * 0.2f + w * 1.4f * s; val band = w * 0.20f; drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.75f), Color.Transparent), Offset(cx - band, a), Offset(cx + band, a + h * 0.7f)), Offset(x, a), Size(w, h)) }
        }
        val sw = (if (liquid) 1.8.dp else 1.4.dp).toPx()
        drawRoundRect(Brush.linearGradient(listOf(Color.White, Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.85f)), Offset(x, a), Offset(x + w, a + h)), Offset(x + sw / 2f, a + sw / 2f), Size(w - sw, h - sw), CornerRadius(round.x - sw / 2f), style = Stroke(sw))
    }
}

private data class SlabPainter(val slab: IceSlab, val colors: List<Color>, val glow: Color, val deep: Color, val liquid: Boolean) : AlonePainter {
    //o brilho em volta, e o balanço da mola quando ela chega
    override fun Density.outset(): Float = 24.dp.toPx()
    override fun DrawScope.paint() = with(slab) { draw(colors, glow, deep, liquid) }
}
