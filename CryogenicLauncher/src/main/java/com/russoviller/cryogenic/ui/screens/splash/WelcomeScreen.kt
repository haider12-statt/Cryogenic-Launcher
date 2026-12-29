/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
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

package com.russoviller.cryogenic.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.russoviller.cryogenic.BuildConfig
import com.russoviller.cryogenic.BuildKeys
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.legal.AvailableAgreement
import com.russoviller.cryogenic.ui.base.BaseScreen
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.safeRadialGradient
import com.russoviller.cryogenic.ui.screens.game.BootFont
import com.russoviller.cryogenic.ui.screens.game.BootText
import com.russoviller.cryogenic.ui.screens.game.glass
import com.russoviller.cryogenic.ui.screens.game.overshoot
import com.russoviller.cryogenic.ui.screens.game.smooth
import com.russoviller.cryogenic.viewmodel.SplashBackStackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

/*
 * Tela de boas-vindas do Cryogenic (primeira abertura depois de instalar), dentro do túnel de gelo (EntranceStage).
 *
 * 1. A descida ao zero absoluto (~4 s, toque para pular): a câmera dispara pelo túnel enquanto o termômetro cai de 24 °C até
 *    -273,15 °C; aí tudo congela de uma vez, um cristal de gelo cobre a tela, a logo sai do fundo e abre o nome do Launcher.
 *    A abertura termina exatamente na primeira etapa: não tem corte.
 * 2. Três etapas (deslizar ou Próximo), trocadas andando para dentro do túnel: a marca, o que a pessoa ganha e tudo pronto (com os
 *    termos de uso, quando houver).
 * 3. Começar: a câmera acelera, um clarão, e a tela de instalação já vem saindo do fundo do mesmo túnel.
 */

/** Marcas da abertura, em segundos: quando congela, quando o nome abre e quando a apresentação assume. */
private const val FREEZE = 1.95f
private const val OPEN = 2.45f
private const val END = 4.10f
private const val STEPS = 3
/** onde a logo fica na primeira etapa (fração da tela, a partir do meio) */
private val BRAND = Offset(-0.228f, -0.03f)

@Composable
fun WelcomeScreen(
    onFinished: () -> Unit,
    availableAgreement: StateFlow<AvailableAgreement?>,
    screenViewModel: SplashBackStackViewModel,
    modifier: Modifier = Modifier
) {
    BaseScreen(
        screenKey = SplashOperation.Welcome,
        currentKey = screenViewModel.splashScreen.currentKey
    ) { isVisible ->
        val agreement by availableAgreement.collectAsStateWithLifecycle()
        var agreementRequired by remember(agreement) { mutableStateOf(agreement != null) }
        var agreementChecked by remember(agreement) { mutableStateOf(false) }

        WelcomeExperience(
            modifier = modifier,
            isVisible = isVisible,
            canStart = !agreementRequired || agreementChecked,
            hasTerms = agreementRequired,
            onFinished = onFinished
        ) { termsModifier ->
            WelcomeTerms(
                availableAgreement = availableAgreement,
                agreementChecked = agreementChecked,
                onAgreementCheckedChange = { agreementChecked = it },
                onAgreementRequiredChange = { agreementRequired = it },
                modifier = termsModifier
            )
        }
    }
}

/**
 * A experiência completa, sem depender de ViewModel nem de ajustes salvos.
 * @param hasTerms se há termos de uso para aceitar na última etapa
 * @param terms conteúdo dos termos (lista de documentos + confirmação)
 * @param startAt em que segundo da abertura começar
 */
