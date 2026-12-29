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

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Movimento da Hyoka por cima das animações do GLB. A cada quadro recebe a pose da animação e devolve a pose final:
 *
 * 1. Troca de animação por inércia: a pose nova começa valendo na hora e a diferença para a pose que estava na
 *    tela (com a velocidade que ela tinha) se dissolve numa curva de quinto grau. Nada para nem "derrete" no meio.
 * 2. Molas nos ossos: cabeça, braços, mãos e dedos seguem a animação com um pouco de atraso, passam do ponto e assentam.
 * 3. Vida: microbalanços que nunca se repetem, para ela nunca ficar congelada.
 * 4. Cadeias (cabelo, franja, fita, abas, saia): vários segmentos com mola, vento, inércia e colisão. O pano da saia encosta no corpo
 *    de verdade ([CompanionBody]) e desliza por cima dele em vez de entrar, pule ela, ande ou se incline para onde for ([drape]).
 * 5. Mãos: uma nunca entra na outra, nem quando as molas ou a troca de animação levariam para lá ([handsApart]).
 * 6. Sentada de pernas cruzadas: a canela de cima é um pêndulo que encosta na perna de baixo em vez de entrar nela, e as mãos
 *    continuam no joelho (uma em cima dele, a outra em cima da primeira) por mais que o corpo se mexa.
 *
 * Não depende de Android nem do Filament (matrizes 4x4 coluna-maior), então dá para testar fora do aparelho.
 */
class CompanionMotion(val names: Array<String>, private val parent: IntArray, rest: Array<FloatArray>, baseRest: FloatArray) {
    val count = names.size
    private val restT = FloatArray(count * 3)
    private val restQ = FloatArray(count * 4)
    private val restS = FloatArray(count * 3)

    /** pose da animação neste quadro (local) */
    private val inQ = FloatArray(count * 4)
    private val inT = FloatArray(count * 3)
    /** pose mostrada (depois da troca por inércia, antes das molas) */
    private val showQ = FloatArray(count * 4)
    private val showT = FloatArray(count * 3)
    private val prevShowQ = FloatArray(count * 4)
    private val prevShowT = FloatArray(count * 3)
    /** saída: rotação local final */
    private val outQ = FloatArray(count * 4)

    // troca por inércia: x(t) = a t^5 + b t^4 + c t^3 + d t^2 + v t + x0, por componente
    private val offX = FloatArray(count * 6)
    private val offV = FloatArray(count * 6)
    private var offTime = 0f
    private var offDur = 0f
    private var pendingFade = -1f
    private var frames = 0

    // molas dos ossos
    private class Spring(val bone: Int, val w: Float, val z: Float, val follow: Float, val max: Float, val leg: Boolean = false)
    private val springs = ArrayList<Spring>()
    private val sprQ = FloatArray(count * 4)
    private val sprW = FloatArray(count * 3)
    private val lastTarget = FloatArray(count * 4)

    // mundo
    private val wp = FloatArray(count * 3)
    private val wq = FloatArray(count * 4)
    private val wp0 = FloatArray(count * 3)
    private val wq0 = FloatArray(count * 4)
    private var scale = 1f

    /** O que a cena informa a cada quadro. */
    class Scene {
        /** velocidade do giro com o dedo (graus/s): a cabeça e o tronco ficam um pouco para trás */
        var yawVel = 0f
        /** quanto a cintura, o pescoço e a cabeça viram a mais, em graus, para o rosto achar a pessoa */
        var look = 0f
        /** quanto o corpo girou neste quadro (graus) e o eixo do giro */
        var yawStep = 0f
        var yawZ = 0f
        var yawX = 0f
        /** 1 = de pé; menor = mais quietinha (sentada) */
        var life = 1f
        var onSofa = false
        /** sentada de pernas cruzadas, com as mãos no joelho */
        var seated = false
        var wind = 1f
        /** 0..1: quanto o indicador esquerdo está indo no lugar que a tela mandou (ver [pointAt]) */
        var point = 0f
        /** a câmera e a direção (tamanho 1) do lugar da tela em que a ponta do dedo tem que ficar, e a folga até encostar (metros) */
        val eye = FloatArray(3); val ray = floatArrayOf(0f, 0f, -1f); var lift = 0f
    }

    // ---------------- cadeias ----------------
    private class Kind(
        val hz: Float, val hzTip: Float, val damping: Float, val hang: Float, val wind: Float,
        val maxAngle: Float, val head: Boolean = false, val legs: Boolean = false, val sofa: Boolean = false, val carry: Float = 0f,
        /** quanto da virada do corpo (girar com o dedo) a peça acompanha junto: 1 = gira colada, 0 = inércia toda */
        val spin: Float = 0f,
        /** quanto o ar levanta a peça quando ela sobe ou cai (pulos), e quanto disso é para fora */
        val loft: Float = 0f, val flare: Float = 0f,
        /** o mesmo que [carry], para cima e para baixo: a saia abre no pulo sem virar */
        val rise: Float = carry,
        /** no chão a peça acompanha o corpo e balança pouco; é no pulo que ela se solta (ver [fly]) */
        val calm: Boolean = false,
        /** mecha da frente: sobe para o lado, nunca passa por cima do rosto */
        val face: Boolean = false
    )
    private class Chain(val kind: Kind, val nodes: IntArray, val phase: Float) {
        val n = nodes.size - 1
        val x = FloatArray(n * 3); val v = FloatArray(n * 3)
        val len = FloatArray(n)
        /** direção de repouso de cada segmento no mundo e no espaço do osso pai */
        val dirW = FloatArray(n * 3); val dirP = FloatArray(n * 3)
        /** a mesma direção no espaço do osso em que a peça toda está presa */
        val dirB = FloatArray(n * 3)
        /** mecha da frente: para que lado do rosto ela fica (no espaço da cabeça) e a que distância do meio está cada pedaço */
        val asideB = FloatArray(3); val asideAt = FloatArray(n)
        /** saia: a mesma direção no espaço de cada coxa */
        val dirL = FloatArray(n * 3); val dirR = FloatArray(n * 3)
        var side = 0.5f
        var skirt = false
        /** saia: 1 = bem atrás dela, 0 = dos lados e na frente */
        var back = 0f
        /** saia: quanto a peça abre no pulo (a da frente não precisa: as coxas já levantam ela) */
        var opens = 0f
        /** abas e fitas laterais: encostam na mão desse lado */
        var hand = false; var right = false; var handDepth = 0.03f
        /** onde o repouso estava no passo anterior (o ar freia a mecha em relação a isso) */
        val goalPrev = FloatArray(n * 3)
        /** quanto a mão está empurrando cada segmento para dentro (suavizado) */
        val press = FloatArray(n)
        /** quanto cada colisor pode empurrar sem deformar o repouso */
        val reach = Array(n) { FloatArray(0) }
        var ringNext: Chain? = null
        val ringLen = FloatArray(n)
        val parentPrevP = FloatArray(3); val parentPrevQ = FloatArray(4)
    }
    private val chains = ArrayList<Chain>()
    private var simReady = false

    private class Capsule(val a: Int, val b: Int, val r: Float, val head: Boolean, val legs: Boolean, val up: Float = 0f) {
        val pa = FloatArray(3); val pb = FloatArray(3)
    }
    private val capsules = ArrayList<Capsule>()

    private val iHead = index("Head"); private val iHips = index("Hips")
    private val iLegL = index("LeftUpLeg"); private val iLegR = index("RightUpLeg")
    private val iSpine = intArrayOf(index("Spine02"), index("Spine01"), index("Spine"), index("neck"), index("Head"))
    private val spineShare = floatArrayOf(0.16f, 0.16f, 0.16f, 0.22f, 0.30f)
    private var time = 0f
    private var lag = 0f

    fun index(n: String) = names.indexOf(n)

    private fun buildSprings() {
        fun add(n: String, hz: Float, z: Float, follow: Float, maxDeg: Float, leg: Boolean = false) {
            val i = index(n); if (i >= 0) springs += Spring(i, hz * TAU, z, follow, maxDeg * DEG, leg)
        }
        for (n in listOf("Spine02", "Spine01", "Spine")) add(n, 3.6f, 0.62f, 0.72f, 6f)
        add("neck", 3.0f, 0.52f, 0.70f, 8f); add("Head", 2.6f, 0.48f, 0.68f, 12f)
        for (sd in listOf("Left", "Right")) {
            add(sd + "Shoulder", 3.8f, 0.60f, 0.72f, 6f)
            add(sd + "Arm", 3.9f, 0.62f, 0.78f, 11f)
            add(sd + "ForeArm", 3.4f, 0.54f, 0.76f, 14f)
            add(sd + "Hand", 2.8f, 0.46f, 0.70f, 18f)
            for (f in listOf("Fingers", "Index", "Ring", "Pinky", "Thumb")) { add(sd + f + "1", 3.0f, 0.45f, 0.62f, 20f); add(sd + f + "2", 2.5f, 0.42f, 0.58f, 24f) }
        }
        //só valem sentada de pernas cruzadas: em pé, as pernas são exatamente as da animação (o pé não escorrega)
        add("RightLeg", 2.4f, 0.42f, 0.80f, 7f, leg = true); add("RightFoot", 2.0f, 0.34f, 0.66f, 12f, leg = true)
    }

    private fun kindOf(n: String) = when {
        //cabelo solto: raiz mais firme, ponta mais mole e atrasada
        n.startsWith("Hair") -> Kind(2.2f, 1.75f, 0.40f, 0.42f, 0.085f, 0.50f, head = true, carry = 0.56f, loft = 0.20f, flare = 0.33f, calm = true)
        //as duas mechas da frente do rosto: iguais ao cabelo, só que mais curtas, então respondem um pouco mais rápido
        n.startsWith("Lock") -> Kind(2.5f, 2.0f, 0.36f, 0.30f, 0.090f, 0.50f, head = true, carry = 0.56f, loft = 0.18f, flare = 0.28f, calm = true, face = true)
        n.startsWith("Bang") -> Kind(2.6f, 2.6f, 0.32f, 0.12f, 0.050f, 0.20f, carry = 0.50f, loft = 0.05f, flare = 0.06f)
        n.startsWith("Ahoge") -> Kind(3.1f, 3.1f, 0.17f, 0.0f, 0.075f, 0.50f, carry = 0.40f)
        n.startsWith("Ribbon") -> Kind(1.9f, 1.6f, 0.34f, 0.55f, 0.080f, 0.60f, carry = 0.40f, loft = 0.28f, flare = 0.28f)
        n.startsWith("Fin") -> Kind(2.3f, 1.9f, 0.36f, 0.25f, 0.050f, 0.55f, legs = true, sofa = true, carry = 0.45f, spin = 0.84f, loft = 0.20f, flare = 0.10f)
        n.startsWith("Tail") -> Kind(1.6f, 1.35f, 0.33f, 0.70f, 0.085f, 1.05f, legs = true, sofa = true, carry = 0.35f, spin = 0.72f, loft = 0.30f, flare = 0.12f)
        n.startsWith("Skirt") -> Kind(2.5f, 2.0f, 0.36f, 0.10f, 0.045f, 0.85f, legs = true, sofa = true, carry = 0.45f, spin = 0.93f, loft = 0.04f, flare = 0.09f, rise = 0.76f)
        else -> null
    }

    private fun buildChains() {
        fun cap(a: String, b: String, r: Float, head: Boolean = false, legs: Boolean = false, up: Float = 0f) {
            val ia = index(a); val ib = index(b); if (ia >= 0 && ib >= 0) capsules += Capsule(ia, ib, r, head, legs, up)
        }
        cap("Head", "Head", 0.088f, head = true, up = 0.075f)
        cap("neck", "Head", 0.050f, head = true)
        cap("LeftShoulder", "LeftArm", 0.045f, head = true); cap("RightShoulder", "RightArm", 0.045f, head = true)
        cap("Spine", "Spine01", 0.085f, head = true)
        cap("LeftUpLeg", "LeftLeg", 0.066f, legs = true); cap("RightUpLeg", "RightLeg", 0.066f, legs = true)
        updateCapsules()

        val roots = names.indices.filter { names[it].endsWith("_0") }
        for (r in roots) {
            val base = names[r].dropLast(2)
            val kind = kindOf(base) ?: continue
            val list = ArrayList<Int>(); var k = 0
            while (true) { val i = index("${base}_$k"); if (i < 0) break; list += i; k++ }
            val end = index("${base}_e"); if (end < 0) continue
            list += end
            val ch = Chain(kind, list.toIntArray(), (chains.size * 2.399f) % TAU)
            ch.skirt = base.startsWith("Skirt")
            if (ch.skirt && iHips >= 0) {
                val x = wp[r * 3] - wp[iHips * 3]; val z = wp[r * 3 + 2] - wp[iHips * 3 + 2]
                val rear = -z / sqrt(x * x + z * z).coerceAtLeast(1e-4f)
                val u = (rear / 0.75f).coerceIn(0f, 1f); ch.back = u * u * (3 - 2 * u)
                val o = ((rear + 0.8f) / 1.6f).coerceIn(0f, 1f); ch.opens = o * o * (3 - 2 * o)
            }
            ch.hand = base.startsWith("Fin") || base.startsWith("Tail"); ch.right = base.endsWith("R")
            ch.handDepth = if (base.startsWith("Fin")) 0.09f else 0.04f
            for (s in 0 until ch.n) {
                val a = ch.nodes[s]; val b = ch.nodes[s + 1]
                for (c in 0..2) tmpA[c] = wp[b * 3 + c] - wp[a * 3 + c]
                val l = max(1e-5f, len(tmpA)); ch.len[s] = l
                for (c in 0..2) ch.dirW[s * 3 + c] = tmpA[c] / l
                //no espaço do osso pai do segmento (o anterior da cadeia, já girado)
                unrotate(wq, parent[a] * 4, ch.dirW, s * 3, ch.dirP, s * 3); unrotate(wq, parent[r] * 4, ch.dirW, s * 3, ch.dirB, s * 3)
                if (iLegL >= 0 && iLegR >= 0) {
                    unrotate(wq, iLegL * 4, ch.dirW, s * 3, ch.dirL, s * 3); unrotate(wq, iLegR * 4, ch.dirW, s * 3, ch.dirR, s * 3)
                }
                if (kind.face) {
                    val hd = parent[r]; val sd = if (wp[r * 3] < wp[hd * 3]) -1f else 1f
                    tmpA[0] = sd; tmpA[1] = 0f; tmpA[2] = 0f; unrotate(wq, hd * 4, tmpA, 0, ch.asideB, 0); ch.asideAt[s] = (wp[b * 3] - wp[hd * 3]) * sd
                }
                ch.reach[s] = FloatArray(capsules.size) { ci -> min(capsules[ci].r, capDist(capsules[ci], wp, b * 3) * 0.97f) }
            }
            if (iHips >= 0) {
                val u = ((wp[r * 3] - wp[iHips * 3] + 0.07f) / 0.14f).coerceIn(0f, 1f); ch.side = u * u * (3 - 2 * u)
            }
            chains += ch
        }
        //saia: cada gomo conhece o vizinho (o tecido anda junto)
        val sk = chains.filter { names[it.nodes[0]].startsWith("Skirt") }
        if (sk.size > 2) for (i in sk.indices) {
            val nx = sk[(i + 1) % sk.size]; sk[i].ringNext = nx
            for (s in 0 until min(sk[i].n, nx.n)) sk[i].ringLen[s] = dist(wp, sk[i].nodes[s + 1] * 3, wp, nx.nodes[s + 1] * 3)
        }
        if (sk.size > 2 && sk.all { it.n == 2 && parent[it.nodes[0]] == iHips } && iLegL >= 0 && iLegR >= 0) buildDrape(sk)
        //as fitas nascem na ponta das abas: calcula as abas primeiro
        chains.sortBy { if (names[it.nodes[0]].startsWith("Tail")) 1 else 0 }
        wq.copyInto(wq0); wp.copyInto(wp0)
    }

