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

package com.russoviller.cryogenic.ui.screens.content.companion

import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.russoviller.cryogenic.ui.components.CryoDialog as Dialog
import androidx.compose.ui.window.DialogProperties
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.assistant.AiMessage
import com.russoviller.cryogenic.assistant.AiMode
import com.russoviller.cryogenic.assistant.AssistantBrain
import com.russoviller.cryogenic.assistant.voice.HyokaEar
import com.russoviller.cryogenic.assistant.voice.HyokaVoice
import com.russoviller.cryogenic.assistant.LocalModel
import com.russoviller.cryogenic.ui.components.CryoButton
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.CryoInterface2
import com.russoviller.cryogenic.ui.components.CryoTonalButton
import com.russoviller.cryogenic.ui.components.cryoBackground
import com.russoviller.cryogenic.ui.components.cryoGlass
import com.russoviller.cryogenic.ui.components.cryoGradient
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.launch

/** Quanto o wallpaper escurece e o volume dele dentro da sala da Hyoka. */
private const val ROOM_DIM = 0.55f
private const val ROOM_VOLUME = 0f

/**
 * Sala da Hyoka: a personagem em 3D (à esquerda) e o chat com a IA (à direita).
 */
@Composable
fun CompanionScreen(
    /** abre o jogo, igual ao botão Jogar da tela inicial */
    onPlay: (com.russoviller.cryogenic.game.version.installed.Version) -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AssistantBrain.init(context); AssistantBrain.prepareGreeting()
        //logo depois do fade: IA local recomendada → voz natural → aviso da voz personalizada
        kotlinx.coroutines.delay(1300)
        AssistantBrain.onRoomEntered()
    }

    //entrar na sala: wallpaper mais escuro e som dele quase mudo (volta ao sair)
    LaunchedEffect(Unit) {
        val dim = Animatable(CryoInterface2.roomDim.floatValue)
        val duck = Animatable(CryoInterface2.roomDuck.floatValue)
        launch { dim.animateTo(ROOM_DIM, tween(900)) { CryoInterface2.roomDim.floatValue = value } }
        launch { duck.animateTo(ROOM_VOLUME, tween(900)) { CryoInterface2.roomDuck.floatValue = value } }
    }
    DisposableEffect(Unit) {
        onDispose {
            AssistantBrain.onScreenClosed()
            //fora da composição não existe relógio de quadros do Compose (Animatable crasha aqui):
            //volta o escurecimento e o som com o ValueAnimator do Android
            val dim0 = CryoInterface2.roomDim.floatValue
            val duck0 = CryoInterface2.roomDuck.floatValue
            android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 700
                addUpdateListener { a ->
                    val f = a.animatedFraction
                    CryoInterface2.roomDim.floatValue = dim0 * (1f - (f * 700f / 500f).coerceAtMost(1f))
                    CryoInterface2.roomDuck.floatValue = duck0 + (1f - duck0) * f
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        CryoInterface2.roomDim.floatValue = 0f
                        CryoInterface2.roomDuck.floatValue = 1f
                    }
                    override fun onAnimationCancel(animation: android.animation.Animator) = onAnimationEnd(animation)
                })
                start()
            }
        }
    }

    DisposableEffect(Unit) {
        CompanionRoomFade.roomAlive = true
        onDispose { CompanionRoomFade.roomAlive = false }
    }
    //saindo e já no preto: nada dela continua na tela durante a troca
    if (CompanionRoomFade.hideRoom.value) return

    var showSettings by remember { mutableStateOf(false) }
    //sair da sala: pelo preto (o botão de voltar e o voltar do Android fazem igual)
    val backDispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    var leaving by remember { mutableStateOf(false) }
    val leave: () -> Unit = {
        if (!leaving) {
            leaving = true
            CompanionRoomFade.run(entering = false) { backDispatcher?.onBackPressed() }
        }
    }
    androidx.activity.compose.BackHandler(enabled = !leaving) { leave() }
    //a sala é só dela: a Hyoka na esquerda e o chat ocupando a direita
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Stage(modifier = Modifier.weight(0.49f).fillMaxHeight(), onBack = leave)
        ChatPanel(modifier = Modifier.weight(0.51f).fillMaxHeight(), onSettings = { showSettings = true })
    }

    AssistantBrain.downloadOffer?.let { offer -> DownloadDialog(offer) }
    //ela ofereceu o Discord e a pessoa tocou no botão: sair do Launcher só com um "sim"
    if (AssistantBrain.discordAsk) com.russoviller.cryogenic.ui.components.SimpleAlertDialog(
        title = stringResource(R.string.cryo_discord_leave_title), text = stringResource(R.string.cryo_discord_leave_text),
        confirmText = stringResource(R.string.cryo_discord_leave_open),
        onConfirm = {
            AssistantBrain.discordAnswer(true)
            com.russoviller.cryogenic.ui.screens.content.web.openExternal(context, android.net.Uri.parse(com.russoviller.cryogenic.ui.screens.content.web.RV_DISCORD_URL))
        },
        onDismiss = { AssistantBrain.discordAnswer(false) }
    )
    if (AssistantBrain.voiceTip && AssistantBrain.downloadOffer == null) VoiceTipDialog(onOpenSettings = { showSettings = true })
    if (showSettings) AiSettingsDialog(onDismiss = { showSettings = false })
    //ela apertou Jogar (e já se despediu)
    AssistantBrain.playOrder?.let { version -> LaunchedEffect(version) { onPlay(version); AssistantBrain.playSent() } }
    //ela confirmou: a instalação padrão de modpack do Launcher, com a mesma janela de progresso
    AssistantBrain.installOrder?.let { order ->
        com.russoviller.cryogenic.ui.screens.content.download.CompanionModpackInstall(
            version = order.version,
            icon = order.icon,
            onResult = { result, name -> AssistantBrain.installFinished(result, name) }
        )
    }
}