@Composable
internal fun WelcomeExperience(
    isVisible: Boolean,
    canStart: Boolean,
    hasTerms: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    startAt: Float = 0f,
    startPage: Int = 0,
    terms: @Composable (Modifier) -> Unit
) {
    val scope = rememberCoroutineScope(); val stage = LocalEntrance.current
    val cut = remember { mutableFloatStateOf(startAt) }
    val leave = remember { Animatable(0f) }; var started by remember { mutableStateOf(false) }
    val pager = rememberPagerState(initialPage = startPage) { STEPS }

    LaunchedEffect(isVisible) {
        if (!isVisible) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (cut.floatValue < END) withFrameNanos { now ->
            val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now; val was = cut.floatValue; val t = was + dt
            stage.cruise = if (t < 0.22f) 0.02f else if (t < FREEZE) 0.25f + 0.85f * smooth(t, 0.22f, 0.9f) else 0.07f
            stage.brightness = if (t < 0.22f) 0.25f else 1f; stage.aim = if (t < OPEN) Offset.Zero else BRAND
            if (was < FREEZE && t >= FREEZE) stage.freeze()
            cut.floatValue = t
        }
    }
    //trocar de etapa é andar para dentro do túnel
    LaunchedEffect(pager) { androidx.compose.runtime.snapshotFlow { pager.isScrollInProgress }.collect { if (it) stage.rush(0.55f) } }
    val page by remember { derivedStateOf { if (cut.floatValue < END) -1 else pager.targetPage } }
    LaunchedEffect(page, hasTerms) { if (page >= 0) { stage.aim = when (page) { 0 -> BRAND; 1 -> Offset(0f, -0.06f); else -> if (hasTerms) Offset(-0.33f, 0f) else Offset(-0.145f, 0f) }; stage.brightness = if (page == 1) 0.62f else 1f } }

    val intro by remember { derivedStateOf { cut.floatValue < END } }
    val start: () -> Unit = {
        if (canStart && !started) {
            started = true
            scope.launch { stage.cruise = 1.1f; stage.aim = Offset.Zero; stage.rush(1.2f); leave.animateTo(1f, tween(620, easing = FastOutSlowInEasing)); stage.burst(); stage.cruise = 0.07f; onFinished() }
        }
    }
    val goTo: (Int) -> Unit = { page -> scope.launch { pager.animateScrollToPage(page.coerceIn(0, STEPS - 1), animationSpec = tween(620, easing = FastOutSlowInEasing)) } }

    Box(modifier) {
        if (intro) IceBloom(Modifier.fillMaxSize(), { ((cut.floatValue - FREEZE) / 0.34f).coerceIn(0f, 1f).let { 1f - (1f - it).pow(3) } }, { 0.85f * (1f - smooth(cut.floatValue, FREEZE + 0.30f, FREEZE + 1.05f)) })
        EntranceFrame {
            Box(Modifier.fillMaxSize().graphicsLayer { val l = leave.value; alpha = 1f - smooth(l, 0.25f, 0.95f); val k = 1f + 0.55f * l * l; scaleX = k; scaleY = k }) {
                HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, userScrollEnabled = !intro) { page ->
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            //as páginas não andam de lado: a que sai passa pela câmera e a que chega vem do fundo
                            val off = (pager.currentPage - page) + pager.currentPageOffsetFraction; val a = abs(off).coerceIn(0f, 1f)
                            translationX = off * size.width; val k = if (off > 0f) 1f + 0.75f * a else 1f - 0.42f * a; scaleX = k; scaleY = k; alpha = (1f - a * 1.9f).coerceIn(0f, 1f)
                        }.padding(top = 50.dp, bottom = 74.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val active = pager.settledPage == page && !intro
                        when (page) { 0 -> StepBrand(cut, stage); 1 -> StepFeatures(stage, active); else -> StepReady(stage, active, hasTerms, terms) }
                    }
                }
                TopBar(Modifier.align(Alignment.TopCenter), cut, pager, goTo)
                Dock(Modifier.align(Alignment.BottomCenter), cut, stage, pager, canStart && !started, started, start, goTo)
            }
            if (intro) Descent(cut, stage) {
                val t = cut.floatValue
                if (t < FREEZE - 0.02f) cut.floatValue = FREEZE - 0.02f else if (t > FREEZE + 0.35f) cut.floatValue = maxOf(t, END - 0.25f)
            }
        }
    }
}

// ---------------- abertura ----------------

/** O termômetro caindo até o zero absoluto. */
@Composable
private fun Descent(cut: State<Float>, stage: EntranceState, onSkip: () -> Unit) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora
    fun drop(t: Float) = ((t - 0.25f) / (FREEZE - 0.30f)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    val counting by remember { derivedStateOf { cut.value < FREEZE + 0.30f } }
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = onSkip), contentAlignment = Alignment.Center) {
        if (counting) {
            Spacer(Modifier.size(330.dp).graphicsLayer { alpha = 0.85f * smooth(cut.value, 0.1f, 0.5f) * (1f - smooth(cut.value, FREEZE - 0.10f, FREEZE)) }.drawWithCache { val g = safeRadialGradient(0f to Color(0xF0030611), 0.55f to Color(0xC0030611), 1f to Color.Transparent, center = Offset(size.width / 2f, size.height / 2f), radius = size.width / 2f); onDrawBehind { drawCircle(g) } })
            Canvas(Modifier.size(300.dp).graphicsLayer { alpha = smooth(cut.value, 0.05f, 0.35f) * (1f - smooth(cut.value, FREEZE, FREEZE + 0.12f)); val k = 0.82f + 0.18f * overshoot(cut.value, 0.05f, 0.55f) + 0.5f * smooth(cut.value, FREEZE, FREEZE + 0.25f); scaleX = k; scaleY = k }) {
                val r = size.minDimension / 2f; val n = 60; val lit = drop(cut.value) * n; val t = stage.time
                for (i in 0 until n) {
                    val f = i / (n - 1f); val deg = 135f + 270f * f; val on = (lit - i).coerceIn(0f, 1f); val head = on > 0f && i + 1.5f >= lit; val col = lerp(lerp(Color(0xFFFFB454), ice, (f * 3.2f).coerceIn(0f, 1f)), aurora, ((f - 0.6f) * 2.5f).coerceIn(0f, 1f)); val big = i % 10 == 0
                    if (on > 0f) drawLine(col.copy(alpha = 0.25f * on), polar(center, r * 0.86f, deg), polar(center, r * 0.96f, deg), r * 0.055f, StrokeCap.Round)
                    drawLine(if (on > 0f) lerp(col, Color.White, if (head) 0.85f else 0.10f) else Color.White.copy(alpha = 0.14f), polar(center, r * (if (big) 0.84f else 0.875f), deg), polar(center, r * (if (head) 1.0f else 0.95f), deg), r * 0.020f, StrokeCap.Round)
                }
                for (k in 0..1) drawArc(if (k == 0) ice else aurora, t * (if (k == 0) 210f else -150f), 70f, false, Offset(r * 0.24f, r * 0.24f), Size(r * 1.52f, r * 1.52f), alpha = 0.75f, style = Stroke(r * 0.010f, cap = StrokeCap.Round))
                val e = polar(center, r * 0.80f, 135f + 270f * drop(cut.value)); drawCircle(Color.White, r * 0.016f, e); drawCircle(ice.copy(alpha = 0.4f), r * 0.045f, e)
            }
            Column(Modifier.graphicsLayer { alpha = smooth(cut.value, 0.05f, 0.30f) * (1f - smooth(cut.value, FREEZE + 0.05f, FREEZE + 0.28f)); val k = 1f + 0.9f * smooth(cut.value, FREEZE, FREEZE + 0.28f); scaleX = k; scaleY = k }, horizontalAlignment = Alignment.CenterHorizontally) {
                BootText("CRYO CORE // COLD START", 10.sp, ice, strong = false, spacing = 3.sp)
                val shown by remember { derivedStateOf { val d = 24f - 297.15f * drop(cut.value); String.format(Locale.US, if (d <= -273.1f) "%.2f" else "%.1f", if (d <= -273.1f) -273.15f else d).replace('-', '\u2212') } }
                BootText(shown, 62.sp, Color.White, italic = true, brush = Brush.verticalGradient(listOf(Color.White, lerp(Color.White, ice, 0.45f), ice)))
                BootText("\u00B0C", 20.sp, aurora, spacing = 2.sp)
            }
        }
        Row(
            Modifier.align(Alignment.BottomEnd).padding(18.dp).graphicsLayer { alpha = smooth(cut.value, 0.4f, 0.7f) * (1f - smooth(cut.value, END - 0.6f, END - 0.3f)) }.clip(CircleShape)
                .drawBehind { drawRect(Color.Black.copy(alpha = 0.35f)); drawRoundRect(ice.copy(alpha = 0.5f), cornerRadius = CornerRadius(size.height / 2f), style = Stroke(1.4.dp.toPx())) }.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) { BootText(stringResource(R.string.welcome_screen_skip), 11.sp, Color.White, spacing = 0.5.sp); Icon(painterResource(R.drawable.ic_arrow_right_rounded), null, Modifier.size(14.dp), tint = ice) }
    }
}