    // ---------------- entrada e saída ----------------
    /** Pose da animação (matriz local) do osso [i]. */
    fun setLocal(i: Int, m: FloatArray) {
        quatFrom(m, inQ, i * 4); for (c in 0..2) inT[i * 3 + c] = m[12 + c]
    }

    /** true se o osso é de uma cadeia (não vem da animação). */
    fun isChain(i: Int): Boolean = names[i].let { n -> n.length > 2 && n[n.length - 2] == '_' && kindOf(n) != null }

    /** A próxima pose é de outra animação: dissolve a diferença em [dur] segundos. */
    fun transition(dur: Float) { pendingFade = dur }

    fun reset() { frames = 0; simReady = false; pendingFade = -1f; offDur = 0f; lag = 0f; seat = 0f; push.fill(0f); hold = 0f }

    /** Matriz local final do osso [i]. */
    fun getLocal(i: Int, out: FloatArray) {
        val q = i * 4
        val x = outQ[q]; val y = outQ[q + 1]; val z = outQ[q + 2]; val w = outQ[q + 3]
        val sx = restS[i * 3]; val sy = restS[i * 3 + 1]; val sz = restS[i * 3 + 2]
        out[0] = (1 - 2 * (y * y + z * z)) * sx; out[1] = 2 * (x * y + z * w) * sx; out[2] = 2 * (x * z - y * w) * sx; out[3] = 0f
        out[4] = 2 * (x * y - z * w) * sy; out[5] = (1 - 2 * (x * x + z * z)) * sy; out[6] = 2 * (y * z + x * w) * sy; out[7] = 0f
        out[8] = 2 * (x * z + y * w) * sz; out[9] = 2 * (y * z - x * w) * sz; out[10] = (1 - 2 * (x * x + y * y)) * sz; out[11] = 0f
        out[12] = showT[i * 3]; out[13] = showT[i * 3 + 1]; out[14] = showT[i * 3 + 2]; out[15] = 1f
    }

    // ---------------- quadro ----------------
    private val rv = FloatArray(3); private val rq = FloatArray(4); private val rq2 = FloatArray(4)
    private val tmpA = FloatArray(3); private val tmpB = FloatArray(3); private val tmpC = FloatArray(3)

    fun update(dtIn: Float, base: FloatArray, sc: Scene) {
        val dt = dtIn.coerceIn(1f / 500f, 0.05f)
        time += dt
        inertia(dt)
        showQ.copyInto(outQ)
        seat = if (frames == 0) (if (sc.seated) 1f else 0f) else seat + ((if (sc.seated) 1f else 0f) - seat) * (1f - exp(-dt * 13f))
        if (seat < 0.002f) seat = 0f
        alive(sc)
        //giro com o dedo: cintura, pescoço e cabeça chegam um pouco depois do quadril
        lag += ((-sc.yawVel * 0.055f).coerceIn(-24f, 24f) - lag) * (1f - exp(-dt * 9f))
        val turn = lag + sc.look
        if (abs(turn) > 0.01f) for (k in iSpine.indices) worldYaw(iSpine[k], turn * spineShare[k] * DEG, base)
        spring(dt)
        forward(base)
        if (seat > 0f) { crossedLeg(); restHands(base); forward(base) }
        if (seat < 1f && handsApart(dt)) forward(base)
        armBones[0][0].let { i -> if (i >= 0) for (c in 0..2) shoulderAt[c] = wp[i * 3 + c] }
        if (sc.point > 0f) pointAt(dt, sc, base) else { lean.fill(0f); leanVel.fill(0f); leanTo.fill(0f) }
        airflow(dt, sc.onSofa)
        simulate(dt, sc)
        frames++
    }

    private fun inertia(dt: Float) {
        if (frames == 0) {
            inQ.copyInto(showQ); inT.copyInto(showT); inQ.copyInto(prevShowQ); inT.copyInto(prevShowT)
            pendingFade = -1f; offDur = 0f; return
        }
        if (pendingFade > 0f) {
            //show = pose na tela no quadro passado; prevShow = um quadro antes
            offDur = pendingFade; offTime = 0f; pendingFade = -1f
            for (i in 0 until count) {
                diff(showQ, i * 4, inQ, i * 4, rv)
                diff(prevShowQ, i * 4, inQ, i * 4, tmpB)
                for (c in 0..2) {
                    offX[i * 6 + c] = rv[c]; offV[i * 6 + c] = ((rv[c] - tmpB[c]) / dt).coerceIn(-9f, 9f)
                    val d1 = showT[i * 3 + c] - inT[i * 3 + c]
                    offX[i * 6 + 3 + c] = d1; offV[i * 6 + 3 + c] = (showT[i * 3 + c] - prevShowT[i * 3 + c]) / dt
                }
            }
        }
        showQ.copyInto(prevShowQ); showT.copyInto(prevShowT)
        offTime += dt
        val live = offTime < offDur
        for (i in 0 until count) {
            if (!live) {
                for (c in 0..3) showQ[i * 4 + c] = inQ[i * 4 + c]
                for (c in 0..2) showT[i * 3 + c] = inT[i * 3 + c]
                continue
            }
            for (c in 0..2) rv[c] = decay(offX[i * 6 + c], offV[i * 6 + c])
            fromRotVec(rv, rq); mul(rq, 0, inQ, i * 4, showQ, i * 4)
            for (c in 0..2) showT[i * 3 + c] = inT[i * 3 + c] + decay(offX[i * 6 + 3 + c], offV[i * 6 + 3 + c])
        }
    }

    /** x0 com velocidade v0 até zero em offDur, chegando com velocidade e aceleração zero. */
    private fun decay(x0In: Float, v0In: Float): Float {
        var x0 = x0In; var v0 = v0In
        if (x0 == 0f && v0 == 0f) return 0f
        val s = if (x0 < 0f) -1f else 1f
        x0 *= s; v0 *= s
        var t1 = offDur
        if (v0 < 0f && x0 > 1e-6f) t1 = min(t1, -5f * x0 / v0).coerceAtLeast(offDur * 0.35f)
        val t = offTime; if (t >= t1) return 0f
        val u = t / t1
        //Hermite quíntico: posição, velocidade e aceleração (0) nas duas pontas
        val u3 = u * u * u; val u4 = u3 * u; val u5 = u4 * u
        val h0 = 1 - 10 * u3 + 15 * u4 - 6 * u5
        val h1 = u - 6 * u3 + 8 * u4 - 3 * u5
        return s * (x0 * h0 + v0 * t1 * h1)
    }

    /** microbalanços (somas de senos que não fecham ciclo juntas) */
    private fun alive(sc: Scene) {
        val a = sc.life; if (a <= 0f) return
        val t = time
        fun n(p: Float, f: Float) = 0.6f * sin(t * f + p) + 0.3f * sin(t * f * 1.73f + p * 2.1f) + 0.1f * sin(t * f * 3.31f + p * 3.7f)
        fun add(i: Int, x: Float, y: Float, z: Float) {
            if (i < 0) return
            tmpA[0] = x * a * DEG; tmpA[1] = y * a * DEG; tmpA[2] = z * a * DEG
            fromRotVec(tmpA, rq); mul(outQ, i * 4, rq, 0, rq2, 0); rq2.copyInto(outQ, i * 4)
        }
        add(iSpine[1], 0.5f * n(0.3f, 0.9f), 0.9f * n(1.9f, 0.62f), 0.6f * n(4.1f, 0.71f))
        add(iSpine[3], 0.7f * n(2.2f, 1.02f), 1.0f * n(0.7f, 0.77f), 0.9f * n(5.3f, 0.66f))
        add(iSpine[4], 1.0f * n(3.4f, 1.18f), 1.4f * n(2.7f, 0.83f), 1.5f * n(1.1f, 0.58f))
        for ((k, sd) in SIDES.withIndex()) {
            val p = k * 2.6f
            add(armIdx[k * 5], 0.8f * n(p + .4f, 0.92f), 0f, 0.8f * n(p + 1.6f, 0.74f))
            add(armIdx[k * 5 + 1], 1.1f * n(p + 2.4f, 0.98f), 0.8f * n(p + .9f, 0.8f), 0f)
            add(armIdx[k * 5 + 2], 1.8f * n(p + 3.1f, 1.1f), 0f, 1.8f * n(p + .2f, 0.9f))
            add(armIdx[k * 5 + 3], fingerAxis * 3.0f * n(p + 1.2f, 1.25f), 0f, 0f)
            add(armIdx[k * 5 + 4], fingerAxis * 2.5f * n(p + 2.9f, 1.07f), 0f, 0f)
            add(looseIdx[k * 2], fingerAxis * 3.2f * n(p + .5f, 1.18f), 0f, 0f)
            add(looseIdx[k * 2 + 1], fingerAxis * 3.6f * n(p + 4.4f, 1.12f), 0f, 0f)
        }
    }
    private val armIdx = IntArray(10).also { a ->
        for ((k, sd) in SIDES.withIndex()) for ((j, n) in listOf("Arm", "ForeArm", "Hand", "Fingers1", "Index1").withIndex()) a[k * 5 + j] = index(sd + n)
    }
    private val looseIdx = IntArray(4) { index(SIDES[it / 2] + if (it % 2 == 0) "Ring1" else "Pinky1") }
    private val fingerAxis = 1f

    /** gira o osso em volta do eixo vertical do mundo (antes das molas) */
    private fun worldYaw(i: Int, ang: Float, base: FloatArray) {
        if (i < 0) return
        val p = parent[i]
        //rotação do pai no quadro anterior já basta (o ângulo é pequeno)
        if (p >= 0) { tmpB[0] = 0f; tmpB[1] = 1f; tmpB[2] = 0f; unrotate(wq, p * 4, tmpB, 0, tmpA, 0) } else { tmpA[0] = 0f; tmpA[1] = 1f; tmpA[2] = 0f }
        for (c in 0..2) tmpA[c] *= ang
        fromRotVec(tmpA, rq); mul(rq, 0, outQ, i * 4, rq2, 0); rq2.copyInto(outQ, i * 4)
    }

    private fun spring(dt: Float) {
        for (s in springs) {
            val q = s.bone * 4; val w = s.bone * 3
            if (frames == 0 || s.leg && seat == 0f) {
                for (c in 0..3) { sprQ[q + c] = outQ[q + c]; lastTarget[q + c] = outQ[q + c] }
                for (c in 0..2) sprW[w + c] = 0f
                continue
            }
            diff(outQ, q, lastTarget, q, tmpC)             //quanto o alvo andou
            val n = max(1, ceil(dt * 160f).toInt()); val h = dt / n
            for (k in 1..n) {
                //alvo no meio do quadro
                val f = k.toFloat() / n
                for (c in 0..2) tmpA[c] = tmpC[c] * f
                fromRotVec(tmpA, rq); mul(rq, 0, lastTarget, q, rq2, 0)
                diff(rq2, 0, sprQ, q, rv)
                for (c in 0..2) {
                    sprW[w + c] += (s.w * s.w * rv[c] + 2 * s.z * s.w * (s.follow * tmpC[c] / dt - sprW[w + c])) * h
                    tmpB[c] = sprW[w + c] * h
                }
                fromRotVec(tmpB, rq); mul(rq, 0, sprQ, q, rq2, 0); norm(rq2, 0); rq2.copyInto(sprQ, q)
            }
            for (c in 0..3) lastTarget[q + c] = outQ[q + c]
            //limite: a mola nunca descola demais da animação
            diff(sprQ, q, outQ, q, rv); val a = len(rv)
            if (a > s.max) {
                val k = s.max / a; for (c in 0..2) { rv[c] *= k; sprW[w + c] *= 0.9f }
                fromRotVec(rv, rq); mul(rq, 0, outQ, q, rq2, 0); rq2.copyInto(sprQ, q)
            }
            if (s.leg && seat < 1f) { nlerp(outQ, q, sprQ, q, seat, rq2); rq2.copyInto(outQ, q) } else for (c in 0..3) outQ[q + c] = sprQ[q + c]
        }
    }

