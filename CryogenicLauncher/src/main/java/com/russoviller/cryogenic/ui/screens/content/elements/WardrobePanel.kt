/*
 * Cryogenic Launcher (unofficial modified version of Zalith Launcher 2)
 * Copyright (C) 2026 RussoViller
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.russoviller.cryogenic.ui.screens.content.elements

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.game.account.wardrobe.SkinLibrary
import com.russoviller.cryogenic.game.account.wardrobe.SkinModelType
import com.russoviller.cryogenic.ui.components.CryoButton
import com.russoviller.cryogenic.ui.components.CryoDanger
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.CryoTheme
import com.russoviller.cryogenic.ui.components.CryoTonalButton
import com.russoviller.cryogenic.ui.components.cryoBackground
import com.russoviller.cryogenic.ui.components.cryoBorderBrush
import com.russoviller.cryogenic.ui.components.cryoGlow
import com.russoviller.cryogenic.ui.components.cryoGradient
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** O que o guarda-roupa mostra. */
@Immutable
internal data class WardrobeUi(
    val username: String,
    /** null = ainda lendo as skins do aparelho */
    val shelf: SkinLibrary.Shelf?,
    val selected: File?,
    /** modelo do braço da skin mostrada; null = não há o que escolher */
    val arm: SkinModelType?,
    val armEnabled: Boolean,
    val frozen: Boolean,
    val importing: Boolean,
    /** null = a conta não usa capas por aqui */
    val capesLoading: Boolean?,
    /** null = a conta não tem skin própria para tirar */
    val defaultSelected: Boolean?,
    val canApply: Boolean
)

@Stable
internal class WardrobeActions(
    val onDownload: () -> Unit,
    val onCapes: () -> Unit,
    val onImport: () -> Unit,
    val onArm: (SkinModelType) -> Unit,
    val onToggleFrozen: () -> Unit,
    val onPick: (SkinLibrary.Entry) -> Unit,
    val onDelete: (SkinLibrary.Entry) -> Unit,
    val onDefault: () -> Unit,
    val onCancel: () -> Unit,
    val onApply: () -> Unit
)

private val CardShape = RoundedCornerShape(20.dp)
private val CardGap = 8.dp
private val CardMinWidth = 84.dp
private const val VISIBLE_ROWS = 2

/** Recuo dos dois lados: é onde cabem o brilho dos botões, o do cartão marcado e a barra de rolagem. */
private val SideInset = 5.dp

/**
 * O guarda-roupa numa área só: o personagem à esquerda e, à direita, as ações e as skins salvas logo abaixo,
 * sem caixa separada. As skins ficam com todo o espaço que sobra.
 */