// ---------------- etapas ----------------

/** 01: a logo sai do fundo do túnel, vai para o lado e abre o nome. */
@Composable
private fun StepBrand(cut: State<Float>, stage: EntranceState) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; var width by remember { mutableFloatStateOf(0f) }; var logo by remember { mutableFloatStateOf(0f) }
    Row(Modifier.onSizeChanged { width = it.width.toFloat() }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(34.dp)) {
        LogoCore(
            stage,
            Modifier.size(208.dp).onSizeChanged { logo = it.width.toFloat() }.graphicsLayer {
                val t = cut.value; translationX = (width - logo) / 2f * (1f - smooth(t, OPEN, OPEN + 0.55f)); val k = 1f + 0.12f * (1f - smooth(t, OPEN, OPEN + 0.55f)); scaleX = k; scaleY = k
                rotationY = 8f * sin(stage.time * 0.7f); rotationX = 5f * sin(stage.time * 0.53f); cameraDistance = 12f
            },
            open = { overshoot(cut.value, FREEZE + 0.02f, FREEZE + 0.50f, 1.5f) }, charge = { smooth(cut.value, FREEZE + 0.2f, OPEN + 0.7f) }
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val kicker = stringResource(R.string.welcome_screen_kicker).uppercase()
            val typed by remember(kicker) { derivedStateOf { kicker.take(((cut.value - OPEN - 0.55f) / 0.45f * kicker.length).toInt().coerceIn(0, kicker.length)) } }
            Box { BootText(kicker, 14.sp, Color.Transparent, spacing = 5.sp); BootText(typed, 14.sp, ice, spacing = 5.sp) }
            Box(Modifier.wipe(cut, OPEN + 0.10f, OPEN + 0.62f)) {
                BootText("CRYOGENIC", 60.sp, aurora, Modifier.graphicsLayer { val g = 1f - smooth(cut.value, OPEN + 0.5f, OPEN + 0.95f); translationX = (1.6f + 14f * g * sin(cut.value * 83f)).dp.toPx(); translationY = 1.6.dp.toPx(); alpha = 0.55f }.padding(end = 14.dp), italic = true, spacing = 1.5.sp)
                BootText("CRYOGENIC", 60.sp, Color.White, Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                    drawContent()
                    val u = ((stage.time * 0.30f) % 1f) * 2.4f - 0.4f; val x = u * size.width; val w = size.width * 0.12f
                    drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White, Color.Transparent), Offset(x - w, 0f), Offset(x + w, size.height * 0.7f)), blendMode = BlendMode.SrcAtop)
                }.padding(end = 14.dp), italic = true, spacing = 1.5.sp, brush = Brush.verticalGradient(listOf(Color.White, lerp(Color.White, ice, 0.35f), ice)))
            }
            Row(Modifier.graphicsLayer { alpha = smooth(cut.value, OPEN + 0.45f, OPEN + 0.8f) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BootText("LAUNCHER", 17.sp, Color.White, spacing = 13.sp)
                Box(Modifier.size(120.dp, 4.dp).graphicsLayer { scaleX = smooth(cut.value, OPEN + 0.5f, OPEN + 1.0f); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }.clip(CircleShape).drawBehind {
                    drawRect(Brush.horizontalGradient(listOf(ice, aurora, Color.Transparent))); val x = ((stage.time * 0.5f) % 1.4f) * size.width; drawCircle(Color.White, size.height * 0.5f, Offset(x, size.height / 2f))
                })
            }
            Text(
                stringResource(R.string.welcome_screen_subtitle), Modifier.padding(top = 12.dp).graphicsLayer { val p = smooth(cut.value, OPEN + 0.8f, OPEN + 1.2f); alpha = p; translationY = 10.dp.toPx() * (1f - p) },
                style = TextStyle(fontFamily = BootFont, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Color.White.copy(alpha = 0.85f)), maxLines = 2
            )
        }
    }
}

