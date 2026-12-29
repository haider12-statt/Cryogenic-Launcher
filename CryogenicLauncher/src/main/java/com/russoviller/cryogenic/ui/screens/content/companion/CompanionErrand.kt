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

import com.russoviller.cryogenic.assistant.HerMenu
import com.russoviller.cryogenic.assistant.Tone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * "Deixa que eu pego pra você": a cena em que a Hyoka sai andando da tela, volta trazendo um botão, põe ele do lado,
 * vira, inclina o corpo e clica. O clique tem três jeitos: com a perninha pra trás, na ponta dos pés e mirando com o braço
 * apoiado. O botão vira luz, ela volta dois passinhos e puxa dele o menu das versões, que se abre do lado dela.
 *
 * Abrindo o jogo, o menu sai do ar, entre as duas mãos dela. Nos dois casos ela passa a lista com o dedo até achar a versão e
 * toca nela; abrindo o jogo, a mão já sai do toque para o tchauzinho (ou para um beijinho).
 *
 * E o botão que quem toca é a pessoa (o Discord): ela junta o frio entre as duas mãos (nasce um floco de gelo com uma luz no
 * meio), puxa a luz pra cima e ela se abre no botão, que gira e pousa em cima da palma. Depois ela fecha a mão e ele vira neve.
 *
 * Só decide onde ela está, pra onde olha, qual animação toca e onde fica o botão. Quem manda avançar é o assistente
 * (no ritmo da voz); quem desenha é o [CompanionRenderer]. Não depende do Android.
 */
internal class CompanionErrand {
    enum class Stage { OFF, ANSWER, EXIT, AWAY, ENTER, PLACE, READY, PRESS, HOVER, OPEN, SEARCH, LOOK, PICK, LOWER, REST, BACK, OFFER, HOLD, BYE, CLOSE }

    var stage = Stage.OFF; private set
    val active: Boolean get() = stage != Stage.OFF

    /** deslocamento dela no chão (metros) e giro do corpo (graus) */
    var x = 0f; private set
    var z = 0f; private set
    var yaw = 0f; private set
    /** animação de agora: nome, mistura e se repete; andando, o passo segue a distância percorrida (o pé não escorrega) */
    var clip = "idle"; private set
    var fade = 0.45f; private set
    var loop = true; private set
    val walking: Boolean get() = clip == "walk" || clip == "carry"
    private var stepTime = 0f
    private var clipAt = 0f
    /** em que segundo da animação ela está: andando, conta pela distância; nas outras, pelo relógio da cena */
    val clipTime: Float get() = if (walking) stepTime else if (clip == "vm_find" || clip == "vm_back") (t - clipAt) * SWING / HerMenu.SWIPE else t - clipAt

    /**
     * O caminho que o corpo faz durante uma animação (metros e graus, 60 por segundo). Cada pé da animação já foi colocado contando com
     * ele: pisa num lugar do chão e só sai dali no próximo passo.
     */
    class Path(private val v: FloatArray) {
        private val n = v.size / 3
        fun at(time: Float, out: FloatArray) {
            val f = (time * 60f).coerceIn(0f, n - 1f); val i = min(f.toInt(), max(0, n - 2)); val u = if (n > 1) f - i else 0f
            for (c in 0..2) { val a = v[i * 3 + c]; out[c] = if (n > 1) a + (v[i * 3 + 3 + c] - a) * u else a }
        }
        companion object {
            /** "nome quantidade" e, nas linhas seguintes, x z giro */
            fun read(text: String): Map<String, Path> {
                val out = HashMap<String, Path>(); val w = text.split(' ', '\n').filter { it.isNotEmpty() }; var i = 0
                while (i + 1 < w.size) { val name = w[i]; val k = w[i + 1].toInt() * 3; out[name] = Path(FloatArray(k) { w[i + 2 + it].toFloat() }); i += 2 + k }
                return out
            }
        }
    }
    var paths: Map<String, Path> = emptyMap()
    private val here = FloatArray(3)
    /** de onde o caminho começa, e a diferença entre onde ela estava e onde ele começa (some no primeiro meio segundo) */
    private var baseX = 0f
    private val gap = FloatArray(3)

    /** avisos para o assistente (na thread da tela) */
    var onAway: (() -> Unit)? = null
    var onReady: (() -> Unit)? = null
    var onTap: (() -> Unit)? = null
    var onRest: (() -> Unit)? = null
    var onEnd: (() -> Unit)? = null
    /** o botão surgiu na palma */
    var onOffer: (() -> Unit)? = null
    /** no menu: "menu" (ele aparece), "swipe" (cada passada), "found" (achou), "aim" (vai tocar), "pick" (encostou), "bye" (despedida) */
    var onMenu: ((String) -> Unit)? = null

    private var t = 0f
    private var at = 0f
    private var yawVel = 0f
    private var yawTo = 0f
    private var withButton = false
    /** a resposta ao pedido, antes de sair: o gesto e quanto dele aparece */
    private class Reply(val clip: String, val time: Float)
    private var reply = Reply("talk", 1.75f)
    private var replies = 0
    private var tapped = false
    private var out = 1.6f
    /** jeito de clicar desta vez: 0 = perninha pra trás, 1 = na ponta dos pés, 2 = mirando */
    private var style = -1
    private val suffix: String get() = SUFFIX[style.coerceIn(0, 2)]
    /** mirando com um olho fechado, ou piscando depois do beijinho */
    val aiming: Boolean get() = (stage == Stage.BYE && kiss && t - at in 1.14f..2.03f) || (style == 2 && stage == Stage.PRESS && t - at in 0.45f..1.32f)
    /** carinha feliz: o pulinho de alegria, achou a versão, tocou nela, o tchauzinho */
    val glad: Boolean get() = when (stage) {
        Stage.ANSWER -> (clip == "jump" && t - at > 0.25f) || (clip == "heart" && t - at in 1.00f..2.70f)
        Stage.LOOK -> t - at < 1.10f && picks == 0
        Stage.PICK -> t - at > VPICK + 0.10f
        Stage.BYE -> clip != "vm_kiss" && t - at > (if (kiss) 2.70f else 0.55f)
        Stage.OFFER -> t - at in 3.35f..4.15f
        else -> false
    }