/** Liga as ordens do assistente à cena 3D e desenha o botão que ela traz. */
private class CompanionActor(private val context: android.content.Context, private val r: CompanionRenderer) : com.russoviller.cryogenic.assistant.StageActor {
    override var onCue: ((String) -> Unit)? = null
    init {
        r.errand.onAway = { onCue?.invoke("away") }
        r.errand.onReady = { onCue?.invoke("ready") }
        r.errand.onTap = { onCue?.invoke("tap") }
        r.errand.onRest = { onCue?.invoke("rest") }
        r.errand.onEnd = { onCue?.invoke("end") }
        r.errand.onOffer = { onCue?.invoke("offer") }
        r.errand.onMenu = { onCue?.invoke(it) }
        r.onButtonTouched = { onCue?.invoke("touch") }
    }
    override val standing: Boolean get() = r.standing
    override fun begin(tone: com.russoviller.cryogenic.assistant.Tone) = r.startErrand(tone)
    override fun comeBack(withButton: Boolean) = r.errand.comeBack(withButton)
    override fun press() = r.errand.press()
    override fun turnMenu(ways: IntArray) = r.errand.turnMenu(ways)
    override fun openMenu(ways: IntArray): Boolean { r.propLabel(buttonLabel("", R.drawable.ic_play_arrow_filled, 124f), false); return r.startMenu(ways) }
    override fun pick(bye: Boolean, kiss: Boolean) = r.errand.pick(bye, kiss)
    override fun settle() = r.errand.settle()
    override fun finish() = r.errand.finish()
    override fun celebrate() = r.celebrate()
    override fun label(text: String) = r.propLabel(buttonLabel(text), false)
    override fun offer() = r.startOffer()
    override fun discordLabel() = r.propLabel(buttonLabel("DISCORD", R.drawable.ic_cryo_discord, 104f), false)

    /** O texto do botão: só a tinta (o raio da aba Otimização e as letras); quem dá cor e brilho é o [CompanionButton]. */
    private fun buttonLabel(text: String, glyph: Int = R.drawable.ic_bolt, alone: Float = 88f): android.graphics.Bitmap {
        val w = 736; val h = 256; val side = 62f; val icon = if (alone > 100f) 128 else 84; val gap = if (alone > 100f) 8f else 16f
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.SUBPIXEL_TEXT_FLAG)
        val white = android.graphics.Color.WHITE
        val room = w - side - icon - gap - side
        val bold = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        val narrow = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
        /** tamanho que cabe: primeiro a letra normal, depois a estreita, e só então diminui */
        fun fit(s: String, size: Float): Float {
            p.typeface = bold; p.textSize = size
            if (p.measureText(s) <= room) return p.measureText(s)
            p.typeface = narrow
            val real = p.measureText(s); if (real > room) p.textSize = size * room / real
            return p.measureText(s)
        }
        p.color = white; p.textAlign = android.graphics.Paint.Align.CENTER
        //o raio e o texto ficam centralizados juntos
        val wide = fit(text, alone)
        val from = (w - (icon + gap + wide)) / 2f
        androidx.core.content.ContextCompat.getDrawable(context, glyph)?.mutate()?.let { d ->
            d.setTint(white); d.setBounds(from.toInt(), (h - icon) / 2, from.toInt() + icon, (h + icon) / 2); d.draw(c)
        }
        val m = p.fontMetrics
        c.drawText(text, from + icon + gap + wide / 2f, h / 2f - (m.ascent + m.descent) / 2f, p)
        return bmp
    }
}

/** Fade preto ao entrar e sair da sala (quem anima é a tela principal, que continua viva na saída). */
object CompanionRoomFade {
    internal var runner: ((entering: Boolean, action: () -> Unit) -> Unit)? = null
    /** ela já apareceu desenhada na tela (entrando) */
    @Volatile var roomDrawn = false
    /** quando o preto da entrada terminou de sumir, em ms do relógio do aparelho (0 = ainda não) */
    @Volatile var clearedAt = 0L
    /** segundos desde que a sala ficou toda à vista (-1 = ainda no preto) */
    fun clearFor(): Float = clearedAt.let { if (it == 0L) -1f else (android.os.SystemClock.uptimeMillis() - it) / 1000f }
    /** a sala ainda existe na tela (saindo: a troca de tela do launcher demora um pouco para tirá-la) */
    @Volatile var roomAlive = false
    /** saindo, já no preto: a sala some na hora, antes da troca de tela */
    val hideRoom = mutableStateOf(false)
    fun run(entering: Boolean, action: () -> Unit) { runner?.invoke(entering, action) ?: run { if (entering) clearedAt = android.os.SystemClock.uptimeMillis(); action() } }
}

/** Símbolo de raiva de anime (quatro "veias" curvas em cruz), centrado em [c], raio [r] px. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAngerMark(c: androidx.compose.ui.geometry.Offset, r: Float, alpha: Float) {
    val red = Color(0xFFE53935).copy(alpha = alpha.coerceIn(0f, 1f))
    val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = r * 0.26f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    for (k in 0 until 4) {
        val a = Math.toRadians(90.0 * k - 8.0)
        fun pt(x: Float, y: Float): androidx.compose.ui.geometry.Offset {
            //gira (x, y) e escala pelo raio
            val cs = kotlin.math.cos(a).toFloat(); val sn = kotlin.math.sin(a).toFloat()
            return androidx.compose.ui.geometry.Offset(c.x + (x * cs - y * sn) * r, c.y + (x * sn + y * cs) * r)
        }
        //cada veia: arco que entra pro meio (como ")(" em cruz)
        val p0 = pt(-0.62f, -0.95f); val mid = pt(0f, -0.42f); val p1 = pt(0.62f, -0.95f)
        val ctl = androidx.compose.ui.geometry.Offset(2 * mid.x - (p0.x + p1.x) / 2, 2 * mid.y - (p0.y + p1.y) / 2)
        val path = androidx.compose.ui.graphics.Path().apply { moveTo(p0.x, p0.y); quadraticTo(ctl.x, ctl.y, p1.x, p1.y) }
        drawPath(path, red, style = stroke)
    }
}

/** A tela está sendo gravada ou transmitida por outro app (o Android só conta isso a partir do 15). */
@Composable
private fun screenRecorded(): Boolean {
    var on by remember { mutableStateOf(false) }
    val context = LocalContext.current
    DisposableEffect(context) {
        var undo: (() -> Unit)? = null
        if (android.os.Build.VERSION.SDK_INT >= 35) runCatching {
            var c: android.content.Context? = context
            while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
            val wm = (c as android.app.Activity).windowManager
            val heard = java.util.function.Consumer<Int> { on = it == android.view.WindowManager.SCREEN_RECORDING_STATE_VISIBLE }
            on = wm.addScreenRecordingCallback(c.mainExecutor, heard) == android.view.WindowManager.SCREEN_RECORDING_STATE_VISIBLE
            undo = { wm.removeScreenRecordingCallback(heard) }
        }.onFailure { Logger.warning("CompanionScreen", "Screen recording state unavailable", it) }
        onDispose { runCatching { undo?.invoke() } }
    }
    return on
}

