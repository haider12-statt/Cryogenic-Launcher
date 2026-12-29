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

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.R
import kotlinx.coroutines.delay
import java.util.Date

val LocalXModePeek = compositionLocalOf<((Boolean) -> Unit)?> { null }

class XModeButton(
    val iconRes: Int,
    val label: String,
    val enabled: Boolean = true,
    val danger: Boolean = false,
    val active: Boolean = false,
    val onClick: (() -> Unit)? = null,
    val panel: (@Composable () -> Unit)? = null,
    /** Nome fixo para abrir este painel de fora do menu (ver [XModePanelRequest]). */
    val id: String? = null,
    /** Painel que precisa de quase a tela toda (ex.: mapa do ChunkBase). */
    val wide: Boolean = false
)

/** Pedido para abrir um painel do menu pelo [XModeButton.id] (ex.: o player de música flutuante). */
object XModePanelRequest {
    var id by mutableStateOf<String?>(null)
}

@Composable
internal fun rememberClockText(): String {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        //acorda só na virada de cada minuto (antes eram 4 vezes por minuto, com até 15 s de atraso)
        while (true) {
            now = Date()
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50L)
        }
    }
    return remember(now) { DateFormat.getTimeFormat(context).format(now) }
}

@Composable
internal fun rememberBattery(): Pair<Int, Boolean> {
    val context = LocalContext.current
    var level by remember { mutableIntStateOf(-1) }
    var charging by remember { mutableStateOf(false) }
    //o sistema avisa quando a bateria muda; nada de ficar consultando de tempos em tempos
    androidx.compose.runtime.DisposableEffect(context) {
        fun read(intent: Intent?) {
            if (intent == null) return
            val l = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            level = if (l >= 0) l * 100 / scale else -1
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        }
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, intent: Intent?) = read(intent)
        }
        val sticky = runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }.getOrNull()
        read(sticky)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return level to charging
}