/** abre da esquerda para a direita, com um fio de luz na ponta */
private fun Modifier.wipe(cut: State<Float>, from: Float, to: Float): Modifier = drawWithContent {
    val p = smooth(cut.value, from, to); if (p <= 0f) return@drawWithContent
    val x = size.width * p; if (p >= 1f) { drawContent(); return@drawWithContent }
    clipRect(-20f, -40f, x, size.height + 40f) { this@drawWithContent.drawContent() }
    drawLine(Color.White.copy(alpha = 0.35f), Offset(x, 0f), Offset(x, size.height), 9.dp.toPx(), StrokeCap.Round); drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 2.5.dp.toPx(), StrokeCap.Round)
}

@Composable
private fun rememberReveal(active: Boolean): State<Float> {
    val a = remember { Animatable(0f) }
    LaunchedEffect(active) { if (active && a.value < 1f) a.animateTo(1f, tween(1200, easing = LinearEasing)) }
    return a.asState()
}
/** aparece vindo do fundo, um depois do outro */
private fun Modifier.rise(reveal: State<Float>, order: Int): Modifier = graphicsLayer {
    val a = order * 0.10f; val u = overshoot(reveal.value, a, a + 0.42f, 1.3f); alpha = smooth(reveal.value, a, a + 0.24f); val k = 0.72f + 0.28f * u; scaleX = k; scaleY = k; translationY = 26.dp.toPx() * (1f - u); rotationX = 24f * (1f - u); cameraDistance = 12f
}

@Composable
private fun StepTitle(number: String, text: String, modifier: Modifier = Modifier) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Box(Modifier.clip(CircleShape).background(Brush.horizontalGradient(listOf(ice, aurora))).padding(horizontal = 12.dp, vertical = 3.dp)) { BootText(number, 14.sp, CryoGlassColors.Deep) }
        BootText(text, 26.sp, Color.White, italic = true, fit = 15.sp, brush = Brush.verticalGradient(listOf(Color.White, lerp(Color.White, ice, 0.5f))))
    }
}

/** 02: o que a pessoa ganha, em três cartões que se acendem um de cada vez. */
@Composable
private fun StepFeatures(stage: EntranceState, active: Boolean) {
    val rv = rememberReveal(active)
    Column(Modifier.widthIn(max = 770.dp).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StepTitle("02", stringResource(R.string.welcome_screen_features_title), Modifier.rise(rv, 0))
        Text(
            stringResource(R.string.welcome_screen_intro_primary, BuildKeys.LAUNCHER_NAME) + " " + stringResource(R.string.welcome_screen_intro_core), Modifier.widthIn(max = 640.dp).rise(rv, 1),
            style = TextStyle(fontFamily = BootFont, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, lineHeight = 15.sp, color = Color.White.copy(alpha = 0.74f), textAlign = TextAlign.Center), maxLines = 3, overflow = TextOverflow.Ellipsis
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FeatureCard(stage, 0, stringResource(R.string.welcome_screen_feature_light), stringResource(R.string.welcome_screen_feature_light_desc), Modifier.weight(1f).rise(rv, 2)) { battery(stage.time, it) }
            FeatureCard(stage, 1, stringResource(R.string.welcome_screen_feature_modern), stringResource(R.string.welcome_screen_feature_modern_desc), Modifier.weight(1f).rise(rv, 3)) { themes(stage.time, it) }
            FeatureCard(stage, 2, stringResource(R.string.welcome_screen_feature_android), stringResource(R.string.welcome_screen_feature_android_desc), Modifier.weight(1f).rise(rv, 4)) { phone(stage.time, it) }
        }
    }
}