/** Palco 3D. Arrastar para os lados gira a Hyoka. */
@Composable
private fun Stage(modifier: Modifier, onBack: () -> Unit) {
    val context = LocalContext.current
    var renderer by remember { mutableStateOf<CompanionRenderer?>(null) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose { renderer?.destroy(); renderer = null }
    }
    //na sala dela a tela fica na maior taxa de atualização do aparelho (mesma resolução); na saída volta ao que era.
    //Durante uma live vai até 60: o vídeo não passa disso, e sobra celular para a voz, a IA e a própria transmissão
    val view = androidx.compose.ui.platform.LocalView.current
    val live = com.russoviller.cryogenic.live.LiveClient.active || screenRecorded()
    LaunchedEffect(renderer, live) { renderer?.maxFps = if (live) 60 else 0 }
    DisposableEffect(view, live) {
        var c: android.content.Context? = view.context
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        val window = (c as? android.app.Activity)?.window
        val old = window?.attributes?.let { it.preferredDisplayModeId to it.preferredRefreshRate }
        runCatching {
            @Suppress("DEPRECATION") val display = view.display ?: window?.windowManager?.defaultDisplay
            val now = display?.mode
            val modes = display?.supportedModes?.filter { it.physicalWidth == now?.physicalWidth && it.physicalHeight == now.physicalHeight }.orEmpty()
            val best = modes.filter { !live || it.refreshRate < 61f }.ifEmpty { modes }.maxByOrNull { it.refreshRate }
            if (window != null && best != null) window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId; preferredRefreshRate = best.refreshRate }
        }
        onDispose {
            if (window != null && old != null) runCatching {
                window.attributes = window.attributes.apply { preferredDisplayModeId = old.first; preferredRefreshRate = old.second }
            }
        }
    }
    LaunchedEffect(renderer, AssistantBrain.speaking) { renderer?.talking = AssistantBrain.speaking }
    //parada esperando: de vez em quando ela olha em volta e solta uma frase (35 a 60 s de silêncio, contados do fim da
    //última fala dela ou da última vez que a pessoa mexeu)
    LaunchedEffect(renderer) {
        fun pause() = 35_000L + kotlin.random.Random.nextLong(25_000L)
        var gap = pause(); var lastSpeech = 0L; var second = 0
        while (true) {
            kotlinx.coroutines.delay(1000)
            if (++second % 30 == 0) AssistantBrain.keepVoiceWarm()
            if (AssistantBrain.speaking) lastSpeech = System.currentTimeMillis()
            val last = AssistantBrain.lastActivity.let { if (it == 0L) 0L else maxOf(it, lastSpeech) }
            if (last == 0L || AssistantBrain.busy || AssistantBrain.speaking || AssistantBrain.listening || AssistantBrain.downloadOffer != null || AssistantBrain.voiceTip || AssistantBrain.installOrder != null) continue
            if (System.currentTimeMillis() - last < gap) continue
            AssistantBrain.idleRemark()
            AssistantBrain.lastActivity = System.currentTimeMillis()
            gap = pause()
        }
    }
    //app em segundo plano: o 3D para de desenhar
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, renderer) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> renderer?.pause()
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> renderer?.start()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    BoxWithConstraints(modifier = modifier) {
        //com um menu dela aberto, ela chega para o lado e a mão cai em cima dele
        val beside = besideHerScreen(maxWidth, maxHeight, hers = AssistantBrain.packMenu.let { it == null || it.wanted != null }); val screenWidth = herScreenWidth(maxWidth)
        val showing = AssistantBrain.versionMenu != null || AssistantBrain.packMenu != null
        LaunchedEffect(renderer, beside) { renderer?.besideMenu = beside }
        LaunchedEffect(renderer, showing) { renderer?.menuShown = showing }
        //os menus em que ela mesma mexe ficam atrás dela: o 3D é transparente, e a mão passa por cima do vidro
        val room = remember { arrayOfNulls<LayoutCoordinates>(1) }; val finger = renderer?.menuFinger
        Box(Modifier.fillMaxSize().onPlaced { room[0] = it })
        Box(Modifier.align(Alignment.CenterEnd).width(screenWidth).fillMaxHeight()) {
            PackMenuPanel(Modifier.fillMaxSize(), hers = true, finger) { room[0] }
            VersionMenuPanel(Modifier.fillMaxSize(), finger) { room[0] }
        }
        if (!failed) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { renderer?.dragging = true; AssistantBrain.touch() },
                            onDragEnd = { renderer?.dragging = false },
                            onDragCancel = { renderer?.dragging = false }
                        ) { _, dx -> renderer?.dragBy(dx) }
                    }
                    .pointerInput(Unit) {
                        //tocar no tronco/braços: pulinhos felizes; cabeça pela frente e pés: cada um com as reações dele
                        detectTapGestures { pos ->
                            AssistantBrain.touch()
                            renderer?.tap(pos.x, pos.y)
                        }
                    },
                factory = { ctx ->
                    TextureView(ctx).apply {
                        isOpaque = false
                        try {
                            renderer = CompanionRenderer(ctx).also { r ->
                                r.onGreeting = { AssistantBrain.greet() }
                                r.introReady = { AssistantBrain.introReady() }
                                r.hello = { AssistantBrain.hello().ordinal }
                                r.helloScene = { AssistantBrain.helloScene }
                                r.helloBeats = { AssistantBrain.helloBeats() }
                                r.startleScene = { AssistantBrain.startleScene }
                                r.onHelloMissed = { AssistantBrain.helloMissed() }
                                r.onStartled = { AssistantBrain.startled() }
                                r.onSeen = { AssistantBrain.seen() }
                                r.touchScene = { AssistantBrain.touchScene(it) }
                                r.onTouchSaid = { AssistantBrain.touchSaid() }
                                r.onCount = { AssistantBrain.counted() }
                                r.countBeats = { AssistantBrain.countBeats() }
                                AssistantBrain.onPointAt = { d -> r.pointIn(d) }
                                AssistantBrain.onHeartAt = { d -> r.heartIn(d) }
                                AssistantBrain.onReaction = { n -> r.react(n) }
                                r.mouthShape = { AssistantBrain.voiceMouth(it) }
                                r.speechLeft = { AssistantBrain.speechLeft() }
                                AssistantBrain.actor = CompanionActor(ctx, r)
                                r.attach(this)
                            }
                        } catch (t: Throwable) {
                            Logger.error("CompanionScreen", "3D failed", t)
                            failed = true; CompanionRoomFade.roomDrawn = true
                        }
                    }
                }
            )
        }
        //símbolo de raiva animado na testa (quando ela fica bravinha)
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val m = renderer?.angerMark?.value ?: return@Canvas
            drawAngerMark(androidx.compose.ui.geometry.Offset(m[0], m[1]), m[2], m[3])
        }
        //voltar (o único botão da sala que não é dela)
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp)
                .size(44.dp)
                .cryoGlass(shape = CircleShape, cornerRadius = 22.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.generic_back), Modifier.size(22.dp), tint = Color.White)
        }
        //nome dela embaixo, num vidro
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 4.dp, bottom = 4.dp)
                .cryoGlass(shape = RoundedCornerShape(50), cornerRadius = 16.dp)
                .padding(start = 4.dp, end = 11.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier.size(20.dp).clip(CircleShape).cryoBackground(cryoGradient()),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.ic_cryo_snowflake), null, Modifier.size(12.dp), tint = CryoGlassColors.Deep)
            }
            Text(
                text = "${AssistantBrain.name} - v1.5",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black, letterSpacing = 0.5.sp),
                color = Color.White
            )
            if (AssistantBrain.speaking) SpeakingBars()
        }
        Box(Modifier.align(Alignment.CenterEnd).width(screenWidth).fillMaxHeight()) {
            PackMenuPanel(Modifier.fillMaxSize(), hers = false, null) { null }
        }
        if (failed) {
            Text(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                text = stringResource(R.string.cryo_companion_3d_failed),
                color = CryoGlassColors.Frost,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/** Barrinhas que pulam enquanto ela fala. */
@Composable
private fun SpeakingBars() {
    val tr = rememberInfiniteTransition(label = "bars")
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val h by tr.animateFloat(4f, 14f, infiniteRepeatable(tween(320 + i * 90, easing = LinearEasing), RepeatMode.Reverse), label = "b$i")
            Box(Modifier.width(3.dp).height(h.dp).clip(RoundedCornerShape(50)).background(CryoGlassColors.Ice))
        }
    }
}

