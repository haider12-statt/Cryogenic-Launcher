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

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.ui.components.star.StarClock
import com.russoviller.cryogenic.ui.components.star.StarPrelude
import com.russoviller.cryogenic.ui.components.star.StarRenderer
import com.russoviller.cryogenic.ui.components.star.StarSound
import com.russoviller.cryogenic.ui.components.star.StarStage
import com.russoviller.cryogenic.ui.components.star.StarStory
import com.russoviller.cryogenic.ui.components.star.starInput
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/** Tempo que o botão precisa ficar pressionado. */
private const val HOLD_MS = 3500

/** Estado do Liquid Glass e da cutscene de entrada. */
object CryoInterface2 {
    /** Cutscene tocando agora. */
    var playing by mutableStateOf(false)
        private set

    val enabled: Boolean get() = AllSettings.cryoInterface2.state

    // ------------------------------------------------ transformação sem cutscene
    /** Interface antiga (foto da tela) sendo transformada em Liquid Glass pela onda. */
    var morphing by mutableStateOf(false)
        private set
    internal var morphSnapshot: androidx.compose.ui.graphics.ImageBitmap? = null
    private var morphBitmap: android.graphics.Bitmap? = null
    /** Foto de uma janela por cima (ex.: a janela de ajustes do Liquid Glass), dissolvida na mesma onda. */
    internal var morphDialogSnapshot: androidx.compose.ui.graphics.ImageBitmap? = null
    private var morphDialogBitmap: android.graphics.Bitmap? = null
    /** Onde a janela do Launcher começa na tela (a onda é calculada nas coordenadas dela). */
    internal var morphWindowOnScreen: Offset = Offset.Zero
    /** Ponto de partida da onda (centro do botão), na janela. */
    internal var morphOrigin: Offset = Offset.Zero
    /** Progresso da onda (0..1), lido só na hora de desenhar. */
    internal val morph = mutableFloatStateOf(0f)
    /** Distância até o canto mais longe, em fração do maior lado da janela. */
    internal var morphReach = 1.2f
    internal var morphMaxDim = 1f

    /** Raio da onda (px na janela) para um progresso. */
    internal fun morphRadius(p: Float = morph.floatValue): Float = easeOut(p) * morphReach * morphMaxDim

    /** Activity de um Context (para tirar a foto da janela). */
    fun android.content.Context.activityOrNull(): android.app.Activity? = findActivity()

    /** Forma da onda da transformação atual. */
    internal var morphStyle: com.russoviller.cryogenic.setting.enums.CryoLiquidWave =
        com.russoviller.cryogenic.setting.enums.CryoLiquidWave.RANDOM
    /** Tamanho da janela na foto (px). */
    internal var morphSize: Size = Size.Zero
    /** Onda de 3 pontos: os pontos e o raio que cobre a tela inteira. */
    internal var morphPoints: List<Offset> = emptyList()
    internal var morphPointsReach = 1f

    /**
     * Troca a interface numa onda, sem cutscene: tira uma foto da tela, troca a interface na hora
     * (liga ou desliga o Liquid Glass) e a foto some na onda escolhida em Ajustes > Liquid Glass.
     * A onda "Aleatória" sai de [originInWindow] (o botão ou o ponto tocado).
     */
    internal fun startMorph(
        activity: android.app.Activity,
        originInWindow: Offset,
        scope: kotlinx.coroutines.CoroutineScope,
        target: Boolean = true,
        extraWindow: android.view.Window? = null
    ) {
        if (playing || morphing || AllSettings.cryoInterface2.getValue() == target) return
        scope.launch {
            val bmp = activity.window?.let { captureWindow(it) }
            if (bmp == null) {
                AllSettings.cryoInterface2.save(target)
                return@launch
            }
            val w = bmp.width.toFloat()
            val h = bmp.height.toFloat()
            val far = maxOf(
                originInWindow.getDistance(),
                (originInWindow - Offset(w, 0f)).getDistance(),
                (originInWindow - Offset(0f, h)).getDistance(),
                (originInWindow - Offset(w, h)).getDistance()
            )
            morphMaxDim = maxOf(w, h)
            morphReach = far / morphMaxDim * 1.12f + 0.05f
            morphSize = Size(w, h)
            morphStyle = runCatching {
                if (target) AllSettings.cryoLiquidWaveOn.getValue() else AllSettings.cryoLiquidWaveOff.getValue()
            }.getOrDefault(com.russoviller.cryogenic.setting.enums.CryoLiquidWave.RANDOM)
            morphPoints = listOf(Offset(w * 0.17f, h * 0.22f), Offset(w * 0.83f, h * 0.30f), Offset(w * 0.50f, h * 0.86f))
            morphPointsReach = coverRadius(morphPoints, w, h) * 1.12f
            morphBitmap = bmp
            val loc = IntArray(2)
            runCatching { activity.window.decorView.getLocationOnScreen(loc) }
            morphWindowOnScreen = Offset(loc[0].toFloat(), loc[1].toFloat())
            val extra = extraWindow?.let { runCatching { captureWindow(it) }.getOrNull() }
            morphDialogBitmap = extra
            morphDialogSnapshot = extra?.asImageBitmap()
            morphSnapshot = bmp.asImageBitmap()
            morphOrigin = originInWindow
            morph.floatValue = 0f
            morphing = true
            AllSettings.cryoInterface2.save(target)
        }
    }

