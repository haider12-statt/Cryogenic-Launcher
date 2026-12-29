package com.russoviller.cryogenic.ui.screens.game.elements

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.cryoLiquidPress
import com.russoviller.cryogenic.ui.components.safeRadialGradient
import com.russoviller.cryogenic.ui.screens.content.tasks.CancelRed
import com.russoviller.cryogenic.ui.screens.content.tasks.IceTube
import com.russoviller.cryogenic.ui.screens.content.tasks.TaskWindow
import com.russoviller.cryogenic.ui.screens.content.tasks.rememberLite
import com.russoviller.cryogenic.ui.screens.content.tasks.rememberSeconds
import com.russoviller.cryogenic.ui.screens.game.BootFont
import com.russoviller.cryogenic.ui.screens.game.BootText
import kotlinx.coroutines.delay
import kotlin.math.sin

sealed interface ForceCloseOperation {
    data object None : ForceCloseOperation
    /** 显示强制关闭对话框 */
    data object Show : ForceCloseOperation
}

/** [warning] = o que a pessoa pode perder ao fechar assim. */
@Composable
fun ForceCloseOperation(
    operation: ForceCloseOperation,
    onChange: (ForceCloseOperation) -> Unit,
    onForceClose: () -> Unit,
    text: String,
    warning: String? = null
) {
    if (operation != ForceCloseOperation.Show) return
    TaskWindow(onBack = { onChange(ForceCloseOperation.None) }) {
        ForceCloseScreen(text, warning, onCancel = { onChange(ForceCloseOperation.None) }, onForceClose = onForceClose)
    }
}

private val HotRed = Color(0xFFFF4D6D)
private val PanelShape = RoundedCornerShape(30.dp)

