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

package com.russoviller.cryogenic.ui.screens.content.elements

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.ui.components.CryoDialog as Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Immutable
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.components.CryoTheme
import com.russoviller.cryogenic.game.account.Account
import com.russoviller.cryogenic.game.account.AccountsManager
import com.russoviller.cryogenic.game.account.wardrobe.OfficialCape
import com.russoviller.cryogenic.game.account.wardrobe.OfficialCapes
import com.russoviller.cryogenic.game.account.isLocalAccount
import com.russoviller.cryogenic.game.account.wardrobe.EmptyCape
import com.russoviller.cryogenic.game.account.yggdrasil.PlayerProfile
import com.russoviller.cryogenic.game.account.yggdrasil.getFile
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.cryoBackground
import com.russoviller.cryogenic.ui.components.cryoChamferShape
import com.russoviller.cryogenic.ui.components.cryoGradient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import com.russoviller.cryogenic.ui.components.safeRadialGradient

fun capeFrontOf(bytes: ByteArray): ImageBitmap? {
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val scale = (bitmap.width / 64).coerceAtLeast(1)
    if (bitmap.width < 22 * scale || bitmap.height < 17 * scale) return null
    val out = Bitmap.createBitmap(bitmap, scale, scale, 10 * scale, 16 * scale)
    return out.asImageBitmap()
}

private object CapeGalleryCache {
    @Volatile
    var capes: List<OfficialCape>? = null
    val bytes = ConcurrentHashMap<String, ByteArray>()
    val previews = ConcurrentHashMap<String, ImageBitmap>()
    val failedPreviews: MutableSet<String> = ConcurrentHashMap.newKeySet()
    val scroll = ConcurrentHashMap<String, Pair<Int, Int>>()
    val downloads = Semaphore(4)
}

private data class CapeEntry(
    val key: String,
    val name: String,
    val official: OfficialCape?,
    val owned: PlayerProfile.Cape?
)

private fun textureHashOf(url: String): String = url.substringBefore('?').substringAfterLast('/').lowercase()

private fun buildCapeEntries(capes: List<OfficialCape>, owned: List<PlayerProfile.Cape>?): List<CapeEntry> {
    if (owned == null) return capes.map { CapeEntry(it.texture, it.alias.ifBlank { it.name }, it, null) }
    val used = HashSet<String>()
    val ownedEntries = owned.filter { it.id.isNotEmpty() }.map { cape ->
        val hash = textureHashOf(cape.url)
        val match = capes.firstOrNull { official ->
            official.texture !in used && (
                cape.alias.equals(official.alias, ignoreCase = true) ||
                    cape.alias.equals(official.name, ignoreCase = true) ||
                    (hash.isNotEmpty() && textureHashOf(official.texture) == hash)
                )
        }
        if (match != null) used.add(match.texture)
        CapeEntry(
            key = match?.texture ?: "owned:${cape.id}",
            name = cape.alias.ifBlank { match?.alias?.ifBlank { match.name } ?: cape.id },
            official = match,
            owned = cape
        )
    }
    val rest = capes.filter { it.texture !in used }.map { CapeEntry(it.texture, it.alias.ifBlank { it.name }, it, null) }
    return ownedEntries + rest
}

private fun downloadCapeBytes(entry: CapeEntry): ByteArray? {
    return try {
        entry.official?.let { OfficialCapes.download(it) }
            ?: entry.owned?.let { cape ->
                val file = cape.getFile(PathManager.DIR_ACCOUNT_CAPE)
                if (file.exists()) file.readBytes() else java.net.URL(cape.url).readBytes()
            }
    } catch (_: Exception) {
        null
    }
}

private suspend fun loadCapeBytes(entry: CapeEntry, priority: Boolean = false): ByteArray? {
    CapeGalleryCache.bytes[entry.key]?.let { return it }
    val bytes = withContext(Dispatchers.IO) {
        if (priority) {
            downloadCapeBytes(entry) ?: downloadCapeBytes(entry)
        } else {
            CapeGalleryCache.downloads.withPermit {
                CapeGalleryCache.bytes[entry.key] ?: downloadCapeBytes(entry)
            }
        }
    }
    if (bytes != null) CapeGalleryCache.bytes[entry.key] = bytes
    kotlinx.coroutines.yield()
    return bytes
}