    // ---------------- sentada de pernas cruzadas ----------------
    /** 0..1: quanto vale a física das pernas cruzadas e das mãos no joelho */
    private var seat = 0f
    private val iThigh = index("RightUpLeg"); private val iCalf = index("RightLeg"); private val iFoot = index("RightFoot")
    private val iKneeL = index("LeftLeg"); private val iAnkleL = index("LeftFoot")
    private val calfQ = FloatArray(4); private val ankle = FloatArray(3); private val hinge = FloatArray(3); private val hingeP = FloatArray(3)
    private val onA = FloatArray(3); private val onB = FloatArray(3)

    /**
     * A canela de cima balança solta no joelho (nunca duas balançadas iguais) e bate na perna de baixo sem entrar nela: se a mola ou o
     * balanço levariam a canela para dentro, ela gira de volta em volta do joelho até só encostar, e perde a velocidade que ia para lá.
     */
    private fun crossedLeg() {
        if (iThigh < 0 || iCalf < 0 || iFoot < 0 || iLegL < 0 || iKneeL < 0 || iAnkleL < 0) return
        val k = iCalf * 3
        //onde a animação põe o tornozelo: é a folga que a malha tem de verdade
        mul(wq, iThigh * 4, showQ, iCalf * 4, calfQ, 0); ankleOf(calfQ, k)
        val free0 = gap(k, iLegL * 3, iKneeL * 3); val free1 = gap(k, iKneeL * 3, iAnkleL * 3)
        for (c in 0..3) calfQ[c] = wq[iCalf * 4 + c]
        ankleOf(calfQ, k)
        //dobradiça do joelho: positivo fecha (leva o pé para trás)
        for (c in 0..2) { tmpA[c] = wp[k + c] - wp[iThigh * 3 + c]; tmpB[c] = ankle[c] - wp[k + c] }
        cross(tmpA, tmpB, hinge)
        turnCalf(hinge, 1.5f * seat * DEG * (0.6f * sin(time * 0.83f + 1.1f) + 0.4f * sin(time * 1.47f + 4.2f)), k)
        //a mesma dobradiça no espaço da coxa, que é onde a mola da canela guarda a velocidade
        unrotate(wq, iThigh * 4, hinge, 0, hingeP, 0)
        var hit = 0f; var total = 0f
        for (round in 0 until 4) {
            var open = 0f
            for (part in 0..1) {
                val d = if (part == 0) gap(k, iLegL * 3, iKneeL * 3) else gap(k, iKneeL * 3, iAnkleL * 3)
                val need = min(if (part == 0) free0 else free1, if (part == 0) TOUCH_THIGH else TOUCH_CALF) - d
                if (need < 1e-5f || d < 1e-5f) continue
                if (round == 0) hit = max(hit, need)
                //quanto a folga aumenta abrindo o joelho
                for (c in 0..2) { tmpA[c] = onA[c] - wp[k + c]; tmpB[c] = (onA[c] - onB[c]) / d }
                val arm = cross(tmpA, tmpB, tmpC)
                val lever = -arm * (tmpC[0] * hinge[0] + tmpC[1] * hinge[1] + tmpC[2] * hinge[2])
                open = max(open, need / max(lever, 0.05f))
            }
            if (open <= 0f) break
            turnCalf(hinge, -min(open, 6f * DEG), k)
            total += min(open, 6f * DEG)
        }
        if (hit > 0f) {
            //contato macio: encostar de leve quase não empurra; batendo de verdade, segura tudo e sai a velocidade que ia para dentro
            val firm = hit / (hit + SQUEEZE)
            turnCalf(hinge, total * (1f - firm), k)
            val into = sprW[k] * hingeP[0] + sprW[k + 1] * hingeP[1] + sprW[k + 2] * hingeP[2]
            if (into > 0f) for (c in 0..2) sprW[k + c] -= hingeP[c] * into * firm * firm
        }
        conj(wq, iThigh * 4, rq); mul(rq, 0, calfQ, 0, outQ, iCalf * 4); norm(outQ, iCalf * 4)
    }

    private fun ankleOf(q: FloatArray, knee: Int) {
        for (c in 0..2) tmpA[c] = showT[iFoot * 3 + c] * scale
        rotate(q, 0, tmpA, 0, tmpB, 0); for (c in 0..2) ankle[c] = wp[knee + c] + tmpB[c]
    }

    /** gira a canela em volta do joelho */
    private fun turnCalf(axis: FloatArray, angle: Float, knee: Int) {
        for (c in 0..2) tmpA[c] = axis[c] * angle
        fromRotVec(tmpA, rq); mul(rq, 0, calfQ, 0, rq2, 0); norm(rq2, 0); rq2.copyInto(calfQ); ankleOf(calfQ, knee)
    }

    /** distância entre a canela de cima (joelho [k] até o tornozelo) e o osso [a]-[b] da perna de baixo; onA e onB = os pontos mais perto */
    private fun gap(k: Int, a: Int, b: Int): Float {
        var aa = 0f; var ee = 0f; var f = 0f; var cc = 0f; var bb = 0f
        for (c in 0..2) {
            val d1 = ankle[c] - wp[k + c]; val d2 = wp[b + c] - wp[a + c]; val r = wp[k + c] - wp[a + c]
            aa += d1 * d1; ee += d2 * d2; f += d2 * r; cc += d1 * r; bb += d1 * d2
        }
        val den = aa * ee - bb * bb
        var u = if (den > 1e-10f) ((bb * f - cc * ee) / den).coerceIn(0f, 1f) else 0f
        var v = (bb * u + f) / max(ee, 1e-9f)
        if (v < 0f) { v = 0f; u = (-cc / max(aa, 1e-9f)).coerceIn(0f, 1f) } else if (v > 1f) { v = 1f; u = ((bb - cc) / max(aa, 1e-9f)).coerceIn(0f, 1f) }
        for (c in 0..2) { onA[c] = wp[k + c] + (ankle[c] - wp[k + c]) * u; onB[c] = wp[a + c] + (wp[b + c] - wp[a + c]) * v }
        return dist(onA, 0, onB, 0)
    }

    private val armBones = Array(2) { k -> intArrayOf(index(SIDES[k] + "Arm"), index(SIDES[k] + "ForeArm"), index(SIDES[k] + "Hand")) }
    /** caminho do quadril até a mão, para saber onde a animação põe ela */
    private val handPath = Array(2) { k ->
        val l = ArrayList<Int>(); var i = index(SIDES[k] + "Hand"); while (i >= 0) { l.add(0, i); i = parent[i] }; l.toIntArray()
    }
    private val fingers = names.indices.filter { i -> listOf("Fingers", "Index", "Ring", "Pinky", "Thumb").any { f -> names[i] == "Left${f}1" || names[i] == "Left${f}2" || names[i] == "Right${f}1" || names[i] == "Right${f}2" } }.toIntArray()
    private val handP = FloatArray(3); private val handQ = FloatArray(4); private val elbow = FloatArray(3); private val armQ = FloatArray(4); private val foreQ = FloatArray(4)

    /**
     * As molas da coluna e dos braços deixavam as mãos escorregando em cima do joelho. Aqui o braço se dobra (ombro e cotovelo) até a
     * mão ficar onde a animação põe: a direita no joelho e a esquerda em cima dela.
     */
    private fun restHands(base: FloatArray) {
        for (k in 0..1) {
            val (iS, iE, iH) = armBones[k]; if (iS < 0 || iE < 0 || iH < 0) continue
            //a mão na pose da animação, sem as molas
            quatFrom(base, handQ, 0); for (c in 0..2) handP[c] = base[12 + c]
            for (i in handPath[k]) {
                for (c in 0..2) tmpA[c] = showT[i * 3 + c] * scale
                rotate(handQ, 0, tmpA, 0, tmpB, 0); for (c in 0..2) handP[c] += tmpB[c]
                mul(handQ, 0, showQ, i * 4, rq2, 0); rq2.copyInto(handQ)
            }
            for (c in 0..2) handP[c] = wp[iH * 3 + c] + (handP[c] - wp[iH * 3 + c]) * seat
            nlerp(wq, iH * 4, handQ, 0, seat, rq2); rq2.copyInto(handQ)
            reach(k)
        }
        //os dedos também: apoiados, quase não se mexem sozinhos
        for (i in fingers) { nlerp(outQ, i * 4, showQ, i * 4, seat * 0.88f, rq2); rq2.copyInto(outQ, i * 4) }
    }

    /** dobra o ombro e o cotovelo do braço [k] até a mão chegar em handP, na rotação handQ; [aside] = quanto o cotovelo vai para [POLE] em vez de ficar do lado em que a animação põe ele */
    private fun reach(k: Int, aside: Float = 0f) {
        val (iS, iE, iH) = armBones[k]
        //braço de dois ossos: comprimento de cada um, distância até a mão e para que lado o cotovelo já aponta
        val a = dist(wp, iS * 3, wp, iE * 3); val b = dist(wp, iE * 3, wp, iH * 3)
        for (c in 0..2) { tmpA[c] = handP[c] - wp[iS * 3 + c]; tmpB[c] = wp[iE * 3 + c] - wp[iS * 3 + c] }
        val far = len(tmpA).coerceAtLeast(1e-5f); val d = far.coerceIn(abs(a - b) + 0.002f, a + b - 0.0005f)
        for (c in 0..2) tmpA[c] /= far
        for (c in 0..2) tmpC[c] = tmpB[c] * (1f - aside) + POLE[c] * a * aside
        val along = tmpA[0] * tmpC[0] + tmpA[1] * tmpC[1] + tmpA[2] * tmpC[2]
        for (c in 0..2) tmpC[c] -= tmpA[c] * along
        val out = len(tmpC); if (out < 1e-4f) return
        val ca = ((a * a + d * d - b * b) / (2f * a * d)).coerceIn(-1f, 1f); val sa = sqrt(max(0f, 1f - ca * ca))
        for (c in 0..2) { elbow[c] = wp[iS * 3 + c] + tmpA[c] * a * ca + tmpC[c] / out * a * sa; handP[c] = wp[iS * 3 + c] + tmpA[c] * d }
        //braço, antebraço e mão no mundo e de volta para o espaço de cada pai
        for (c in 0..2) { tmpB[c] /= a; tmpC[c] = (elbow[c] - wp[iS * 3 + c]) / a }
        between(tmpB, tmpC, rq); mul(rq, 0, wq, iS * 4, armQ, 0); norm(armQ, 0)
        for (c in 0..2) { tmpB[c] = (wp[iH * 3 + c] - wp[iE * 3 + c]) / b; tmpC[c] = (handP[c] - elbow[c]) / b }
        between(tmpB, tmpC, rq); mul(rq, 0, wq, iE * 4, foreQ, 0); norm(foreQ, 0)
        conj(wq, parent[iS] * 4, rq); mul(rq, 0, armQ, 0, outQ, iS * 4)
        conj(armQ, 0, rq); mul(rq, 0, foreQ, 0, outQ, iE * 4)
        conj(foreQ, 0, rq); mul(rq, 0, handQ, 0, outQ, iH * 4)
    }

    // ---------------- o dedo dela em cima do menu ----------------
    private val iIndex1 = index("LeftIndex1"); private val iIndex2 = index("LeftIndex2"); private val iClavicle = index("LeftShoulder")
    private val trunk = intArrayOf(index("Spine02"), index("Spine01"), index("Spine"))
    private val iNeck = intArrayOf(index("neck"), index("Head"))
    /** os outros dedos fechados, e quanto cada um dobra */
    private val curled = listOf("Fingers" to 1.12f, "Ring" to 1.22f, "Pinky" to 1.28f).flatMap { (f, k) -> listOf(index("Left${f}1") to k, index("Left${f}2") to k * 1.14f) }
    private val iThumb = intArrayOf(index("LeftThumb1"), index("LeftThumb2"))
    /** da mão até a ponta do indicador, com ele quase esticado (no espaço da mão) */
    private val toTip = FloatArray(3).also { o ->
        if (iIndex1 >= 0 && iIndex2 >= 0) {
            val q1 = FloatArray(4); val q2 = FloatArray(4); val q = FloatArray(4); val a = FloatArray(3)
            bendQ(INDEX_1, q1); bendQ(INDEX_2, q2); mul(q1, 0, q2, 0, q, 0)
            for (c in 0..2) o[c] = rest[iIndex1][12 + c] * colLen(baseRest, 0)
            for (c in 0..2) a[c] = rest[iIndex2][12 + c] * colLen(baseRest, 0)
            rotate(q1, 0, a, 0, a, 0); for (c in 0..2) o[c] += a[c]
            rotate(q, 0, TIP_L, 0, a, 0); for (c in 0..2) o[c] += a[c]
        }
    }
    private val spot = FloatArray(3); private val fwd = FloatArray(3); private val palm = FloatArray(3); private val side = FloatArray(3); private val wrist = FloatArray(3)
    /** quanto o tronco se inclina para o braço alcançar: de lado e o ombro para cima (radianos), com mola */
    private val lean = FloatArray(2); private val leanVel = FloatArray(2); private val leanTo = FloatArray(2)
    /** onde a ponta do dedo ficou de verdade, e onde está o ombro antes de o corpo ajudar (mundo) */
    val tipAt = FloatArray(3)
    val shoulderAt = FloatArray(3)