/** O núcleo do jogo com o botão de desligar aceso; ao confirmar, as luzes em volta dele se apagam uma a uma. */
@Composable
internal fun BoxScope.ForceCloseScreen(text: String, warning: String?, onCancel: () -> Unit, onForceClose: () -> Unit) {
    val deep = CryoGlassColors.Deep; val ice = CryoGlassColors.Ice; val frost = CryoGlassColors.Frost
    val enter = remember { Animatable(0f) }; LaunchedEffect(Unit) { enter.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(closing) { if (closing) { delay(420L); onForceClose() } }
    //o jogo continua aparecendo atrás, bem escurecido
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = enter.value }.background(lerp(deep, Color.Black, 0.6f).copy(alpha = 0.72f)).clickable(interactionSource = null, indication = null, enabled = !closing, onClick = onCancel))
    Row(
        modifier = Modifier
            .align(Alignment.Center)
            .padding(16.dp)
            .width(640.dp)
            .graphicsLayer { val k = enter.value; alpha = k; scaleX = 0.94f + 0.06f * k; scaleY = scaleX }
            .clip(PanelShape)
            .drawWithCache {
                val fill = Brush.linearGradient(listOf(lerp(deep, HotRed, 0.13f).copy(alpha = 0.97f), lerp(deep, Color.Black, 0.35f).copy(alpha = 0.97f)), Offset.Zero, Offset(size.width, size.height))
                val heat = safeRadialGradient(listOf(HotRed.copy(alpha = 0.30f), HotRed.copy(alpha = 0.07f), Color.Transparent), Offset(size.width * 0.15f, size.height * 0.5f), size.height * 0.95f)
                val cold = safeRadialGradient(listOf(ice.copy(alpha = 0.16f), Color.Transparent), Offset(size.width, 0f), size.height * 0.9f)
                onDrawBehind { drawRect(fill); drawRect(heat); drawRect(cold) }
            }
            .border(1.4.dp, Brush.linearGradient(listOf(CancelRed.copy(alpha = 0.85f), CancelRed.copy(alpha = 0.22f), ice.copy(alpha = 0.55f))), PanelShape)
            //toque no painel não fecha
            .clickable(interactionSource = null, indication = null) {}
            .padding(start = 22.dp, end = 26.dp, top = 24.dp, bottom = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        PowerCore(closing)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BootText(stringResource(R.string.game_button_force_close), 27.sp, Color.White, fit = 16.sp, brush = Brush.verticalGradient(listOf(Color.White, lerp(Color.White, CancelRed, 0.55f))))
            Text(text, style = TextStyle(fontFamily = BootFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.5.sp, color = lerp(Color.White, frost, 0.6f)), maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (warning != null) Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(HotRed.copy(alpha = 0.13f)).border(1.dp, CancelRed.copy(alpha = 0.32f), RoundedCornerShape(16.dp)).padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Icon(painterResource(R.drawable.ic_warning_filled), null, Modifier.size(21.dp), tint = CancelRed)
                Text(warning, style = TextStyle(fontFamily = BootFont, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 15.sp, color = Color(0xFFFFD9E0)), maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.fillMaxWidth().padding(top = 3.dp).height(46.dp), contentAlignment = Alignment.Center) {
                if (closing) IceTube(-1f, rememberSeconds(), Modifier.fillMaxWidth())
                else Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    Choice(stringResource(R.string.generic_cancel), R.drawable.ic_close, hot = false, onClick = onCancel)
                    Choice(stringResource(R.string.game_button_force_close), R.drawable.ic_cryo_power, hot = true) { closing = true }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Choice(text: String, icon: Int, hot: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }; val ice = CryoGlassColors.Ice; val dark = Color(0xFF2B0410)
    val ink = if (hot) dark else Color.White
    Row(
        Modifier.weight(if (hot) 1.35f else 1f).height(46.dp).cryoLiquidPress(interaction).clip(CircleShape)
            .background(if (hot) Brush.horizontalGradient(listOf(HotRed, Color(0xFFFF8FA3))) else Brush.horizontalGradient(listOf(ice.copy(alpha = 0.20f), ice.copy(alpha = 0.10f))))
            .border(1.2.dp, if (hot) Color.White.copy(alpha = 0.55f) else ice.copy(alpha = 0.60f), CircleShape)
            .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        Icon(painterResource(icon), null, Modifier.size(19.dp), tint = ink)
        BootText(text, 15.sp, ink, Modifier.weight(1f, fill = false), fit = 9.sp)
    }
}

/** Botão de desligar no meio de 24 luzes: elas respiram enquanto a pessoa decide e se apagam quando ela confirma. */
@Composable
private fun PowerCore(closing: Boolean) {
    val lite = rememberLite(); val seconds = rememberSeconds(lite); val ice = CryoGlassColors.Ice; val deep = CryoGlassColors.Deep
    val off by animateFloatAsState(if (closing) 1f else 0f, tween(400), label = "off")
    Spacer(Modifier.size(148.dp).drawWithCache {
        val c = Offset(size.width / 2f, size.height / 2f); val r = size.minDimension / 2f
        val halo = safeRadialGradient(listOf(HotRed.copy(alpha = 0.55f), HotRed.copy(alpha = 0.14f), Color.Transparent), c, r)
        val core = safeRadialGradient(listOf(lerp(deep, HotRed, 0.38f), lerp(deep, Color.Black, 0.45f)), Offset(c.x, c.y - r * 0.18f), r * 0.72f)
        val shell = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.75f), CancelRed.copy(alpha = 0.45f), CancelRed.copy(alpha = 0.10f)))
        val sign = Brush.verticalGradient(listOf(Color.White, CancelRed), c.y - r * 0.34f, c.y + r * 0.34f)
        onDrawBehind {
            val t = seconds.floatValue; val beat = 0.5f + 0.5f * sin(t * 2.6f); val live = 1f - off
            drawCircle(halo, r, c, alpha = (0.50f + 0.40f * beat) * live)
            //as luzes: a onda dá a volta; fechando, somem em ordem
            for (i in 0 until 24) {
                val gone = ((off * 1.25f - i / 24f) * 6f).coerceIn(0f, 1f); val wave = 0.5f + 0.5f * sin(t * 2.2f - i * 0.2618f * 2f)
                rotate(i * 15f, c) { drawLine(lerp(CancelRed, ice, wave * 0.55f).copy(alpha = (0.35f + 0.65f * wave) * (1f - gone)), Offset(c.x, c.y - r * 0.93f), Offset(c.x, c.y - r * (0.93f - 0.10f - 0.05f * wave)), 3.2.dp.toPx(), StrokeCap.Round) }
            }
            rotate(-t * 16f, c) { for (i in 0 until 3) drawArc(CancelRed.copy(alpha = 0.55f * live), i * 120f, 62f, false, Offset(c.x - r * 0.72f, c.y - r * 0.72f), Size(r * 1.44f, r * 1.44f), style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)) }
            drawCircle(core, r * 0.62f, c); drawCircle(shell, r * 0.62f, c, style = Stroke(1.6.dp.toPx()))
            //o símbolo de desligar: o vão de cima se fecha ao confirmar
            val s = r * 0.27f; val pen = Stroke(r * 0.085f, cap = StrokeCap.Round); val gap = 74f * live; val a = 0.55f + 0.45f * live
            drawArc(sign, -90f + gap / 2f, 360f - gap, false, Offset(c.x - s, c.y - s * 0.90f), Size(s * 2, s * 2), alpha = a, style = pen)
            drawLine(Color.White.copy(alpha = a), Offset(c.x, c.y - s * 1.22f), Offset(c.x, c.y - s * (1.22f - 1.05f * live)), pen.width, StrokeCap.Round)
        }
    })
}