@Composable
fun XModeMenu(
    visible: Boolean,
    closeScreen: () -> Unit,
    topLabel: String,
    onTopAction: () -> Unit,
    leftButtons: List<XModeButton>,
    rightButtons: List<XModeButton>,
    modeLabel: String = "CRYO-MODE",
    /** Segunda página da asa direita (arrastando para a esquerda). */
    rightPageButtons: List<XModeButton> = emptyList(),
    /** Botão redondo no painel central, ao lado da marca (CryoMods do jogo). */
    centerButton: XModeButton? = null,
    /** API 4: aceita as skins/estilos dos CryoMods (não no editor de controles). */
    allowMods: Boolean = true
) {
    //API 4: skin do menu (menu/menu.json dos CryoMods ativos)
    val skin = if (allowMods) com.russoviller.cryogenic.cmod.CmodSkins.skin else null
    val skinItems = if (allowMods) com.russoviller.cryogenic.cmod.CmodSkins.items else emptyList()
    val hasWidgets = allowMods && skinItems.any { it.widget != null }
    if (allowMods) LaunchedEffect(visible) { com.russoviller.cryogenic.cmod.CmodSkins.menuVisible = visible }
    val modulesLabel = skin?.modulesName?.ifEmpty { null } ?: skin?.name?.ifEmpty { null } ?: stringResource(com.russoviller.cryogenic.R.string.cryo_skin_modules)
    val editHudLabel = stringResource(com.russoviller.cryogenic.R.string.cryo_hud_edit)
    //botões do Launcher escondidos/renomeados pela skin (pelo id estável de cada um)
    val hiddenIds = skin?.hide.orEmpty()
    val renames = skin?.rename.orEmpty()
    fun adjust(list: List<XModeButton>): List<XModeButton> = list.filter { it.id == null || it.id !in hiddenIds }.map { b ->
        val name = b.id?.let { renames[it] }
        if (name == null) b else XModeButton(b.iconRes, name, b.enabled, b.danger, b.active, b.onClick, b.panel, b.id, b.wide)
    }
    val extraButtons = buildList {
        if (skinItems.isNotEmpty() && (skin == null || skin.layout < com.russoviller.cryogenic.cmod.api.CryoMenuStyle.LAYOUT_CARDS)) {
            add(XModeButton(com.russoviller.cryogenic.R.drawable.ic_cryo_view_grid, modulesLabel, id = "cryo.skin_modules", panel = {
                val panelTiles = rememberSkinTiles(
                    items = emptyList(), skin = skin, onOpen = {},
                    onOpenId = { XModePanelRequest.id = it },
                    onEditHud = {
                        com.russoviller.cryogenic.cmod.CmodSkins.editingHud = true
                        closeScreen()
                    }
                )
                SkinModulesPanel(skin, panelTiles)
            }))
        }
        if (hasWidgets && (skin == null || skin.layout < com.russoviller.cryogenic.cmod.api.CryoMenuStyle.LAYOUT_CARDS)) {
            add(XModeButton(com.russoviller.cryogenic.R.drawable.ic_edit_filled, editHudLabel, id = "cryo.edit_hud", onClick = {
                com.russoviller.cryogenic.cmod.CmodSkins.editingHud = true
                closeScreen()
            }))
        }
    }
    val leftButtons = adjust(leftButtons)
    val rightButtons = adjust(rightButtons)
    val rightPageButtons = adjust(rightPageButtons) + extraButtons
    val centerButton = centerButton?.takeIf { it.id == null || it.id !in hiddenIds }
    var expanded by remember { mutableStateOf<XModeButton?>(null) }
    var expandedFromLeft by remember { mutableStateOf(true) }
    var peeking by remember { mutableStateOf(false) }
    LaunchedEffect(visible) { if (!visible) expanded = null }
    //abre direto o painel pedido de fora do menu (quando o menu já está na tela)
    val requested = XModePanelRequest.id
    LaunchedEffect(visible, requested) {
        if (!visible || requested == null) return@LaunchedEffect
        val fromLeft = leftButtons.firstOrNull { it.id == requested }
        val target = fromLeft ?: (rightButtons + rightPageButtons + listOfNotNull(centerButton)).firstOrNull { it.id == requested }
        if (target?.panel != null) {
            expandedFromLeft = fromLeft != null
            expanded = target
        }
        XModePanelRequest.id = null
    }
    LaunchedEffect(expanded) { peeking = false }
    //API 4: estilo/menu dos CryoMods
    val modStyle = com.russoviller.cryogenic.cmod.CmodMenuOverride.style?.style
    val modRenderer = com.russoviller.cryogenic.cmod.CmodMenuOverride.renderer
    val items = remember(leftButtons, rightButtons, rightPageButtons, centerButton) {
        xmodeItems(leftButtons, rightButtons, rightPageButtons, centerButton)
    }
    //ordem da skin também nos layouts Lista/Grade/Barra
    val orderedItems = if (skin == null || skin.order.isEmpty()) items else items.sortedBy { i -> skin.order.indexOf(i.id).let { if (it < 0) Int.MAX_VALUE else it } }
    val context = LocalContext.current
    LaunchedEffect(items) {
        com.russoviller.cryogenic.cmod.CmodMenuOverride.entries = items.map { item ->
            com.russoviller.cryogenic.cmod.api.CryoMenuEntry(
                item.id, item.button.label,
                com.russoviller.cryogenic.cmod.CmodMenuOverride.iconBitmap(context, item.button.iconRes),
                item.group, item.button.panel != null, item.button.active, item.button.danger
            )
        } + com.russoviller.cryogenic.cmod.api.CryoMenuEntry("cryo.top", topLabel, null, com.russoviller.cryogenic.cmod.api.CryoMenuEntry.GROUP_TOP, false, false, true)
    }
    val openItem: (XModeItem) -> Unit = { item ->
        if (item.button.panel != null) {
            expandedFromLeft = item.group == com.russoviller.cryogenic.cmod.api.CryoMenuEntry.GROUP_LEFT
            expanded = item.button
        } else {
            item.button.onClick?.invoke()
        }
    }
    val openById: (String) -> Unit = { id ->
        if (id == "cryo.top") onTopAction() else items.firstOrNull { it.id == id }?.let(openItem)
    }
    //pedido de abrir uma entrada (CryoGameApi.openMenu)
    val pendingEntry = com.russoviller.cryogenic.cmod.CmodMenuOverride.openRequest
    LaunchedEffect(visible, pendingEntry) {
        if (visible && pendingEntry != null) {
            com.russoviller.cryogenic.cmod.CmodMenuOverride.openRequest = null
            if (pendingEntry.isNotEmpty()) openById(pendingEntry)
        }
    }
    val scrimAlpha by animateFloatAsState(if (peeking) 0f else (modStyle?.scrim?.takeIf { it >= 0f }?.let { (it / 0.55f).coerceIn(0f, 1.8f) } ?: 1f), tween(160), label = "scrim")
    BackHandler(enabled = visible && expanded != null) { expanded = null }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(scrimAlpha)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.55f))))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = { if (expanded != null) expanded = null else closeScreen() }
                    )
            )
        }

        //Abertura do dock: um único progresso (0..1) dirige todas as etapas, lido só na fase de
        //desenho/camada (graphicsLayer), sem recompor nada durante a animação
        val intro = remember { Animatable(0f) }
        val dockOpen = visible && expanded == null
        LaunchedEffect(dockOpen) {
            if (dockOpen) intro.animateTo(1f, tween(if (intro.value > 0f) 420 else 680, easing = LinearEasing))
            else intro.animateTo(0f, tween(if (visible) 170 else 260, easing = LinearEasing))
        }
        val dockShown by remember { derivedStateOf { intro.value > 0f } }
        val modLayout = modStyle?.layout ?: com.russoviller.cryogenic.cmod.api.CryoMenuStyle.LAYOUT_DOCK
        val modLabel = modStyle?.label ?: modeLabel
        //skin com layout novo (Cards, Barra lateral, Colunas); um estilo de código com esses layouts
        //ganha uma skin mínima com as cores dele
        val skinForLayout = when {
            !allowMods -> null
            skin != null && skin.layout >= com.russoviller.cryogenic.cmod.api.CryoMenuStyle.LAYOUT_CARDS && (modStyle == null || modStyle.layout == skin.layout) -> skin
            modStyle != null && modLayout >= com.russoviller.cryogenic.cmod.api.CryoMenuStyle.LAYOUT_CARDS -> remember(modStyle) { com.russoviller.cryogenic.cmod.CmodSkins.fromStyle(modStyle) }
            else -> null
        }
        val tiles = rememberSkinTiles(
            items = orderedItems.filter { it.id != "cryo.skin_modules" && it.id != "cryo.edit_hud" },
            skin = skin ?: skinForLayout,
            onOpen = openItem,
            onOpenId = openById,
            onEditHud = {
                com.russoviller.cryogenic.cmod.CmodSkins.editingHud = true
                closeScreen()
            }
        )
        if (modRenderer == null && skinForLayout != null) {
            AnimatedVisibility(
                visible = dockOpen, modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(200)) + androidx.compose.animation.scaleIn(tween(240), initialScale = 0.94f),
                exit = fadeOut(tween(150)) + androidx.compose.animation.scaleOut(tween(160), targetScale = 0.96f)
            ) {
                XModeSkinLayout(skinForLayout, tiles, modLabel, topLabel, onTopAction, closeScreen)
            }
        } else if (modRenderer != null) {
            //menu inteiro de um CryoMod (View dele)
            AnimatedVisibility(visible = dockOpen, enter = fadeIn(tween(180)), exit = fadeOut(tween(140)), modifier = Modifier.fillMaxSize()) {
                val activity = remember(context) { context.findActivity() }
                val host = remember(items, modRenderer) {
                    com.russoviller.cryogenic.cmod.CmodMenuOverride.Host(
                        activity ?: (context as android.app.Activity),
                        com.russoviller.cryogenic.cmod.CmodMenuOverride.entries,
                        onOpen = openById,
                        onClose = closeScreen
                    )
                }
                androidx.compose.ui.viewinterop.AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { _ ->
                        runCatching { modRenderer.renderer.createMenu(host) }.getOrNull()
                            ?: android.widget.FrameLayout(context)
                    },
                    onRelease = { runCatching { modRenderer.renderer.onMenuClosed() } }
                )
            }
        } else if (modLayout == com.russoviller.cryogenic.cmod.api.CryoMenuStyle.LAYOUT_LIST) {
            AnimatedVisibility(
                visible = dockOpen, modifier = Modifier.align(Alignment.CenterStart),
                enter = fadeIn(tween(200)) + androidx.compose.animation.slideInHorizontally(tween(260)) { -it / 2 },
                exit = fadeOut(tween(150)) + androidx.compose.animation.slideOutHorizontally(tween(180)) { -it / 2 }
            ) {
                XModeListLayout(orderedItems, modStyle, modLabel, topLabel, onTopAction, openItem)
            }
        } else if (modLayout == com.russoviller.cryogenic.cmod.api.CryoMenuStyle.LAYOUT_GRID) {
            AnimatedVisibility(
                visible = dockOpen, modifier = Modifier.align(Alignment.Center),
                enter = fadeIn(tween(200)) + androidx.compose.animation.scaleIn(tween(240), initialScale = 0.9f),
                exit = fadeOut(tween(150)) + androidx.compose.animation.scaleOut(tween(160), targetScale = 0.94f)
            ) {
                XModeGridLayout(orderedItems, modStyle, modLabel, topLabel, onTopAction, openItem)
            }
        } else if (modLayout == com.russoviller.cryogenic.cmod.api.CryoMenuStyle.LAYOUT_BAR) {
            AnimatedVisibility(
                visible = dockOpen, modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it }
            ) {
                XModeBarLayout(orderedItems, modStyle, modLabel, onTopAction, openItem)
            }
        } else if (dockShown || dockOpen) BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(bottom = 6.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            //a barra inteira cresce junto (teclas, letras e ícones), até quase a largura da tela
            val zoom = dockZoom(maxWidth, maxHeight); val room = maxWidth * 0.975f / zoom
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density * zoom, density.fontScale)) {
                Box(Modifier.widthIn(max = 800.dp).width(room)) {
                    XModeDock(
                        intro = { intro.value },
                        topLabel = topLabel,
                        onTopAction = onTopAction,
                        leftButtons = leftButtons,
                        rightButtons = rightButtons,
                        rightPageButtons = rightPageButtons,
                        centerButton = centerButton,
                        modeLabel = modLabel,
                        onOpen = { button, fromLeft ->
                            if (button.panel != null) {
                                expandedFromLeft = fromLeft
                                expanded = button
                            } else {
                                button.onClick?.invoke()
                            }
                        }
                    )
                }
            }
        }

        //Painéis dos botões das asas: abrem saindo do lado do botão e, ao fechar/voltar, recolhem
        //para o mesmo lado enquanto o dock volta. O painel fica na tela até o fim da saída (antes ele
        //sumia na hora e a animação de fechar não aparecia). Um progresso só, lido na fase de camada.
        var shownPanel by remember { mutableStateOf<XModeButton?>(null) }
        var shownFromLeft by remember { mutableStateOf(true) }
        val panelAnim = remember { Animatable(0f) }
        val panelTarget = if (visible) expanded else null
        LaunchedEffect(panelTarget) {
            if (panelTarget != null) {
                if (shownPanel != null && shownPanel !== panelTarget) {
                    //troca direta de painel: recolhe o atual rapidinho antes de abrir o outro
                    panelAnim.animateTo(0f, tween(150, easing = FastOutLinearInEasing))
                    panelAnim.snapTo(0f)
                }
                shownFromLeft = expandedFromLeft
                shownPanel = panelTarget
                panelAnim.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
            } else if (shownPanel != null) {
                panelAnim.animateTo(0f, tween(230, easing = FastOutLinearInEasing))
                shownPanel = null
            }
        }
        val panelButton = shownPanel
        if (panelButton != null) {
            val fromLeft = shownFromLeft
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        val p = panelAnim.value
                        alpha = (p * 1.7f).coerceIn(0f, 1f)
                        val scale = 0.72f + 0.28f * p
                        scaleX = scale
                        scaleY = scale
                        translationX = (1f - p) * (if (fromLeft) -36f else 36f) * density
                        translationY = (1f - p) * 56f * density
                        transformOrigin = TransformOrigin(if (fromLeft) 0.12f else 0.88f, 0.92f)
                        compositingStrategy = if (p < 1f) CompositingStrategy.ModulateAlpha else CompositingStrategy.Auto
                    }
            ) {
                CompositionLocalProvider(LocalXModePeek provides { peeking = it }) {
                    XModePanel(
                        button = panelButton,
                        peeking = peeking,
                        onClose = { expanded = null }
                    )
                }
            }
        }
    }
}