    /** Menor raio que, saindo dos pontos, cobre a tela toda (amostrado numa grade). */
    private fun coverRadius(points: List<Offset>, w: Float, h: Float): Float {
        var worst = 0f
        val n = 24
        for (i in 0..n) for (j in 0..n) {
            val q = Offset(w * i / n, h * j / n)
            val near = points.minOf { (it - q).getDistance() }
            if (near > worst) worst = near
        }
        return worst
    }

    /**
     * Liga ou desliga pelo toque em [originInWindow]: desligar e ligar sem cutscene usam a onda;
     * ligar com a cutscene ativa toca a cutscene.
     */
    fun request(
        activity: android.app.Activity?,
        originInWindow: Offset,
        scope: kotlinx.coroutines.CoroutineScope,
        /** Janela por cima do Launcher (ex.: janela de ajustes) que também se transforma na onda. */
        extraWindow: android.view.Window? = null
    ) {
        if (playing || morphing) return
        val on = AllSettings.cryoInterface2.getValue()
        val canMorph = activity != null && android.os.Build.VERSION.SDK_INT >= 26
        when {
            on && canMorph -> startMorph(activity, originInWindow, scope, target = false, extraWindow = extraWindow)
            on -> AllSettings.cryoInterface2.save(false)
            !AllSettings.cryoLiquidSkipCutscene.getValue() -> playing = true
            canMorph -> startMorph(activity, originInWindow, scope, target = true, extraWindow = extraWindow)
            else -> AllSettings.cryoInterface2.save(true)
        }
    }