@Composable
fun OfflineCapeDialog(
    account: Account,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
    owned: List<PlayerProfile.Cape>? = null,
    selectedOwned: PlayerProfile.Cape? = null,
    onSelectOwned: (PlayerProfile.Cape) -> Unit = {}
) {
    val microsoft = owned != null
    val local = account.isLocalAccount()
    val scope = rememberCoroutineScope()
    val targetFile = remember(account.uniqueUUID) { if (local) account.getCapeFile() else account.getCapeOverrideFile() }
    val sourceFile = remember(account.uniqueUUID) { account.getCapeSourceFile() }

    var capes by remember { mutableStateOf(CapeGalleryCache.capes) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var hasTarget by remember { mutableStateOf(targetFile.exists()) }
    var activeKey by remember {
        mutableStateOf(
            if (targetFile.exists()) runCatching { sourceFile.readText().trim() }.getOrNull()?.ifEmpty { null } else null
        )
    }
    val previews = remember {
        mutableStateMapOf<String, ImageBitmap?>().apply { putAll(CapeGalleryCache.previews) }
    }

    LaunchedEffect(Unit) {
        if (capes == null) {
            val result = withContext(Dispatchers.IO) { runCatching { OfficialCapes.fetch() } }
            result.onSuccess {
                CapeGalleryCache.capes = it
                capes = it
            }.onFailure { failed = true }
        }
    }

    val ownedHolder = remember { arrayOfNulls<List<PlayerProfile.Cape>>(1) }
    if (owned != null && (owned.isNotEmpty() || ownedHolder[0] == null)) ownedHolder[0] = owned
    val stableOwned = if (owned == null) null else ownedHolder[0]
    val entries = remember(capes, stableOwned) { capes?.let { buildCapeEntries(it, stableOwned) } }
    val ownedCount = remember(entries) { entries?.count { it.owned != null } ?: 0 }

    val scrollKey = account.uniqueUUID
    val scrollState = rememberScrollState(CapeGalleryCache.scroll[scrollKey]?.first ?: 0)
    val gesture = remember { CapeScrollGesture() }
    var anchor by remember { mutableIntStateOf(scrollState.value) }
    LaunchedEffect(scrollState) {
        var userSession = false
        var wasInProgress = false
        snapshotFlow {
            CapeScrollSnapshot(scrollState.value, scrollState.maxValue, scrollState.isScrollInProgress, gesture.dragging)
        }.collect { snap ->
            if (snap.inProgress && !wasInProgress) userSession = gesture.isUserDriven()
            val endedUserSession = !snap.inProgress && wasInProgress && userSession
            wasInProgress = snap.inProgress
            if (!snap.inProgress) userSession = false
            if (snap.max == Int.MAX_VALUE) return@collect
            if (snap.dragging || userSession || endedUserSession) {
                anchor = snap.value
                CapeGalleryCache.scroll[scrollKey] = snap.value to 0
                return@collect
            }
            val target = anchor.coerceIn(0, snap.max)
            if (snap.value != target) scrollState.scrollTo(target)
        }
    }

    LaunchedEffect(entries) {
        entries?.forEach { entry ->
            if (previews.containsKey(entry.key) || entry.key in CapeGalleryCache.failedPreviews) return@forEach
            launch {
                val bitmap = loadCapeBytes(entry)?.let { bytes ->
                    withContext(Dispatchers.Default) { runCatching { capeFrontOf(bytes) }.getOrNull() }
                }
                if (bitmap != null) CapeGalleryCache.previews[entry.key] = bitmap
                else CapeGalleryCache.failedPreviews.add(entry.key)
                previews[entry.key] = bitmap
            }
        }
    }

    val density = LocalDensity.current
    val hostHeight = LocalWindowInfo.current.containerSize.height
    val maxDialogHeight = remember(hostHeight, density) {
        with(density) { (hostHeight * 0.96f).toDp() }.takeIf { it > 0.dp } ?: Dp.Unspecified
    }

    var applyJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val wardrobeDirty = remember { booleanArrayOf(false) }
    DisposableEffect(Unit) {
        onDispose { if (wardrobeDirty[0]) AccountsManager.refreshWardrobe() }
    }

    fun clearTarget(afterClear: () -> Unit) {
        applyJob?.cancel()
        busy = null
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching { targetFile.delete() }
                runCatching { sourceFile.delete() }
            }
            hasTarget = false
            activeKey = null
            afterClear()
            wardrobeDirty[0] = true
            onChanged()
        }
    }

    fun applyEntry(entry: CapeEntry) {
        val ownedCape = entry.owned
        if (microsoft && ownedCape != null) {
            clearTarget { onSelectOwned(ownedCape) }
            return
        }
        applyJob?.cancel()
        busy = entry.key
        applyJob = scope.launch {
            val ok = runCatching {
                val bytes = loadCapeBytes(entry, priority = true) ?: error("download")
                withContext(Dispatchers.IO) {
                    targetFile.parentFile?.mkdirs()
                    targetFile.writeBytes(bytes)
                    sourceFile.writeText(entry.key)
                }
            }.isSuccess
            if (busy == entry.key) busy = null
            if (ok) {
                hasTarget = true
                activeKey = entry.key
                wardrobeDirty[0] = true
                onChanged()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        com.russoviller.cryogenic.ui.components.CryoTheme.QuietWhileOpen()
        Column(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(0.9f)
                .heightIn(max = maxDialogHeight)
                .fillMaxHeight()
                .wardrobeGlass(RoundedCornerShape(24.dp), 24.dp, com.russoviller.cryogenic.ui.components.cryoLiquid)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(cryoChamferShape(10.dp))
                        .cryoBackground(cryoGradient()),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        modifier = Modifier.size(22.dp),
                        painter = painterResource(R.drawable.ic_styler),
                        contentDescription = null,
                        tint = CryoGlassColors.Deep
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.cryo_capes_kicker),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, letterSpacing = 2.sp),
                        color = CryoGlassColors.Ice
                    )
                    Text(
                        text = stringResource(R.string.cryo_capes_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Black,
                            brush = Brush.horizontalGradient(listOf(Color.White, CryoGlassColors.Ice))
                        )
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.5f), CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        modifier = Modifier.size(18.dp),
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.generic_close),
                        tint = CryoGlassColors.Ice
                    )
                }
            }
            Text(
                text = stringResource(
                    when {
                        local -> R.string.cryo_capes_summary
                        microsoft -> R.string.cryo_capes_summary_ms
                        else -> R.string.cryo_capes_summary_online
                    }
                ),
                style = MaterialTheme.typography.labelSmall,
                color = CryoGlassColors.Frost.copy(alpha = 0.75f)
            )
            if (microsoft) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OwnedMark()
                    Text(
                        text = stringResource(R.string.cryo_capes_owned_count, ownedCount),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                val list = entries
                when {
                    list == null && failed -> Text(
                        modifier = Modifier.align(Alignment.Center),
                        text = stringResource(R.string.cryo_capes_failed),
                        color = CryoGlassColors.Frost
                    )
                    list == null -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val spacing = 10.dp
                        val look = rememberCapeLook()
                        val columns = (((maxWidth - 4.dp) + spacing) / (96.dp + spacing)).toInt().coerceAtLeast(1)
                        val rows = remember(list, columns) { (listOf<CapeEntry?>(null) + list).chunked(columns) }
                        //abre com o que cabe na tela e monta o resto uma fileira por quadro (voltando a um ponto lá embaixo, monta tudo)
                        var shown by remember(rows) { mutableIntStateOf(if (anchor > 0) rows.size else minOf(rows.size, 4)) }
                        LaunchedEffect(rows) {
                            while (shown < rows.size) {
                                androidx.compose.runtime.withFrameNanos { }
                                shown++
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .capeScrollGesture(gesture)
                                .verticalScroll(scrollState, overscrollEffect = null)
                                .padding(2.dp),
                            verticalArrangement = Arrangement.spacedBy(spacing)
                        ) {
                            rows.take(shown).forEach { row ->
                                Row(
                                    //uma camada por fileira: rolar só desloca as que aparecem
                                    modifier = Modifier.fillMaxWidth().graphicsLayer(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing)
                                ) {
                                    row.forEach { entry ->
                                        key(entry?.key ?: "none") {
                                            //lido dentro do cartão: cada capa que chega redesenha só o cartão dela, não a lista toda
                                            CapeCell(
                                                modifier = Modifier.weight(1f),
                                                entry = entry,
                                                owned = microsoft && entry?.owned != null,
                                                look = look,
                                                preview = { previews[it.key] },
                                                selected = {
                                                    when {
                                                        entry == null -> !hasTarget && (!microsoft || selectedOwned == null || selectedOwned.id.isEmpty())
                                                        hasTarget -> activeKey == entry.key
                                                        microsoft -> entry.owned != null && selectedOwned != null &&
                                                            selectedOwned.id.isNotEmpty() && selectedOwned.id == entry.owned.id
                                                        else -> false
                                                    }
                                                },
                                                waiting = { !previews.containsKey(it.key) && it.key !in CapeGalleryCache.failedPreviews },
                                                applying = { busy == it.key },
                                                onClick = {
                                                    if (entry == null) clearTarget { if (microsoft) onSelectOwned(EmptyCape) } else applyEntry(entry)
                                                }
                                            )
                                        }
                                    }
                                    repeat(columns - row.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.cryo_capes_note),
                style = MaterialTheme.typography.labelSmall,
                color = CryoGlassColors.Frost.copy(alpha = 0.6f)
            )
        }
    }
}

private data class CapeScrollSnapshot(val value: Int, val max: Int, val inProgress: Boolean, val dragging: Boolean)

private class CapeScrollGesture {
    var dragging by mutableStateOf(false)
    var touching = false
    var lastDragRelease = 0L

    fun isUserDriven(): Boolean =
        dragging || (!touching && SystemClock.uptimeMillis() - lastDragRelease < 250L)
}

private fun Modifier.capeScrollGesture(gesture: CapeScrollGesture): Modifier = pointerInput(gesture) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        gesture.touching = true
        val slop = viewConfiguration.touchSlop
        var dragged = false
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (!dragged) {
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change != null && (change.position - down.position).getDistance() > slop) {
                        dragged = true
                        gesture.dragging = true
                    }
                }
                if (event.changes.none { it.pressed }) break
            }
        } finally {
            gesture.touching = false
            if (dragged) gesture.lastDragRelease = SystemClock.uptimeMillis()
            gesture.dragging = false
        }
    }
}