@Composable
internal fun XModePanel(button: XModeButton, peeking: Boolean, onClose: () -> Unit) {
    val liquid = CryoLiquid.on
    val modRadius = com.russoviller.cryogenic.cmod.CmodMenuOverride.style?.style?.cornerRadiusDp?.takeIf { it >= 0f }
    val shape = if (modRadius != null) RoundedCornerShape(modRadius.coerceIn(4f, 40f).dp)
        else if (liquid) RoundedCornerShape(28.dp) else cryoChamferShape(20.dp)
    val surface by animateFloatAsState(if (peeking) 0f else 1f, tween(160), label = "surface")
    val content by animateFloatAsState(if (peeking) 0.42f else 1f, tween(160), label = "content")
    val nav = remember { PanelNav() }
    val large by animateFloatAsState(if (button.wide || nav.entries.any { it.wide() }) 1f else 0f, tween(220), label = "large")
    Column(
        modifier = Modifier
            .fillMaxWidth(0.62f + 0.34f * large)
            .fillMaxHeight(0.86f + 0.08f * large)
            .then(if (surface > 0.5f && !liquid) Modifier.cryoGlow(20.dp, selected = true, strength = 0.8f) else Modifier)
            .clip(shape)
            .background(
                if (liquid) Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.16f * surface),
                        CryoGlassColors.Navy.copy(alpha = 0.86f * surface),
                        CryoGlassColors.Deep.copy(alpha = 0.92f * surface)
                    )
                )
                else Brush.verticalGradient(listOf(CryoGlassColors.Navy.copy(alpha = 0.97f * surface), CryoGlassColors.Deep.copy(alpha = 0.98f * surface)))
            )
            .border(
                if (liquid) 1.dp else 1.5.dp,
                if (liquid) Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.15f), CryoGlassColors.Ice.copy(alpha = 0.5f)))
                else Brush.linearGradient(listOf(CryoGlassColors.Ice, CryoGlassColors.Ice.copy(alpha = 0.1f), CryoGlassColors.Aurora)),
                shape
            )
            .alpha(content)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            )
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            //dentro de uma tela do painel: o lugar do ícone vira o botão de voltar
            val inner = nav.entries.lastOrNull()
            if (inner != null) CryoBackButton(enabled = inner.enabled(), onClick = inner.onBack)
            else Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .cryoBackground(cryoGradient()),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    modifier = Modifier.size(19.dp),
                    painter = painterResource(button.iconRes),
                    contentDescription = null,
                    tint = CryoGlassColors.Deep
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (inner != null) button.label else if (liquid) "LIQUID // MODULE" else "CRYO // MODULE",
                    style = if (inner != null) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, letterSpacing = 2.sp, fontSize = 9.sp),
                    color = CryoGlassColors.Ice,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    text = inner?.title?.invoke() ?: button.label,
                    style = MaterialTheme.typography.titleMedium.copy(
                        brush = Brush.horizontalGradient(listOf(Color.White, CryoGlassColors.Ice))
                    ),
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.5f), CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    modifier = Modifier.size(17.dp),
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.generic_close),
                    tint = CryoGlassColors.Ice
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Brush.horizontalGradient(listOf(CryoGlassColors.Ice.copy(alpha = 0.7f), CryoGlassColors.Aurora.copy(alpha = 0.3f), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            CompositionLocalProvider(LocalContentColor provides CryoGlassColors.Frost, LocalPanelNav provides nav) {
                button.panel?.invoke()
            }
        }
    }
}