@Composable
internal fun WardrobePanel(
    modifier: Modifier,
    ui: WardrobeUi,
    actions: WardrobeActions,
    grid: LazyGridState,
    character: @Composable (Modifier) -> Unit
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        //esquerda: só o personagem, com o nome por cima da cabeça
        Box(Modifier.weight(0.68f).fillMaxHeight().clipToBounds()) {
            character(Modifier.fillMaxSize())
            Column(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                FitText(
                    text = stringResource(R.string.cryo_wardrobe_title),
                    style = MaterialTheme.typography.titleMedium.copy(brush = Brush.horizontalGradient(listOf(Color.White, CryoGlassColors.Ice))),
                    weight = FontWeight.Black
                )
                FitText(
                    text = ui.username,
                    style = MaterialTheme.typography.labelSmall,
                    color = CryoGlassColors.Frost.copy(alpha = 0.75f)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1.32f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            //cada faixa numa camada: um toque num botão não redesenha a janela inteira
            Row(Modifier.fillMaxWidth().graphicsLayer().padding(horizontal = SideInset), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionPill(Modifier.weight(1f), stringResource(R.string.cryo_wardrobe_download_skins), primary = true, onClick = actions.onDownload) {
                    Icon(painterResource(R.drawable.ic_download_2_filled), null, Modifier.size(19.dp), tint = CryoGlassColors.Deep)
                }
                if (ui.capesLoading != null) {
                    ActionPill(Modifier.weight(1f), stringResource(R.string.cryo_wardrobe_capes), loading = ui.capesLoading, onClick = actions.onCapes) {
                        Image(painterResource(R.drawable.ic_cryo_cape), null, Modifier.size(25.dp), contentScale = ContentScale.Fit)
                    }
                }
                ActionPill(Modifier.weight(1f), stringResource(R.string.cryo_wardrobe_import_png), loading = ui.importing, onClick = actions.onImport) {
                    Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp), tint = CryoGlassColors.Ice)
                }
            }

            BoxWithConstraints(Modifier.fillMaxWidth().graphicsLayer().padding(horizontal = SideInset)) {
                val narrow = maxWidth < 380.dp
                val armWidth = if (narrow) maxWidth * 0.46f else (maxWidth * 0.52f).coerceAtMost(270.dp)
                Row(
                    modifier = Modifier.fillMaxWidth().height(36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FitText(
                            modifier = Modifier.weight(1f, fill = false),
                            text = stringResource(R.string.cryo_wardrobe_saved),
                            style = if (narrow) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
                            weight = FontWeight.Black,
                            color = CryoGlassColors.Ice,
                            align = TextAlign.Start,
                            lines = 2
                        )
                        ui.shelf?.let { shelf ->
                            Text(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(CryoGlassColors.Ice.copy(alpha = 0.18f))
                                    .padding(horizontal = 9.dp, vertical = 2.dp),
                                text = shelf.entries.size.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }
                    }
                    ui.arm?.let { ArmSwitch(Modifier.width(armWidth), it, ui.armEnabled, actions.onArm) }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(CryoGlassColors.Ice.copy(alpha = 0.12f))
                            .border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.45f), CircleShape)
                            .clickable(onClick = actions.onToggleFrozen),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painterResource(if (ui.frozen) R.drawable.ic_play_arrow_filled else R.drawable.ic_pause_filled),
                            stringResource(if (ui.frozen) R.string.cryo_wardrobe_animate else R.string.cryo_wardrobe_freeze),
                            Modifier.size(19.dp),
                            tint = CryoGlassColors.Ice
                        )
                    }
                }
            }

            SavedSkins(Modifier.weight(1f).fillMaxWidth(), ui, actions, grid)

            Row(Modifier.fillMaxWidth().graphicsLayer(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CryoTonalButton(modifier = Modifier.weight(1f), onClick = actions.onCancel) {
                    Text(text = stringResource(R.string.generic_cancel), maxLines = 1)
                }
                CryoButton(modifier = Modifier.weight(1f), enabled = ui.canApply, onClick = actions.onApply) {
                    Text(text = stringResource(R.string.cryo_wardrobe_apply), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SavedSkins(modifier: Modifier, ui: WardrobeUi, actions: WardrobeActions, grid: LazyGridState) {
    val shelf = ui.shelf
    if (shelf == null || (shelf.entries.isEmpty() && ui.defaultSelected == null)) {
        Box(modifier, contentAlignment = Alignment.Center) {
            if (shelf == null) CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.5.dp, color = CryoGlassColors.Ice)
            else Text(
                text = stringResource(R.string.cryo_wardrobe_empty),
                style = MaterialTheme.typography.labelLarge,
                color = CryoGlassColors.Frost.copy(alpha = 0.7f),
                textAlign = TextAlign.Center
            )
        }
        return
    }
    //só um cartão por vez pergunta se pode apagar; rolar a lista desiste
    var asking by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(grid) { snapshotFlow { grid.isScrollInProgress }.collect { if (it) asking = null } }
    val onAsk = remember { { file: File? -> asking = file } }

    BoxWithConstraints(modifier) {
        val cards = shelf.entries.size + if (ui.defaultSelected != null) 1 else 0
        val columns = ((maxWidth - SideInset * 2 + CardGap) / (CardMinWidth + CardGap)).toInt().coerceAtLeast(1)
        val free = maxHeight - SideInset * 2
        //a altura do cartão sai do espaço livre: poucas skins ficam grandes numa fileira só; com mais, cabem duas inteiras
        val cardHeight = if (cards <= columns) free.coerceIn(84.dp, 156.dp)
        else ((free - CardGap * (VISIBLE_ROWS - 1)) / VISIBLE_ROWS).coerceIn(84.dp, 136.dp)
        val look = rememberCardLook((maxWidth - SideInset * 2 - CardGap * (columns - 1)) / columns)
        LazyVerticalGrid(
            modifier = Modifier.fillMaxSize(),
            state = grid,
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(SideInset),
            horizontalArrangement = Arrangement.spacedBy(CardGap),
            verticalArrangement = Arrangement.spacedBy(CardGap, if (cards <= columns) Alignment.CenterVertically else Alignment.Top)
        ) {
            if (ui.defaultSelected != null) {
                item(key = "default", contentType = "default") {
                    DefaultSkinCard(Modifier.fillMaxWidth().height(cardHeight), look, ui.defaultSelected, actions.onDefault)
                }
            }
            items(shelf.entries, key = { it.file.absolutePath }, contentType = { "skin" }) { entry ->
                SkinCard(
                    modifier = Modifier.animateItem(fadeInSpec = null).fillMaxWidth().height(cardHeight),
                    entry = entry,
                    look = look,
                    selected = ui.selected == entry.file,
                    inUse = shelf.inUse == entry.file,
                    asking = asking == entry.file,
                    onPick = actions.onPick,
                    onAsk = onAsk,
                    onDelete = actions.onDelete
                )
            }
        }
        ScrollMark(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(3.dp), grid)
    }
}

/** Em que altura da lista você está. Fica numa camada própria: rolar redesenha só este risquinho e desloca os cartões prontos. */
@Composable
private fun ScrollMark(modifier: Modifier, grid: LazyGridState) = Spacer(
    modifier.graphicsLayer().drawBehind {
        if (!grid.canScrollBackward && !grid.canScrollForward) return@drawBehind
        val info = grid.layoutInfo
        val first = info.visibleItemsInfo.firstOrNull() ?: return@drawBehind
        val columns = info.maxSpan.coerceAtLeast(1)
        val step = first.size.height + CardGap.toPx()
        val total = (info.totalItemsCount + columns - 1) / columns * step
        val seen = (size.height / total).coerceIn(0.12f, 1f)
        val at = ((first.row * step - first.offset.y) / (total - size.height).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val bar = Size(size.width, size.height * seen)
        val radius = CornerRadius(size.width / 2f)
        drawRoundRect(CryoGlassColors.Ice.copy(alpha = 0.14f), cornerRadius = radius)
        drawRoundRect(CryoGlassColors.Ice.copy(alpha = 0.85f), Offset(0f, (size.height - bar.height) * at), bar, radius)
    }
)

/** Tudo que os cartões têm em comum, preparado uma vez só: textos já medidos, ícones e cores. */
@Immutable
private class CardLook(
    val wide: TextLayoutResult, val slim: TextLayoutResult, val inUse: TextLayoutResult, val reset: TextLayoutResult,
    val trash: Painter, val restart: Painter,
    val ice: Color, val aurora: Color, val deep: Color, val navy: Color,
    val deleteLabel: String
)

@Composable
private fun rememberCardLook(cardWidth: Dp): CardLook {
    val measurer = rememberTextMeasurer(8)
    val density = LocalDensity.current
    val style = LocalTextStyle.current.merge(MaterialTheme.typography.labelSmall)
        .copy(fontSize = 9.5.sp, lineHeight = 13.sp, letterSpacing = 0.6.sp, shadow = null, fontWeight = FontWeight.Black)
    val inUse = stringResource(R.string.cryo_account_in_use)
    val reset = stringResource(R.string.generic_reset)
    val delete = stringResource(R.string.generic_delete)
    val trash = painterResource(R.drawable.ic_delete_outlined)
    val restart = painterResource(R.drawable.ic_restart_alt)
    val spec = CryoTheme.spec
    return remember(cardWidth, density, style, inUse, reset, delete, trash, restart, spec) {
        val room = with(density) { (cardWidth - 34.dp).toPx() }
        fun fit(text: String): TextLayoutResult {
            var size = 9.5f
            var laid = measurer.measure(text, style, maxLines = 1, softWrap = false, density = density)
            while (laid.size.width > room && size > 6f) {
                size -= 0.5f
                laid = measurer.measure(text, style.copy(fontSize = size.sp), maxLines = 1, softWrap = false, density = density)
            }
            return laid
        }
        CardLook(fit("WIDE"), fit("SLIM"), fit(inUse), fit(reset), trash, restart, spec.ice, spec.aurora, spec.deep, spec.navy, delete)
    }
}

private val TagHeight = 15.dp
private val TagBottom = 6.dp
/** canto do cartão que apaga: bem maior que o desenho da lixeira */
private val TrashTouch = 42.dp

/**
 * Um cartão inteiro num desenho só, guardado pronto: sem recortes, camadas nem componentes dentro dele. Eram mais de dez por
 * cartão, e rolar a lista montava e redesenhava todos.
 */
private fun Modifier.cardArt(
    look: CardLook, selected: Boolean, dimmed: Boolean, tag: TextLayoutResult, tagFilled: Boolean, trash: Boolean, picture: DrawScope.(Rect) -> Unit
): Modifier = this.graphicsLayer {
    //guardado como imagem: rolar só desloca, sem refazer os degradês. O marcado fica de fora: o brilho dele passa da borda
    compositingStrategy = if (selected) CompositingStrategy.Auto else CompositingStrategy.Offscreen
}.drawWithCache {
    val corner = CornerRadius(20.dp.toPx())
    val fill = Brush.verticalGradient(
        if (selected) listOf(look.ice.copy(alpha = 0.34f), look.navy) else listOf(Color.White.copy(alpha = 0.09f), look.navy.copy(alpha = 0.55f))
    )
    val edge = Brush.linearGradient(
        if (selected) listOf(look.ice, look.ice.copy(alpha = 0.35f), look.aurora) else listOf(look.ice.copy(alpha = 0.30f), look.ice.copy(alpha = 0.10f))
    )
    val line = (if (selected) 2.dp else 1.dp).toPx()
    val tagW = tag.size.width + 18.dp.toPx(); val tagH = TagHeight.toPx()
    val tagAt = Offset((size.width - tagW) / 2f, size.height - TagBottom.toPx() - tagH)
    val tagFill = Brush.horizontalGradient(listOf(look.ice, look.aurora), tagAt.x, tagAt.x + tagW)
    val area = Rect(0f, 7.dp.toPx(), size.width, tagAt.y - 4.dp.toPx())
    val center = Offset(size.width - 19.dp.toPx(), 19.dp.toPx()); val disc = 12.5.dp.toPx(); val icon = 15.dp.toPx()
    val tint = ColorFilter.tint(CryoDanger)
    fun inset(by: Float) = Size(size.width - by * 2f, size.height - by * 2f)
    onDrawBehind {
        if (selected) for ((grow, alpha) in GLOW) {
            val g = grow.dp.toPx()
            drawRoundRect(look.ice.copy(alpha = alpha), Offset(-g / 2f, -g / 2f), inset(-g / 2f), CornerRadius(corner.x + g / 2f), Stroke(g))
        }
        drawRoundRect(fill, cornerRadius = corner)
        drawRoundRect(edge, Offset(line / 2f, line / 2f), inset(line / 2f), CornerRadius(corner.x - line / 2f), style = Stroke(line))
        if (dimmed) return@onDrawBehind
        picture(area)
        val round = CornerRadius(tagH / 2f)
        if (tagFilled) drawRoundRect(tagFill, tagAt, Size(tagW, tagH), round) else drawRoundRect(look.ice.copy(alpha = 0.14f), tagAt, Size(tagW, tagH), round)
        drawText(tag, if (tagFilled) look.deep else look.ice, Offset(tagAt.x + 9.dp.toPx(), tagAt.y + (tagH - tag.size.height) / 2f))
        if (trash) {
            drawCircle(look.deep.copy(alpha = 0.65f), disc, center)
            drawCircle(CryoDanger.copy(alpha = 0.7f), disc - 0.5.dp.toPx(), center, style = Stroke(1.dp.toPx()))
            translate(center.x - icon / 2f, center.y - icon / 2f) { with(look.trash) { draw(Size(icon, icon), colorFilter = tint) } }
        }
    }
}

/** brilho em volta do cartão marcado: largura (dp) e força de cada traço */
private val GLOW = listOf(4.5f to 0.16f, 2.6f to 0.26f, 1.2f to 0.45f)

/** Skin salva: corpo inteiro, WIDE/SLIM (ou "Em uso") e a lixeira, que pergunta antes de apagar. */
@Composable
private fun SkinCard(
    modifier: Modifier,
    entry: SkinLibrary.Entry,
    look: CardLook,
    selected: Boolean,
    inUse: Boolean,
    asking: Boolean,
    onPick: (SkinLibrary.Entry) -> Unit,
    onAsk: (File?) -> Unit,
    onDelete: (SkinLibrary.Entry) -> Unit
) {
    val slim = entry.model == SkinModelType.ALEX
    //quase sempre já está pronta (ver [warmSkinFronts]); lida só na hora de desenhar
    val body = produceState(skinFrontCache.get(skinFrontKey(entry.file, slim)), entry) {
        if (value == null) value = withContext(Dispatchers.IO) { skinFrontBitmap(entry.file, slim) }
    }
    val tag = if (inUse) look.inUse else if (slim) look.slim else look.wide
    Box(
        modifier
            .cardArt(look, selected, dimmed = asking, tag = tag, tagFilled = inUse, trash = true) { area ->
                body.value?.let { image ->
                    val h = area.height.roundToInt(); val w = h / 2
                    drawImage(image, dstOffset = IntOffset(((area.width - w) / 2f).roundToInt(), area.top.roundToInt()), dstSize = IntSize(w, h), filterQuality = FilterQuality.None)
                }
            }
            .pointerInput(entry) {
                val corner = TrashTouch.toPx()
                detectTapGestures { at -> if (at.x > size.width - corner && at.y < corner) onAsk(entry.file) else { onAsk(null); onPick(entry) } }
            }
            .semantics {
                role = Role.Button
                this.selected = selected
                contentDescription = tag.layoutInput.text.text
                onClick { onPick(entry); true }
                customActions = listOf(CustomAccessibilityAction(look.deleteLabel) { onAsk(entry.file); true })
            }
    ) {
        if (asking) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 7.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) {
                AskButton(look.deleteLabel, danger = true, onClick = { onAsk(null); onDelete(entry) })
                AskButton(stringResource(R.string.generic_cancel), danger = false, onClick = { onAsk(null) })
            }
        }
    }
}

@Composable
private fun AskButton(text: String, danger: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(CircleShape)
            .background(if (danger) CryoDanger else CryoGlassColors.Deep.copy(alpha = 0.85f))
            .border(1.dp, if (danger) Color.White.copy(alpha = 0.55f) else CryoGlassColors.Ice.copy(alpha = 0.5f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        FitText(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(shadow = null),
            weight = FontWeight.Black,
            color = if (danger) Color(0xFF2A0610) else Color.White
        )
    }
}

/** Conta local: tirar a skin e voltar para a padrão do jogo. */
@Composable
private fun DefaultSkinCard(modifier: Modifier, look: CardLook, selected: Boolean, onClick: () -> Unit) = Box(
    modifier
        .cardArt(look, selected, dimmed = false, tag = look.reset, tagFilled = false, trash = false) { area ->
            val icon = 22.dp.toPx(); val tint = ColorFilter.tint(look.ice)
            drawCircle(look.ice.copy(alpha = 0.16f), 19.dp.toPx(), area.center)
            translate(area.center.x - icon / 2f, area.center.y - icon / 2f) { with(look.restart) { draw(Size(icon, icon), colorFilter = tint) } }
        }
        .clip(CardShape)
        .clickable(onClickLabel = look.reset.layoutInput.text.text, role = Role.Button, onClick = onClick)
)

/** Braços largos ou finos: uma chave só, com os dois lados do mesmo tamanho. */
@Composable
private fun ArmSwitch(modifier: Modifier, model: SkinModelType, enabled: Boolean, onArm: (SkinModelType) -> Unit) {
    Row(
        modifier = modifier
            .height(36.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .background(CryoGlassColors.Deep.copy(alpha = 0.55f))
            .border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.35f), CircleShape)
            .padding(3.dp)
    ) {
        listOf(
            SkinModelType.STEVE to R.string.account_change_skin_arm_wide,
            SkinModelType.ALEX to R.string.account_change_skin_arm_slim
        ).forEach { (type, label) ->
            val on = model == type
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .then(if (on) Modifier.cryoBackground(cryoGradient()) else Modifier)
                    .clickable(enabled = enabled && !on) { onArm(type) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                FitText(
                    text = stringResource(label),
                    style = MaterialTheme.typography.labelMedium.copy(shadow = null),
                    weight = FontWeight.Black,
                    color = if (on) CryoGlassColors.Deep else Color.White.copy(alpha = 0.85f),
                    lines = 2
                )
            }
        }
    }
}

@Composable
private fun ActionPill(
    modifier: Modifier,
    text: String,
    primary: Boolean = false,
    loading: Boolean = false,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Row(
        modifier = modifier
            .height(44.dp)
            .then(if (primary) Modifier.cryoGlow(22.dp, selected = true, strength = 0.5f, maxSpread = 6.dp) else Modifier)
            .clip(CircleShape)
            .then(
                if (primary) Modifier.cryoBackground(cryoGradient())
                else Modifier.background(Brush.horizontalGradient(listOf(CryoGlassColors.Ice.copy(alpha = 0.18f), CryoGlassColors.Aurora.copy(alpha = 0.10f))))
            )
            .border(1.dp, if (primary) Brush.linearGradient(listOf(Color.White.copy(alpha = 0.8f), CryoGlassColors.Ice)) else cryoBorderBrush(), CircleShape)
            .clickable(enabled = !loading, onClick = onClick)
            .padding(start = 6.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(if (primary) Color.White.copy(alpha = 0.35f) else CryoGlassColors.Deep.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center
        ) {
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = CryoGlassColors.Ice) else icon()
        }
        FitText(
            modifier = Modifier.weight(1f),
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(shadow = null),
            weight = FontWeight.Black,
            color = if (primary) CryoGlassColors.Deep else Color.White,
            align = TextAlign.Start,
            lines = 2
        )
    }
}

/** Texto que diminui a letra até caber, em qualquer idioma. Com duas linhas, quebra só entre as palavras. */
@Composable
private fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle,
    weight: FontWeight = FontWeight.Medium,
    color: Color = Color.Unspecified,
    align: TextAlign = TextAlign.Center,
    min: TextUnit = 7.sp,
    lines: Int = 1
) {
    @Composable
    fun Line(modifier: Modifier, max: TextUnit) = Text(
        text = text,
        modifier = modifier,
        style = if (lines > 1) style.copy(lineHeight = 1.05.em) else style,
        fontWeight = weight,
        color = color,
        textAlign = align,
        maxLines = lines,
        softWrap = lines > 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = min, maxFontSize = max, stepSize = 0.5.sp)
    )
    if (lines == 1) return Line(modifier, style.fontSize)
    val measurer = rememberTextMeasurer()
    val base = LocalTextStyle.current.merge(style).copy(fontWeight = weight)
    val word = remember(text, base) { text.split(' ').maxOf { measurer.measure(it, base, maxLines = 1).size.width } }
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart.takeIf { align == TextAlign.Start } ?: Alignment.Center) {
        val fit = (constraints.maxWidth * 0.98f / word.coerceAtLeast(1)).coerceAtMost(1f)
        Line(Modifier, (style.fontSize.value * fit).coerceAtLeast(min.value + 0.5f).sp)
    }
}