@Composable
internal fun ChatPanel(modifier: Modifier, onSettings: () -> Unit) {
    var input by remember { mutableStateOf("") }
    val hearing = HyokaEar.listening
    val talk = rememberTalk(input) { input = it }
    val listState = rememberLazyListState()
    val msgs = AssistantBrain.messages.filter { it.role != AiMessage.Role.SYSTEM }
    val streaming = AssistantBrain.streaming
    LaunchedEffect(msgs.size, streaming?.length) {
        val count = msgs.size + (if (streaming != null) 1 else 0)
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    Column(
        modifier = modifier
            .cryoGlass(shape = RoundedCornerShape(26.dp), cornerRadius = 26.dp, opaque = true)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        //cabeçalho
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).cryoBackground(cryoGradient()),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.ic_cryo_snowflake), null, Modifier.size(22.dp), tint = CryoGlassColors.Deep)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AssistantBrain.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Black,
                        brush = Brush.horizontalGradient(listOf(Color.White, CryoGlassColors.Ice))
                    )
                )
                Text(
                    text = screenText(AssistantBrain.status),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = lerp(CryoGlassColors.Ice, Color.White, 0.5f).copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            //limpa a conversa inteira
            RoundIcon(R.drawable.ic_delete_outlined) { AssistantBrain.clearChat() }
            RoundIcon(if (AssistantBrain.voiceOn) R.drawable.ic_cryo_volume_on else R.drawable.ic_cryo_volume_off) {
                AssistantBrain.changeVoice(!AssistantBrain.voiceOn)
            }
            RoundIcon(R.drawable.ic_settings_filled, onClick = onSettings)
        }

        ModeSelector()

        AssistantBrain.downloadProgress?.let { p ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.cryo_companion_downloading, (p * 100).toInt()),
                    style = MaterialTheme.typography.labelSmall,
                    color = CryoGlassColors.Frost
                )
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)), color = CryoGlassColors.Ice)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            items(msgs) { m -> Bubble(text = if (m.role == AiMessage.Role.USER) m.text else screenText(m.text), mine = m.role == AiMessage.Role.USER, by = m.by) }
            if (streaming != null) item { Bubble(text = screenText(streaming.ifEmpty { "…" }), mine = false, live = true) }
        }

        AssistantBrain.lastError?.let { err ->
            Text(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x33FF6B7A))
                    .border(1.dp, Color(0x99FF6B7A), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                text = screenText(err),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White
            )
        }

        //digitação
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val busy = AssistantBrain.busy
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.BottomEnd) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(Color.Black.copy(alpha = 0.25f))
                        .border(1.dp, CryoGlassColors.Ice.copy(alpha = if (hearing) 0.85f else 0.35f), RoundedCornerShape(23.dp))
                        //tocar no texto enquanto ela ouve: para de ouvir e deixa a pessoa corrigir
                        .then(if (hearing) Modifier.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = talk.stop) else Modifier)
                        .padding(start = 16.dp, end = 52.dp, top = 12.dp, bottom = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (input.isEmpty()) {
                        Text(if (hearing) stringResource(R.string.cryo_ear_listening) else stringResource(R.string.cryo_companion_input_hint, AssistantBrain.name), maxLines = 1, overflow = TextOverflow.Ellipsis, color = CryoGlassColors.Frost.copy(alpha = 0.5f), style = MaterialTheme.typography.bodyMedium)
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it; AssistantBrain.typing(it) },
                        enabled = !hearing,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                        cursorBrush = SolidColor(CryoGlassColors.Ice),
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { AssistantBrain.send(input); input = "" })
                    )
                }
                MicButton(Modifier.padding(6.dp), hearing, enabled = hearing || !busy, onClick = if (hearing) talk.stop else talk.start)
            }
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .cryoBackground(cryoGradient())
                    .clickable {
                        if (busy) AssistantBrain.stopByUser() else if (hearing) HyokaEar.sendNow() else if (input.isNotBlank()) { AssistantBrain.send(input); input = "" }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(if (busy) R.drawable.ic_cryo_stop else R.drawable.ic_cryo_send), null, Modifier.size(20.dp), tint = CryoGlassColors.Deep)
            }
        }
    }
}