    internal fun endMorph() {
        morphing = false
        morphSnapshot = null
        morph.floatValue = 0f
        morphBitmap?.let { b -> android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ b.recycle() }, 300L) }
        morphBitmap = null
        morphDialogSnapshot = null
        morphDialogBitmap?.let { b -> android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ b.recycle() }, 300L) }
        morphDialogBitmap = null
    }

    /** Centro da onda de vidro na janela durante a transformação (null = centro da tela). */
    fun waveCenter(): Offset? = when {
        morphing -> morphOrigin
        playing && cutsceneImpact != null -> cutsceneImpact
        else -> null
    }

    /** Quanto a borda da abertura ondula (0 = círculo perfeito): a mesma forma que a cena desenha. */
    fun waveWobble(): Float = if (playing) 1f - 0.55f * StarStory.reveal(time.floatValue) else 0f

    /** Onde a estrela toca o mar (na janela): centro da explosão e da abertura. */
    internal var cutsceneImpact: Offset? = null
    /** Até onde a abertura vai, em fração do maior lado da tela. */
    internal var cutsceneReach = 1.15f

    /** A cena cobre a tela inteira: o Launcher não precisa se desenhar por baixo dela. */
    var covered by mutableStateOf(false)
        internal set

    /** Fator do som dos wallpapers (0..1): abaixa junto com a tela escurecendo e volta no fim. */
    val audioScale = mutableFloatStateOf(1f)

    /** Sala da Hyoka: escurece o wallpaper (0..1) e abaixa o som dele (multiplicador do volume). */
    val roomDim = mutableFloatStateOf(0f)
    val roomDuck = mutableFloatStateOf(1f)

    /** Tempo da cutscene em segundos (lido na hora de desenhar, sem recompor). */
    val time = mutableFloatStateOf(0f)

    /**
     * Raio da abertura depois da explosão, em fração do maior lado da tela: a interface nova
     * aparece por um círculo que cresce do centro (e a onda de vidro corre na borda dele).
     */
    fun revealFraction(): Float {
        if (morphing) return if (morphStyle == com.russoviller.cryogenic.setting.enums.CryoLiquidWave.RANDOM) morphRadius() / morphMaxDim else 0f
        if (!playing) return 0f
        return StarStory.reveal(time.floatValue) * cutsceneReach
    }

    /** Força da onda de vidro sobre a interface (0 quando parada). */
    fun waveAmplitude(): Float {
        if (morphing) {
            //a onda de vidro do Android 13+ é circular: só acompanha a onda "Aleatória"
            if (morphStyle != com.russoviller.cryogenic.setting.enums.CryoLiquidWave.RANDOM) return 0f
            val p = morph.floatValue
            return (p / 0.08f).coerceIn(0f, 1f) * (1f - p).coerceIn(0f, 1f) * 0.85f
        }
        if (!playing) return 0f
        val open = StarStory.reveal(time.floatValue)
        return if (open <= 0f || open >= 1f) 0f else (open / 0.12f).coerceIn(0f, 1f) * (1f - open).coerceIn(0f, 1f) * 1.35f
    }

    /** Liga (com cutscene, se não estiver ignorada) ou desliga o Liquid Glass. */
    fun toggle() {
        if (playing) return
        when {
            //voltar para a interface padrão é direto, sem cutscene
            AllSettings.cryoInterface2.getValue() -> AllSettings.cryoInterface2.save(false)
            AllSettings.cryoLiquidSkipCutscene.getValue() -> AllSettings.cryoInterface2.save(true)
            else -> playing = true
        }
    }

    /** A cena não pôde ser desenhada: a troca acontece com a onda, saindo do meio da tela. */
    internal fun fallBack(activity: android.app.Activity?) {
        val owner = activity as? androidx.lifecycle.LifecycleOwner
        if (owner == null) { finish(); return }
        clear()
        val view = activity.window?.decorView
        startMorph(activity, Offset((view?.width ?: 0) / 2f, (view?.height ?: 0) / 2f), owner.lifecycleScope)
    }

    internal fun finish() {
        if (!AllSettings.cryoInterface2.getValue()) AllSettings.cryoInterface2.save(true)
        clear()
    }

    private fun clear() {
        cutsceneImpact = null
        covered = false
        audioScale.floatValue = 1f
        time.floatValue = 0f
        playing = false
    }
}

/**
 * Botão "Liquid Glass" da barra do topo.
 * Para ligar: segurar por 3,5 segundos (a pílula enche de líquido), ou um toque com
 * "Ignorar tempo de pressionar" ligado. Para voltar ao padrão: um toque.
 */