@Composable
private fun FeatureCard(stage: EntranceState, index: Int, title: String, desc: String, modifier: Modifier, art: DrawScope.(Float) -> Unit) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep
    //0..1: a vez deste cartão
    fun turn(): Float { val q = ((stage.time / 2.4f) - index + 300f) % 3f; return smooth(q, 0f, 0.14f) * (1f - smooth(q, 0.90f, 1.04f)) }
    Box(modifier) {
        Box(Modifier.fillMaxWidth().height(186.dp).graphicsLayer { val k = 1f + 0.035f * turn(); scaleX = k; scaleY = k; translationY = -4.dp.toPx() * turn() }) {
            Spacer(Modifier.matchParentSize().glass(26.dp, ice, aurora, deep))
            Spacer(Modifier.matchParentSize().drawWithCache {
                val cr = CornerRadius(26.dp.toPx()); val sw = 1.5.dp.toPx(); val rim = Brush.linearGradient(listOf(ice, Color.White.copy(alpha = 0.25f), aurora), Offset.Zero, Offset(size.width, size.height)); val spot = safeRadialGradient(0f to ice.copy(alpha = 0.34f), 1f to Color.Transparent, center = Offset(size.width / 2f, size.height * 0.28f), radius = size.width * 0.62f)
                onDrawBehind {
                    val on = turn(); drawRoundRect(spot, cornerRadius = cr, alpha = 0.25f + 0.75f * on)
                    if (on > 0.02f) drawRoundRect(ice.copy(alpha = 0.22f * on), Offset(-3.dp.toPx(), -3.dp.toPx()), Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()), CornerRadius(29.dp.toPx()), style = Stroke(6.dp.toPx()))
                    drawRoundRect(rim, Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), cr, alpha = 0.38f + 0.62f * on, style = Stroke(sw * (1f + 0.5f * on)))
                }
            })
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.fillMaxWidth().weight(1f)) { art(turn()) }
                BootText(title, 17.sp, Color.White, Modifier.padding(top = 8.dp, bottom = 2.dp), fit = 10.sp)
                Text(desc, Modifier.height(30.dp), style = TextStyle(fontFamily = BootFont, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, lineHeight = 13.sp, color = Color.White.copy(alpha = 0.72f), textAlign = TextAlign.Center), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** bateria: a carga quase não desce, e uma faísca passa por ela */
private fun DrawScope.battery(t: Float, on: Float) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val h = size.height * 0.62f; val w = h * 2.15f; val o = Offset(center.x - w / 2f - h * 0.05f, center.y - h / 2f); val cr = CornerRadius(h * 0.30f); val sw = h * 0.055f; val pad = h * 0.15f
    drawRoundRect(ice.copy(alpha = 0.12f + 0.10f * on), Offset(o.x - sw, o.y - sw), Size(w + sw * 2, h + sw * 2), CornerRadius(h * 0.34f), style = Stroke(sw * 2.4f))
    drawRoundRect(Color(0xFF070B15), o, Size(w, h), cr); drawRoundRect(Brush.linearGradient(listOf(lerp(ice, Color.White, 0.4f), ice, aurora), o, Offset(o.x + w, o.y + h)), o, Size(w, h), cr, style = Stroke(sw))
    drawRoundRect(aurora, Offset(o.x + w + h * 0.06f, center.y - h * 0.17f), Size(h * 0.09f, h * 0.34f), CornerRadius(h * 0.045f))
    val n = 6; val gap = h * 0.075f; val cw = (w - pad * 2 - gap * (n - 1)) / n; val run = (t * 1.4f) % (n + 3f)
    for (i in 0 until n) { val near = (1f - abs(run - i - 0.5f)).coerceIn(0f, 1f); val col = lerp(ice, aurora, i / (n - 1f)); drawRoundRect(lerp(col, Color.White, 0.75f * near).copy(alpha = 0.72f + 0.28f * near), Offset(o.x + pad + i * (cw + gap), o.y + pad), Size(cw, h - pad * 2), CornerRadius(cw * 0.42f)) }
}

/** leque de temas trocando de cor */
private fun DrawScope.themes(t: Float, on: Float) {
    val sets = listOf(0xFF6EC6FF to 0xFF67E6C8, 0xFFB5B3FE to 0xFFDEADFF, 0xFFFF8FB1 to 0xFFFFC46B, 0xFF7CF5A8 to 0xFF39C6B4, 0xFFFFB454 to 0xFFFF6B5E); val h = size.height * 0.74f; val w = h * 0.66f; val fan = 0.78f + 0.12f * sin(t * 1.1f) + 0.12f * on
    val order = listOf(0, 4, 1, 3, 2)
    for (i in order) {
        val k = i - 2; val p = Offset(center.x, center.y + h * 1.55f)
        rotate(k * 12.5f * fan, p) {
            val o = Offset(center.x - w / 2f, center.y - h * 0.58f); val cr = CornerRadius(w * 0.24f); val a = Color(sets[i].first); val b = Color(sets[i].second)
            drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(o.x + h * 0.03f, o.y + h * 0.04f), Size(w, h), cr)
            drawRoundRect(Brush.linearGradient(listOf(lerp(a, Color.Black, 0.62f), lerp(b, Color.Black, 0.72f)), o, Offset(o.x + w, o.y + h)), o, Size(w, h), cr); drawRoundRect(Brush.linearGradient(listOf(a, b), o, Offset(o.x + w, o.y + h)), o, Size(w, h), cr, style = Stroke(h * 0.028f))
            //uma telinha: círculo, duas linhas e o botão
            drawCircle(Brush.linearGradient(listOf(a, b), o, Offset(o.x + w, o.y + h)), w * 0.17f, Offset(o.x + w / 2f, o.y + h * 0.27f))
            for (q in 0..1) drawRoundRect(Color.White.copy(alpha = 0.55f - q * 0.2f), Offset(o.x + w * (0.20f + q * 0.08f), o.y + h * (0.49f + q * 0.10f)), Size(w * (0.60f - q * 0.16f), h * 0.045f), CornerRadius(h * 0.03f))
            drawRoundRect(Brush.horizontalGradient(listOf(a, b), o.x + w * 0.2f, o.x + w * 0.8f), Offset(o.x + w * 0.20f, o.y + h * 0.74f), Size(w * 0.60f, h * 0.13f), CornerRadius(h * 0.07f))
        }
    }
}