    /** olhos fechados: mandando o beijinho, ou concentrada juntando o frio entre as mãos */
    val eyesClosed: Boolean get() = (stage == Stage.BYE && kiss && t - at in 0.44f..1.07f) || (stage == Stage.OFFER && t - at in 1.12f..2.02f)
    /** boquinha de surpresa quando o botão se abre (0..1) */
    val gasp: Float get() = if (stage == Stage.OFFER) { val u = (t - at - BLOOM - 0.04f) / 0.62f; if (u in 0f..1f) sin(u * PI.toFloat()).let { it * it } else 0f } else 0f
    /** ela está com o botão na palma (ou fazendo ele surgir): a câmera chega mais perto */
    val close: Boolean get() = stage == Stage.OFFER || stage == Stage.HOLD
    private var kiss = false
    private var raised = 0f
    private var born = false
    private var charged = false
    private var bloomed = false
    private var shut = false
    /** as passadas na lista (1 = desce, -1 = volta), em qual está, se a desta volta já saiu, e quantas vezes ela já tocou no menu */
    private var ways = IntArray(0)
    private var pass = 0
    private var flicked = false
    private var picks = 0
    private var parting = false
    /** o que ela faz depois de baixar a mão: volta pro meio ou fica no lugar */
    private var stay = false

    private fun go(s: Stage) { stage = s; at = t; tapped = false }
    private fun play(name: String, f: Float, l: Boolean, from: Float = 0f, late: Float = 0f) {
        clip = name; fade = f; loop = l; clipAt = t - late; baseX = from
        val p = paths[name] ?: return
        p.at(0f, here)
        if (f <= SEAM) gap.fill(0f) else { gap[0] = x - from - here[0]; gap[1] = z - here[1]; gap[2] = turn(yaw - here[2]) }
    }
    private fun turn(a: Float): Float { var d = a % 360f; if (d > 180f) d -= 360f; if (d < -180f) d += 360f; return d }
    /** a animação de agora leva o corpo pelo caminho dela */
    private fun follow(): Boolean {
        val p = paths[clip] ?: return false
        val u = clipTime; p.at(u, here); val k = (u / 0.5f).coerceIn(0f, 1f); val g = 1f - k * k * k * (k * (6f * k - 15f) + 10f)
        x = baseX + here[0] + gap[0] * g; z = here[1] + gap[1] * g; yaw = here[2] + gap[2] * g; yawTo = yaw; yawVel = 0f
        return true
    }