private class Talk(val start: () -> Unit, val stop: () -> Unit)

/** Conversar falando: o que a pessoa diz vai aparecendo no campo e, quando ela para de falar, a mensagem é enviada. */
@Composable
private fun rememberTalk(input: String, write: (String) -> Unit): Talk {
    val context = LocalContext.current
    val current by androidx.compose.runtime.rememberUpdatedState(input)
    val put by androidx.compose.runtime.rememberUpdatedState(write)
    //o que já estava escrito quando ela começou a ouvir continua lá
    var before by remember { mutableStateOf("") }
    fun all(heard: String) = listOf(before, heard).filter { it.isNotBlank() }.joinToString(" ")
    val stop: () -> Unit = remember { { HyokaEar.stop(); AssistantBrain.listen(false) } }
    fun listen() {
        before = current.trim(); AssistantBrain.listen(true)
        HyokaEar.start(context, onDone = { said ->
            AssistantBrain.listen(false)
            val message = all(said)
            if (said.isBlank() || AssistantBrain.busy) put(message) else { put(""); AssistantBrain.send(message) }
        }, onFail = { why -> AssistantBrain.listen(false); AssistantBrain.lastError = context.getString(why) })
    }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) listen() else AssistantBrain.lastError = context.getString(R.string.cryo_ear_permission)
    }
    LaunchedEffect(HyokaEar.text) { if (HyokaEar.listening && HyokaEar.text.isNotBlank()) all(HyokaEar.text).let { put(it); AssistantBrain.typing(it) } }
    //saiu do app ou da sala: o microfone fecha na hora
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE && HyokaEar.listening) stop() }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); if (HyokaEar.listening) stop() }
    }
    return Talk(start = {
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) listen()
        else ask.launch(android.Manifest.permission.RECORD_AUDIO)
    }, stop = stop)
}

/** O microfone do chat. Ouvindo, ele pulsa com a voz, e o anel em volta vai fechando quando a pessoa para de falar: acabou o anel, enviou. */
@Composable
private fun MicButton(modifier: Modifier, hearing: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora
    val on by androidx.compose.animation.core.animateFloatAsState(if (hearing) 1f else 0f, tween(220), label = "mic")
    Box(
        modifier = modifier
            .size(34.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .drawBehind {
                val r = size.minDimension / 2f; val ring = 2.4.dp.toPx()
                drawCircle(Color.White.copy(alpha = 0.08f), r)
                if (on > 0.01f) {
                    drawCircle(ice.copy(alpha = 0.30f * on), r * (0.62f + 0.38f * HyokaEar.level))
                    drawCircle(Brush.linearGradient(listOf(ice, aurora)), r * 0.70f, alpha = on)
                    drawCircle(Color.White.copy(alpha = 0.18f * on), r - ring / 2f, style = androidx.compose.ui.graphics.drawscope.Stroke(ring))
                    drawArc(Brush.linearGradient(listOf(ice, aurora)), -90f, 360f * HyokaEar.left, false, androidx.compose.ui.geometry.Offset(ring / 2f, ring / 2f),
                        androidx.compose.ui.geometry.Size(size.width - ring, size.height - ring), on, androidx.compose.ui.graphics.drawscope.Stroke(ring, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
                if (on < 0.99f) drawCircle(ice.copy(alpha = 0.35f * (1f - on)), r - 0.5.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            }
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(R.drawable.ic_cryo_mic), stringResource(if (hearing) R.string.cryo_ear_stop else R.string.cryo_ear_speak), Modifier.size(18.dp), tint = lerp(ice, CryoGlassColors.Deep, on))
    }
}

@Composable
internal fun RoundIcon(icon: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.35f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = CryoGlassColors.Ice)
    }
}

@Composable
private fun ModeSelector() {
    val modes = listOf(
        AiMode.AUTO to R.string.cryo_companion_mode_auto,
        AiMode.LOCAL to R.string.cryo_companion_mode_local,
        AiMode.CLOUD to R.string.cryo_companion_mode_cloud
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.22f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        modes.forEach { (mode, label) ->
            val sel = AssistantBrain.mode == mode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(50))
                    .then(if (sel) Modifier.cryoBackground(cryoGradient()) else Modifier)
                    .clickable { AssistantBrain.changeMode(mode) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(label),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (sel) CryoGlassColors.Deep else CryoGlassColors.Frost
                )
            }
        }
    }
}

/** O que a Hyoka escreve é chinês simplificado por dentro; com o Launcher em tradicional, vai convertido para a tela. */
@Composable
private fun screenText(text: String): String = remember(text) { com.russoviller.cryogenic.assistant.ZhScript.shown(text) }