/** celular deitado com um mundo de blocos girando dentro e os controles de toque */
private fun DrawScope.phone(t: Float, on: Float) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val h = size.height * 0.84f; val w = h * 1.95f; val o = Offset(center.x - w / 2f, center.y - h / 2f); val cr = CornerRadius(h * 0.22f)
    drawRoundRect(ice.copy(alpha = 0.10f + 0.12f * on), Offset(o.x - 3f, o.y - 3f), Size(w + 6f, h + 6f), CornerRadius(h * 0.24f), style = Stroke(h * 0.10f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF0E1D38), Color(0xFF1C3D5E)), o.y, o.y + h), o, Size(w, h), cr); drawRoundRect(Brush.linearGradient(listOf(lerp(ice, Color.White, 0.4f), ice, aurora), o, Offset(o.x + w, o.y + h)), o, Size(w, h), cr, style = Stroke(h * 0.042f))
    fun cube(c: Offset, s: Float, top: Color, left: Color, right: Color) {
        val hx = s * 0.866f; val hy = s * 0.5f
        fun face(a: Offset, b: Offset, d: Offset, e: Offset, col: Color) { val p = Path(); p.moveTo(a.x, a.y); p.lineTo(b.x, b.y); p.lineTo(d.x, d.y); p.lineTo(e.x, e.y); p.close(); drawPath(p, col); drawPath(p, col, style = Stroke(s * 0.04f, join = androidx.compose.ui.graphics.StrokeJoin.Round)) }
        val m = c; face(Offset(c.x, c.y - s), Offset(c.x + hx, c.y - hy), m, Offset(c.x - hx, c.y - hy), top); face(Offset(c.x - hx, c.y - hy), m, Offset(c.x, c.y + s), Offset(c.x - hx, c.y + hy), left); face(m, Offset(c.x + hx, c.y - hy), Offset(c.x + hx, c.y + hy), Offset(c.x, c.y + s), right)
    }
    val s = h * 0.145f; val bob = sin(t * 1.7f) * h * 0.022f; val snow = Color(0xFFF1FBFF); val hx = s * 0.866f; val base = Offset(center.x, center.y + h * 0.10f + bob)
    //ilha: três fileiras de gelo com neve em cima e um bloco aceso no topo
    for ((x, y) in listOf(0 to 0, -1 to 1, 1 to 1, 0 to 2, -2 to 2, 2 to 2, -1 to 3, 1 to 3, 0 to 4)) cube(Offset(base.x + x * hx, base.y + (y - 2) * s * 0.5f), s, snow, lerp(ice, Color(0xFF16365C), 0.55f), lerp(ice, Color(0xFF16365C), 0.25f))
    val g = 0.5f + 0.5f * sin(t * 2.6f); cube(Offset(base.x, base.y - s * 1.0f), s, lerp(aurora, Color.White, 0.45f + 0.3f * g), lerp(aurora, Color.Black, 0.25f), aurora); drawCircle(safeRadialGradient(0f to aurora.copy(alpha = 0.40f * g), 1f to Color.Transparent, center = Offset(base.x, base.y - s), radius = s * 2.6f), s * 2.6f, Offset(base.x, base.y - s))
    //controles
    val l = Offset(o.x + h * 0.36f, o.y + h * 0.66f); val rr = h * 0.17f; drawCircle(Color.White.copy(alpha = 0.16f), rr, l); drawCircle(Color.White.copy(alpha = 0.55f), rr, l, style = Stroke(h * 0.018f)); drawCircle(Color.White.copy(alpha = 0.85f), rr * 0.42f, Offset(l.x + rr * 0.35f * sin(t * 1.9f), l.y - rr * 0.30f * sin(t * 1.3f + 1f)))
    for ((i, q) in listOf(Offset(-0.30f, 0.72f), Offset(-0.42f, 0.44f)).withIndex()) { val c = Offset(o.x + w + h * q.x, o.y + h * q.y); val tap = ((t * 0.9f + i * 0.5f) % 1f); drawCircle(Color.White.copy(alpha = 0.16f), h * 0.10f, c); drawCircle(Color.White.copy(alpha = 0.6f), h * 0.10f, c, style = Stroke(h * 0.018f)); drawCircle(aurora.copy(alpha = 0.6f * (1f - tap)), h * (0.10f + 0.08f * tap), c, style = Stroke(h * 0.014f)) }
}