    // ---------------- ordens ----------------
    fun start(yawNow: Float, tone: Tone = Tone.PLAIN) {
        yaw = yawNow; yawVel = 0f; yawTo = 0f; x = 0f; z = 0f; stepTime = 0f
        withButton = false; button.reset()
        //nunca o mesmo jeito duas vezes seguidas
        style = if (style < 0) (Math.random() * 3).toInt().coerceIn(0, 2) else (style + 1 + (Math.random() * 2).toInt().coerceIn(0, 1)) % 3
        //o gesto combina com o jeito do pedido; o dedinho de "ai ai ai" ficou só para a preguiça
        reply = when (tone) {
            Tone.LAZY -> Reply("talk_d", 1.75f)
            Tone.SWEET, Tone.NEW -> Reply("heart", 3.50f)
            Tone.PUMPED -> Reply("jump", 2.45f)
            Tone.HURRY -> Reply("talk_b", 1.55f)
            Tone.ASK -> Reply("talk", 1.75f)
            Tone.PLAIN -> Reply(PLAIN_REPLIES[replies++ % PLAIN_REPLIES.size], 1.75f)
        }
        go(Stage.ANSWER); play(reply.clip, 0.45f, false)
    }
    /** Volta pra tela; [button] = trazendo o botão. Só vale depois de sair. */
    fun comeBack(button: Boolean) {
        if (stage != Stage.AWAY) return
        withButton = button
        //o lugar dela: um pouco à esquerda com o botão, no meio sem ele. O laço de andar começa no ponto do passo que faz o último
        //cair bem no começo da parada
        stop = if (button) "carry_stop" else "walk_stop"; goal = if (button) -STAND_X else 0f
        val p = paths[stop]; if (p != null) p.at(0f, here) else { here[0] = -0.45f; here[1] = -0.13f; here[2] = ENTER_YAW }
        val h = here[2] / DEG; left = max(0f, (goal + here[0] + out) / sin(h))
        x = goal + here[0] - sin(h) * left; z = here[1] - cos(h) * left
        yaw = here[2]; yawTo = yaw; yawVel = 0f; stepTime = (LAP - left % LAP) / SPEED
        go(Stage.ENTER); play(if (button) "carry" else "walk", 0f, true)
        if (button) this.button.hold()
    }
    private var stop = "carry_stop"
    private var goal = 0f
    private var left = 0f
    fun press() { if (stage == Stage.READY) { go(Stage.PRESS); play("press$suffix", 0.30f, false) } }
    /** O botão apertado vira luz e, dela, o menu. */
    fun turnMenu(ways: IntArray): Boolean {
        if (stage != Stage.PRESS && stage != Stage.HOVER) return false
        search(ways); button.vanish(); button.sparkle = true; go(Stage.OPEN); play("vm_turn$suffix", 0.30f, false); return true
    }
    /** Junta uma luz entre as mãos e puxa dela o menu. */
    fun openMenu(yawNow: Float, ways: IntArray) {
        yaw = yawNow; yawVel = 0f; yawTo = 0f; x = 0f; z = 0f; stepTime = 0f; withButton = false; button.reset()
        search(ways); go(Stage.OPEN); play("vm_open", 0.40f, false)
    }
    private fun search(list: IntArray) { ways = list; pass = 0; flicked = false; picks = 0; parting = false; kiss = false; homing = false; opened = false; charged = false; shut = false }
    private var opened = false
    /** a mão esquerda está no menu: o dedo dela deixa um rastro de luz */
    val browsing: Boolean get() = stage in Stage.OPEN..Stage.PICK
    /** quando, no estágio de agora; o menu já apareceu; a passada de agora, para que lado ela vai e para que lado vai a próxima (0 = não tem); já agarrou a lista */
    val stageTime: Float get() = t - at
    val menuOpen: Boolean get() = opened
    val menuPass: Int get() = pass
    val menuWay: Int get() = ways.getOrElse(pass) { 0 }
    val menuNext: Int get() = ways.getOrElse(pass + 1) { 0 }
    val grabbed: Boolean get() = stage == Stage.SEARCH && flicked
    /** já apertou o botão que trouxe: a luz corre pela borda dele até ele virar o menu */
    val working: Boolean get() = (stage == Stage.PRESS && tapped) || stage == Stage.HOVER || (stage == Stage.OPEN && withButton)
    /** Toca no que achou; [bye] = já emenda na despedida, [withKiss] = com um beijinho antes. */
    fun pick(bye: Boolean, withKiss: Boolean) {
        if (stage != Stage.LOOK && stage != Stage.SEARCH && stage != Stage.PICK) return
        parting = bye; kiss = bye && withKiss
        go(Stage.PICK); play("vm_tap", 0.20f, false); onMenu?.invoke("aim")
    }
    /** Baixa a mão e fica onde está. */
    fun settle() { if (stage in Stage.OPEN..Stage.PICK) lower(true) }
    private fun lower(here: Boolean) { stay = here; button.vanish(); go(Stage.LOWER); play("vm_off", 0.25f, false) }
    /** Junta o frio entre as mãos e puxa dele um botão, que fica na palma da mão esquerda. */
    fun offer(yawNow: Float) {
        yaw = yawNow; yawVel = 0f; yawTo = OFFER_YAW; x = 0f; z = 0f; stepTime = 0f
        withButton = true; kiss = false; born = false; charged = false; bloomed = false; shut = false; button.reset()
        go(Stage.OFFER); play("offer", 0.70f, false)
    }
    /** os jeitos de voltar pro meio: passinhos, cruzando os pés, saltitando, girando ou patinando; nunca o mesmo duas vezes seguidas */
    private var way = -1
    /** Terminou (ou desistiu): volta pro lugar dela. */
    fun finish() {
        if (stage == Stage.OFF || stage == Stage.BACK) return
        if (stage == Stage.CLOSE) return
        if (stage == Stage.LOWER) { stay = false; return }
        //no menu: fecha ele e baixa a mão; no tchauzinho, o braço desce do aceno
        if (stage in Stage.OPEN..Stage.PICK) { lower(false); return }
        if (stage == Stage.BYE) { stay = false; go(Stage.LOWER); play(if (clip == "vm_kiss") "vm_off" else "vm_bye_off", 0.30f, false); return }
        //já está no lugar dela: fecha a mão em volta do botão, que vira neve
        if (stage in Stage.OFFER..Stage.HOLD) {
            shut = false
            if (stage == Stage.OFFER && !bloomed) { button.vanish(); shut = true }
            go(Stage.CLOSE); play("offer_off", 0.65f, false); return
        }
        button.vanish()
        //fora da tela: volta de mãos vazias, e ela já para no lugar
        if (stage == Stage.AWAY) { comeBack(false); homing = true; return }
        if (stage == Stage.EXIT) { homing = true; return }
        if (stage == Stage.ENTER) { homing = true; return }
        go(Stage.BACK)
        if (abs(x) < 0.05f) play("idle", 0.5f, true)
        else { way = if (way < 0) (Math.random() * WAYS.size).toInt().coerceIn(0, WAYS.size - 1) else (way + 1 + (Math.random() * (WAYS.size - 1)).toInt().coerceIn(0, WAYS.size - 2)) % WAYS.size; play(WAYS[way], 0.28f, false) }
    }
    /** terminou enquanto ela ainda estava andando: quando chegar, a cena acaba */
    private var homing = false
    fun cancel() { stage = Stage.OFF; x = 0f; z = 0f; homing = false; button.reset() }