    /**
     * Põe a ponta do indicador esquerdo exatamente em cima de um ponto da tela. A tela só diz para onde olhar; a profundidade é a que deixa
     * o braço mais à vontade. O ombro, o cotovelo e a mão se dobram até lá, os outros dedos se fecham, e longe demais o tronco ajuda.
     */
    private fun pointAt(dt: Float, sc: Scene, base: FloatArray) {
        val (iS, iE, iH) = armBones[0]
        if (iS < 0 || iE < 0 || iH < 0 || iIndex1 < 0 || iIndex2 < 0) return
        val g = sc.point.coerceIn(0f, 1f)
        //o tronco primeiro: o alvo de quem ainda não alcança
        for (n in 0..1) { val h = dt * 7.5f; val e = exp(-h); val d = lean[n] - leanTo[n]; val q = (leanVel[n] + 7.5f * d) * dt; leanVel[n] = (leanVel[n] - 7.5f * q) * e; lean[n] = leanTo[n] + (d + q) * e }
        if (abs(lean[0]) + abs(lean[1]) > 1e-4f) {
            for (i in trunk) worldRoll(i, -lean[0] * g / trunk.size)
            for (i in iNeck) worldRoll(i, lean[0] * g * 0.42f)
            worldRoll(iClavicle, lean[1] * g)
            forward(base)
        }
        //a profundidade: perto, a mão vem para a frente e o cotovelo dobra; quanto mais longe na tela, mais ela fica do lado do ombro
        val iZ = iS * 3 + 2; aim(sc, wp[iZ] + BACK)
        val away = sqrt(sq(spot[0] - shoulderAt[0]) + sq(spot[1] - shoulderAt[1])); aim(sc, wp[iZ] + FRONT + (BACK - FRONT) * ease(away / FAR))
        wristFor(iS, sc.lift)
        //o que falta para o ombro parado alcançar é o quanto o tronco se inclina
        val room = (dist(wp, iS * 3, wp, iE * 3) + dist(wp, iE * 3, wp, iH * 3)) * REACHED
        leanTo[0] = (max(0f, dist(wrist, 0, shoulderAt, 0) - room) * 2.4f).coerceAtMost(0.24f)
        leanTo[1] = (0.9f * (spot[1] - shoulderAt[1]) + 0.05f).coerceIn(-0.12f, 0.32f)
        //a mão no mundo: o dedo na direção de [fwd], a palma para [palm]
        handTurn(handQ)
        //quase esticado o braço cede aos poucos: o cotovelo não estala no fim do alcance
        val arm = room / REACHED; val far = dist(wrist, 0, wp, iS * 3); val soft = arm * SOFT_FROM; val slack = arm - soft
        if (far > soft) { val k = (soft + slack * (1f - exp(-(far - soft) / slack))) / far; for (c in 0..2) wrist[c] = wp[iS * 3 + c] + (wrist[c] - wp[iS * 3 + c]) * k }
        for (c in 0..2) handP[c] = wp[iH * 3 + c] + (wrist[c] - wp[iH * 3 + c]) * g
        nlerp(wq, iH * 4, handQ, 0, g, rq2); rq2.copyInto(handQ)
        reach(0, g)
        bend(iIndex1, INDEX_1, g); bend(iIndex2, INDEX_2, g)
        for ((i, k) in curled) bend(i, k, g)
        for (n in 0..1) if (iThumb[n] >= 0) { for (c in 0..2) tmpA[c] = THUMB[c] * (1f + 0.14f * n); fromRotVec(tmpA, foreQ); nlerp(outQ, iThumb[n] * 4, foreQ, 0, g, rq2); rq2.copyInto(outQ, iThumb[n] * 4) }
        forward(base)
        for (c in 0..2) tmpA[c] = TIP_L[c]
        rotate(wq, iIndex2 * 4, tmpA, 0, tmpB, 0); for (c in 0..2) tipAt[c] = wp[iIndex2 * 3 + c] + tmpB[c]
    }

    /** o ponto do raio na profundidade [z] */
    private fun aim(sc: Scene, z: Float) { val u = (z - sc.eye[2]) / sc.ray[2]; for (c in 0..2) spot[c] = sc.eye[c] + sc.ray[c] * u }

    /** onde o punho fica para a ponta do dedo cair em [spot] (com a folga [lift]), e para onde a mão aponta */
    private fun wristFor(iS: Int, lift: Float) {
        for (c in 0..2) fwd[c] = spot[c] - wp[iS * 3 + c]
        unit(fwd)
        //aponta para o lado e um pouco para dentro do menu, que flutua logo atrás da mão
        fwd[0] = fwd[0] * 0.72f + 0.34f; fwd[1] = fwd[1] * 0.80f; fwd[2] = fwd[2] * 0.30f - 0.42f; unit(fwd)
        //palma para baixo, quase de frente para o menu
        palm[0] = 0.10f; palm[1] = -0.88f; palm[2] = -0.30f
        val d = palm[0] * fwd[0] + palm[1] * fwd[1] + palm[2] * fwd[2]; for (c in 0..2) palm[c] -= fwd[c] * d; unit(palm)
        handTurn(armQ); rotate(armQ, 0, toTip, 0, tmpA, 0)
        for (c in 0..2) wrist[c] = spot[c] - tmpA[c] - fwd[c] * lift
    }
    private fun unit(v: FloatArray) { val l = len(v).coerceAtLeast(1e-6f); for (c in 0..2) v[c] /= l }

    /** a mão com os dedos para [fwd] e a palma para [palm] (a palma dela fica na diagonal do osso) */
    private fun handTurn(o: FloatArray) {
        cross(palm, fwd, side)
        for (c in 0..2) { turnM[c] = palm[c] * CURL_Z - side[c] * CURL_X; turnM[4 + c] = fwd[c]; turnM[8 + c] = palm[c] * CURL_X + side[c] * CURL_Z }
        quatFrom(turnM, o, 0)
    }
    private val turnM = FloatArray(16).also { it[15] = 1f }
    /** dobra um dedo para dentro da palma */
    private fun bend(i: Int, angle: Float, g: Float) { if (i < 0) return; bendQ(angle, foreQ); nlerp(outQ, i * 4, foreQ, 0, g, rq2); rq2.copyInto(outQ, i * 4) }
    /** gira o osso em volta do eixo que sai da tela */
    private fun worldRoll(i: Int, ang: Float) {
        if (i < 0) return
        val p = parent[i]; tmpB[0] = 0f; tmpB[1] = 0f; tmpB[2] = 1f
        if (p >= 0) unrotate(wq, p * 4, tmpB, 0, tmpA, 0) else tmpB.copyInto(tmpA)
        for (c in 0..2) tmpA[c] *= ang
        fromRotVec(tmpA, rq); mul(rq, 0, outQ, i * 4, rq2, 0); rq2.copyInto(outQ, i * 4)
    }

    // ---------------- uma mão não entra na outra ----------------
    /** quanto as mãos estão sendo afastadas uma da outra (a direita anda metade, a esquerda a outra metade, para o lado contrário) */
    private val push = FloatArray(3)
    /** 1 = as mãos estão encostadas na animação (palmas juntas): na tela elas ficam encostadas do mesmo jeito, sem as molas abrirem uma fresta */
    private var hold = 0f
    private val heldP = Array(2) { FloatArray(3) }; private val heldQ = Array(2) { FloatArray(4) }
    private val besideP = FloatArray(3); private val besideQ = FloatArray(4)
    private val iTip = IntArray(4) { index(SIDES[it / 2] + "Fingers" + (it % 2 + 1)) }
    /** punho, palma e dedos de cada mão: na tela e como a animação desenhou */
    private val shownHand = Array(2) { FloatArray(PADS * 6) }
    private val drawnHand = Array(2) { FloatArray(PADS * 6) }
    private val awayShown = FloatArray(3); private val awayDrawn = FloatArray(3)

    private fun pads(k: Int, hand: FloatArray, q: FloatArray, elbowX: Float, elbowY: Float, elbowZ: Float, o: FloatArray, bend1: FloatArray, bend2: FloatArray) {
        //punho: os últimos 6 cm do antebraço
        val ex = elbowX - hand[0]; val ey = elbowY - hand[1]; val ez = elbowZ - hand[2]; val el = sqrt(ex * ex + ey * ey + ez * ez).coerceAtLeast(1e-5f)
        o[0] = hand[0] + ex / el * 0.06f; o[1] = hand[1] + ey / el * 0.06f; o[2] = hand[2] + ez / el * 0.06f
        for (c in 0..2) { o[3 + c] = hand[c]; o[6 + c] = hand[c] }
        val f1 = iTip[k * 2]; val f2 = iTip[k * 2 + 1]
        for (c in 0..2) tmpA[c] = showT[f1 * 3 + c] * scale
        rotate(q, 0, tmpA, 0, tmpB, 0); for (c in 0..2) { o[9 + c] = hand[c] + tmpB[c]; o[12 + c] = o[9 + c] }
        mul(q, 0, bend1, f1 * 4, rq, 0)
        for (c in 0..2) tmpA[c] = showT[f2 * 3 + c] * scale
        rotate(rq, 0, tmpA, 0, tmpB, 0); mul(rq, 0, bend2, f2 * 4, rq2, 0); rotate(rq2, 0, tmpA, 0, tmpC, 0)
        //o segundo osso tem quase o tamanho do primeiro
        for (c in 0..2) o[15 + c] = o[12 + c] + tmpB[c] + tmpC[c] * 0.8f
    }

    /** a menor folga entre as duas mãos (negativa = uma dentro da outra); [away] = da esquerda para a direita, tamanho 1; devolve também a distância em gapDist */
    private var gapDist = 0f
    private fun clearance(l: FloatArray, r: FloatArray, away: FloatArray): Float {
        var best = 9f
        for (i in 0 until PADS) for (j in 0 until PADS) {
            if (i == 0 && j == 0) continue
            val d = segments(l, i * 6, r, j * 6); val c = d - PAD_R[i] - PAD_R[j]
            if (c < best) { best = c; gapDist = d; for (n in 0..2) away[n] = if (d > 1e-5f) (onB[n] - onA[n]) / d else 0f }
        }
        return best
    }

    /** distância entre o segmento em [i] de a e o em [j] de b; onA e onB = os pontos mais perto */
    private fun segments(a: FloatArray, i: Int, b: FloatArray, j: Int): Float {
        var aa = 0f; var ee = 0f; var f = 0f; var cc = 0f; var bb = 0f
        for (c in 0..2) {
            val d1 = a[i + 3 + c] - a[i + c]; val d2 = b[j + 3 + c] - b[j + c]; val r = a[i + c] - b[j + c]
            aa += d1 * d1; ee += d2 * d2; f += d2 * r; cc += d1 * r; bb += d1 * d2
        }
        val den = aa * ee - bb * bb
        var u = if (den > 1e-12f) ((bb * f - cc * ee) / den).coerceIn(0f, 1f) else 0f
        var v = (bb * u + f) / max(ee, 1e-9f)
        if (v < 0f) { v = 0f; u = (-cc / max(aa, 1e-9f)).coerceIn(0f, 1f) } else if (v > 1f) { v = 1f; u = ((bb - cc) / max(aa, 1e-9f)).coerceIn(0f, 1f) }
        for (c in 0..2) { onA[c] = a[i + c] + (a[i + 3 + c] - a[i + c]) * u; onB[c] = b[j + c] + (b[j + 3 + c] - b[j + c]) * v }
        return dist(onA, 0, onB, 0)
    }

    /**
     * Na animação as mãos no máximo se encostam. O que as molas, o balanço ou a passagem de uma animação para outra puserem a mais
     * é desfeito aqui: as duas se afastam pelo lado em que a animação as desenhou, macio, dobrando os braços.
     */
    private fun handsApart(dt: Float): Boolean {
        val (sL, eL, hL) = armBones[0]; val (sR, eR, hR) = armBones[1]
        if (sL < 0 || sR < 0 || eL < 0 || eR < 0 || hL < 0 || hR < 0 || iTip.any { it < 0 } || handPath[0].isEmpty() || handPath[0][0] != handPath[1][0]) return false
        var want = 0f; var touch = 0f; var loose = false
        if (dist(wp, hL * 3, wp, hR * 3) < 0.34f) {
            for (k in 0..1) {
                val (_, e, h) = armBones[k]
                for (c in 0..2) handP[c] = wp[h * 3 + c]; for (c in 0..3) handQ[c] = wq[h * 4 + c]
                pads(k, handP, handQ, wp[e * 3], wp[e * 3 + 1], wp[e * 3 + 2], shownHand[k], outQ, outQ)
                //as mesmas mãos como a animação deste instante desenhou, no lugar em que o quadril está
                val root = handPath[k][0]
                for (c in 0..3) handQ[c] = wq[root * 4 + c]; for (c in 0..2) handP[c] = wp[root * 3 + c]
                for ((n, i) in handPath[k].withIndex()) {
                    if (n == 0) continue
                    if (i == h) for (c in 0..2) elbow[c] = handP[c]
                    for (c in 0..2) tmpA[c] = inT[i * 3 + c] * scale
                    rotate(handQ, 0, tmpA, 0, tmpB, 0); for (c in 0..2) handP[c] += tmpB[c]
                    mul(handQ, 0, inQ, i * 4, rq2, 0); rq2.copyInto(handQ)
                }
                pads(k, handP, handQ, elbow[0], elbow[1], elbow[2], drawnHand[k], inQ, inQ)
                handP.copyInto(heldP[k]); handQ.copyInto(heldQ[k])
            }
            val drawn = clearance(drawnHand[0], drawnHand[1], awayDrawn); val near = gapDist
            val shown = clearance(shownHand[0], shownHand[1], awayShown); val d = gapDist
            val same = awayShown[0] * awayDrawn[0] + awayShown[1] * awayDrawn[1] + awayShown[2] * awayDrawn[2]
            //já trocaram de lado: o caminho de volta passa pela mão inteira
            val crossed = same < -0.2f && near < 0.12f && drawn < 0.06f
            val need = if (crossed) d + d - shown + min(drawn, 0f) else min(drawn, 0f) - shown
            if (need > 0f) { want = min(need, 0.08f); if (crossed || d < 0.004f) awayDrawn.copyInto(awayShown) }
            //como a direita está em relação à esquerda na animação, e quanto isso está longe do que aparece na tela
            for (c in 0..2) tmpA[c] = heldP[1][c] - heldP[0][c]
            unrotate(heldQ[0], 0, tmpA, 0, tmpC, 0)
            //outra animação (ou as mãos se abrindo depressa): solta como estava, sem puxar para o jeito novo
            loose = hold >= 0.02f && dist(tmpC, 0, besideP, 0) > 0.025f
            if (!loose) { tmpC.copyInto(besideP); conj(heldQ[0], 0, rq); mul(rq, 0, heldQ[1], 0, besideQ, 0) }
            rotate(wq, hL * 4, besideP, 0, tmpB, 0); var off = 0f
            for (c in 0..2) off += sq(wp[hR * 3 + c] - wp[hL * 3 + c] - tmpB[c])
            if (!loose) touch = ease((0.004f - drawn) / 0.012f) * ease((0.16f - sqrt(off)) / 0.09f)
        }
        val was = len(push)
        hold += (touch - hold) * (1f - exp(-dt * (if (touch > hold) 28f else if (loose) 40f else 16f))); if (touch <= 0f && hold < 0.004f) hold = 0f
        if (want <= 0f && was < 2e-4f && hold <= 0f) { push.fill(0f); return false }
        val k = 1f - exp(-dt * (if (want > was) 42f else 14f))
        for (c in 0..2) push[c] += ((if (want > 0f) awayShown[c] * want else 0f) - push[c]) * k
        for (side in 0..1) {
            val h = armBones[side][2]; val sign = if (side == 0) -0.5f else 0.5f
            for (c in 0..2) heldP[side][c] = wp[h * 3 + c] + push[c] * sign; for (c in 0..3) heldQ[side][c] = wq[h * 4 + c]
        }
        if (hold > 0f) {
            //cada mão cede metade: a rotação do meio, e as duas em volta do ponto em que já estão
            conj(besideQ, 0, rq); mul(heldQ[1], 0, rq, 0, rq2, 0); nlerp(heldQ[0], 0, rq2, 0, 0.5f, foreQ)
            rotate(foreQ, 0, besideP, 0, tmpB, 0); mul(foreQ, 0, besideQ, 0, armQ, 0)
            for (c in 0..2) {
                val mid = (heldP[0][c] + heldP[1][c]) / 2f
                heldP[0][c] += (mid - tmpB[c] / 2f - heldP[0][c]) * hold; heldP[1][c] += (mid + tmpB[c] / 2f - heldP[1][c]) * hold
            }
            nlerp(heldQ[0], 0, foreQ, 0, hold, rq); rq.copyInto(heldQ[0]); nlerp(heldQ[1], 0, armQ, 0, hold, rq); rq.copyInto(heldQ[1])
            for (f in iTip) { nlerp(outQ, f * 4, inQ, f * 4, hold, rq); rq.copyInto(outQ, f * 4) }
        }
        for (side in 0..1) { heldP[side].copyInto(handP); heldQ[side].copyInto(handQ); reach(side) }
        return true
    }