/** Miniaturas já montadas (rolar a lista não decodifica a skin de novo). */
private val skinFrontCache = LruCache<String, ImageBitmap>(160)

/** O nome do arquivo já é o hash do conteúdo: não precisa consultar o disco para cada cartão. */
private fun skinFrontKey(file: File, slim: Boolean) = "${file.name}:$slim"

/** Frente da skin (corpo inteiro, 16 x 32 px) para os cartões das skins salvas. */
private fun skinFrontBitmap(file: File, slim: Boolean): ImageBitmap? {
    val key = skinFrontKey(file, slim)
    skinFrontCache.get(key)?.let { return it }
    return buildSkinFrontBitmap(file, slim)?.also { skinFrontCache.put(key, it) }
}

/** Deixa prontas as miniaturas das primeiras skins antes de a lista aparecer: os cartões já entram desenhados. */
internal fun warmSkinFronts(entries: List<SkinLibrary.Entry>) =
    entries.take(80).forEach { skinFrontBitmap(it.file, it.model == SkinModelType.ALEX) }

private fun buildSkinFrontBitmap(file: File, slim: Boolean): ImageBitmap? = runCatching {
    val src = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching null
    val modern = src.height >= 64
    val out = Bitmap.createBitmap(16, 32, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    fun part(x: Int, y: Int, w: Int, h: Int, dx: Int, dy: Int, mirror: Boolean = false) {
        if (x + w > src.width || y + h > src.height) return
        val piece = Bitmap.createBitmap(src, x, y, w, h)
        val p = if (mirror) {
            val m = Matrix().apply { preScale(-1f, 1f) }
            Bitmap.createBitmap(piece, 0, 0, w, h, m, false)
        } else piece
        c.drawBitmap(p, dx.toFloat(), dy.toFloat(), null)
    }
    val armW = if (slim) 3 else 4
    val armOff = if (slim) 1 else 0
    //cabeça, corpo, braços e pernas (frente) + camadas de cima
    part(8, 8, 8, 8, 4, 0)
    part(20, 20, 8, 12, 4, 8)
    part(44, 20, armW, 12, armOff, 8)
    if (modern) part(36, 52, armW, 12, 12, 8) else part(44, 20, armW, 12, 12, 8, mirror = true)
    part(4, 20, 4, 12, 4, 20)
    if (modern) part(20, 52, 4, 12, 8, 20) else part(4, 20, 4, 12, 8, 20, mirror = true)
    part(40, 8, 8, 8, 4, 0)
    if (modern) {
        part(20, 36, 8, 12, 4, 8)
        part(44, 36, armW, 12, armOff, 8)
        part(52, 52, armW, 12, 12, 8)
        part(4, 36, 4, 12, 4, 20)
        part(4, 52, 4, 12, 8, 20)
    }
    out.asImageBitmap()
}.getOrNull()