/** 03: tudo pronto (+ termos, quando houver). */
@Composable
private fun StepReady(stage: EntranceState, active: Boolean, hasTerms: Boolean, terms: @Composable (Modifier) -> Unit) {
    val rv = rememberReveal(active); val text: @Composable (TextAlign) -> Unit = { al ->
        Text(stringResource(if (hasTerms) R.string.welcome_screen_ready_terms else R.string.welcome_screen_ready_desc), Modifier.rise(rv, 2), style = TextStyle(fontFamily = BootFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp, color = Color.White.copy(alpha = 0.80f), textAlign = al))
    }
    Row(Modifier.widthIn(max = 770.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(30.dp)) {
        LogoCore(stage, Modifier.size(if (hasTerms) 168.dp else 196.dp).rise(rv, 0), charge = { smooth(rv.value, 0.1f, 0.8f) }, tint = { smooth(rv.value, 0.75f, 1f) })
        Column(if (hasTerms) Modifier.weight(1f) else Modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StepTitle("03", stringResource(R.string.welcome_screen_ready_title), Modifier.rise(rv, 1))
            text(TextAlign.Start)
            terms(Modifier.fillMaxWidth().rise(rv, 3))
        }
    }
}

// ---------------- barras ----------------

@Composable
private fun TopBar(modifier: Modifier, cut: State<Float>, pager: PagerState, goTo: (Int) -> Unit) {
    val ice = CryoGlassColors.Ice; val last by remember { derivedStateOf { pager.targetPage >= STEPS - 1 } }
    val show = androidx.compose.animation.core.animateFloatAsState(if (last) 0f else 1f, label = "skip")
    Row(Modifier.fillMaxWidth().then(modifier).padding(horizontal = 22.dp, vertical = 14.dp).graphicsLayer { val p = smooth(cut.value, END - 0.7f, END - 0.2f); alpha = p; translationY = -20.dp.toPx() * (1f - p) }, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_cryo_snowflake), null, Modifier.size(13.dp), tint = ice); Spacer(Modifier.width(8.dp))
        BootText("CRYOGENIC", 11.sp, Color.White, spacing = 2.5.sp); Spacer(Modifier.width(8.dp)); BootText(BuildConfig.VERSION_NAME, 11.sp, ice, strong = false, spacing = 1.sp)
        Spacer(Modifier.weight(1f))
        Row(Modifier.graphicsLayer { alpha = show.value }.clip(CircleShape).clickable(enabled = !last) { goTo(STEPS - 1) }.background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 13.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            BootText(stringResource(R.string.welcome_screen_skip_intro), 11.sp, Color.White); Icon(painterResource(R.drawable.ic_arrow_right_rounded), null, Modifier.size(14.dp), tint = ice)
        }
    }
}