    /** posições e rotações no mundo de todos os ossos */
    private fun forward(base: FloatArray) {
        scale = colLen(base, 0)
        quatFrom(base, rq2, 0)
        for (i in 0 until count) {
            val p = parent[i]
            for (c in 0..2) tmpA[c] = showT[i * 3 + c] * scale
            if (p < 0) {
                rotate(rq2, 0, tmpA, 0, tmpB, 0); for (c in 0..2) wp[i * 3 + c] = base[12 + c] + tmpB[c]
                mul(rq2, 0, outQ, i * 4, wq, i * 4)
            } else {
                rotate(wq, p * 4, tmpA, 0, tmpB, 0); for (c in 0..2) wp[i * 3 + c] = wp[p * 3 + c] + tmpB[c]
                mul(wq, p * 4, outQ, i * 4, wq, i * 4)
            }
        }
    }

    // ---------------- simulação das cadeias ----------------
    private fun updateCapsules() {
        for (cp in capsules) for (c in 0..2) { cp.pa[c] = wp[cp.a * 3 + c]; cp.pb[c] = wp[cp.b * 3 + c] }
        for (cp in capsules) if (cp.up != 0f) {
            tmpB[0] = 0f; tmpB[1] = cp.up; tmpB[2] = -0.01f
            //o "pra cima" da cabeça na pose de repouso, girado com ela
            if (simReady) { unrotate(wq0, cp.a * 4, tmpB, 0, tmpC, 0); rotate(wq, cp.a * 4, tmpC, 0, tmpB, 0) }
            for (c in 0..2) { cp.pa[c] += tmpB[c]; cp.pb[c] = cp.pa[c] }
        }
    }

    private fun capDist(cp: Capsule, p: FloatArray, o: Int): Float {
        closest(cp, p, o); return sqrt(sq(p[o] - tmpB[0]) + sq(p[o + 1] - tmpB[1]) + sq(p[o + 2] - tmpB[2]))
    }
    private fun closest(cp: Capsule, p: FloatArray, o: Int) {
        val dx = cp.pb[0] - cp.pa[0]; val dy = cp.pb[1] - cp.pa[1]; val dz = cp.pb[2] - cp.pa[2]
        val l2 = dx * dx + dy * dy + dz * dz
        val u = if (l2 < 1e-8f) 0f else (((p[o] - cp.pa[0]) * dx + (p[o + 1] - cp.pa[1]) * dy + (p[o + 2] - cp.pa[2]) * dz) / l2).coerceIn(0f, 1f)
        tmpB[0] = cp.pa[0] + dx * u; tmpB[1] = cp.pa[1] + dy * u; tmpB[2] = cp.pa[2] + dz * u
    }

    private val pq = FloatArray(4); private val pp = FloatArray(3)
    private val goal = FloatArray(3); private val cdir = FloatArray(3); private val piv = FloatArray(3); private val cur = FloatArray(3)
    private val legA = FloatArray(3); private val legB = FloatArray(3); private val old = FloatArray(3); private val yawQ = FloatArray(4)

    private fun simulate(dt: Float, sc: Scene) {
        if (chains.isEmpty()) return
        val first = !simReady
        if (first) { simReady = true }
        updateCapsules()
        if (!first && sc.yawStep != 0f) for (ch in chains) if (ch.kind.spin > 0f) turn(ch, sc.yawStep * DEG * ch.kind.spin, sc.yawX, sc.yawZ)
        updateHands()
        if (cloth.isNotEmpty()) { skinBody(); if (first) { skinB.copyInto(skinA); sideB.copyInto(sideA) } }
        val steps = if (first) 1 else max(1, ceil(dt * 140f).toInt())
        val h = dt / steps
        for (st in 1..steps) {
            val f = st.toFloat() / steps
            for (ch in chains) stepChain(ch, h, f, first, sc, time - dt + h * st)
            if (!first) for (ch in chains) { val nx = ch.ringNext ?: continue; ring(ch, nx) }
            if (!first && !sc.onSofa) drape(f, dt)
        }
        if (cloth.isNotEmpty()) { skinB.copyInto(skinA); sideB.copyInto(sideA) }
        //guarda o pai deste quadro para interpolar no próximo
        for (ch in chains) {
            val p = parent[ch.nodes[0]]
            for (c in 0..2) ch.parentPrevP[c] = wp[p * 3 + c]
            for (c in 0..3) ch.parentPrevQ[c] = wq[p * 4 + c]
        }
        for (ch in chains) writeChain(ch)
    }

    /** leva a cadeia junto com o giro do corpo (só o que sobra vira inércia) */
    private fun turn(ch: Chain, a: Float, x0: Float, z0: Float) {
        val c = cos(a); val s = sin(a)
        fun pt(p: FloatArray, o: Int) { val x = p[o] - x0; val z = p[o + 2] - z0; p[o] = c * x + s * z + x0; p[o + 2] = -s * x + c * z + z0 }
        fun vec(p: FloatArray, o: Int) { val x = p[o]; val z = p[o + 2]; p[o] = c * x + s * z; p[o + 2] = -s * x + c * z }
        for (k in 0 until ch.n) { pt(ch.x, k * 3); pt(ch.goalPrev, k * 3); vec(ch.v, k * 3) }
        pt(ch.parentPrevP, 0)
        rq[0] = 0f; rq[1] = sin(a * .5f); rq[2] = 0f; rq[3] = cos(a * .5f)
        mul(rq, 0, ch.parentPrevQ, 0, rq2, 0); rq2.copyInto(ch.parentPrevQ)
    }

    // mãos: pulso, nós dos dedos, meio e pontas (as fitas laterais encostam nelas em vez de atravessar)
    private val handBones = Array(2) { k -> intArrayOf(index(SIDES[k] + "Hand"), index(SIDES[k] + "Fingers1"), index(SIDES[k] + "Fingers2"), index(SIDES[k] + "Index1"), index(SIDES[k] + "Index2")) }
    private val hands = Array(2) { FloatArray(7 * 3) }
    private val lateral = FloatArray(3); private val depth = FloatArray(3)
    private fun updateHands() {
        if (iHips < 0) return
        bodyYaw(iHips, wq, iHips * 4)
        tmpA[0] = 1f; tmpA[1] = 0f; tmpA[2] = 0f; rotate(yawQ, 0, tmpA, 0, lateral, 0)
        tmpA[0] = 0f; tmpA[2] = 1f; rotate(yawQ, 0, tmpA, 0, depth, 0)
        for (k in 0..1) {
            val b = handBones[k]; val h = hands[k]; if (b.any { it < 0 }) continue
            for (j in 0..4) for (c in 0..2) h[j * 3 + c] = wp[b[j] * 3 + c]
            //pontas: seguem a última falange
            for (c in 0..2) { h[15 + c] = h[6 + c] + (h[6 + c] - h[3 + c]) * 1.5f; h[18 + c] = h[12 + c] + (h[12 + c] - h[9 + c]) * 1.5f }
        }
    }

    /** quanto o ponto [p] da fita passou do lado de dentro da mão (0 = não encosta) */
    private fun handOver(ch: Chain, px: Float, py: Float, pz: Float): Float {
        val k = if (ch.right) 1 else 0; val h = hands[k]; val sg = if (ch.right) -1f else 1f
        if (handBones[k].any { it < 0 }) return 0f
        val hx = wp[iHips * 3]; val hz = wp[iHips * 3 + 2]
        fun lat(x: Float, z: Float) = sg * ((x - hx) * lateral[0] + (z - hz) * lateral[2])
        fun dep(x: Float, z: Float) = (x - hx) * depth[0] + (z - hz) * depth[2]
        val span = piv[1] - py; if (span < 0.004f) return 0f
        val lp = lat(piv[0], piv[2]); val lx = lat(px, pz); val dz = dep(px, pz)
        var need = 0f
        for (j in 0..6) {
            val u = (piv[1] - h[j * 3 + 1]) / span
            //perto das bordas a mão entra e sai aos poucos
            val wy = ((u + 0.45f) / 0.35f).coerceIn(0f, 1f) * ((1.7f - u) / 0.4f).coerceIn(0f, 1f); if (wy <= 0f) continue
            val lh = lat(h[j * 3], h[j * 3 + 2]); if (lh < 0.07f) continue
            val wz = 1f - ((abs(dep(h[j * 3], h[j * 3 + 2]) - dz) - ch.handDepth) / 0.05f).coerceIn(0f, 1f); if (wz <= 0f) continue
            val over = lp + (lx - lp) * u.coerceIn(0f, 1.2f) - (lh - HAND_GAP)
            //mão bem pra dentro (na cintura, por exemplo): a fita passa por fora dela, não é puxada pro corpo
            val deep = 1f - ((over - 0.055f) / 0.045f).coerceIn(0f, 1f)
            if (over > 0f) need = max(need, over / u.coerceIn(0.45f, 1f) * wy * wz * deep)
        }
        return min(need, 0.12f)
    }

    /** a fita (superfície que se estende para a frente e para trás) fica do lado de dentro da mão: o repouso dela cede macio */
    private fun handPress(ch: Chain, s: Int, L: Float, h: Float) {
        val need = handOver(ch, piv[0] + goal[0] * L, piv[1] + goal[1] * L, piv[2] + goal[2] * L)
        ch.press[s] += (need - ch.press[s]) * (1f - exp(-h * (if (need > ch.press[s]) 26f else 9f)))
        if (ch.press[s] < 1e-4f) return
        val m = ch.press[s] / L * (if (ch.right) -1f else 1f)
        goal[0] -= lateral[0] * m; goal[2] -= lateral[2] * m
        val l = max(1e-5f, len(goal)); for (c in 0..2) goal[c] /= l
    }

    /** o que sobrar (a fita ainda vindo com embalo) sai pela posição, sem virar impulso */
    private fun handPush(ch: Chain, o: Int, h: Float) {
        val need = handOver(ch, ch.x[o], ch.x[o + 1], ch.x[o + 2]); if (need <= 0f) return
        val sg = if (ch.right) -1f else 1f; val m = min(need * 0.16f, h * 0.55f) * sg
        ch.x[o] -= lateral[0] * m; ch.x[o + 2] -= lateral[2] * m
        val out = (ch.v[o] * lateral[0] + ch.v[o + 2] * lateral[2]) * sg
        if (out > 0f) { ch.v[o] -= lateral[0] * out * sg * 0.3f; ch.v[o + 2] -= lateral[2] * out * sg * 0.3f }
    }