    // ---------------- quadro ----------------
    /** [halfWidth] = metade da largura visível da sala (metros) na distância dela. */
    fun step(dt: Float, halfWidth: Float, dur: (String) -> Float) {
        if (stage == Stage.OFF) return
        t += dt
        out = max(1.15f, halfWidth) + 0.55f
        val u = t - at
        when (stage) {
            Stage.ANSWER -> { yawTo = 0f; if (u > reply.time) { homing = false; go(Stage.EXIT); play("walk_out", 0.25f, false) } }
            Stage.EXIT -> {
                //vira e dá os primeiros passos; a animação termina bem no começo do laço de andar, com a mesma velocidade
                val d = dur("walk_out")
                if (clip == "walk_out" && clipTime >= d) { val late = clipTime - d; follow(); stepTime = 0f; clip = "walk"; fade = SEAM; loop = true; walk(late) }
                else if (clip == "walk") walk(dt)
                if (x < -out) { go(Stage.AWAY); play("idle", 0f, true); if (homing) comeBack(false) else onAway?.invoke() }
            }
            Stage.AWAY -> {}
            Stage.ENTER -> {
                if (walking) {
                    val m = min(dt * SPEED, left); walk(m / SPEED); left -= m
                    if (left <= 1e-5f) play(stop, SEAM, false, goal, dt - m / SPEED)
                } else if (clipTime > dur(stop) - (if (withButton) 0.38f else 0.10f)) {
                    if (withButton && !homing) { go(Stage.PLACE); play("place", 0.30f, false) }
                    else { go(Stage.REST); play("idle", 0.5f, true); onRest?.invoke(); if (homing) finish() }
                }
            }
            Stage.PLACE -> {
                yawTo = PLACE_YAW
                if (u > RELEASE && button.held) button.release()
                if (u > dur("place") - 0.50f) { go(Stage.READY); play("idle", 0.5f, true); onReady?.invoke() }
            }
            Stage.READY -> { yawTo = PLACE_YAW; button.faceYaw = BUTTON_REST }
            Stage.PRESS -> {
                button.faceYaw = BUTTON_PRESS
                //o clique vale quando o dedo encosta de verdade; o tempo é só garantia
                if (!tapped && u > TAP1 - 0.25f) { button.armed = true; if (button.touched || u > TAP1 + 0.16f) tap() }
                if (u > dur(clip) - 0.04f) { if (!tapped) tap(); go(Stage.HOVER); tapped = true; play("hover$suffix", 0.35f, true) }
            }
            Stage.HOVER -> { button.faceYaw = BUTTON_HOVER }
            Stage.OPEN -> {
                yawTo = 0f
                if (clip == "vm_open") {
                    //uma luz se junta entre as mãos e estoura na hora em que o menu sai dela
                    if (!charged && u > 0.14f) { charged = true; button.charge(cup = false) }
                    if (charged && !shut && u > MENU_AT - 0.04f) { shut = true; button.scatter() }
                }
                if (!opened && u > (if (clip == "vm_open") MENU_AT else TURN_AT)) { opened = true; onMenu?.invoke("menu") }
                if (u > dur(clip) - 0.06f) { if (!opened) { opened = true; onMenu?.invoke("menu") }; next(0f) }
            }
            Stage.SEARCH -> {
                yawTo = 0f
                if (!flicked && u > HerMenu.GRAB) { flicked = true; onMenu?.invoke("swipe") }
                if (u >= HerMenu.SWIPE) { pass++; next(u - HerMenu.SWIPE) }
            }
            Stage.LOOK -> yawTo = 0f
            Stage.PICK -> {
                yawTo = 0f
                if (!tapped && u > VPICK) { tapped = true; picks++; onMenu?.invoke("pick") }
                //a despedida pega a mão ainda voltando do toque: esperar o fim dele fazia ela parar e dar um pulo pro aceno
                if (parting && u > VLEAVE) { go(Stage.BYE); play(if (kiss) "vm_kiss" else "vm_bye_in", if (kiss) 0.20f else 0.18f, false); onMenu?.invoke("bye") }
                else if (u > dur(clip) - 0.05f) { go(Stage.LOOK); play("vm_look", 0.22f, true) }
            }
            Stage.LOWER -> {
                yawTo = 0f
                if (u > dur(clip) - 0.12f) {
                    if (stay) { go(Stage.REST); play("idle", 0.45f, true); onRest?.invoke() }
                    else if (abs(x) < 0.05f) { go(Stage.BACK); play("idle", 0.45f, true) }
                    else { go(Stage.REST); play("idle", 0.30f, true); finish() }
                }
            }
            Stage.REST -> yawTo = 0f
            Stage.BACK -> {
                //chegou: fica de frente, no lugar dela
                if (clip != "idle" && clipTime > dur(clip) - 0.10f) { play("idle", 0.45f, true); x = 0f; z = 0f; yaw = turn(yaw); yawVel = 0f; at = t }
                else if (clip == "idle") { yawTo = 0f; if (abs(yaw) < 1f && !button.visible) { x = 0f; z = 0f; stage = Stage.OFF; onEnd?.invoke() } }
            }
            Stage.OFFER -> {
                yawTo = OFFER_YAW; button.faceYaw = -OFFER_YAW
                if (!charged && u > CHARGE) { charged = true; button.charge() }
                if (!bloomed && u > BLOOM) { bloomed = true; button.bloom() }
                if (!born && u > BORN) { born = true; onOffer?.invoke() }
                if (u > dur("offer") - 0.30f) { go(Stage.HOLD); play("offer_hold", 0.55f, true) }
            }
            Stage.HOLD -> { yawTo = OFFER_YAW; button.faceYaw = -OFFER_YAW }
            Stage.BYE -> {
                yawTo = 0f
                if (clip == "vm_kiss" && u > KISS_LEAVE) { play("vm_kiss_in", 0.18f, false); raised = u }
                //o fim da subida é igual ao começo do laço, com a mesma velocidade: troca sem emenda
                else if ((clip == "vm_bye_in" && u > dur("vm_bye_in")) || (clip == "vm_kiss_in" && u - raised > dur("vm_kiss_in"))) play("vm_bye", 0.10f, true)
            }
            Stage.CLOSE -> {
                yawTo = if (u < 0.95f) OFFER_YAW else 0f; button.faceYaw = -OFFER_YAW
                if (!shut && u > SHUT) { shut = true; button.vanish() }
                if (u > dur("offer_off") - 0.40f) { go(Stage.BACK); play("idle", 0.60f, true) }
            }
            Stage.OFF -> {}
        }
        button.bodyYaw = yaw
        // giro com mola, sem passar do ponto
        if (stage != Stage.OFF && !follow() && !walking) yaw = spring(yaw, yawTo, if (stage == Stage.OFFER || stage == Stage.HOLD || stage == Stage.BYE || stage == Stage.CLOSE) 5.6f else 6.8f, dt, yawVel) { yawVel = it }
    }
    /** andando reto, na velocidade da animação */
    private fun walk(time: Float) { val a = yaw / DEG; val go = SPEED * time; x += sin(a) * go; z += cos(a) * go; stepTime += time }

    /** a próxima passada na lista, ou já achou */
    private fun next(late: Float) {
        if (pass < ways.size) { val name = if (ways[pass] > 0) "vm_find" else "vm_back"; val same = stage == Stage.SEARCH && clip == name; go(Stage.SEARCH); at = t - late; flicked = false; if (!same) play(name, 0.18f, true, late = late) }
        else { go(Stage.LOOK); play("vm_look", 0.22f, true); onMenu?.invoke("found") }
    }