@Composable
private fun OwnedMark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(CryoGlassColors.Aurora)
            .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            modifier = Modifier.size(11.dp),
            painter = painterResource(R.drawable.ic_star_filled),
            contentDescription = null,
            tint = CryoGlassColors.Deep
        )
    }
}

@Composable
private fun Modifier.capeTap(onClick: () -> Unit): Modifier {
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .indication(interactionSource, LocalIndication.current)
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val press = PressInteraction.Press(down.position)
                interactionSource.tryEmit(press)
                val slop = viewConfiguration.touchSlop
                var tapped = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        val synthetic = change.isConsumed && change.uptimeMillis == change.previousUptimeMillis
                        val inside = !synthetic && change.position.x in 0f..size.width.toFloat() &&
                            change.position.y in 0f..size.height.toFloat()
                        tapped = inside && (change.position - down.position).getDistance() <= slop * 2f
                        break
                    }
                    if ((change.position - down.position).getDistance() > slop) break
                }
                if (tapped) {
                    interactionSource.tryEmit(PressInteraction.Release(press))
                    currentOnClick()
                } else {
                    interactionSource.tryEmit(PressInteraction.Cancel(press))
                }
            }
        }
}

/** Tudo que os cartões de capa têm em comum, preparado uma vez só. */
@Immutable
private class CapeLook(
    val measurer: TextMeasurer, val style: TextStyle, val badge: TextLayoutResult,
    val star: Painter, val check: Painter, val none: Painter,
    val ice: Color, val aurora: Color, val deep: Color, val navy: Color, val frost: Color,
    /** a altura do cartão: a capa e duas linhas de nome */
    val height: Dp
)