@Composable
private fun Dock(modifier: Modifier, cut: State<Float>, stage: EntranceState, pager: PagerState, canStart: Boolean, started: Boolean, onStart: () -> Unit, goTo: (Int) -> Unit) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val page by remember { derivedStateOf { pager.targetPage } }
    val back = androidx.compose.animation.core.animateFloatAsState(if (page > 0 && !started) 1f else 0f, label = "back")
    Row(Modifier.fillMaxWidth().then(modifier).padding(start = 24.dp, end = 22.dp, bottom = 18.dp).height(46.dp).graphicsLayer { val p = smooth(cut.value, END - 0.6f, END - 0.1f); alpha = p; translationY = 26.dp.toPx() * (1f - p) }, verticalAlignment = Alignment.CenterVertically) {
        //trilho das etapas: a energia corre até a de agora
        Canvas(Modifier.size(250.dp, 40.dp).clip(RoundedCornerShape(20.dp)).clickable(remember { MutableInteractionSource() }, null) { goTo((page + 1) % STEPS) }) {
            val at = pager.currentPage + pager.currentPageOffsetFraction; val r = 11.dp.toPx(); val y = size.height / 2f; val x0 = r + 6.dp.toPx(); val gap = (size.width - x0 * 2) / (STEPS - 1); val th = 3.dp.toPx(); val t = stage.time
            for (i in 0 until STEPS - 1) {
                val a = x0 + gap * i + r + 5.dp.toPx(); val b = x0 + gap * (i + 1) - r - 5.dp.toPx(); drawLine(Color.White.copy(alpha = 0.14f), Offset(a, y), Offset(b, y), th, StrokeCap.Round); val f = (at - i).coerceIn(0f, 1f)
                if (f > 0.01f) { drawLine(ice.copy(alpha = 0.25f), Offset(a, y), Offset(a + (b - a) * f, y), th * 3f, StrokeCap.Round); drawLine(Brush.horizontalGradient(listOf(ice, aurora), a, b), Offset(a, y), Offset(a + (b - a) * f, y), th, StrokeCap.Round); val u = (t * 0.7f + i * 0.4f) % 1f; if (u < f) drawCircle(Color.White.copy(alpha = sin(u * PI.toFloat())), th * 0.75f, Offset(a + (b - a) * u, y)) }
            }
            for (i in 0 until STEPS) {
                val c = Offset(x0 + gap * i, y); val on = (at - i + 1f).coerceIn(0f, 1f); val now = (1f - abs(at - i)).coerceIn(0f, 1f); val col = lerp(ice, aurora, i / (STEPS - 1f))
                drawCircle(safeRadialGradient(0f to col.copy(alpha = 0.6f * now), 1f to Color.Transparent, center = c, radius = r * 2f), r * 2f, c); drawCircle(Color(0xFF070B15), r, c); drawCircle(Color.White.copy(alpha = 0.20f), r - 1f, c, style = Stroke(1.4.dp.toPx()))
                if (on > 0f) drawCircle(col, r * (0.42f + 0.10f * now), c, alpha = on); if (now > 0f) for (q in 0..1) drawArc(if (q == 0) Color.White else col, t * 240f + q * 180f, 110f, false, Offset(c.x - r, c.y - r), Size(r * 2f, r * 2f), alpha = now, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        BootText("0${page + 1}", 20.sp, Color.White, Modifier.padding(start = 10.dp)); BootText(" / 0$STEPS", 13.sp, Color.White.copy(alpha = 0.55f), strong = false)
        Spacer(Modifier.weight(1f))
        EntranceButton(stage, stringResource(R.string.welcome_screen_back), R.drawable.ic_arrow_left_rounded, false, page > 0 && !started, { goTo(page - 1) }, Modifier.fillMaxHeight().graphicsLayer { alpha = back.value; translationX = 30.dp.toPx() * (1f - back.value) }, iconFirst = true)
        Spacer(Modifier.width(14.dp))
        val last = page >= STEPS - 1
        EntranceButton(stage, stringResource(if (last) R.string.welcome_screen_start else R.string.welcome_screen_next).uppercase(), if (last) R.drawable.ic_bolt else R.drawable.ic_arrow_right_rounded, true, !last || canStart, { if (last) onStart() else goTo(page + 1) }, Modifier.fillMaxHeight().widthIn(min = 170.dp))
    }
}

// ---------------- termos de uso ----------------

@Composable
internal fun WelcomeTerms(
    availableAgreement: StateFlow<AvailableAgreement?>,
    agreementChecked: Boolean,
    onAgreementCheckedChange: (Boolean) -> Unit,
    onAgreementRequiredChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val agreement by availableAgreement.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var currentAgreement by remember(agreement) {
        mutableStateOf<AvailableAgreement.DocumentFile?>(null)
    }
    var documents by remember(agreement) {
        mutableStateOf<List<AvailableAgreement.DocumentFile.Data>>(emptyList())
    }
    var selectedDocument by remember(agreement) {
        mutableStateOf<AvailableAgreement.DocumentFile.Data?>(null)
    }

    LaunchedEffect(agreement) {
        val region = if (Locale.getDefault().country.equals("CN", ignoreCase = true)) "zh" else "global"
        val selectedAgreement = agreement?.files?.firstOrNull {
            it.effectiveRegion.equals(region, ignoreCase = true)
        } ?: agreement?.files?.firstOrNull {
            it.effectiveRegion.equals("global", ignoreCase = true)
        }
        currentAgreement = selectedAgreement

        val availableDocuments = withContext(Dispatchers.IO) {
            selectedAgreement?.dataList.orEmpty().filter {
                it.title.isNotBlank() && it.path.isNotBlank() && runCatching {
                    context.assets.open(it.path).close()
                }.isSuccess
            }
        }
        documents = availableDocuments
        onAgreementRequiredChange(availableDocuments.isNotEmpty())
        if (availableDocuments.isEmpty()) onAgreementCheckedChange(false)
    }

    if (documents.isNotEmpty()) {
        val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep
        Box(modifier) {
            Spacer(Modifier.matchParentSize().glass(24.dp, ice, aurora, deep))
            Spacer(Modifier.matchParentSize().drawWithCache {
                val sw = 1.4.dp.toPx(); val rim = Brush.linearGradient(listOf(ice.copy(alpha = 0.8f), Color.White.copy(alpha = 0.15f), aurora.copy(alpha = 0.8f)), Offset.Zero, Offset(size.width, size.height))
                onDrawBehind { drawRoundRect(rim, Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), CornerRadius(24.dp.toPx()), style = Stroke(sw)) }
            })
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BootText(stringResource(R.string.welcome_screen_agreement_title), 13.sp, ice, spacing = 1.sp)
                Column(Modifier.fillMaxWidth().heightIn(max = 116.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    documents.forEach { document ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.07f)).clickable { selectedDocument = document }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(painterResource(R.drawable.ic_article_outlined), null, Modifier.size(18.dp), tint = ice)
                            BootText(document.title, 12.5.sp, Color.White, Modifier.weight(1f), fit = 9.sp)
                            Icon(painterResource(R.drawable.ic_arrow_right_rounded), null, Modifier.size(18.dp), tint = Color.White.copy(alpha = 0.6f))
                        }
                    }
                }
                val check = androidx.compose.animation.core.animateFloatAsState(if (agreementChecked) 1f else 0f, androidx.compose.animation.core.spring(0.55f, 600f), label = "check")
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(agreementChecked, role = androidx.compose.ui.semantics.Role.Checkbox, onValueChange = onAgreementCheckedChange).padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    Box(Modifier.size(26.dp).drawBehind {
                        val r = size.minDimension / 2f; drawCircle(Color.Black.copy(alpha = 0.35f), r); drawCircle(ice.copy(alpha = 0.8f), r - 1.dp.toPx(), style = Stroke(1.6.dp.toPx())); if (check.value > 0.01f) drawCircle(Brush.linearGradient(listOf(ice, aurora)), r * check.value)
                    }, contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp).graphicsLayer { scaleX = check.value; scaleY = check.value }, tint = deep) }
                    Text(stringResource(R.string.welcome_screen_agreement_confirmation), Modifier.weight(1f), style = TextStyle(fontFamily = BootFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 15.sp, color = Color.White.copy(alpha = 0.88f)), maxLines = 2)
                }
            }
        }
    }

    selectedDocument?.let { document ->
        AgreementDocumentDialog(
            document = document,
            onDismissRequest = { selectedDocument = null }
        )
    }
}