    private fun tap() {
        tapped = true
        if (!button.touched) button.poke(TOUCH_X, 0f)
        button.armed = false; button.touched = false
        onTap?.invoke()
    }

    // ---------------- o botão ----------------
    val button = Prop()

    /**
     * O botão que ela traz. Nas mãos dela, ele fica exatamente onde a pegada manda (apoiado nas duas palmas); solto, flutua
     * preso por molas. O dedo empurra de verdade: a face nunca passa pela ponta do dedo, afunda junto com ela, balança se o
     * toque for fora do meio e volta quicando. No toque nasce uma onda que troca o texto.
     */
    class Prop {
        var visible = false; private set
        var held = false; private set
        /** para onde a frente dele aponta quando está solto (graus) */
        var faceYaw = BUTTON_REST
        /** o próximo toque conta como clique */
        var armed = false
        var touched = false
        /** o toque: onde foi (metros, a partir do meio) e há quanto tempo (a onda corre a partir daí); -1 = nenhuma onda */
        var touchX = 0f; private set
        var touchY = 0f; private set
        var wave = -1f; private set
        /** clarão do clique (0..1), quanto está afundado (metros) e quanto já sumiu (0..1) */
        var glow = 0f; private set
        val depth: Float get() = -press
        var gone = 0f; private set
        /** há quanto tempo ele se abriu na palma (-1 = não foi assim): um anel de luz abre em volta */
        var born = -1f; private set
        /** tamanho (1 = o botão grande que ela traz) e se é o botão Jogar, o da palma */
        private var size = 1f
        var palm = false; private set
        /** surgindo da luz: 1 = luz pura; quanto a bolinha cresceu e quanto já se esticou em botão */
        var heat = 0f; private set
        var seed = 1f; private set
        var open = 1f; private set
        /** o floco de gelo atrás dele: quanto cresceu, giro (radianos), brilho e tamanho */
        var flake = 0f; private set
        var flakeTurn = 0f; private set
        var flakeGlow = 0f; private set
        var flakeSize = 1f; private set
        /** 0 = nada, 1 = juntando o frio, 2 = botão, 3 = virando neve; e onde ele e a palma estão (para as partículas) */
        val phase: Int get() = when { !visible || !palm -> 0; leave >= 0f -> 3; blown -> 2; else -> 1 }
        val center: FloatArray get() = pos
        /** pra que lado a frente dele aponta agora (graus) */
        val facing: Float get() = yaw + turn
        /** pra que lado ela está virada (graus): de lado pra ela, o botão sobe um pouco e não encosta na manga */
        var bodyYaw = 0f
        val hand = FloatArray(3)
        /** há quanto tempo está na fase de agora */
        val since: Float get() = if (leave >= 0f) leave else if (blown) sinceBloom else age
        private var blown = false
        private var sinceBloom = 0f
        private var seedVel = 0f; private var openVel = 0f
        private var lift = 0f; private var liftVel = 0f
        private var turn = 0f; private var turnVel = 0f

        private val pos = FloatArray(3); private val vel = FloatArray(3); private val last = FloatArray(3)
        private var yaw = 0f; private var yawVel = 0f
        private var pitch = 0f; private var pitchVel = 0f
        private var roll = 0f; private var rollVel = 0f
        private var press = 0f; private var pressVel = 0f
        private var wobY = 0f; private var wobYVel = 0f; private var wobP = 0f; private var wobPVel = 0f
        private var leave = -1f
        private var age = 0f
        private var fresh = true

        fun reset() {
            visible = false; held = false; leave = -1f; press = 0f; pressVel = 0f; glow = 0f; wave = -1f; gone = 0f; armed = false; touched = false
            wobY = 0f; wobYVel = 0f; wobP = 0f; wobPVel = 0f; faceYaw = BUTTON_REST; vel.fill(0f); yawVel = 0f; pitchVel = 0f; rollVel = 0f
            palm = false; size = 1f; born = -1f; age = 0f
            heat = 0f; seed = 1f; seedVel = 0f; open = 1f; openVel = 0f; flake = 0f; flakeTurn = 0f; flakeGlow = 0f; flakeSize = 1f
            blown = false; sinceBloom = 0f; lift = 0f; liftVel = 0f; turn = 0f; turnVel = 0f
        }
        fun hold() { reset(); visible = true; held = true; fresh = true }
        fun release() { held = false; age = 0f }
        /** O frio começa a se juntar em cima da palma: um floco de gelo se desenha no ar e uma luz cresce no meio dele. */
        fun charge(cup: Boolean = true) { val f = faceYaw; reset(); faceYaw = f; visible = true; palm = true; this.cup = cup; fresh = true; size = PLAY_SIZE; seed = 0f; open = 0f; heat = 1f; lift = CHARGE_LIFT }
        /** a luz descansa na palma (e ilumina ela) ou está solta entre as duas mãos */
        var cup = true; private set
        /** pede um estouro de flocos no lugar em que ele está (as partículas apagam o pedido) */
        var sparkle = false
        /** A luz estoura de uma vez, sem virar botão. */
        fun scatter() { if (visible && palm && leave < 0f) { leave = MELT; sparkle = true } }
        /** A luz é puxada pra cima, se estica no formato do botão, dá uma volta e desce até a palma. */
        fun bloom() { if (!palm || leave >= 0f) return; blown = true; sinceBloom = 0f; born = 0f; glow = 1f; liftVel = 0.92f; turn = -360f; turnVel = 120f; seedVel = 5f; flakeGlow = 1.5f }
        fun vanish() { if (visible && leave < 0f) { leave = 0f; glow = max(glow, if (palm) 0.6f else 0f) } }