@Composable
private fun rememberCapeLook(): CapeLook {
    val measurer = rememberTextMeasurer(0)
    val density = LocalDensity.current
    val base = LocalTextStyle.current.merge(MaterialTheme.typography.labelMedium).copy(shadow = null, color = Color.White, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
    val badge = stringResource(R.string.cryo_capes_owned_badge)
    val star = painterResource(R.drawable.ic_star_filled); val check = painterResource(R.drawable.ic_check); val none = painterResource(R.drawable.ic_close)
    val spec = CryoTheme.spec; val frost = CryoGlassColors.Frost
    return remember(density, base, badge, star, check, none, spec, frost) {
        val lines = measurer.measure("A\nA", base, density = density).size.height
        CapeLook(
            measurer, base, measurer.measure(badge, base.copy(fontSize = 8.sp, lineHeight = 10.sp, fontWeight = FontWeight.Black), maxLines = 1, density = density),
            star, check, none, spec.ice, spec.aurora, spec.deep, spec.navy, frost, 96.dp + with(density) { lines.toDp() }
        )
    }
}

/**
 * Um cartão de capa num desenho só. Eram mais de dez componentes por cartão, com a galeria inteira montada, e cada capa ainda não
 * baixada girava uma animação própria: dezenas girando ao mesmo tempo é que derrubavam o FPS.
 */
@Composable
private fun CapeCell(
    modifier: Modifier,
    entry: CapeEntry?,
    owned: Boolean,
    look: CapeLook,
    preview: (CapeEntry) -> ImageBitmap?,
    selected: () -> Boolean,
    waiting: (CapeEntry) -> Boolean,
    applying: (CapeEntry) -> Boolean,
    onClick: () -> Unit
) {
    val name = entry?.name ?: stringResource(R.string.cape_name_none)
    Box(
        modifier
            .height(look.height)
            //guardado como imagem: rolar só desloca o que já está pronto
            .graphicsLayer { shape = CapeShape; clip = true; compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val label = look.measurer.measure(name, look.style, TextOverflow.Ellipsis, maxLines = 2, constraints = Constraints.fixedWidth((size.width - 16.dp.toPx()).toInt().coerceAtLeast(1)))
                val radius = CornerRadius(14.dp.toPx())
                val fill = Brush.verticalGradient(listOf(look.navy.copy(alpha = 0.85f), look.deep))
                val chosen = Brush.linearGradient(listOf(look.ice, look.ice.copy(alpha = 0.45f), look.aurora))
                val stand = Rect(Offset((size.width - 56.dp.toPx()) / 2f, 9.dp.toPx()), Size(56.dp.toPx(), 78.dp.toPx())); val round = CornerRadius(12.dp.toPx())
                val light = safeRadialGradient(listOf(look.ice.copy(alpha = 0.22f), look.deep), center = stand.center, radius = stand.height * 0.6f)
                val mark = 9.dp.toPx(); val gap = 3.dp.toPx()
                val gradient = Brush.linearGradient(listOf(look.ice, look.aurora), Offset(stand.right - gap - mark * 2f, stand.top), Offset(stand.right, stand.top + mark * 2f))
                fun DrawScope.icon(painter: Painter, at: Offset, side: Float, color: Color) =
                    translate(at.x - side / 2f, at.y - side / 2f) { with(painter) { draw(Size(side, side), colorFilter = ColorFilter.tint(color)) } }
                onDrawBehind {
                    //lido na hora de desenhar: cada capa que chega redesenha só o cartão dela
                    val on = selected(); val line = (if (on) 2.dp else 1.dp).toPx(); val image = entry?.let(preview)
                    drawRoundRect(fill, cornerRadius = radius)
                    drawRoundRect(light, stand.topLeft, stand.size, round)
                    when {
                        image != null -> {
                            val w = 40.dp.roundToPx(); val h = 64.dp.roundToPx()
                            drawImage(image, dstOffset = IntOffset((stand.center.x - w / 2f).roundToInt(), (stand.center.y - h / 2f).roundToInt()), dstSize = IntSize(w, h), filterQuality = FilterQuality.None)
                        }
                        entry != null && waiting(entry) -> for (i in -1..1) drawCircle(look.ice.copy(alpha = 0.45f), 2.5.dp.toPx(), stand.center + Offset(i * 10.dp.toPx(), 0f))
                        else -> icon(look.none, stand.center, 22.dp.toPx(), look.frost.copy(alpha = 0.5f))
                    }
                    if (owned) {
                        val c = Offset(stand.left + gap + mark, stand.top + gap + mark)
                        drawCircle(look.aurora, mark, c); drawCircle(Color.White.copy(alpha = 0.8f), mark - 0.5.dp.toPx(), c, style = Stroke(1.dp.toPx())); icon(look.star, c, 11.dp.toPx(), look.deep)
                        val w = look.badge.size.width + 8.dp.toPx(); val h = look.badge.size.height + 2.dp.toPx(); val at = Offset(stand.center.x - w / 2f, stand.bottom - gap - h)
                        drawRoundRect(look.aurora, at, Size(w, h), CornerRadius(h / 2f)); drawText(look.badge, look.deep, at + Offset(4.dp.toPx(), 1.dp.toPx()))
                    }
                    if (on) {
                        val c = Offset(stand.right - gap - mark, stand.top + gap + mark)
                        drawCircle(gradient, mark, c); icon(look.check, c, 12.dp.toPx(), look.deep)
                    }
                    drawText(label, topLeft = Offset(8.dp.toPx(), stand.bottom + 4.dp.toPx()))
                    val inset = Size(size.width - line, size.height - line); val corner = CornerRadius(radius.x - line / 2f)
                    if (on) drawRoundRect(chosen, Offset(line / 2f, line / 2f), inset, corner, style = Stroke(line))
                    else drawRoundRect(look.ice.copy(alpha = 0.22f), Offset(line / 2f, line / 2f), inset, corner, style = Stroke(line))
                }
            }
            .focusProperties { canFocus = false }
            .capeTap(onClick)
            .semantics {
                role = Role.Button
                contentDescription = name
                this.selected = selected()
                onClick { onClick(); true }
            },
        contentAlignment = Alignment.TopCenter
    ) {
        if (entry != null && applying(entry)) CircularProgressIndicator(Modifier.padding(top = 36.dp).size(24.dp), strokeWidth = 2.5.dp, color = look.ice)
    }
}

private val CapeShape = RoundedCornerShape(14.dp)