@Composable
private fun Bubble(text: String, mine: Boolean, live: Boolean = false, by: String? = null) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        val shape = RoundedCornerShape(18.dp)
        Text(
            modifier = Modifier
                .widthIn(max = 290.dp)
                .clip(shape)
                .then(
                    if (mine) Modifier.cryoBackground(cryoGradient())
                    else Modifier.background(Color.White.copy(alpha = if (live) 0.12f else 0.08f)).border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.3f), shape)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (mine) CryoGlassColors.Deep else Color.White
        )
        //qual modelo escreveu esta resposta
        if (by != null) Text(
            modifier = Modifier.padding(start = 14.dp),
            text = by,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = CryoGlassColors.Frost.copy(alpha = 0.55f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Autorização antes de qualquer download de modelo. */
@Composable
private fun DownloadDialog(offer: AssistantBrain.DownloadOffer) {
    val (title, size) = when (offer) {
        is AssistantBrain.DownloadOffer.OnDevice -> offer.model.label to offer.model.sizeBytes
        is AssistantBrain.DownloadOffer.Ollama -> "Ollama: ${offer.model}" to 0L
        AssistantBrain.DownloadOffer.Voice -> stringResource(R.string.cryo_companion_voice_label) to HyokaVoice.TOTAL_BYTES
    }
    val isVoice = offer == AssistantBrain.DownloadOffer.Voice
    val intro = offer is AssistantBrain.DownloadOffer.OnDevice && offer.intro
    Dialog(onDismissRequest = { AssistantBrain.dismissOffer() }) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .cryoGlass(shape = RoundedCornerShape(26.dp), cornerRadius = 26.dp, opaque = true)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(when { isVoice -> R.string.cryo_companion_voice_title; intro -> R.string.cryo_companion_ai_tip_title; else -> R.string.cryo_companion_download_title }),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = Color.White
            )
            Text(
                text = when {
                    isVoice -> stringResource(R.string.cryo_companion_voice_body, "${size / 1_000_000} MB")
                    intro -> stringResource(R.string.cryo_companion_ai_tip_body, AssistantBrain.name, title, "${size / 1_000_000} MB")
                    else -> stringResource(R.string.cryo_companion_download_body, title, if (size > 0) "${size / 1_000_000} MB" else "?")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = CryoGlassColors.Frost
            )
            if (!isVoice) AssistantBrain.hardware?.let {
                Text(it.summary(), style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = CryoGlassColors.Ice)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CryoTonalButton(modifier = Modifier.weight(1f), onClick = { AssistantBrain.dismissOffer() }) { Text(stringResource(R.string.cryo_companion_not_now)) }
                CryoButton(modifier = Modifier.weight(1f), onClick = { AssistantBrain.acceptDownload(offer) }) { Text(stringResource(R.string.cryo_companion_download)) }
            }
        }
    }
}

/** Aviso depois da IA recomendada: como deixar a voz dela realista com uma chave da nuvem. */
@Composable
private fun VoiceTipDialog(onOpenSettings: () -> Unit) {
    Dialog(onDismissRequest = { AssistantBrain.voiceTip = false }) {
        Column(
            modifier = Modifier
                .width(440.dp)
                .cryoGlass(shape = RoundedCornerShape(26.dp), cornerRadius = 26.dp, opaque = true)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.cryo_companion_voice_tip_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = Color.White)
            Text(stringResource(R.string.cryo_companion_voice_tip_body, AssistantBrain.name), style = MaterialTheme.typography.bodyMedium, color = CryoGlassColors.Frost)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CryoTonalButton(modifier = Modifier.weight(1f), onClick = { AssistantBrain.voiceTip = false }) { Text(stringResource(R.string.cryo_companion_voice_tip_ok)) }
                CryoButton(modifier = Modifier.weight(1f), onClick = { AssistantBrain.voiceTip = false; onOpenSettings() }) { Text(stringResource(R.string.cryo_companion_voice_tip_settings)) }
            }
        }
    }
}