        /** O toque: clarão, onda a partir do ponto e um empurrãozinho. */
        fun poke(x: Float, y: Float) {
            if (palm) { flakeGlow = 1.35f; flakeSize = 1f }
            touched = true; touchX = x; touchY = y; glow = 1f; wave = 0f; pressVel -= 0.35f
        }

        /**
         * [left]/[right] = matrizes (mundo, coluna) dos ossos das mãos; [tip] = ponta do indicador direito (null = longe).
         * Escreve em [out] a matriz do botão.
         */
        fun update(dt: Float, left: FloatArray, right: FloatArray, tip: FloatArray?, out: FloatArray): Boolean {
            if (!visible) return false
            age += dt
            if (held) grip(dt, left, right) else if (palm) hover(dt, left) else drift(dt)
            if (born >= 0f) { born += dt; if (born > 0.9f) born = -1f }
            touch(dt, tip)
            glow *= exp(-dt * 3.6f)
            if (wave >= 0f) { wave += dt; if (wave > WAVE_TIME) wave = -1f }
            var s = 1f
            if (leave >= 0f && palm) {
                //o contrário de surgir: encolhe até virar luz, a luz se junta e estoura em neve
                leave += dt; val k = (leave / MELT).coerceIn(0f, 1f)
                heat = max(heat, smooth(k / 0.45f)); open = min(open, 1f - smooth(k / 0.62f))
                seed = min(seed, 1f - 0.45f * smooth(k / 0.62f)) * (1f - smooth((k - 0.66f) / 0.34f)); flakeGlow *= exp(-dt * 7f)
                if (k >= 1f) { if (leave > MELT + 0.12f) { reset(); return false }; seed = 0f }
            } else if (leave >= 0f) {
                leave += dt; val k = (leave / 0.45f).coerceIn(0f, 1f); gone = k
                //incha um tiquinho e encolhe até sumir
                s = if (k < 0.28f) 1f + 0.07f * sin(k / 0.28f * PI.toFloat() / 2f) else 1.07f * (1f - ((k - 0.28f) / 0.72f).let { it * it * (3f - 2f * it) })
                if (k >= 1f) { reset(); return false }
            }
            compose(out, s)
            return true
        }

        /** Apoiado nas palmas: a posição e o giro saem das duas mãos (a pegada foi medida na animação). */
        private fun grip(dt: Float, l: FloatArray, r: FloatArray) {
            val a = FloatArray(3); val b = FloatArray(3); val n = FloatArray(3); val m = FloatArray(3)
            place(l, GRIP_L, a, true); place(r, GRIP_R, b, true); place(l, FRONT_L, n, false); place(r, FRONT_R, m, false)
            val u = FloatArray(3) { a[it] - b[it] }; unit(u)
            for (c in 0..2) n[c] += m[c]
            val d = u[0] * n[0] + u[1] * n[1] + u[2] * n[2]; for (c in 0..2) n[c] -= u[c] * d; unit(n)
            for (c in 0..2) {
                val goal = (a[c] + b[c]) * 0.5f
                vel[c] = if (fresh) 0f else vel[c] + (((goal - last[c]) / dt).coerceIn(-1.5f, 1.5f) - vel[c]) * 0.5f
                pos[c] = goal; last[c] = goal
            }
            val y = atan2(n[0], n[2]) * DEG
            yawVel = if (fresh) 0f else (wrap(y - yaw) / dt).coerceIn(-120f, 120f); yaw = y
            pitch = asin((-n[1]).coerceIn(-1f, 1f)) * DEG; roll = asin((u[1] / cos(pitch / DEG).coerceAtLeast(0.2f)).coerceIn(-1f, 1f)) * DEG
            pitchVel = 0f; rollVel = 0f; fresh = false
        }

        /** Em cima da palma: a luz cresce, se abre em botão e fica flutuando quase encostada na mão, seguindo ela como um ímã. */
        private fun hover(dt: Float, l: FloatArray) {
            place(l, PALM, hand, true)
            val h = min(dt, 1f / 60f); val n = max(1, (dt / h + 0.5f).toInt()); val d = dt / n
            if (blown) sinceBloom += dt
            val aside = abs(wrap(yaw + turn - bodyYaw - PALM_FACE)); val rest = PALM_LIFT + ASIDE_LIFT * smooth((aside - 6f) / 30f)
            repeat(n) {
                if (!blown) {
                    //pulsa enquanto junta, cada vez mais forte
                    val g = smooth(age / 1.5f); seed = 0.60f * g * (1f + 0.07f * g * sin(age * 11f)); seedVel = 0f
                } else {
                    seedVel += ((1f - seed) * 130f - seedVel * 12.5f) * d; seed += seedVel * d
                    if (sinceBloom > 0.10f) { openVel += ((1f - open) * 66f - openVel * 8.6f) * d; open += openVel * d }
                    //sobe com a mão que puxa e depois desce devagar até a palma
                    liftVel += ((rest - lift) * (if (sinceBloom > 1.6f) 46f else 19.5f) - liftVel * (if (sinceBloom > 1.6f) 11f else 5.7f)) * d; lift += liftVel * d
                    turnVel += (-turn * 8.4f - turnVel * 4.9f) * d; turn += turnVel * d
                }
            }
            if (blown) heat = 1f - smooth((sinceBloom - 0.08f) / 0.80f)
            //o floco: se desenha, gira cada vez mais rápido, clareia quando o botão sai dele e fica de leve atrás
            flake = smooth(age / 1.35f)
            flakeTurn += dt * (if (!blown) 0.5f + 2.6f * flake * flake else 0.35f + 4.2f * exp(-sinceBloom * 1.7f))
            if (!blown) flakeGlow += (1f - flakeGlow) * (1f - exp(-dt * 6f))
            else { flakeGlow += (FLAKE_REST - flakeGlow) * (1f - exp(-dt * 2.6f)); flakeSize += (1.22f - flakeSize) * (1f - exp(-dt * 2.2f)) }

            val a = (if (fresh) faceYaw else yaw) / DEG; val out = PALM_OUT * smooth(open)
            val goal = floatArrayOf(hand[0] + cos(a) * out, hand[1] + lift + 0.004f * sin(age * 2.1f) * smooth(open), hand[2] - sin(a) * out)
            if (fresh) { fresh = false; for (c in 0..2) { pos[c] = goal[c]; vel[c] = 0f; last[c] = goal[c] }; yaw = faceYaw - 14f }
            for (c in 0..2) {
                val v = ((goal[c] - last[c]) / dt).coerceIn(-1.5f, 1.5f); last[c] = goal[c]
                vel[c] += ((goal[c] - pos[c]) * 210f + (v - vel[c]) * 22f) * dt; pos[c] += vel[c] * dt
            }
            val sway = if (blown) 0f else 13f * sin(age * 1.9f)
            yawVel += (wrap(faceYaw + sway - yaw) * 60f - yawVel * 12.5f) * dt; yaw += yawVel * dt
            pitchVel += ((-3f + 1.4f * sin(age * 1.7f) - pitch) * 40f - pitchVel * 9f) * dt; pitch += pitchVel * dt
            rollVel += ((-vel[0] * 14f + 1.2f * sin(age * 1.3f) - roll) * 60f - rollVel * 9f) * dt; roll += rollVel * dt
        }
        private fun smooth(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }

        /** Solto: flutua até o lugar dele, balançando de leve. */
        private fun drift(dt: Float) {
            val calm = min(1f, age / 1.2f)
            for (c in 0..2) {
                val goal = REST[c] + if (c == 1) sin(age * 1.7f) * 0.006f * calm else 0f
                vel[c] += ((goal - pos[c]) * 40f - vel[c] * 9.6f) * dt; pos[c] += vel[c] * dt
            }
            yawVel += (wrap(faceYaw - yaw) * 44f - yawVel * 10.5f) * dt; yaw += yawVel * dt
            pitchVel += ((1.2f * sin(age * 1.3f) * calm - pitch) * 40f - pitchVel * 9f) * dt; pitch += pitchVel * dt
            rollVel += ((0.9f * sin(age * 1.1f + 1f) * calm - roll) * 40f - rollVel * 8f) * dt; roll += rollVel * dt
        }

        /** O dedo na frente do botão: encostou, empurra. */
        private fun touch(dt: Float, tip: FloatArray?) {
            var push = 0f; var lx = 0f; var ly = 0f
            //enquanto ele surge, a mão que puxa passa perto sem empurrar
            if (!held && leave < 0f && tip != null && (!palm || sinceBloom > 1.8f)) {
                axes(yaw, pitch, roll)
                val dx = tip[0] - pos[0]; val dy = tip[1] - pos[1]; val dz = tip[2] - pos[2]
                //em medidas do botão grande (o da palma é o mesmo, só que menor)
                lx = (dx * U[0] + dy * U[1] + dz * U[2]) / size; ly = (dx * V[0] + dy * V[1] + dz * V[2]) / size
                val lz = (dx * N[0] + dy * N[1] + dz * N[2]) / size
                val r = H / 2f; val ox = (abs(lx) - (W / 2f - r)).coerceAtLeast(0f)
                if (sqrt(ox * ox + ly * ly) < r - 0.004f && lz > -0.045f) push = (D / 2f + SKIN - lz).coerceIn(0f, 0.045f)
            }
            if (push > 0f) {
                if (armed && !touched) poke(lx, ly)
                if (-press < push) { pressVel = ((-push - press) / dt).coerceIn(-0.6f, 0.6f); press = -push }
            }
            pressVel += (-press * 620f - pressVel * 21f) * dt; press += pressVel * dt
            if (push > 0f && -press < push) press = -push
            press = press.coerceIn(-0.045f, 0.014f)
            //fora do meio, o lado apertado vai mais pra trás
            wobYVel += ((lx * push * 1500f - wobY) * 420f - wobYVel * 15f) * dt; wobY += wobYVel * dt
            wobPVel += ((-ly * push * 1500f - wobP) * 420f - wobPVel * 15f) * dt; wobP += wobPVel * dt
        }

        private val U = FloatArray(3); private val V = FloatArray(3); private val N = FloatArray(3)
        private fun axes(yawD: Float, pitchD: Float, rollD: Float) {
            val a = yawD / DEG; val p = pitchD / DEG; val r = rollD / DEG
            val ca = cos(a); val sa = sin(a); val cp = cos(p); val sp = sin(p); val cr = cos(r); val sr = sin(r)
            //Ry * Rx * Rz
            U[0] = ca * cr + sa * sp * sr; U[1] = cp * sr; U[2] = -sa * cr + ca * sp * sr
            V[0] = -ca * sr + sa * sp * cr; V[1] = cp * cr; V[2] = sa * sr + ca * sp * cr
            N[0] = sa * cp; N[1] = -sp; N[2] = ca * cp
        }

        private fun compose(o: FloatArray, s: Float) {
            axes(yaw + turn + wobY.coerceIn(-9f, 9f), pitch + wobP.coerceIn(-9f, 9f), roll)
            //apertado ele amassa e afunda: de frente, é ficar menor que mostra que o dedo entrou nele
            val q = (-press).coerceIn(-0.014f, 0.045f); val k = s * size * (1f - 3.2f * max(q, 0f)); val wide = k * (1f + 0.55f * q); val thin = k * (1f - 2.6f * q)
            for (c in 0..2) {
                o[c] = U[c] * wide; o[4 + c] = V[c] * wide; o[8 + c] = N[c] * thin
                o[12 + c] = pos[c] + N[c] * press * size
            }
            o[3] = 0f; o[7] = 0f; o[11] = 0f; o[15] = 1f
        }