    /**
     * direção de repouso do segmento [s] com o pai na rotação pq: presa ao pai, puxada pela gravidade ou levada pelas coxas.
     * Na parte de trás da saia as coxas só empurram para fora: quando elas vão para a frente (pulo), o pano de trás pende do quadril
     * em vez de ser puxado para dentro. [free]: 0 na poltrona, 1 em pé.
     */
    private fun goalDir(ch: Chain, s: Int, free: Float) {
        rotate(pq, 0, ch.dirP, s * 3, cdir, 0)
        val k = ch.kind
        if (ch.skirt && iLegL >= 0) {
            rotate(wq, iLegL * 4, ch.dirL, s * 3, legA, 0); rotate(wq, iLegR * 4, ch.dirR, s * 3, legB, 0)
            val w = ch.side
            for (c in 0..2) legA[c] = legA[c] * w + legB[c] * (1 - w)
            val back = ch.back * free
            if (free > 0f) backward(ch)
            if (back > 0f) {
                rotate(yawQ, 0, ch.dirW, s * 3, legB, 0)
                val pull = (legA[0] - legB[0]) * away[0] + (legA[2] - legB[2]) * away[2]
                if (pull < 0f) { legA[0] -= away[0] * pull * back; legA[2] -= away[2] * pull * back; val l = max(1e-5f, len(legA)); for (c in 0..2) legA[c] /= l }
            }
            for (c in 0..2) goal[c] = cdir[c] * 0.22f + legA[c] * 0.78f
        } else {
            //como ficaria com o corpo reto (só girado de lado): é para onde o peso puxa
            rotate(yawQ, 0, ch.dirW, s * 3, legA, 0)
            for (c in 0..2) goal[c] = cdir[c] * (1 - k.hang) + legA[c] * k.hang
        }
        val l = max(1e-5f, len(goal)); for (c in 0..2) goal[c] /= l
        if (k.loft > 0f && abs(air) > 0.05f) {
            //o ar passando por ela no pulo: caindo levanta (e abre) o tecido e o cabelo, subindo gruda um pouco
            val axis = (if (k.head) iHead else iHips) * 3
            val ox = piv[0] - wp[axis]; val oz = piv[2] - wp[axis + 2]; val ol = sqrt(ox * ox + oz * oz).coerceAtLeast(1e-4f)
            val much = if (k.calm) 0.30f + 0.70f * fly else 1f
            val up = (if (air < 0f) -air else -0.45f * air) * much; val out = k.flare * abs(air) * much
            goal[0] += ox / ol * out; goal[1] += k.loft * up; goal[2] += oz / ol * out
            val n = max(1e-5f, len(goal)); for (c in 0..2) goal[c] /= n
        }
        //no ar os lados e a parte de trás abrem junto com a da frente, até onde a saia ainda cobre ela
        if (free > 0f && ch.opens > 0f) {
            val open = ch.opens * free * aloft * (OPEN_FLOAT * drift + OPEN_FALL * max(0f, -air)); if (open < 0.01f) return
            goal[0] += away[0] * open; goal[2] += away[2] * open
            val n = max(1e-5f, len(goal)); for (c in 0..2) goal[c] /= n
            modest(ch, goal, 1f)
        }
    }

    /** a parte de trás da saia nunca passa do ângulo em que ainda cobre ela: [d] volta para baixo na fração [k] do que passou */
    private fun modest(ch: Chain, d: FloatArray, k: Float): Boolean {
        val r = ch.nodes[0] * 3; val h = iHips * 3
        val x = wp[r] - wp[h]; val z = wp[r + 2] - wp[h + 2]; val l = sqrt(x * x + z * z).coerceAtLeast(1e-4f)
        val out = (d[0] * x + d[2] * z) / l; val most = OPEN_MAX + (1f - ch.back) * 0.45f
        val over = atan2(out, -d[1]) - most; if (over <= 0f || out <= 0f) return false
        //gira em volta do eixo que passa de lado pelo gomo
        val a = over * k; val c = cos(a); val s = sin(a); val no = out * c + d[1] * s; val ny = d[1] * c - out * s
        d[0] += (no - out) * x / l; d[2] += (no - out) * z / l; d[1] = ny
        return true
    }

    /** onde o pedaço estaria se a peça fosse dura, e o osso em que ela está presa */
    private val fixed = FloatArray(3)
    private val baseQ = FloatArray(4)
    private val aside = FloatArray(3); private val headP = FloatArray(3)
    /** a direção [d] não passa de [most] radianos de [fixed]: volta na fração [k] do que passou. O fim do caminho freia, não bate */
    private fun within(d: FloatArray, most: Float, k: Float): Boolean {
        val dot = (d[0] * fixed[0] + d[1] * fixed[1] + d[2] * fixed[2]).coerceIn(-1f, 1f); val an = acos(dot); val free = most * 0.55f
        if (an <= free) return false
        val room = most - free; val to = an + (free + room * (1f - exp(-(an - free) / room)) - an) * k
        val sn = sin(an); if (sn < 1e-4f) return false
        val ka = sin(an - to) / sn; val kb = sin(to) / sn
        for (c in 0..2) d[c] = fixed[c] * ka + d[c] * kb
        val l = max(1e-5f, len(d)); for (c in 0..2) d[c] /= l
        return true
    }

    /** para onde a parte de trás da saia abre: para trás dela e um pouco para fora (os gomos vão juntos, sem esticar o pano) */
    private val away = FloatArray(3)
    private fun backward(ch: Chain) {
        val r = ch.nodes[0] * 3; val h = iHips * 3
        var x = wp[r] - wp[h]; var z = wp[r + 2] - wp[h + 2]; var l = sqrt(x * x + z * z).coerceAtLeast(1e-4f); x /= l; z /= l
        val b = 0.65f * ch.back; x = x * (1 - b) - depth[0] * b; z = z * (1 - b) - depth[2] * b; l = sqrt(x * x + z * z).coerceAtLeast(1e-4f); away[0] = x / l; away[2] = z / l
    }

    /** velocidade para cima do quadril (m/s), suavizada */
    private var air = 0f
    /** quanto o pano está sem peso (0 = normal, 1 = flutua), que é o que acontece no alto do pulo */
    private var drift = 0f
    /** 1 = os pés saíram do chão. Agachar ou abaixar rápido não levanta a saia, só o pulo */
    private var aloft = 0f
    /** quanto o cabelo está solto: 1 = no ar, e depois do pouso ele ainda desce sozinho antes de se aquietar */
    private var fly = 0f
    /** quanto a saia já está livre da poltrona */
    private var loose = 0f
    private var hipsY = 0f
    private fun airflow(dt: Float, onSofa: Boolean) {
        val y = if (iHips >= 0) wp[iHips * 3 + 1] else 0f
        val v = if (frames == 0) 0f else ((y - hipsY) / dt).coerceIn(-2.2f, 2.2f)
        hipsY = y; val was = air; air += (v - air) * (1f - exp(-dt * 34f)); if (frames == 0) air = 0f
        val fall = if (frames == 0) 0f else ((was - air) / dt)
        drift += (((fall - 2.5f) / 4f).coerceIn(0f, 1f) - drift) * (1f - exp(-dt * 16f)); if (frames == 0) drift = 0f
        val high = if (iHips >= 0 && !onSofa) ((y - wp0[iHips * 3 + 1] - 0.005f) / 0.03f).coerceIn(0f, 1f) else 0f
        aloft += (high - aloft) * (1f - exp(-dt * (if (high > aloft) 30f else 12f))); if (frames == 0) aloft = 0f
        fly += (aloft - fly) * (1f - exp(-dt * (if (aloft > fly) 40f else 3.4f))); if (frames == 0) fly = 0f
        loose = if (onSofa) 0f else if (frames == 0) 1f else loose + (1f - loose) * (1f - exp(-dt * 6f))
    }

    private fun bodyYaw(node: Int, qa: FloatArray, qo: Int) {
        //giro em volta do Y do mundo desde o repouso
        conj(wq0, node * 4, rq); mul(qa, qo, rq, 0, rq2, 0)
        val n = sqrt(rq2[1] * rq2[1] + rq2[3] * rq2[3])
        if (n < 1e-4f) { yawQ[0] = 0f; yawQ[1] = 0f; yawQ[2] = 0f; yawQ[3] = 1f } else { yawQ[0] = 0f; yawQ[1] = rq2[1] / n; yawQ[2] = 0f; yawQ[3] = rq2[3] / n }
    }