/** Configurações da IA: modelos locais, Ollama e nuvem. */
@Composable
private fun AiSettingsDialog(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var endpoint by remember { mutableStateOf(AssistantBrain.ollamaEndpoint) }
    var base by remember { mutableStateOf(AssistantBrain.cloudBaseUrl) }
    var model by remember { mutableStateOf(AssistantBrain.cloudModel) }
    var key by remember { mutableStateOf(AssistantBrain.cloudKey) }
    var vProvider by remember { mutableStateOf(AssistantBrain.cloudVoiceProvider) }
    var vKey by remember { mutableStateOf(AssistantBrain.cloudVoiceKey) }
    //Fish Audio: a voz principal da Hyoka já vem preenchida
    var vId by remember { mutableStateOf(AssistantBrain.cloudVoiceId.ifBlank { if (AssistantBrain.cloudVoiceProvider == com.russoviller.cryogenic.assistant.voice.CloudVoiceProvider.FISH) com.russoviller.cryogenic.assistant.voice.HYOKA_FISH_VOICE else "" }) }
    var tab by remember { mutableStateOf(0) }
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    fun saveVoice() {
        AssistantBrain.cloudVoiceProvider = vProvider
        AssistantBrain.cloudVoiceKey = vKey
        AssistantBrain.cloudVoiceId = vId
    }
    var ollamaModels by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    var installed by remember { mutableStateOf(AssistantBrain.installedLocal()) }
    LaunchedEffect(endpoint) { ollamaModels = AssistantBrain.ollamaModels() }
    val recommended = AssistantBrain.recommendedLocal()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .cryoGlass(shape = RoundedCornerShape(26.dp), cornerRadius = 26.dp, opaque = true)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.cryo_companion_settings), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = Color.White)
            //categorias
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(R.string.cryo_companion_tab_voices, R.string.cryo_companion_tab_cloud, R.string.cryo_companion_tab_local).forEachIndexed { i, res ->
                    PresetChip(stringResource(res).uppercase(), selected = tab == i) { tab = i }
                }
            }
            //quem está respondendo de verdade agora, sempre à vista
            if (tab != 0) NowUsing()
          Column(
              modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
           if (tab == 0) {
            Section(stringResource(R.string.cryo_companion_voice))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.cryo_companion_voice_label), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    Text(
                        (if (AssistantBrain.voiceInstalled) stringResource(R.string.cryo_companion_voice_ready) + " · " else "${HyokaVoice.TOTAL_BYTES / 1_000_000} MB · ") +
                            stringResource(R.string.cryo_companion_voice_hint),
                        color = CryoGlassColors.Frost.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall
                    )
                }
                if (AssistantBrain.voiceInstalled) {
                    CryoTonalButton(onClick = { AssistantBrain.deleteVoice() }) { Text(stringResource(R.string.cryo_companion_delete)) }
                } else {
                    CryoButton(
                        enabled = AssistantBrain.downloadProgress == null,
                        onClick = { AssistantBrain.downloadOffer = AssistantBrain.DownloadOffer.Voice; onDismiss() }
                    ) { Text(stringResource(R.string.cryo_companion_download)) }
                }
            }

            //voz realista na nuvem (chave da própria pessoa)
            Section(stringResource(R.string.cryo_companion_cloud_voice))
            Text(stringResource(R.string.cryo_companion_cloud_voice_hint), style = MaterialTheme.typography.labelSmall, color = CryoGlassColors.Frost)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                com.russoviller.cryogenic.assistant.voice.CloudVoiceProvider.entries.forEach { p ->
                    PresetChip(p.label, selected = p == vProvider) {
                        if (p != vProvider) { vProvider = p; vId = if (p == com.russoviller.cryogenic.assistant.voice.CloudVoiceProvider.FISH) com.russoviller.cryogenic.assistant.voice.HYOKA_FISH_VOICE else "" }
                    }
                }
            }
            Field(vKey, { vKey = it }, stringResource(R.string.cryo_companion_key_here, vProvider.label), secret = true)
            Field(vId, { vId = it }, stringResource(R.string.cryo_companion_voice_id, vProvider.defaultVoice.ifBlank { "fish.audio/m/…" }))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CryoTonalButton(modifier = Modifier.weight(1f), onClick = { runCatching { uri.openUri(vProvider.keyUrl) } }) { Text(stringResource(R.string.cryo_companion_get_key)) }
                CryoButton(modifier = Modifier.weight(1f), enabled = vKey.isNotBlank(), onClick = { saveVoice(); AssistantBrain.testVoice() }) { Text(stringResource(R.string.cryo_companion_test_voice)) }
            }
            //tutorial só do Fish Audio
            if (vProvider == com.russoviller.cryogenic.assistant.voice.CloudVoiceProvider.FISH) FishKeyTutorial()
           }

           if (tab == 2) {
            AssistantBrain.hardware?.let { hw ->
                Section(stringResource(R.string.cryo_companion_device))
                Text(hw.summary(), style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace), color = CryoGlassColors.Ice)
                Text(stringResource(R.string.cryo_companion_tier, hw.tier.name), style = MaterialTheme.typography.labelSmall, color = CryoGlassColors.Frost)
            }
            Section(stringResource(R.string.cryo_companion_local_models))
            val choice = AssistantBrain.localChoice
            val inUse = AssistantBrain.localInUse
            //automático: o melhor modelo instalado
            if (installed.isNotEmpty()) ModelRow(selected = choice == null) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.cryo_companion_auto_model), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(R.string.cryo_companion_auto_model_hint), color = CryoGlassColors.Frost.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
                }
                if (choice == null) UsingTag(stringResource(R.string.cryo_companion_selected), strong = false)
                else CryoTonalButton(onClick = { AssistantBrain.selectLocal(null) }) { Text(stringResource(R.string.cryo_companion_use)) }
            }
            LocalModel.entries.forEach { m ->
                val isInstalled = m in installed
                val using = isInstalled && m == inUse
                ModelRow(selected = using, soft = m == recommended) {
                    Column(Modifier.weight(1f)) {
                        Text(m.label, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        Text(
                            "${m.sizeBytes / 1_000_000} MB · ${m.ramLabel}+ GB RAM" + if (m == recommended) " · " + stringResource(R.string.cryo_companion_recommended) else "",
                            color = CryoGlassColors.Frost.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall
                        )
                        if (m.heavy) {
                            Text(
                                stringResource(R.string.cryo_companion_heavy),
                                color = Color(0xFFFFC46B), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    if (isInstalled) {
                        when {
                            using -> UsingTag(stringResource(R.string.cryo_companion_in_use), strong = true)
                            //escolhido, mas o modo Nuvem está ligado: ele não responde agora
                            m == choice && AssistantBrain.mode == AiMode.CLOUD -> CryoTonalButton(onClick = { AssistantBrain.selectLocal(m) }) { Text(stringResource(R.string.cryo_companion_use)) }
                            m == choice -> UsingTag(stringResource(R.string.cryo_companion_selected), strong = false)
                            else -> CryoTonalButton(onClick = { AssistantBrain.selectLocal(m) }) { Text(stringResource(R.string.cryo_companion_use)) }
                        }
                        CryoTonalButton(onClick = { AssistantBrain.deleteLocal(m); installed = installed - m }) { Text(stringResource(R.string.cryo_companion_delete)) }
                    } else {
                        //sem RAM suficiente o modelo nem abre (e pode fechar o app): não deixa baixar
                        val fits = AssistantBrain.hardware?.let { m.minRamGb <= it.totalRamGb } ?: true
                        CryoButton(
                            enabled = AssistantBrain.downloadProgress == null && fits,
                            onClick = { AssistantBrain.downloadOffer = AssistantBrain.DownloadOffer.OnDevice(m); onDismiss() }
                        ) { Text(stringResource(R.string.cryo_companion_download)) }
                    }
                }
            }

            Section("Ollama")
            Text(stringResource(R.string.cryo_companion_ollama_hint), style = MaterialTheme.typography.labelSmall, color = CryoGlassColors.Frost)
            Field(endpoint, { endpoint = it }, "http://127.0.0.1:11434")
            Text(
                if (ollamaModels.isEmpty()) stringResource(R.string.cryo_companion_ollama_none)
                else ollamaModels.joinToString { it.first },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = CryoGlassColors.Ice
            )
            if (ollamaModels.isEmpty()) {
                Text(stringResource(R.string.cryo_companion_ollama_suggest, AssistantBrain.ollamaSuggested()), style = MaterialTheme.typography.labelSmall, color = CryoGlassColors.Frost)
            }

           }

           if (tab == 1) {
            Section(stringResource(R.string.cryo_companion_cloud))
            Text(stringResource(R.string.cryo_companion_cloud_hint), style = MaterialTheme.typography.labelSmall, color = CryoGlassColors.Frost)
            //serviços prontos: preenche o endereço e um modelo bom (a chave é da pessoa)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CLOUD_PRESETS.forEach { pr ->
                    PresetChip(pr.name, selected = base.trim().trimEnd('/') == pr.base) {
                        base = pr.base; model = pr.model
                        runCatching { if (key.isBlank()) uri.openUri(pr.keyUrl) }
                    }
                }
            }
            Field(base, { base = it }, "https://api.groq.com/openai/v1")
            Field(model, { model = it }, stringResource(R.string.cryo_companion_cloud_model))
            Field(key, { key = it }, stringResource(R.string.cryo_companion_cloud_key), secret = true)
           }
          }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CryoTonalButton(modifier = Modifier.weight(1f), onClick = { AssistantBrain.clearChat(); onDismiss() }) { Text(stringResource(R.string.cryo_companion_clear)) }
                CryoButton(modifier = Modifier.weight(1f), onClick = {
                    AssistantBrain.ollamaEndpoint = endpoint
                    AssistantBrain.cloudBaseUrl = base
                    AssistantBrain.cloudModel = model
                    AssistantBrain.cloudKey = key
                    saveVoice()
                    scope.launch { AssistantBrain.refresh() }
                    onDismiss()
                }) { Text(stringResource(R.string.cryo_companion_save)) }
            }
        }
    }
}