        private fun place(m: FloatArray, p: FloatArray, out: FloatArray, point: Boolean) {
            for (c in 0..2) {
                var x = if (point) m[12 + c] else 0f
                for (k in 0..2) { val l = sqrt(m[k * 4] * m[k * 4] + m[k * 4 + 1] * m[k * 4 + 1] + m[k * 4 + 2] * m[k * 4 + 2]).coerceAtLeast(1e-6f); x += m[k * 4 + c] / l * p[k] }
                out[c] = x
            }
        }
        private fun unit(v: FloatArray) { val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-6f); for (c in 0..2) v[c] /= l }
        private fun wrap(a: Float): Float { var x = a % 360f; if (x > 180f) x -= 360f; if (x < -180f) x += 360f; return x }

        /** Ponta do indicador, a partir do último osso dele. */
        fun fingertip(bone: FloatArray, out: FloatArray, left: Boolean = false) = place(bone, if (left) TIP_L else TIP, out, true)
    }

    companion object {
        private const val DEG = (180.0 / PI).toFloat()
        /** velocidade do ciclo de andar (metros por segundo), igual à da animação */
        const val SPEED = 0.7609f
        /** ela para um pouco à esquerda do meio, com o botão à direita */
        const val STAND_X = 0.34f
        /** uma volta do laço de andar (dois passos), em metros */
        private const val LAP = 0.70f
        /** emenda entre duas animações que já se encaixam: nada para misturar */
        private const val SEAM = 0.02f
        private val WAYS = listOf("back_walk", "back_cross", "back_skip", "back_twirl", "back_glide")
        private const val ENTER_YAW = 74f
        private const val PLACE_YAW = 22f
        private const val RELEASE = 0.86f
        private const val TAP1 = 1.12f
        private val SUFFIX = arrayOf("", "_b", "_c")
        /** o menu das versões: quando ele sai das mãos dela (ou do botão), quando o dedo encosta e quando a mão sai do toque pra despedida */
        private const val MENU_AT = 0.92f
        private const val TURN_AT = 0.94f
        /** uma passada nas animações de procurar: elas andam no passo do dedo */
        private const val SWING = 0.80f
        private const val VPICK = HerMenu.REACH
        private const val VLEAVE = 0.56f
        val MENU_CLIPS = listOf("vm_open", "vm_look", "vm_find", "vm_back", "vm_tap", "vm_bye_in", "vm_bye", "vm_kiss", "vm_kiss_in", "vm_off", "vm_bye_off")
        /** o botão que nasce na palma dela */
        val OFFER_CLIPS = listOf("offer", "offer_hold", "offer_off")
        /** quando a luz começa a se juntar entre as mãos, quando ela se abre em botão e quando já dá pra falar */
        private const val CHARGE = 0.85f
        private const val BLOOM = 2.45f
        private const val BORN = 3.20f
        /** quando o beijinho vira tchauzinho (KIN0 dos clips) */
        private const val KISS_LEAVE = 2.02f
        /** guardando: quando os dedos fecham e quanto o botão leva pra virar neve */
        private const val SHUT = 0.16f
        private const val MELT = 0.72f
        private const val OFFER_YAW = 12f
        private const val PLAY_SIZE = 0.60f
        /** meio da palma no osso da mão esquerda; o botão flutua acima dela, um pouco pra fora */
        private val PALM = floatArrayOf(0.0143f, 0.0679f, 0.0109f)
        private const val PALM_LIFT = 0.063f
        private const val PALM_OUT = 0.042f
        /** o botão em relação a ela parado na palma (graus) e quanto ele sobe quando está virado de outro jeito */
        private const val PALM_FACE = -24f
        private const val ASIDE_LIFT = 0.036f
        /** altura da luz enquanto ela junta o frio (no meio das duas mãos) e quanto o floco continua aparecendo depois */
        private const val CHARGE_LIFT = 0.070f
        private const val FLAKE_REST = 0.20f
        /** as animações de cada jeito de clicar */
        private val PLAIN_REPLIES = listOf("talk_c", "talk", "talk_b")
        val CLIPS = listOf("talk", "talk_b", "talk_c", "talk_d", "heart", "jump", "walk", "carry", "place", "walk_out", "carry_stop", "walk_stop") + WAYS + SUFFIX.flatMap { listOf("press$it", "hover$it", "vm_turn$it") } + MENU_CLIPS

        /** medidas do botão (metros); as mesmas da malha e das animações */
        const val W = 0.450f
        const val H = 0.156f
        const val D = 0.044f
        private const val SKIN = 0.0025f
        /** quanto dura a onda do toque */
        const val WAVE_TIME = 0.95f
        /** onde ele flutua, e para onde olha parado, na hora do clique e enquanto ela fala inclinada */
        private val REST = floatArrayOf(0.2542f, 1.1219f, 0.4521f)
        private const val BUTTON_REST = -15f
        private const val BUTTON_PRESS = -16f
        private const val BUTTON_HOVER = -15f
        private const val TOUCH_X = -0.070f
        /** a pegada, no espaço do osso de cada mão: ponto do botão em cima da palma e direção da frente dele */
        private val GRIP_L = floatArrayOf(0.0813f, 0.0657f, 0.0628f)
        private val GRIP_R = floatArrayOf(-0.0779f, 0.0657f, 0.0670f)
        private val FRONT_L = floatArrayOf(-0.0557f, 0.9950f, 0.0825f)
        private val FRONT_R = floatArrayOf(0.0599f, 0.9950f, 0.0794f)
        private val TIP = floatArrayOf(0.0026f, 0.0237f, 0.0012f)
        private val TIP_L = floatArrayOf(-0.0026f, 0.0237f, 0.0012f)

        private fun tan(deg: Float): Float { val a = deg / DEG; return sin(a) / cos(a) }
        private inline fun spring(x: Float, to: Float, w: Float, dt: Float, v: Float, setV: (Float) -> Unit): Float {
            val e = exp(-w * dt); val d = x - to; val q = (v + w * d) * dt
            setV((v - w * q) * e); return to + (d + q) * e
        }
    }
}