@Composable
fun Interface2Button(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    val wave = rememberCryoClock(1400, enabled = progress.value > 0f)
    val skipHold = AllSettings.cryoLiquidSkipHold.state
    val hint = stringResource(R.string.cryo_ui2_hold_hint)
    val on = CryoInterface2.enabled
    var center by remember { mutableStateOf(Offset.Zero) }
    //liga: sem cutscene, a onda sai deste botão
    fun activate() {
        CryoInterface2.request(context.findActivity(), center, scope)
    }
    Row(
        modifier = modifier
            .height(38.dp)
            .onGloballyPositioned { center = it.boundsInWindow().center }
            .then(if (on) Modifier.cryoGlow(19.dp, selected = true, strength = 0.8f) else Modifier)
            .cryoGlass(shape = cryoGlassShape(19.dp), glow = false, cornerRadius = 19.dp, selected = on)
            .drawWithContent {
                //enchimento do "segurar": líquido com a frente ondulando
                val p = progress.value
                if (p > 0f) {
                    val front = size.width * p
                    val amp = 3.dp.toPx() * (1f - p * 0.5f)
                    val phase = wave.value * 6.2832f
                    val path = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(front, 0f)
                        val steps = 12
                        for (i in 0..steps) {
                            val y = size.height * i / steps
                            lineTo(front + sin(phase + i * 0.9f) * amp, y)
                        }
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(path, brush = Brush.horizontalGradient(listOf(CryoGlassColors.Ice.copy(alpha = 0.18f), Color.White.copy(alpha = 0.36f))))
                }
                drawContent()
            }
            .pointerInput(on, skipHold) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    if (on) {
                        //ligado: um toque volta para a interface padrão
                        val up = waitForUpOrCancellation()
                        if (up != null) {
                            //desliga numa onda que sai deste botão
                            CryoInterface2.request(context.findActivity(), center, scope)
                        }
                        return@awaitEachGesture
                    }
                    if (skipHold) {
                        //sem tempo de pressionar: um toque liga
                        if (waitForUpOrCancellation() != null) {
                            hapticConfirm(view)
                            activate()
                        }
                        return@awaitEachGesture
                    }
                    var completed = false
                    if (!AllSettings.cryoLiquidSkipCutscene.getValue()) StarPrelude.warm(starGatherer(context))
                    val job: Job = scope.launch {
                        progress.snapTo(0f)
                        var tick = 1
                        progress.animateTo(1f, tween(HOLD_MS, easing = LinearEasing)) {
                            //pulsos leves a cada quarto do caminho
                            if (value >= tick * 0.25f && tick < 4) {
                                tick++
                                view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                            }
                        }
                        completed = true
                        hapticConfirm(view)
                        activate()
                        progress.snapTo(0f)
                    }
                    waitForUpOrCancellation()
                    if (!completed) {
                        val short = progress.value < 0.12f
                        job.cancel()
                        StarPrelude.drop()
                        scope.launch { progress.animateTo(0f, tween(220)) }
                        if (short) com.russoviller.cryogenic.utils.CryoToast.makeText(context, hint, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .padding(start = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .cryoBackground(cryoGradient()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                modifier = Modifier.size(17.dp),
                painter = painterResource(R.drawable.ic_star_filled),
                contentDescription = null,
                tint = CryoGlassColors.Deep
            )
        }
        Text(
            text = "Liquid Glass",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1
        )
    }
}

internal tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Foto exata da janela (inclui vídeo do wallpaper e efeitos), pelo PixelCopy. */
private suspend fun captureWindow(window: android.view.Window): android.graphics.Bitmap? {
    val photo = copyWindow(window) ?: return null
    //vai para a memória da GPU antes da onda começar, fora da thread da interface: no primeiro quadro ela já está pronta
    val ready = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        runCatching { photo.copy(android.graphics.Bitmap.Config.HARDWARE, false) }.getOrNull()
    } ?: return photo
    photo.recycle()
    return ready
}

private suspend fun copyWindow(window: android.view.Window): android.graphics.Bitmap? {
    if (android.os.Build.VERSION.SDK_INT < 26) return null
    val view = window.decorView
    if (view.width <= 0 || view.height <= 0) return null
    val bmp = runCatching { android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888) }
        .getOrNull() ?: return null
    return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        runCatching {
            android.view.PixelCopy.request(window, bmp, { result ->
                if (result == android.view.PixelCopy.SUCCESS) cont.resumeWith(Result.success(bmp)) else {
                    bmp.recycle()
                    cont.resumeWith(Result.success(null))
                }
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        }.onFailure {
            bmp.recycle()
            cont.resumeWith(Result.success(null))
        }
    }
}

/** Contorno da onda: um círculo com ondulações em várias direções (forma orgânica, não um anel perfeito). */
private fun morphWavePath(center: Offset, radius: Float, phase: Float, amp: Float): Path = Path().apply {
    val steps = 72
    for (i in 0..steps) {
        val a = i / steps.toFloat() * 6.2832f
        val wobble = 0.055f * sin(5f * a + phase) + 0.035f * sin(8f * a - phase * 1.7f) + 0.022f * sin(13f * a + phase * 0.6f)
        val r = (radius * (1f + wobble * amp)).coerceAtLeast(0f)
        val x = center.x + cos(a) * r
        val y = center.y + sin(a) * r
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * Transformação da interface (ligar sem cutscene ou desligar o Liquid Glass): a foto da interface
 * antiga fica por cima e vai sendo "dissolvida" pela onda escolhida (aleatória a partir do toque,
 * de cima, de baixo, da esquerda ou de 3 pontos que se juntam). Na frente da onda corre um aro de
 * vidro brilhante. 1,5 s.
 */
@Composable
fun Interface2Morph(
    modifier: Modifier = Modifier,
    /** true: desenha a foto da janela de cima (ajustes), seguindo a onda da tela principal. */
    overWindow: Boolean = false
) {
    if (!CryoInterface2.morphing) return
    val img = (if (overWindow) CryoInterface2.morphDialogSnapshot else CryoInterface2.morphSnapshot) ?: return
    //pos: onde o Canvas está na própria janela (para a foto); shift: deslocamento das
    //coordenadas da onda (janela do Launcher) para as do Canvas
    var pos by remember { mutableStateOf(Offset.Zero) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    if (!overWindow) LaunchedEffect(img) {
        //a interface nova é montada agora, escondida atrás da foto: a onda só sai quando os quadros voltam ao ritmo normal
        var start = withFrameNanos { it }
        val limit = start + 700_000_000L
        var calm = 0
        while (calm < 3 && start < limit) {
            val now = withFrameNanos { it }
            calm = if (now - start < 28_000_000L) calm + 1 else 0
            start = now
        }
        val duration = 1500_000_000L
        while (true) {
            val now = withFrameNanos { it }
            val p = ((now - start).toFloat() / duration).coerceIn(0f, 1f)
            CryoInterface2.morph.floatValue = p
            if (p >= 1f) break
        }
        CryoInterface2.endMorph()
    }
    val wave = remember(img) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { MorphWave(img) }.getOrNull() else null }
    Canvas(modifier = modifier.onGloballyPositioned {
        pos = it.positionInWindow()
        shift = if (overWindow) it.positionOnScreen() - CryoInterface2.morphWindowOnScreen else pos
    }) {
        val p = CryoInterface2.morph.floatValue
        val full = CryoInterface2.morphSize.takeIf { it.width > 0f && it.height > 0f } ?: size
        val phase = p * 9f
        val fade = (1f - p).coerceIn(0f, 1f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && wave != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            with(wave) {
                when (val style = CryoInterface2.morphStyle) {
                    com.russoviller.cryogenic.setting.enums.CryoLiquidWave.RANDOM ->
                        round(listOf(WaveSpot(CryoInterface2.morphOrigin - shift, CryoInterface2.morphRadius(p))), pos, phase, 1f - p * 0.4f, fade)
                    com.russoviller.cryogenic.setting.enums.CryoLiquidWave.THREE_POINTS -> {
                        val circles = CryoInterface2.morphPoints.mapIndexed { index, point ->
                            val delay = index * 0.09f
                            WaveSpot(point - shift, easeOut(((p - delay) / (1f - delay)).coerceIn(0f, 1f)) * CryoInterface2.morphPointsReach, index * 2.1f)
                        }
                        round(circles, pos, phase, 1f - p * 0.4f, fade)
                    }
                    else -> {
                        val along = if (style == com.russoviller.cryogenic.setting.enums.CryoLiquidWave.LEFT_RIGHT) full.width else full.height
                        val amp = 22.dp.toPx() * (1f - p * 0.35f)
                        straight(style, easeOut(p) * (along + amp * 2f + 64.dp.toPx()) - amp, full, shift, pos, phase, amp, fade)
                    }
                }
            }
            return@Canvas
        }
        when (val style = CryoInterface2.morphStyle) {
            com.russoviller.cryogenic.setting.enums.CryoLiquidWave.RANDOM -> {
                val origin = CryoInterface2.morphOrigin - shift
                val radius = CryoInterface2.morphRadius(p)
                val amp = 1f - p * 0.4f
                val hole = morphWavePath(origin, radius, phase, amp)
                clipPath(hole, clipOp = androidx.compose.ui.graphics.ClipOp.Difference) {
                    drawImage(img, topLeft = Offset(-pos.x, -pos.y))
                    drawFrontGlow(origin, radius)
                }
                if (radius > 1f) {
                    drawRim(hole, fade)
                    drawPath(morphWavePath(origin, (radius - 9.dp.toPx()).coerceAtLeast(0f), phase + 0.8f, amp), color = CryoGlassColors.Aurora.copy(alpha = 0.35f * fade), style = Stroke(width = 2.dp.toPx()))
                    drawPath(morphWavePath(origin, (radius * 0.72f).coerceAtLeast(0f), -phase, amp * 0.8f), color = Color.White.copy(alpha = 0.22f * fade), style = Stroke(width = 1.5.dp.toPx()))
                }
            }
            com.russoviller.cryogenic.setting.enums.CryoLiquidWave.THREE_POINTS -> {
                //três ondas nascem em pontos diferentes (uma depois da outra) e se juntam
                val reach = CryoInterface2.morphPointsReach
                val circles = CryoInterface2.morphPoints.mapIndexed { index, point ->
                    val delay = index * 0.09f
                    val k = ((p - delay) / (1f - delay)).coerceIn(0f, 1f)
                    Triple(point - shift, easeOut(k) * reach, index)
                }
                var hole = Path()
                circles.forEach { (c, r, index) ->
                    if (r > 0.5f) {
                        val wave = morphWavePath(c, r, phase + index * 2.1f, 1f - p * 0.4f)
                        val union = Path()
                        union.op(hole, wave, androidx.compose.ui.graphics.PathOperation.Union)
                        hole = union
                    }
                }
                clipPath(hole, clipOp = androidx.compose.ui.graphics.ClipOp.Difference) {
                    drawImage(img, topLeft = Offset(-pos.x, -pos.y))
                    circles.forEach { (c, r, _) -> if (r > 0.5f) drawFrontGlow(c, r) }
                }
                drawRim(hole, fade)
            }
            else -> {
                //frente reta ondulada atravessando a tela
                val vertical = style != com.russoviller.cryogenic.setting.enums.CryoLiquidWave.LEFT_RIGHT
                val along = if (vertical) full.height else full.width
                val across = if (vertical) full.width else full.height
                val amp = 22.dp.toPx() * (1f - p * 0.35f)
                val band = 64.dp.toPx()
                val front = easeOut(p) * (along + amp * 2f + band) - amp
                fun map(a: Float, f: Float): Offset = when (style) {
                    com.russoviller.cryogenic.setting.enums.CryoLiquidWave.BOTTOM_UP -> Offset(a, full.height - f)
                    com.russoviller.cryogenic.setting.enums.CryoLiquidWave.LEFT_RIGHT -> Offset(f, a)
                    else -> Offset(a, f)
                } - shift
                fun wobble(a: Float, ph: Float): Float {
                    val x = a / across * 6.2832f
                    return amp * (0.55f * sin(3f * x + ph) + 0.3f * sin(7f * x - ph * 1.7f) + 0.15f * sin(13f * x + ph * 0.6f))
                }
                val steps = 60
                val line = Path()
                val hole = Path().apply {
                    val m0 = map(0f, -band * 4f)
                    moveTo(m0.x, m0.y)
                    val m1 = map(across, -band * 4f)
                    lineTo(m1.x, m1.y)
                    for (i in steps downTo 0) {
                        val a = across * i / steps
                        val q = map(a, front + wobble(a, phase))
                        lineTo(q.x, q.y)
                    }
                    close()
                }
                for (i in 0..steps) {
                    val a = across * i / steps
                    val q = map(a, front + wobble(a, phase))
                    if (i == 0) line.moveTo(q.x, q.y) else line.lineTo(q.x, q.y)
                }
                clipPath(hole, clipOp = androidx.compose.ui.graphics.ClipOp.Difference) {
                    drawImage(img, topLeft = Offset(-pos.x, -pos.y))
                    //faixa de gelo à frente da onda
                    drawRect(
                        brush = Brush.linearGradient(
                            0f to Color.White.copy(alpha = 0.26f),
                            1f to Color.Transparent,
                            start = map(0f, front),
                            end = map(0f, front + band)
                        )
                    )
                }
                if (front > -amp) {
                    drawRim(line, fade)
                    val inner = Path()
                    val trail = Path()
                    for (i in 0..steps) {
                        val a = across * i / steps
                        val q = map(a, front - 9.dp.toPx() + wobble(a, phase + 0.8f))
                        val t = map(a, front * 0.72f + wobble(a, -phase) * 0.8f)
                        if (i == 0) { inner.moveTo(q.x, q.y); trail.moveTo(t.x, t.y) } else { inner.lineTo(q.x, q.y); trail.lineTo(t.x, t.y) }
                    }
                    drawPath(inner, color = CryoGlassColors.Aurora.copy(alpha = 0.35f * fade), style = Stroke(width = 2.dp.toPx()))
                    drawPath(trail, color = Color.White.copy(alpha = 0.22f * fade), style = Stroke(width = 1.5.dp.toPx()))
                }
            }
        }
    }
}

/** Faixa de gelo à frente de uma onda circular: a interface antiga começa a virar vidro. */
private fun DrawScope.drawFrontGlow(origin: Offset, radius: Float) {
    val band = 64.dp.toPx()
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color.Transparent,
            (radius / (radius + band)).coerceIn(0f, 0.999f) to Color.White.copy(alpha = 0.26f),
            1f to Color.Transparent,
            center = origin,
            radius = radius + band
        ),
        radius = radius + band,
        center = origin
    )
}

/** Aro de vidro na frente da onda: brilho largo + linha clara. */
private fun DrawScope.drawRim(path: Path, fade: Float) {
    drawPath(path, color = CryoGlassColors.Ice.copy(alpha = 0.22f * fade + 0.06f), style = Stroke(width = 26.dp.toPx()))
    drawPath(path, color = Color.White.copy(alpha = 0.75f * fade + 0.1f), style = Stroke(width = 3.dp.toPx()))
}

private fun hapticConfirm(view: android.view.View) {
    val type = if (android.os.Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.CONFIRM
    else android.view.HapticFeedbackConstants.LONG_PRESS
    view.performHapticFeedback(type)
}

private fun smooth(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun easeOut(x: Float): Float {
    val t = 1f - x.coerceIn(0f, 1f)
    return 1f - t * t * t
}

/**
 * Abertura do Liquid Glass, por cima de qualquer tela: a interface apaga, uma estrela nasce sozinha no céu, cai, e o personagem da
 * pessoa se vira na água rasa para ver ela tocar o mar. A luz cobre tudo, a interface troca por baixo e um vidro ondulado se abre
 * mostrando a nova. O desenho (OpenGL) fica em ui/components/star; aqui ficam o tempo, o som, a vibração e a troca.
 */
@Composable
fun Interface2Cutscene(modifier: Modifier = Modifier) {
    if (CryoInterface2.playing) StarCutscene(modifier)
}

@Composable
private fun StarCutscene(modifier: Modifier) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val time = CryoInterface2.time
    val clock = remember { StarClock() }
    val sound = remember { StarSound(context.applicationContext) }
    //ninguém toca nem volta durante a abertura
    BackHandler(enabled = true) {}
    DisposableEffect(Unit) {
        //saiu da tela no meio (app fechado, tela trocada): a interface nova entra mesmo assim
        onDispose {
            sound.release()
            if (CryoInterface2.playing) CryoInterface2.finish()
        }
    }
    //foi para outro app: não fica nada tocando nem desenhando escondido
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        sound.release()
        CryoInterface2.finish()
    }
    LaunchedEffect(Unit) {
        val open = StarStory.OPEN
        val first = withFrameNanos { it }
        clock.begin(first)
        val buzz = ArrayDeque(
            listOf(
                StarStory.GLINT to android.view.HapticFeedbackConstants.CLOCK_TICK,
                StarStory.BIRTH to android.view.HapticFeedbackConstants.LONG_PRESS,
                StarStory.LAND to android.view.HapticFeedbackConstants.CLOCK_TICK,
                StarStory.BOOM to android.view.HapticFeedbackConstants.LONG_PRESS
            )
        )
        var switched = false
        while (true) {
            val now = withFrameNanos { it }
            val t = clock.tick(now)
            time.floatValue = t
            //este aparelho não desenha a cena, ou demorou demais para montar: troca com a onda
            if (clock.failed || (!clock.ready && now - first > 9_000_000_000L)) {
                CryoInterface2.fallBack(context.findActivity())
                return@LaunchedEffect
            }
            if (clock.ready && t >= open) sound.play(t)
            //o som do wallpaper some com a tela e volta devagar com a interface nova
            CryoInterface2.audioScale.floatValue = when {
                t < open -> 1f - smooth(t / open)
                t < StarStory.REVEAL + 0.4f -> 0f
                else -> smooth((t - StarStory.REVEAL - 0.4f) / (StarStory.END - StarStory.REVEAL - 0.4f))
            }
            while (buzz.isNotEmpty() && t >= buzz.first().first) view.performHapticFeedback(buzz.removeFirst().second)
            if (!switched && t >= StarStory.WHITE) {
                switched = true
                AllSettings.cryoInterface2.save(true)
            }
            CryoInterface2.covered = clock.shown && t > open + 0.12f && t < StarStory.WHITE
            if (t >= StarStory.END) break
        }
        CryoInterface2.finish()
    }

    val lite = remember { com.russoviller.cryogenic.utils.platform.modestDevice(context) }
    Box(
        modifier = modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
            .onGloballyPositioned {
                val w = it.size.width.toFloat()
                val h = it.size.height.toFloat()
                if (w > 0f && h > 0f) {
                    val from = StarRenderer.impact(w / h)
                    CryoInterface2.cutsceneImpact = it.positionInWindow() + Offset(from.x * w, (1f - from.y) * h)
                    CryoInterface2.cutsceneReach = StarRenderer.reach(from, w / h) * h / maxOf(w, h)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.ui.viewinterop.AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c -> val gather = starGatherer(c); StarStage(c, clock, lite, gather) },
            onRelease = { it.close() }
        )
        //a interface apagando; a cena também começa no preto, e só fica à mostra com o primeiro quadro dela já na tela
        Canvas(Modifier.fillMaxSize()) {
            val t = time.floatValue
            if (!clock.shown || t < StarStory.OPEN + 0.12f) drawRect(Color.Black, alpha = smooth(t / StarStory.OPEN))
        }
        StarTitle(time)
    }
}

/** O que junta a skin, as texturas e as cores do tema para a cena (chamado fora da thread da interface). */
private fun starGatherer(context: android.content.Context): () -> com.russoviller.cryogenic.ui.components.star.StarInput {
    val app = context.applicationContext
    val account = com.russoviller.cryogenic.game.account.AccountsManager.currentAccountFlow.value
    val a = CryoGlassColors.Ice.let { floatArrayOf(it.red, it.green, it.blue) }
    val b = CryoGlassColors.Aurora.let { floatArrayOf(it.red, it.green, it.blue) }
    return { starInput(app, account, a, b) }
}

/** O nome que aparece quando o vidro se abre. */
@Composable
private fun StarTitle(time: androidx.compose.runtime.FloatState) {
    val at = StarStory.REVEAL + 0.35f
    Column(
        modifier = Modifier.graphicsLayer {
            val p = time.floatValue - at
            alpha = (smooth(p / 0.55f) * (1f - smooth((p - 1.75f) / 0.6f))).coerceIn(0f, 1f)
            val s = 0.90f + 0.10f * easeOut(p / 1.1f) + 0.03f * smooth((p - 1.75f) / 0.6f)
            scaleX = s
            scaleY = s
            translationY = (1f - easeOut(p / 0.9f)) * 14.dp.toPx()
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GlowText("LIQUID GLASS 2.0", MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = 6.sp), Color.White)
        GlowText("CRYOGENIC LAUNCHER", MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 8.sp), CryoGlassColors.Ice)
    }
}

/** Texto com contorno escuro: dá para ler por cima de qualquer wallpaper. */
@Composable
private fun GlowText(text: String, style: androidx.compose.ui.text.TextStyle, color: Color) {
    Box {
        Text(text = text, style = style.copy(drawStyle = Stroke(width = 7f, join = androidx.compose.ui.graphics.StrokeJoin.Round), shadow = Shadow(Color.Black.copy(alpha = 0.8f), blurRadius = 26f)), color = Color(0xFF04070C).copy(alpha = 0.72f), maxLines = 1)
        Text(text = text, style = style, color = color, maxLines = 1)
    }
}