/** Faixa "Respondendo agora": o modelo que está mesmo em uso e se foi escolhido ou é o automático. */
@Composable
private fun NowUsing() {
    val model = AssistantBrain.activeModel
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CryoGlassColors.Ice.copy(alpha = if (model != null) 0.16f else 0.06f))
            .border(1.dp, CryoGlassColors.Ice.copy(alpha = if (model != null) 0.65f else 0.25f), shape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(if (model != null) Color(0xFF7CF5B0) else Color(0xFFFFC46B)))
        Text(stringResource(R.string.cryo_companion_now_using), color = CryoGlassColors.Frost, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        Text(
            modifier = Modifier.weight(1f),
            text = screenText(AssistantBrain.status),
            color = Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (AssistantBrain.localInUse != null) Text(
            stringResource(if (AssistantBrain.localChoice != null) R.string.cryo_companion_by_you else R.string.cryo_companion_mode_auto),
            color = lerp(CryoGlassColors.Ice, Color.White, 0.4f), style = MaterialTheme.typography.labelSmall, maxLines = 1
        )
    }
}

/** Linha de um modelo; o que está em uso fica aceso. */
@Composable
private fun ModelRow(selected: Boolean, soft: Boolean = false, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) CryoGlassColors.Ice.copy(alpha = 0.17f) else Color.White.copy(alpha = 0.05f))
            .border(if (selected) 2.dp else 1.dp, CryoGlassColors.Ice.copy(alpha = if (selected) 1f else if (soft) 0.55f else 0.2f), shape)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

/** Etiqueta "Em uso" (acesa) ou "Selecionado" (discreta). */
@Composable
private fun UsingTag(text: String, strong: Boolean) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .padding(5.dp)
            .heightIn(min = 40.dp)
            .clip(shape)
            .then(if (strong) Modifier.cryoBackground(cryoGradient()) else Modifier.background(CryoGlassColors.Ice.copy(alpha = 0.14f)))
            .border(1.dp, if (strong) Color.White.copy(alpha = 0.65f) else CryoGlassColors.Ice.copy(alpha = 0.6f), shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val ink = if (strong) CryoGlassColors.Deep else Color.White
        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), tint = ink)
        Text(text, color = ink, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Passo a passo (com imagens) para criar a chave do Fish Audio e colar no app. */
@Composable
private fun FishKeyTutorial() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(stringResource(R.string.cryo_companion_fish_tut_title), color = Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall)
        listOf(
            R.drawable.fish_tut_1 to R.string.cryo_companion_fish_tut_1,
            R.drawable.fish_tut_2 to R.string.cryo_companion_fish_tut_2,
            R.drawable.fish_tut_3 to R.string.cryo_companion_fish_tut_3,
            R.drawable.fish_tut_4 to R.string.cryo_companion_fish_tut_4,
            R.drawable.fish_tut_5 to R.string.cryo_companion_fish_tut_5
        ).forEachIndexed { i, (img, text) ->
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).cryoBackground(cryoGradient()),
                    contentAlignment = Alignment.Center
                ) { Text("${i + 1}", color = CryoGlassColors.Deep, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium) }
                Text(stringResource(text), color = CryoGlassColors.Frost, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            }
            androidx.compose.foundation.Image(
                painter = painterResource(img),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
        }
    }
}

private class CloudPreset(val name: String, val base: String, val model: String, val keyUrl: String)

/** Serviços de IA na nuvem com plano grátis ou barato (modelos espertos). */
private val CLOUD_PRESETS = listOf(
    CloudPreset("Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-flash-latest", "https://aistudio.google.com/apikey"),
    CloudPreset("Groq", "https://api.groq.com/openai/v1", "openai/gpt-oss-120b", "https://console.groq.com/keys"),
    CloudPreset("Pollinations", "https://gen.pollinations.ai/v1", "openai", "https://enter.pollinations.ai"),
    CloudPreset("OpenAI", "https://api.openai.com/v1", "gpt-5-mini", "https://platform.openai.com/api-keys")
)

@Composable
private fun PresetChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .then(if (selected) Modifier.cryoBackground(cryoGradient()) else Modifier.background(Color.White.copy(alpha = 0.07f)))
            .border(1.dp, if (selected) Color.White.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.15f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text, color = if (selected) CryoGlassColors.Deep else Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun Section(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace, letterSpacing = 2.sp, fontWeight = FontWeight.Bold),
        color = lerp(CryoGlassColors.Ice, Color.White, 0.4f)
    )
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.25f))
            .border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        if (value.isEmpty()) Text(hint, color = CryoGlassColors.Frost.copy(alpha = 0.45f), style = MaterialTheme.typography.bodySmall)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp, fontFamily = FontFamily.Monospace),
            cursorBrush = SolidColor(CryoGlassColors.Ice),
            visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Uri)
        )
    }
}