    private fun stepChain(ch: Chain, h: Float, f: Float, first: Boolean, sc: Scene, t: Float) {
        val root = parent[ch.nodes[0]]; val k = ch.kind
        if (first) { for (c in 0..2) pp[c] = wp[root * 3 + c]; for (c in 0..3) pq[c] = wq[root * 4 + c] }
        else {
            for (c in 0..2) pp[c] = ch.parentPrevP[c] + (wp[root * 3 + c] - ch.parentPrevP[c]) * f
            nlerp(ch.parentPrevQ, 0, wq, root * 4, f, pq)
        }
        bodyYaw(root, pq, 0)
        val easy = if (k.calm) 1f - fly else 0f
        if (k.calm) pq.copyInto(baseQ)
        if (k.face) { rotate(baseQ, 0, ch.asideB, 0, aside, 0); pp.copyInto(headP) }
        for (s in 0 until ch.n) {
            val node = ch.nodes[s]; val o = s * 3; val L = ch.len[s]
            for (c in 0..2) tmpA[c] = restT[node * 3 + c] * scale
            rotate(pq, 0, tmpA, 0, tmpB, 0); for (c in 0..2) piv[c] = pp[c] + tmpB[c]
            goalDir(ch, s, if (sc.onSofa) 0f else loose)
            if (ch.hand && !sc.onSofa) handPress(ch, s, L, h)
            val span = if (k.calm) { rotate(baseQ, 0, ch.dirB, s * 3, fixed, 0); CALM_SPAN[min(s, 2)] + fly * 2.4f } else 0f
            if (k.face && fly > 0.01f) { for (c in 0..2) goal[c] += aside[c] * ASIDE_PULL * fly; val l = max(1e-5f, len(goal)); for (c in 0..2) goal[c] /= l }
            if (k.calm) within(goal, span * 0.8f, 1f)
            if (first) { for (c in 0..2) { ch.x[o + c] = piv[c] + goal[c] * L; ch.v[o + c] = 0f; ch.goalPrev[o + c] = ch.x[o + c] } }
            else {
                val u = if (ch.n == 1) 0f else s.toFloat() / (ch.n - 1)
                val w = (k.hz + (k.hzTip - k.hz) * u) * TAU; val d = 2 * (k.damping + easy * CALM_DAMP) * w
                //vento: onda que desce pela mecha, com rajadas lentas
                val ph = ch.phase - s * 0.75f
                val gust = 0.65f + 0.35f * sin(t * 0.37f + 1.3f) + 0.25f * sin(t * 0.83f + ch.phase * 0.3f)
                val amp = k.wind * (1f - 0.45f * easy) * sc.wind * w * w * L * gust * (0.7f + 0.5f * u)
                val wx = amp * (sin(t * 1.55f + ph) + 0.40f * sin(t * 3.1f + ph * 1.7f)); val wz = amp * 0.7f * (sin(t * 1.2f + ph * 1.3f) + 0.35f * sin(t * 2.6f + ph))
                for (c in 0..2) {
                    old[c] = ch.x[o + c]
                    val gp = piv[c] + goal[c] * L; val gv = (gp - ch.goalPrev[o + c]) / h; ch.goalPrev[o + c] = gp
                    val a = w * w * (gp - old[c]) - d * (ch.v[o + c] - ((if (c == 1) k.rise else k.carry).let { it + (CALM_CARRY - it) * easy }) * gv) + (if (c == 0) wx else if (c == 2) wz else 0f)
                    ch.v[o + c] += a * h
                    ch.x[o + c] = old[c] + ch.v[o + c] * h
                }
                limitLen(ch.x, o, L)
                //a velocidade sai daqui: as correções abaixo só empurram a posição, não viram impulso
                for (c in 0..2) ch.v[o + c] = ((ch.x[o + c] - old[c]) / h).coerceIn(-2.6f, 2.6f)
                if (k.head || k.legs) for (ci in capsules.indices) {
                    val cp = capsules[ci]; if (!((cp.head && k.head) || (cp.legs && k.legs))) continue
                    val r = ch.reach[s][ci]; closest(cp, ch.x, o)
                    var dx = ch.x[o] - tmpB[0]; var dy = ch.x[o + 1] - tmpB[1]; var dz = ch.x[o + 2] - tmpB[2]
                    val dd = sqrt(dx * dx + dy * dy + dz * dz)
                    if (dd >= r) continue
                    //sai sempre pelo lado do repouso (se fosse só pela posição, a ponta podia trocar de lado de uma vez)
                    val ex = piv[0] + goal[0] * L - tmpB[0]; val ey = piv[1] + goal[1] * L - tmpB[1]; val ez = piv[2] + goal[2] * L - tmpB[2]
                    val el = sqrt(ex * ex + ey * ey + ez * ez).coerceAtLeast(1e-5f)
                    dx = dx / r + ex / el; dy = dy / r + ey / el; dz = dz / r + ez / el
                    val nl = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f); val push = (r - dd) * SOFT / nl
                    ch.x[o] += dx * push; ch.x[o + 1] += dy * push; ch.x[o + 2] += dz * push
                    dx /= nl; dy /= nl; dz /= nl
                    val into = ch.v[o] * dx + ch.v[o + 1] * dy + ch.v[o + 2] * dz
                    if (into < 0f) { ch.v[o] -= dx * into; ch.v[o + 1] -= dy * into; ch.v[o + 2] -= dz * into }
                }
                if (ch.hand && !sc.onSofa) handPush(ch, o, h)
                if (k.sofa && sc.onSofa && sofa(ch.x, o)) for (c in 0..2) ch.v[o + c] *= 0.8f
                limitLen(ch.x, o, L)
                //limite do balanço em volta do repouso
                for (c in 0..2) cur[c] = (ch.x[o + c] - piv[c]) / L
                val dot = (cur[0] * goal[0] + cur[1] * goal[1] + cur[2] * goal[2]).coerceIn(-1f, 1f); val an = acos(dot)
                if (an > k.maxAngle && !(k.sofa && sc.onSofa)) {
                    val sn = sin(an).coerceAtLeast(1e-4f); val b = 1f + (k.maxAngle / an - 1f) * SOFT
                    val ka = sin((1 - b) * an) / sn; val kb = sin(b * an) / sn
                    for (c in 0..2) cur[c] = goal[c] * ka + cur[c] * kb
                    val l = max(1e-5f, len(cur)); for (c in 0..2) ch.x[o + c] = piv[c] + cur[c] / l * L
                    for (c in 0..2) ch.v[o + c] *= 0.93f
                }
                if (k.calm) {
                    for (c in 0..2) cur[c] = (ch.x[o + c] - piv[c]) / L
                    if (within(cur, span, 0.4f)) for (c in 0..2) { ch.x[o + c] = piv[c] + cur[c] * L; ch.v[o + c] *= 0.94f }
                }
                if (k.face) {
                    //do lado do rosto dela, e no ar um pouco mais para fora
                    val least = (ch.asideAt[s] - 0.008f) * (1f - fly) + ASIDE_AIR * fly
                    val at = (ch.x[o] - headP[0]) * aside[0] + (ch.x[o + 1] - headP[1]) * aside[1] + (ch.x[o + 2] - headP[2]) * aside[2]
                    if (at < least) {
                        val into = min(0f, ch.v[o] * aside[0] + ch.v[o + 1] * aside[1] + ch.v[o + 2] * aside[2])
                        for (c in 0..2) { ch.x[o + c] += aside[c] * (least - at) * 0.4f; ch.v[o + c] -= aside[c] * into * 0.6f }
                    }
                }
                if (ch.opens > 0f && !sc.onSofa) {
                    for (c in 0..2) cur[c] = (ch.x[o + c] - piv[c]) / L
                    if (modest(ch, cur, SOFT)) for (c in 0..2) { val n = piv[c] + cur[c] * L; ch.v[o + c] += (n - ch.x[o + c]) / h * 0.5f; ch.x[o + c] = n }
                }
            }
            advance(ch, s)
        }
    }

    private fun limitLen(x: FloatArray, o: Int, L: Float) {
        for (c in 0..2) cur[c] = x[o + c] - piv[c]
        val l = max(1e-5f, len(cur)); for (c in 0..2) x[o + c] = piv[c] + cur[c] / l * L
    }

    /** o segmento vira o pai do próximo: posição e rotação dele */
    private fun advance(ch: Chain, s: Int) {
        val node = ch.nodes[s]
        rotate(pq, 0, ch.dirP, s * 3, cdir, 0)
        for (c in 0..2) cur[c] = ch.x[s * 3 + c] - piv[c]
        val l = max(1e-5f, len(cur)); for (c in 0..2) cur[c] /= l
        between(cdir, cur, rq)
        mul(pq, 0, restQ, node * 4, rq2, 0); mul(rq, 0, rq2, 0, pq, 0); norm(pq, 0)
        for (c in 0..2) pp[c] = piv[c]
    }

    /** gomos vizinhos da saia: nem amassam nem abrem demais */
    private fun ring(a: Chain, b: Chain) {
        for (s in 0 until min(a.n, b.n)) {
            val o = s * 3; val r = a.ringLen[s]; val d = dist(a.x, o, b.x, o); if (d < 1e-5f) continue
            val want = d.coerceIn(r * 0.72f, r * (1.22f + 0.34f * aloft)); if (want == d) continue
            val g = (d - want) / d * 0.35f
            for (c in 0..2) { val e = (b.x[o + c] - a.x[o + c]) * g; a.x[o + c] += e; b.x[o + c] -= e }
        }
    }

    // ---------------- a saia por cima do corpo ----------------
    /** os gomos da saia em volta do quadril, na ordem do ângulo; cada um para fora em (outX, outZ), no espaço do quadril em repouso */
    private var cloth: Array<Chain> = emptyArray()
    private var outX = FloatArray(0); private var outZ = FloatArray(0)
    /** para cada gomo: raiz, meio e barra como (distância do eixo do quadril, altura) */
    private var clothR = FloatArray(0); private var clothY = FloatArray(0)
    /** o corpo por baixo, no espaço do quadril: neste quadro e no anterior */
    private var skinA = FloatArray(0); private var skinB = FloatArray(0)
    /** o mesmo para as abas dos lados: a aba de cada lado, os pontos da coxa por baixo dela e onde os nós dela ficam em repouso (para o lado) */
    private var flaps: Array<Chain> = emptyArray()
    private var sideA = FloatArray(0); private var sideB = FloatArray(0); private val flapRest = FloatArray(4); private val flapY = FloatArray(6)
    private val flapX = FloatArray(4); private val flapWas = FloatArray(4)
    /** a que distância da linha das molas o corpo pode chegar em cada ponto */
    private var skinGap = FloatArray(0)
    private val hipQ = FloatArray(4); private var clothWas = FloatArray(0)
    private val moveL = FloatArray(4); private val moveR = FloatArray(4); private val offL = FloatArray(3); private val offR = FloatArray(3)

    private fun buildDrape(sk: List<Chain>) {
        val order = sk.sortedBy { ch -> val a = angle(wp[ch.nodes[0] * 3] - wp[iHips * 3], wp[ch.nodes[0] * 3 + 2] - wp[iHips * 3 + 2]); if (a > TAU - 0.01f) 0f else a }
        val k = order.size; outX = FloatArray(k); outZ = FloatArray(k); clothR = FloatArray(k * 3); clothY = FloatArray(k * 3); clothWas = FloatArray(k * 3)
        for ((i, ch) in order.withIndex()) {
            //os gomos nascem igualmente espaçados
            outX[i] = sin(TAU * i / k); outZ[i] = cos(TAU * i / k)
            val a = angle(wp[ch.nodes[0] * 3] - wp[iHips * 3], wp[ch.nodes[0] * 3 + 2] - wp[iHips * 3 + 2])
            if (abs(sin((a - TAU * i / k) / 2f)) > 0.05f) return
        }
        val b = CompanionBody.points; val n = b.size / CompanionBody.STRIDE
        skinA = FloatArray(n * 3); skinB = FloatArray(n * 3)
        skinGap = FloatArray(n) { j -> val o = j * CompanionBody.STRIDE; b[o + 5] + min(b[o + 6] * 0.8f, CLOTH_GAP) }
        cloth = order.toTypedArray()
        val fl = listOf("FinL_0", "FinR_0").mapNotNull { n -> chains.find { names[it.nodes[0]] == n && it.n == 2 && parent[it.nodes[0]] == iHips } }
        if (fl.size < 2) return
        for ((i, ch) in fl.withIndex()) for (s in 0..2) {
            if (s > 0) flapRest[i * 2 + s - 1] = (wp[ch.nodes[s] * 3] - wp[iHips * 3]) * (if (i == 0) 1f else -1f)
            flapY[i * 3 + s] = wp[ch.nodes[s] * 3 + 1]
        }
        sideA = FloatArray(CompanionBody.sides.size / CompanionBody.SIDE * 3); sideB = FloatArray(sideA.size)
        flaps = fl.toTypedArray()
    }
    private fun angle(x: Float, z: Float): Float { val a = atan2(x, z); return if (a < 0f) a + TAU else a }

    /** a pele por baixo da saia, no espaço do quadril (que em repouso está alinhado com o mundo) */
    private fun skinBody() {
        //o quanto cada coxa girou e andou em relação ao quadril desde o repouso
        conj(wq0, iHips * 4, rq); mul(wq, iHips * 4, rq, 0, hipQ, 0)
        for (side in 0..1) {
            val leg = if (side == 0) iLegL else iLegR; val q = if (side == 0) moveL else moveR; val off = if (side == 0) offL else offR
            conj(wq0, leg * 4, rq); mul(wq, leg * 4, rq, 0, rq2, 0); conj(hipQ, 0, rq); mul(rq, 0, rq2, 0, q, 0)
            for (c in 0..2) tmpA[c] = wp[leg * 3 + c] - wp[iHips * 3 + c]
            unrotate(hipQ, 0, tmpA, 0, off, 0)
        }
        pose(CompanionBody.points, CompanionBody.STRIDE, skinB); if (flaps.isNotEmpty()) pose(CompanionBody.sides, CompanionBody.SIDE, sideB)
    }
    private fun pose(b: FloatArray, stride: Int, to: FloatArray) {
        for (j in 0 until to.size / 3) {
            val o = j * stride; val l = b[o + 3]; val r = b[o + 4]; val h = 1f - l - r
            for (c in 0..2) to[j * 3 + c] = (b[o + c] - wp0[iHips * 3 + c]) * h
            for (c in 0..2) tmpA[c] = b[o + c] - wp0[iLegL * 3 + c]
            rotate(moveL, 0, tmpA, 0, tmpB, 0); for (c in 0..2) to[j * 3 + c] += (tmpB[c] + offL[c]) * l
            for (c in 0..2) tmpA[c] = b[o + c] - wp0[iLegR * 3 + c]
            rotate(moveR, 0, tmpA, 0, tmpB, 0); for (c in 0..2) to[j * 3 + c] += (tmpB[c] + offR[c]) * r
        }
    }

    /**
     * O pano é um tubo em volta do quadril: onde a pele passaria por ele, os dois gomos vizinhos cedem para fora, cada um conforme a distância,
     * e perdem a velocidade com que entravam. O que sobra do movimento desliza por cima do corpo.
     */
    private fun drape(f: Float, dt: Float) {
        if (cloth.isEmpty()) return
        val k = cloth.size; val was = cloth[0].parentPrevP
        //o quadril neste passo
        nlerp(cloth[0].parentPrevQ, 0, wq, iHips * 4, f, pq); conj(wq0, iHips * 4, rq); mul(pq, 0, rq, 0, hipQ, 0)
        for (c in 0..2) pp[c] = was[c] + (wp[iHips * 3 + c] - was[c]) * f
        for (i in 0 until k) {
            val ch = cloth[i]
            for (c in 0..2) tmpA[c] = restT[ch.nodes[0] * 3 + c] * scale
            rotate(pq, 0, tmpA, 0, tmpB, 0); unrotate(hipQ, 0, tmpB, 0, tmpC, 0); clothR[i * 3] = tmpC[0] * outX[i] + tmpC[2] * outZ[i]; clothY[i * 3] = tmpC[1]
            for (s in 0..1) {
                for (c in 0..2) tmpA[c] = ch.x[s * 3 + c] - pp[c]
                unrotate(hipQ, 0, tmpA, 0, tmpC, 0); clothR[i * 3 + s + 1] = tmpC[0] * outX[i] + tmpC[2] * outZ[i]; clothY[i * 3 + s + 1] = tmpC[1]
            }
        }
        clothR.copyInto(clothWas)
        for (j in skinGap.indices) {
            val o = j * 3
            val x = skinA[o] + (skinB[o] - skinA[o]) * f; val y = skinA[o + 1] + (skinB[o + 1] - skinA[o + 1]) * f; val z = skinA[o + 2] + (skinB[o + 2] - skinA[o + 2]) * f
            val u = angle(x, z) / TAU * k; val a = u.toInt() % k; val b = (a + 1) % k; val t = u - u.toInt(); val ia = a * 3; val ib = b * 3
            fun yy(n: Int) = clothY[ia + n] * (1 - t) + clothY[ib + n] * t
            fun rr(n: Int) = clothR[ia + n] * (1 - t) + clothR[ib + n] * t
            val s = if (y > yy(1)) 0 else 1; val top = yy(s); val low = yy(s + 1)
            if (y > top || y < low - 0.004f || top - low < 1e-4f) continue
            val v = ((top - y) / (top - low)).coerceIn(0f, 1f)
            val need = sqrt(x * x + z * z) + skinGap[j] - (rr(s) * (1 - v) + rr(s + 1) * v)
            if (need <= 0f) continue
            //a raiz (no cinto) não se mexe: quem cede é o meio e a barra
            val wu = if (s == 0) 0f else 1 - v; val wd = v
            val sum = (wu * wu + wd * wd) * ((1 - t) * (1 - t) + t * t); val m = min(need, 0.05f) / max(sum, 0.22f)
            if (s == 1) { clothR[ia + 1] += m * wu * (1 - t); clothR[ib + 1] += m * wu * t }
            clothR[ia + s + 1] += m * wd * (1 - t); clothR[ib + s + 1] += m * wd * t
        }
        for (i in 0 until k) {
            val ch = cloth[i]; var moved = false
            for (s in 0..1) {
                val push = clothR[i * 3 + s + 1] - clothWas[i * 3 + s + 1]; if (push <= 1e-6f) continue
                moved = true; tmpA[0] = outX[i]; tmpA[1] = 0f; tmpA[2] = outZ[i]; rotate(hipQ, 0, tmpA, 0, tmpB, 0)
                var into = 0f
                for (c in 0..2) { ch.x[s * 3 + c] += tmpB[c] * push; into += (ch.v[s * 3 + c] - (wp[iHips * 3 + c] - was[c]) / dt) * tmpB[c] }
                if (into < 0f) for (c in 0..2) ch.v[s * 3 + c] -= tmpB[c] * into
            }
            if (!moved) continue
            //o pano não estica: cada pedaço volta ao comprimento dele
            for (c in 0..2) tmpA[c] = restT[ch.nodes[0] * 3 + c] * scale
            rotate(pq, 0, tmpA, 0, tmpB, 0); for (c in 0..2) piv[c] = pp[c] + tmpB[c]
            limitLen(ch.x, 0, ch.len[0]); for (c in 0..2) piv[c] = ch.x[c]; limitLen(ch.x, 3, ch.len[1])
        }
        if (flaps.isNotEmpty()) flapsOut(f, dt, was)
    }

    /** as abas azuis dos lados: a mão pode apertá-las, mas elas param na coxa em vez de entrar nela */
    private fun flapsOut(f: Float, dt: Float, was: FloatArray) {
        for (i in 0..1) for (s in 0..1) {
            for (c in 0..2) tmpA[c] = flaps[i].x[s * 3 + c] - pp[c]
            unrotate(hipQ, 0, tmpA, 0, tmpC, 0); flapX[i * 2 + s] = tmpC[0] * (if (i == 0) 1f else -1f)
        }
        flapX.copyInto(flapWas)
        val b = CompanionBody.sides
        for (j in 0 until sideB.size / 3) {
            val o = j * CompanionBody.SIDE; val at = b[o] - wp0[iHips * 3]; val i = if (at > 0f) 0 else 1; val sg = if (i == 0) 1f else -1f
            //em que altura da aba o ponto fica: raiz, meio ou ponta (daí para baixo ela segue a ponta)
            val y0 = flapY[i * 3]; val y1 = flapY[i * 3 + 1]; val y2 = flapY[i * 3 + 2]; val y = b[o + 1]
            val w0: Float; val w1: Float
            if (y > y1) { w0 = ((y0 - y) / (y0 - y1)).coerceIn(0f, 1f); w1 = 0f } else { w1 = ((y1 - y) / (y1 - y2)).coerceIn(0f, 1f); w0 = 1f - w1 }
            val moved = (sideA[j * 3] + (sideB[j * 3] - sideA[j * 3]) * f - at) * sg
            val need = moved + min(FLAP_GAP, b[o + 5] * 0.6f) - b[o + 5] - (flapX[i * 2] - flapRest[i * 2]) * w0 - (flapX[i * 2 + 1] - flapRest[i * 2 + 1]) * w1
            if (need <= 0f) continue
            val m = min(need, 0.05f) / max(w0 * w0 + w1 * w1, 0.3f); flapX[i * 2] += m * w0; flapX[i * 2 + 1] += m * w1
        }
        for (i in 0..1) {
            val ch = flaps[i]; var any = false
            tmpA[0] = if (i == 0) 1f else -1f; tmpA[1] = 0f; tmpA[2] = 0f; rotate(hipQ, 0, tmpA, 0, tmpB, 0)
            for (s in 0..1) {
                val push = flapX[i * 2 + s] - flapWas[i * 2 + s]; if (push <= 1e-6f) continue
                any = true; var into = 0f
                for (c in 0..2) { ch.x[s * 3 + c] += tmpB[c] * push; into += (ch.v[s * 3 + c] - (wp[iHips * 3 + c] - was[c]) / dt) * tmpB[c] }
                if (into < 0f) for (c in 0..2) ch.v[s * 3 + c] -= tmpB[c] * into
            }
            if (!any) continue
            for (c in 0..2) tmpA[c] = restT[ch.nodes[0] * 3 + c] * scale
            rotate(pq, 0, tmpA, 0, tmpB, 0); for (c in 0..2) piv[c] = pp[c] + tmpB[c]
            limitLen(ch.x, 0, ch.len[0]); for (c in 0..2) piv[c] = ch.x[c]; limitLen(ch.x, 3, ch.len[1])
        }
    }

    /** assento e encosto da poltrona: o tecido deita em cima em vez de atravessar */
    private fun sofa(p: FloatArray, o: Int): Boolean {
        if (abs(p[o]) > 0.26f || p[o + 2] > 0.22f) return false
        var hit = false
        if (p[o + 1] < 0.47f && p[o + 2] > -0.09f) { p[o + 1] += (0.47f - p[o + 1]) * 0.5f; hit = true }
        if (p[o + 2] < -0.09f && p[o + 1] < 0.86f) { p[o + 2] += (-0.09f - p[o + 2]) * 0.5f; hit = true }
        return hit
    }

    private fun writeChain(ch: Chain) {
        val root = parent[ch.nodes[0]]
        for (c in 0..2) pp[c] = wp[root * 3 + c]; for (c in 0..3) pq[c] = wq[root * 4 + c]
        for (s in 0 until ch.n) {
            val node = ch.nodes[s]
            for (c in 0..2) tmpA[c] = restT[node * 3 + c] * scale
            rotate(pq, 0, tmpA, 0, tmpB, 0); for (c in 0..2) piv[c] = pp[c] + tmpB[c]
            conj(pq, 0, yawQ)
            advance(ch, s)
            mul(yawQ, 0, pq, 0, outQ, node * 4); norm(outQ, node * 4)
            for (c in 0..2) wp[node * 3 + c] = pp[c]; for (c in 0..3) wq[node * 4 + c] = pq[c]
        }
    }

    init {
        for (i in 0 until count) {
            val m = rest[i]
            for (c in 0..2) { restT[i * 3 + c] = m[12 + c]; restS[i * 3 + c] = colLen(m, c) }
            quatFrom(m, restQ, i * 4)
        }
        restQ.copyInto(inQ); restT.copyInto(inT); restQ.copyInto(outQ); restQ.copyInto(showQ); restT.copyInto(showT)
        forward(baseRest)
        buildSprings()
        buildChains()
    }

    companion object {
        private const val TAU = 6.2831855f
        /** colisões e limites empurram aos poucos (sem tranco): fração por passo */
        private const val SOFT = 0.28f
        /** folga entre o centro da mão e a fita (meia mão + meia fita) */
        private const val HAND_GAP = 0.043f
        /** o cabelo no chão: até onde cada pedaço se afasta da cabeça (radianos, da raiz para a ponta), quanto ele acompanha ela e quanto freia a mais */
        private val CALM_SPAN = floatArrayOf(0.16f, 0.27f, 0.38f)
        private const val CALM_CARRY = 0.88f
        private const val CALM_DAMP = 0.34f
        /** mechas da frente no pulo: quanto elas abrem para o lado e a que distância do meio do rosto (metros) elas ficam */
        private const val ASIDE_PULL = 0.70f
        private const val ASIDE_AIR = 0.085f
        private const val DEG = 0.017453292f
        /** o pano para a esta distância da pele (a grossura dele mais uma folguinha) */
        private const val CLOTH_GAP = 0.010f
        /** as abas ficam por fora do pano da saia */
        private const val FLAP_GAP = 0.016f
        /** parte de trás da saia no pulo: quanto ela abre solta no ar, quanto o vento da queda abre a mais e até que ângulo (radianos) */
        private const val OPEN_FLOAT = 0.95f
        private const val OPEN_FALL = 0.50f
        private const val OPEN_MAX = 0.92f
        /** distância entre os ossos quando a canela de cima encosta na coxa e na canela de baixo (medida na malha dela) */
        private const val TOUCH_THIGH = 0.1068f
        private const val TOUCH_CALF = 0.1115f
        /** quanto o contato entre as pernas cede antes de ficar firme */
        private const val SQUEEZE = 0.0016f
        private val SIDES = arrayOf("Left", "Right")
        /** o dedo no menu: para que lado os dedos dobram, quanto o indicador dobra, o polegar encostado nos outros e a ponta no último osso */
        private const val CURL_X = 0.608f
        private const val CURL_Z = 0.794f
        private const val INDEX_1 = 0.10f
        private const val INDEX_2 = 0.24f
        private val THUMB = floatArrayOf(0.373f, 0.274f, -0.487f)
        private val TIP_L = floatArrayOf(-0.0026f, 0.0237f, 0.0012f)
        /** até onde o braço estica (1 = todo), e entre que profundidades a ponta do dedo pode ficar em relação ao ombro */
        private const val REACHED = 0.94f
        private const val SOFT_FROM = 0.86f
        private const val FRONT = 0.19f
        private const val BACK = 0.02f
        private const val FAR = 0.46f
        /** com o dedo no menu, o cotovelo fica para baixo e para trás */
        private val POLE = floatArrayOf(-0.05f, -0.55f, -0.83f)
        private fun bendQ(angle: Float, o: FloatArray) { val a = angle * 0.5f; val s = sin(a); o[0] = CURL_X * s; o[1] = 0f; o[2] = -CURL_Z * s; o[3] = cos(a) }
        /** pedaços de cada mão (punho, palma, dedos) e a meia grossura de cada um */
        private const val PADS = 3
        private val PAD_R = floatArrayOf(0.027f, 0.015f, 0.011f)

        private fun sq(x: Float) = x * x
        private fun len(v: FloatArray) = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        /** direção de a × b em [o] (já com tamanho 1); devolve o tamanho que tinha */
        private fun cross(a: FloatArray, b: FloatArray, o: FloatArray): Float {
            val x = a[1] * b[2] - a[2] * b[1]; val y = a[2] * b[0] - a[0] * b[2]; val z = a[0] * b[1] - a[1] * b[0]
            val l = sqrt(x * x + y * y + z * z); val k = if (l < 1e-9f) 0f else 1f / l
            o[0] = x * k; o[1] = y * k; o[2] = z * k; return l
        }
        private fun dist(a: FloatArray, i: Int, b: FloatArray, j: Int) = sqrt(sq(a[i] - b[j]) + sq(a[i + 1] - b[j + 1]) + sq(a[i + 2] - b[j + 2]))
        private fun colLen(m: FloatArray, c: Int) = sqrt(m[c * 4] * m[c * 4] + m[c * 4 + 1] * m[c * 4 + 1] + m[c * 4 + 2] * m[c * 4 + 2]).coerceAtLeast(1e-9f)

        fun mul(a: FloatArray, i: Int, b: FloatArray, j: Int, o: FloatArray, k: Int) {
            val ax = a[i]; val ay = a[i + 1]; val az = a[i + 2]; val aw = a[i + 3]
            val bx = b[j]; val by = b[j + 1]; val bz = b[j + 2]; val bw = b[j + 3]
            o[k] = aw * bx + ax * bw + ay * bz - az * by
            o[k + 1] = aw * by - ax * bz + ay * bw + az * bx
            o[k + 2] = aw * bz + ax * by - ay * bx + az * bw
            o[k + 3] = aw * bw - ax * bx - ay * by - az * bz
        }
        private fun conj(a: FloatArray, i: Int, o: FloatArray) { o[0] = -a[i]; o[1] = -a[i + 1]; o[2] = -a[i + 2]; o[3] = a[i + 3] }
        private fun norm(q: FloatArray, i: Int) {
            val n = sqrt(q[i] * q[i] + q[i + 1] * q[i + 1] + q[i + 2] * q[i + 2] + q[i + 3] * q[i + 3]).coerceAtLeast(1e-9f)
            for (c in 0..3) q[i + c] /= n
        }
        private fun rotate(q: FloatArray, i: Int, v: FloatArray, j: Int, o: FloatArray, k: Int) = rot(q[i], q[i + 1], q[i + 2], q[i + 3], v, j, o, k)
        private fun unrotate(q: FloatArray, i: Int, v: FloatArray, j: Int, o: FloatArray, k: Int) = rot(-q[i], -q[i + 1], -q[i + 2], q[i + 3], v, j, o, k)
        private fun rot(x: Float, y: Float, z: Float, w: Float, v: FloatArray, j: Int, o: FloatArray, k: Int) {
            val vx = v[j]; val vy = v[j + 1]; val vz = v[j + 2]
            val tx = 2 * (y * vz - z * vy); val ty = 2 * (z * vx - x * vz); val tz = 2 * (x * vy - y * vx)
            o[k] = vx + w * tx + y * tz - z * ty; o[k + 1] = vy + w * ty + z * tx - x * tz; o[k + 2] = vz + w * tz + x * ty - y * tx
        }
        /** vetor de rotação de a·b⁻¹ (o caminho mais curto) */
        private fun diff(a: FloatArray, i: Int, b: FloatArray, j: Int, o: FloatArray) {
            val bx = -b[j]; val by = -b[j + 1]; val bz = -b[j + 2]; val bw = b[j + 3]
            val ax = a[i]; val ay = a[i + 1]; val az = a[i + 2]; val aw = a[i + 3]
            var x = aw * bx + ax * bw + ay * bz - az * by; var y = aw * by - ax * bz + ay * bw + az * bx
            var z = aw * bz + ax * by - ay * bx + az * bw; var w = aw * bw - ax * bx - ay * by - az * bz
            if (w < 0f) { x = -x; y = -y; z = -z; w = -w }
            val s = sqrt(x * x + y * y + z * z)
            val k = if (s < 1e-6f) 2f else 2f * atan2(s, w) / s
            o[0] = x * k; o[1] = y * k; o[2] = z * k
        }
        private fun fromRotVec(v: FloatArray, o: FloatArray) {
            val a = len(v)
            if (a < 1e-7f) { o[0] = v[0] * .5f; o[1] = v[1] * .5f; o[2] = v[2] * .5f; o[3] = 1f; return }
            val s = sin(a * .5f) / a; o[0] = v[0] * s; o[1] = v[1] * s; o[2] = v[2] * s; o[3] = cos(a * .5f)
        }
        private fun nlerp(a: FloatArray, i: Int, b: FloatArray, j: Int, t: Float, o: FloatArray) {
            val d = a[i] * b[j] + a[i + 1] * b[j + 1] + a[i + 2] * b[j + 2] + a[i + 3] * b[j + 3]; val s = if (d < 0f) -1f else 1f
            for (c in 0..3) o[c] = a[i + c] * (1 - t) + b[j + c] * s * t
            norm(o, 0)
        }
        /** 0 a 1, saindo e chegando macio */
        private fun ease(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
        /** menor rotação que leva a direção a até b */
        private fun between(a: FloatArray, b: FloatArray, o: FloatArray) {
            val d = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
            if (d < -0.9999f) { o[0] = 1f; o[1] = 0f; o[2] = 0f; o[3] = 0f; return }
            o[0] = a[1] * b[2] - a[2] * b[1]; o[1] = a[2] * b[0] - a[0] * b[2]; o[2] = a[0] * b[1] - a[1] * b[0]; o[3] = 1f + d
            norm(o, 0)
        }
        /** quaternion da rotação de uma matriz coluna-maior (sem a escala) */
        private fun quatFrom(m: FloatArray, o: FloatArray, k: Int) {
            val a = colLen(m, 0); val b = colLen(m, 1); val c = colLen(m, 2)
            val m00 = m[0] / a; val m10 = m[1] / a; val m20 = m[2] / a
            val m01 = m[4] / b; val m11 = m[5] / b; val m21 = m[6] / b
            val m02 = m[8] / c; val m12 = m[9] / c; val m22 = m[10] / c
            val tr = m00 + m11 + m22
            if (tr > 0f) { val r = sqrt(tr + 1f) * 2f; o[k] = (m21 - m12) / r; o[k + 1] = (m02 - m20) / r; o[k + 2] = (m10 - m01) / r; o[k + 3] = .25f * r }
            else if (m00 > m11 && m00 > m22) { val r = sqrt(1f + m00 - m11 - m22) * 2f; o[k] = .25f * r; o[k + 1] = (m01 + m10) / r; o[k + 2] = (m02 + m20) / r; o[k + 3] = (m21 - m12) / r }
            else if (m11 > m22) { val r = sqrt(1f + m11 - m00 - m22) * 2f; o[k] = (m01 + m10) / r; o[k + 1] = .25f * r; o[k + 2] = (m12 + m21) / r; o[k + 3] = (m02 - m20) / r }
            else { val r = sqrt(1f + m22 - m00 - m11) * 2f; o[k] = (m02 + m20) / r; o[k + 1] = (m12 + m21) / r; o[k + 2] = .25f * r; o[k + 3] = (m10 - m01) / r }
            norm(o, k)
        }
    }
}
