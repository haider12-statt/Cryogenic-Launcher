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

import android.content.Context
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.russoviller.cryogenic.assistant.HyokaLines
import com.russoviller.cryogenic.utils.logging.Logger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 3D da sala da Hyoka (Filament, fundo transparente sobre o wallpaper).
 *
 * Abertura: ela está sentada no sofá de pernas cruzadas, mãos no joelho, distraída com alguma coisa → leva um sustinho
 * ("Eita!"), vê a pessoa e pede um instante ("Calmaê!") → descruza a perna, se empurra e termina de levantar com um pulinho →
 * no pouso o sofá congela e se desfaz em neve →
 * sacode a cabeça, acena e se apresenta. Depois fica "viva": respira, olha para os lados quando está à toa,
 * gesticula enquanto fala, pisca sempre, mexe a boca com a voz e, ao tocar nela, dá pulinhos sorrindo.
 * A fluidez (molas, inércia, cabelo e roupa) fica no [CompanionMotion].
 *
 * As animações vêm do próprio GLB (hyoka.glb): sit_idle, stand_up (com o susto), idle, wave,
 * look_around, jump, reações ao toque (cabeça, cabelo e pés) e talk. Rosto: texturas trocadas na hora (olhos abertos/fechados,
 * boca fechada/meio/aberta e o rostinho feliz).
 */
/** Movimentos aleatórios de quando ela está parada. */
private val IDLE_EXTRAS = listOf("look_around", "idle_b", "idle_hand_l", "idle_hand_r", "count", "look_up")

class CompanionRenderer(private val context: Context) : Choreographer.FrameCallback {
    //tem que ser a primeira coisa da classe: os campos abaixo são criados antes do bloco init, e qualquer objeto do
    //Filament entre eles precisa da biblioteca nativa já aberta (sem isso o 3D inteiro não inicia)
    init { Filament.init(); Gltfio.init() }

    private val tag = "CompanionRenderer"
    private val engine: Engine
    private val renderer: Renderer
    private val scene: Scene
    private val view: View
    private val camera: Camera
    private val cameraEntity: Int
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private var swapChain: SwapChain? = null
    private val materials: UbershaderProvider
    private val assetLoader: AssetLoader
    private val resourceLoader: ResourceLoader
    private var character: FilamentAsset? = null
    private var sofa: FilamentAsset? = null
    private val snow = CompanionSnow(context)
    /** Quando ela começou a se levantar (-1 = ainda sentada). */
    private var standAt = -1f
    private val choreographer = Choreographer.getInstance()
    private var startNanos = 0L
    private var lastNanos = 0L
    private var running = false
    private var drawn = 0

    /** Chamado uma vez quando ela vai acenar (hora do "oi"). */
    @Volatile var onGreeting: (() -> Unit)? = null
    /** As duas falas do susto já estão prontas? Ela espera só um instantinho por elas. */
    @Volatile var introReady: () -> Boolean = { true }
    /** O aceno: 0 = a voz da apresentação ainda não está pronta, 1 = pode acenar, 2 = não acena mais (a pessoa já falou com ela). */
    @Volatile var hello: () -> Int = { 1 }
    /** A animação da apresentação de agora (null = o aceno de sempre), onde cada trecho dela começa na voz e quanto a voz dura. */
    @Volatile var helloScene: () -> String? = { null }
    @Volatile var helloBeats: () -> Pair<FloatArray, Float>? = { null }
    private var helloNow: CompanionHello? = null
    private var helloWarp: BeatWarp? = null
    private var helloSayAt = -1f
    /** A animação do susto de agora. */
    @Volatile var startleScene: () -> String = { "stand_up" }
    private var startle = CompanionStartle.SCENES.getValue("stand_up")
    /** Ficou sem acenar. */
    @Volatile var onHelloMissed: (() -> Unit)? = null
    /** de pé, esperando a voz da apresentação, até quando (-1 = não está) */
    private var helloUntil = -1f
    /** Levou o sustinho ("Eita!") e, logo depois, viu quem é ("Calmaê!"). */
    @Volatile var onStartled: (() -> Unit)? = null
    @Volatile var onSeen: (() -> Unit)? = null
    private var startledSaid = false
    private var seenSaid = false
    /** limite de quadros por segundo (0 = o que a tela aguentar) */
    @Volatile var maxFps = 0
    /** true enquanto a voz está falando. */
    @Volatile var talking = false
    /** Boca vinda da voz: abertura (0..1) e formato (-1 "u/o" .. 1 "i/e"). */
    @Volatile var mouthShape: (FloatArray) -> Unit = { it.fill(0f) }
    /** Segundos de fala que ainda faltam (grande = ainda vem mais). */
    @Volatile var speechLeft: () -> Float = { 0f }
    /** Arrastar com o dedo gira a personagem livremente (360°, com embalo ao soltar). */
    private var yaw = 0f
    private var yawVel = 0f
    /** velocidade do giro que está aparecendo (suavizada), para a cabeça e o tronco atrasarem */
    private var yawShown = 0f
    private var yawStep = 0f
    private val pendingDrag = java.util.concurrent.atomic.AtomicReference(0f)
    @Volatile var dragging = false
    fun dragBy(dx: Float) { pendingDrag.getAndUpdate { it + dx } }
    private val poked = AtomicBoolean(false)
    /** toque na tela (pixels da view): o quadro decide se foi na cabeça, no corpo ou fora dela */
    private val pendingTap = java.util.concurrent.atomic.AtomicReference<FloatArray?>(null)
    fun tap(x: Float, y: Float) { pendingTap.set(floatArrayOf(x, y)) }
    /** tocaram na cabeça (pela frente) ou num pé: qual animação ela faz desta vez, e a hora em que a fala dela entra */
    @Volatile internal var touchScene: (HyokaLines.Spot) -> String = { "" }
    @Volatile var onTouchSaid: (() -> Unit)? = null
    /** a reação que está acontecendo (rosto e símbolo de raiva dela) */
    private var touchNow: CompanionTouch? = null
    /** de costas, para que lado ela virou o rosto (1 = a esquerda dela) */
    private var overSide = 1
    private var touchSayAt = -1f
    private var lastJump = "jump_b"
    /** contando nos dedos: fala "1, 2, 3" */
    @Volatile var onCount: (() -> Unit)? = null
    /** quando a voz fala cada número de "1, 2, e 3!" (segundos no áudio) */
    @Volatile var countBeats: () -> FloatArray? = { null }
    private var countSayAt = -1f
    private var countWarp: BeatWarp? = null
    /** reação de uma fala: "look_around", "look_back" (olha o plano de fundo), "angry" (bravinha) ou "secret" (cochicha) */
    private val reactRequest = java.util.concurrent.atomic.AtomicReference<String?>(null)
    private var reaction: String? = null
    fun react(name: String) { if (name == "look_around") lookRequest.set(true) else reactRequest.set(name) }
    /** símbolo de raiva na testa: (x, y, tamanho em px, opacidade) na tela; null = escondido */
    val angerMark = androidx.compose.runtime.mutableStateOf<FloatArray?>(null)
    private var angerFrom = 0f
    private var angerUntil = -1f
    /** apontar pra pessoa durante a apresentação (segundos a partir de agora; NaN = nada pedido) */
    private val pointRequest = java.util.concurrent.atomic.AtomicReference<Float?>(null)
    fun pointIn(delaySec: Float) { pointRequest.set(delaySec) }
    private var pointAt = -1f
    /** duas mãos no peito durante a apresentação ("sou sua assistente pessoal") */
    private val heartRequest = java.util.concurrent.atomic.AtomicReference<Float?>(null)
    fun heartIn(delaySec: Float) { heartRequest.set(delaySec) }
    private var heartAt = -1f
    private var lastExtra = ""
    /** a partir de quando ela pode contar "1, 2, e 3!" de novo, e quando falou pela última vez */
    private var nextCount = 0f
    private var lastTalk = 0f
    /** olhos fechados (gostando do carinho), a boca continua seguindo a voz */
    private var eyesShutFrom = 0f
    private var eyesShutUntil = -1f
    private var vpW = 1
    private var vpH = 1
    private val hitBones = HashMap<String, Int>()

    // ---------------- animações ----------------
    private val anims = HashMap<String, Int>()
    private enum class Phase { SIT, STAND, WAVE, LIVE }
    private var phase = Phase.SIT
    private var phaseStart = 0f
    private var cur = -1
    private var curStart = 0f
    private var curLoop = false
    /** molas, inércia, troca de animação e física do cabelo/roupa */
    private var motion: CompanionMotion? = null
    private val motionScene = CompanionMotion.Scene()
    private var bones = IntArray(0)
    private var bonesParent = 0
    private var nextLook = 0f
    private var happyUntil = -1f
    private var happyFrom = 0f
    private var greeted = false

    // ---------------- rosto ----------------
    /** Uma malha de rosto por expressão: só a atual fica na cena (não depende de trocar textura). */
    private val faceEntities = HashMap<String, Int>()
    private var faceKey = ""
    private var nextBlink = 1.5f
    private var blinkEnd = 0f
    private var mouth = 0f
    private val voiceMouth = FloatArray(2)
    /** rosto animado em quadros contínuos (pálpebras e boca); se o aparelho não aceitar, fica o de malhas trocadas */
    private val face = CompanionFace(context)
    private var faceLive = false
    private var faceTried = false
    private var winkFrom = -1f
    private var winkUntil = -1f

    // ---------------- cena do botão (buscar, trazer, clicar) ----------------
    internal val errand = CompanionErrand()
    private val prop = CompanionButton(context)
    private val handL = FloatArray(16)
    private val handR = FloatArray(16)
    private val finger = FloatArray(16)
    private val fingertip = FloatArray(3)
    private val propM = FloatArray(16)
    private var errandClip = ""

    private var headEntity = 0

    companion object {
        /** metros que cabem na altura da tela, na distância em que ela fica */
        private const val VIEW_HEIGHT = 1.97f
        /** do ombro até a ponta do dedo dela, com o braço à vontade (metros) */
        private const val REACH = 0.45f
        /** tocar no corpo dela: um pulo de cada vez */
        private val JUMPS = listOf("jump", "jump_b")
        /** cada lugar com reação própria */
        private val TOUCHED = mapOf(CompanionHit.HEAD to HyokaLines.Spot.HEAD, CompanionHit.HEAD_BACK to HyokaLines.Spot.HAIR, CompanionHit.BACK to HyokaLines.Spot.BACK, CompanionHit.LEFT_FOOT to HyokaLines.Spot.LEFT_FOOT, CompanionHit.RIGHT_FOOT to HyokaLines.Spot.RIGHT_FOOT, CompanionHit.LEFT_HEEL to HyokaLines.Spot.HEEL, CompanionHit.RIGHT_HEEL to HyokaLines.Spot.HEEL)
        /** quanto tempo ela fica distraída depois que a sala termina de clarear, e quanto mais ela espera a voz do susto */
        private const val DISTRACTED = 0.7f
        private const val STARTLED_WAIT = 0.6f
        /** já de pé, quanto ela espera a voz da apresentação para acenar junto com ela */
        private const val HELLO_WAIT = 10f
        /** na animação de levantar: quando ela solta o "Eita!", quando fala o "Calmaê!" e onde o levantar de verdade começa */
        private const val HUH_AT = 0.06f
        private const val SEEN_AT = 1.60f
        private const val RISE_AT = 1.89f
        /** Onde ela fica em pé (na frente do sofá), em metros. */
        private const val STAND_Z = 0.34f
        /** sacudida de cabeça depois do pulinho de levantar: olhos fechados nesse pedaço */
        private const val SHAKE_FROM = 2.32f
        private const val SHAKE_TO = 3.04f
        /** Depois do pouso o tecido da roupa já não encosta mais na poltrona. */
        private const val OFF_SOFA = 1.95f
        private val FACE_KEYS = listOf("e0m0", "e0m1", "e0m2", "e1m0", "e1m1", "e1m2", "happy")
    }

    init {
        engine = Engine.create()
        renderer = engine.createRenderer()
        scene = engine.createScene()
        view = engine.createView()
        cameraEntity = EntityManager.get().create()
        camera = engine.createCamera(cameraEntity)
        camera.setExposure(1f)
        view.scene = scene
        view.camera = camera
        view.blendMode = View.BlendMode.TRANSLUCENT
        view.colorGrading = ColorGrading.Builder().toneMapper(ToneMapper.Linear()).build(engine)
        view.multiSampleAntiAliasingOptions = View.MultiSampleAntiAliasingOptions().apply { enabled = true; sampleCount = 4 }
        view.dithering = View.Dithering.NONE
        renderer.clearOptions = Renderer.ClearOptions().apply { clear = true; setClearColor(0.0, 0.0, 0.0, 0.0) }
        materials = UbershaderProvider(engine)
        assetLoader = AssetLoader(engine, materials, EntityManager.get())
        resourceLoader = ResourceLoader(engine)
        uiHelper.isOpaque = false
        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface, uiHelper.swapChainFlags)
            }
            override fun onDetachedFromSurface() {
                swapChain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
                swapChain = null
            }
            override fun onResized(width: Int, height: Int) {
                view.viewport = Viewport(0, 0, width, height)
                vpW = max(1, width); vpH = max(1, height)
                camera.setProjection(28.0, width.toDouble() / max(1, height), 0.05, 50.0, Camera.Fov.VERTICAL)
            }
        }
    }

    fun attach(textureView: TextureView) {
        uiHelper.attachTo(textureView)
        if (character == null) { face.prepare(); snow.prepare(); load() }
        start()
    }

    private fun readAsset(path: String): ByteBuffer? = runCatching {
        context.assets.open(path).use { input ->
            val bytes = input.readBytes()
            ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }
        }
    }.onFailure { Logger.warning(tag, "Missing asset $path", it) }.getOrNull()

    private fun loadGlb(path: String): FilamentAsset? {
        val buf = readAsset(path) ?: return null
        val asset = assetLoader.createAsset(buf) ?: return null
        resourceLoader.loadResources(asset)
        asset.releaseSourceData()
        scene.addEntities(asset.entities)
        return asset
    }

    private fun load() {
        character = loadGlb("companion/hyoka.glb")
        errand.paths = runCatching { CompanionErrand.Path.read(context.assets.open("companion/hyoka_paths.txt").bufferedReader().use { it.readText() }) }.onFailure { Logger.warning(tag, "Paths not loaded", it) }.getOrDefault(emptyMap())
        sofa = loadGlb("companion/sofa.glb")
        sofa?.let { scene.removeEntities(it.entities) }
        snow.load(engine, sofa)
        //o botão da cena de instalar: carregado mas fora da cena até ela trazer
        prop.load(engine)
        val ch = character ?: return
        ch.instance.animator.let { a ->
            for (i in 0 until a.animationCount) anims[a.getAnimationName(i)] = i
            Logger.info(tag, "Animations: ${anims.keys}")
        }
        //rosto: uma malha por expressão; começa com olhos abertos e boca fechada
        FACE_KEYS.forEach { k -> ch.getFirstEntityByName("Face_$k").takeIf { it != 0 }?.let { faceEntities[k] = it } }
        faceEntities.forEach { (k, e) -> if (k != "e0m0") scene.remove(e) }
        faceKey = "e0m0"
        Logger.info(tag, "Face expressions: ${faceEntities.keys}")
        for (n in CompanionHit.BONES + listOf("Spine02", "RightIndex2", "LeftIndex2", "LeftUpLeg", "RightUpLeg")) {
            ch.getFirstEntityByName(n).takeIf { it != 0 }?.let { hitBones[n] = it }
        }
        //o tamanho que o motor calcula para a malha com ossos não acompanha a pose: sem isso o corpo podia sumir
        //perto da borda da tela (quando ela sai andando)
        runCatching {
            val rm = engine.renderableManager
            (ch.entities + (sofa?.entities ?: IntArray(0))).forEach { e -> if (rm.hasComponent(e)) rm.setCulling(rm.getInstance(e), false) }
        }.onFailure { Logger.warning(tag, "culling setup failed", it) }
        val skinJoints = runCatching { if (ch.instance.skinCount > 0) ch.instance.getJointsAt(0) else IntArray(0) }.getOrDefault(IntArray(0))
        headEntity = ch.getFirstEntityByName("Head")
        motion = runCatching { buildMotion(ch, skinJoints) }.onFailure { Logger.warning(tag, "motion setup failed", it) }.getOrNull()
        camera.lookAt(0.0, 0.98, 4.2, 0.0, 0.80, 0.25, 0.0, 1.0, 0.0)
    }

    /** rotação 3x3 (coluna principal, sem escala) de uma matriz 4x4 */
    private fun rot3(w: FloatArray): FloatArray {
        val r = FloatArray(9)
        for (c in 0..2) {
            val l = sqrt(w[c * 4] * w[c * 4] + w[c * 4 + 1] * w[c * 4 + 1] + w[c * 4 + 2] * w[c * 4 + 2]).coerceAtLeast(1e-6f)
            r[c * 3] = w[c * 4] / l; r[c * 3 + 1] = w[c * 4 + 1] / l; r[c * 3 + 2] = w[c * 4 + 2] / l
        }
        return r
    }

    /** Junta os ossos da pele e as pontas das cadeias (nomes terminados em _e), do pai para o filho. */
    private fun buildMotion(ch: FilamentAsset, skinJoints: IntArray): CompanionMotion? {
        if (skinJoints.isEmpty()) return null
        val tm = engine.transformManager
        val all = LinkedHashSet<Int>(); skinJoints.forEach { all += it }
        ch.entities.forEach { e -> if (ch.getName(e)?.endsWith("_e") == true && tm.hasComponent(e)) all += e }
        fun parentOf(e: Int): Int = tm.getParent(tm.getInstance(e))
        val order = ArrayList<Int>(); val done = HashSet<Int>()
        fun visit(e: Int) { if (e in done) return; val p = parentOf(e); if (p in all) visit(p); done += e; order += e }
        all.forEach { visit(it) }
        val at = HashMap<Int, Int>(); order.forEachIndexed { i, e -> at[e] = i }
        bones = order.toIntArray()
        bonesParent = parentOf(ch.getFirstEntityByName("Hips"))
        val rest = Array(bones.size) { i -> FloatArray(16).also { tm.getTransform(tm.getInstance(bones[i]), it) } }
        val base = FloatArray(16).also { tm.getWorldTransform(tm.getInstance(bonesParent), it) }
        return CompanionMotion(Array(bones.size) { ch.getName(bones[it]) ?: "" }, IntArray(bones.size) { at[parentOf(bones[it])] ?: -1 }, rest, base)
    }

    private val bm = FloatArray(16)
    private val baseM = FloatArray(16)
    /** Pose da animação → motor de movimento → esqueleto. */
    private fun applyMotion(dt: Float, at: Float, onSofa: Boolean) {
        val mo = motion ?: return
        val tm = engine.transformManager
        for (i in bones.indices) if (!mo.isChain(i)) { tm.getTransform(tm.getInstance(bones[i]), bm); mo.setLocal(i, bm) }
        tm.getWorldTransform(tm.getInstance(bonesParent), baseM)
        motionScene.yawVel = if (phase == Phase.LIVE && !errand.active) yawShown else 0f
        motionScene.yawStep = yawStep
        motionScene.look = touchNow?.looking(at)?.takeIf { it > 0f }?.let { it * CompanionTouch.extra(yaw, overSide) } ?: 0f
        motionScene.onSofa = onSofa
        motionScene.seated = phase == Phase.SIT
        motionScene.life = if (phase == Phase.SIT) 0.55f else 1f
        pointing(dt, mo)
        mo.update(dt, baseM, motionScene)
        tm.openLocalTransformTransaction()
        for (i in bones.indices) { mo.getLocal(i, bm); tm.setTransform(tm.getInstance(bones[i]), bm) }
        tm.commitLocalTransformTransaction()
        //a ponta do dedo de verdade é que empurra a lista do menu
        if (menuFinger.touching && motionScene.point > 0f) screenOf(mo.tipAt)?.let { menuFinger.follow(it[0], it[1]) }
    }

    // ---------------- o dedo dela no menu ----------------
    /** Diz onde o dedo dela tem que estar; o menu aberto se apresenta em [MenuFinger.page]. */
    internal val menuFinger = MenuFinger()
    private val eyeAt = DoubleArray(3)
    private val seen = DoubleArray(16)
    private val lens = DoubleArray(16)
    private val point = DoubleArray(3)
    private fun screenOf(p: FloatArray): FloatArray? { for (c in 0..2) point[c] = p[c].toDouble(); return toScreen(point, camera.getViewMatrix(seen), camera.getProjectionMatrix(lens)) }

    /** O ponto da tela em que a ponta do dedo tem que cair vira uma linha saindo da câmera (ver [CompanionMotion.Scene.ray]). */
    private fun pointing(dt: Float, mo: CompanionMotion) {
        if (!errand.active) { motionScene.point = 0f; menuFinger.reset(); return }
        val arm = screenOf(mo.shoulderAt)
        menuFinger.step(dt, errand, arm?.get(0) ?: 0f, arm?.get(1) ?: 0f, if (arm == null) 0f else REACH * vpH / VIEW_HEIGHT)
        motionScene.point = menuFinger.weight; motionScene.lift = menuFinger.lift
        if (menuFinger.weight <= 0f) return
        camera.getPosition(eyeAt); camera.getProjectionMatrix(lens); camera.getModelMatrix(seen)
        val x = ((menuFinger.at[0] / vpW * 2f - 1f) + lens[8]) / lens[0]; val y = ((1f - menuFinger.at[1] / vpH * 2f) + lens[9]) / lens[5]
        for (c in 0..2) { point[c] = seen[c] * x + seen[4 + c] * y - seen[8 + c]; motionScene.eye[c] = eyeAt[c].toFloat() }
        val l = sqrt(point[0] * point[0] + point[1] * point[1] + point[2] * point[2])
        for (c in 0..2) motionScene.ray[c] = (point[c] / l).toFloat()
    }

    fun start() {
        if (running) return
        running = true
        lastNanos = 0L
        choreographer.postFrameCallback(this)
    }

    fun pause() {
        running = false
        choreographer.removeFrameCallback(this)
    }

    private val lookRequest = java.util.concurrent.atomic.AtomicBoolean(false)
    /** Faz ela olhar em volta agora (quando solta uma frase parada). */
    fun lookAround() { lookRequest.set(true) }

    private fun pickTalk(not: String): String {
        val options = listOf("talk", "talk_b", "talk_c", "talk_d").filter { it != not && anims.containsKey(it) }
        return if (options.isEmpty()) "talk" else options[Random.nextInt(options.size)]
    }

    /**
     * Fim de um gesto: fala com as mãos só se der tempo de fazer o gesto inteiro; senão os braços descansam.
     * (Um gesto que começava no finalzinho da fala era cortado no meio: o braço subia e já descia, sem sentido.)
     */
    private fun afterGesture(t: Float, not: String = ""): String {
        val left = if (talking) runCatching { speechLeft() }.getOrDefault(0f) else 0f
        val soon = (pointAt >= 0f && pointAt - t < 2.4f) || (heartAt >= 0f && heartAt - t < 2.4f)
        return if (left > 1.7f && !soon) pickTalk(not) else "idle"
    }

    /** Laço atual chegando no fim de uma volta. */
    private fun loopEnd(now: Float, margin: Float): Boolean {
        val d = max(0.01f, dur(cur)); val local = (now - curStart) % d
        return now - curStart > d * 0.9f && (local > d - margin || local < 0.02f)
    }

    /** Toque nela: pulinhos felizes (depois que ela já levantou). */
    fun poke() { poked.set(true) }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        choreographer.postFrameCallback(this)
        if (maxFps > 0 && lastNanos != 0L && frameTimeNanos - lastNanos < 1_000_000_000L / maxFps - 2_500_000L) return
        if (startNanos == 0L) startNanos = frameTimeNanos
        //pausado: o tempo da cena não anda
        if (lastNanos != 0L && frameTimeNanos - lastNanos > 250_000_000L) startNanos += frameTimeNanos - lastNanos - 16_000_000L
        val dt = if (lastNanos == 0L) 1f / 60f else ((frameTimeNanos - lastNanos) / 1e9f).coerceIn(1f / 240f, 1f / 20f)
        lastNanos = frameTimeNanos
        val t = (frameTimeNanos - startNanos) / 1e9f
        runCatching { update(t, dt) }.onFailure { Logger.warning(tag, "update failed", it) }
        val sc = swapChain ?: return
        if (!uiHelper.isReadyToRender) return
        if (renderer.beginFrame(sc, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
            //ela já está desenhada: a sala pode clarear (o primeiro quadro ainda leva um tiquinho pra chegar na tela)
            if (drawn < 4 && ((face.ready && snow.ready) || t > 1.2f) && ++drawn == 4) CompanionRoomFade.roomDrawn = true
        }
    }

    /** posição na tela (pixels) de um ponto do mundo; null se estiver atrás da câmera */
    private fun toScreen(p: DoubleArray, view: DoubleArray, proj: DoubleArray): FloatArray? {
        fun mul(m: DoubleArray, v: DoubleArray) = DoubleArray(4) { r -> m[r] * v[0] + m[4 + r] * v[1] + m[8 + r] * v[2] + m[12 + r] * v[3] }
        val c = mul(proj, mul(view, doubleArrayOf(p[0], p[1], p[2], 1.0)))
        if (c[3] <= 1e-6) return null
        return floatArrayOf(((c[0] / c[3] * 0.5 + 0.5) * vpW).toFloat(), ((0.5 - c[1] / c[3] * 0.5) * vpH).toFloat())
    }

    private fun boneWorld(name: String): DoubleArray? {
        val e = hitBones[name] ?: return null
        val tm = engine.transformManager
        val w = FloatArray(16); tm.getWorldTransform(tm.getInstance(e), w)
        return doubleArrayOf(w[12].toDouble(), w[13].toDouble(), w[14].toDouble())
    }

    private fun hitTest(x: Float, y: Float): Int {
        val view = DoubleArray(16).also { camera.getViewMatrix(it) }
        val proj = DoubleArray(16).also { camera.getProjectionMatrix(it) }
        return CompanionHit(::boneWorld, { toScreen(it, view, proj) }, DoubleArray(3).also { camera.getPosition(it) }).test(x, y)
    }

    private fun dur(i: Int): Float = character?.instance?.animator?.getAnimationDuration(i) ?: 0f

    /** Troca de animação: a nova vale na hora e a diferença (com a velocidade) se dissolve em [fade] segundos. */
    private fun play(name: String, now: Float, fade: Float, loop: Boolean) {
        val i = anims[name] ?: return
        if (i == cur) return
        if (cur >= 0 && fade > 0f) motion?.transition(fade.coerceIn(0.16f, if (errand.active) 0.75f else 0.55f))
        cur = i; curStart = now; curLoop = loop; helloNow = null; touchNow = CompanionTouch.SCENES[name]
    }

    private fun animTime(i: Int, local: Float, loop: Boolean): Float {
        val d = max(0.001f, dur(i))
        //o Animator do Filament dá a volta no tempo (fmod): exatamente no fim, a animação pulava pro
        //primeiro quadro, e a mistura com o próximo movimento dava um "corte seco". Para um tiquinho antes.
        return if (loop) local % d else min(local, d - 0.002f).coerceAtLeast(0f)
    }

    /** Há quanto tempo o movimento atual está tocando; contando nos dedos ou se apresentando, no ritmo da voz. */
    private fun clock(now: Float): Float {
        val u = now - curStart
        return when { cur < 0 -> u; helloNow != null -> helloWarp?.at(u) ?: u; cur == anims["count"] -> countWarp?.at(u) ?: u; else -> u }
    }

    private fun curDone(now: Float, early: Float = 0f) = cur < 0 || clock(now) >= dur(cur) - early

    private fun setPhase(p: Phase, now: Float) { phase = p; phaseStart = now }

    private fun update(t: Float, dt: Float) {
        pointRequest.getAndSet(null)?.let { d -> pointAt = t + d }
        heartRequest.getAndSet(null)?.let { d -> heartAt = t + d }
        val now = anims.entries.firstOrNull { it.value == cur }?.key ?: ""
        val busyBody = now in JUMPS || now in CompanionTouch.SCENES
        //mãos no peito: sai do alto do aceno (que já deu pelo menos um tchauzinho) direto pro gesto
        if (heartAt in 0f..t && (phase != Phase.WAVE || t - phaseStart > 1.25f)) {
            heartAt = -1f
            if (anims.containsKey("heart") && (phase == Phase.WAVE || phase == Phase.LIVE) && !busyBody && (pointAt < 0f || pointAt - t > 0.8f)) {
                setPhase(Phase.LIVE, t); play("heart", t, 0.5f, false); nextLook = t + 8f
            }
        }
        //hora de apontar: sai do aceno (ou do gesto de falar) direto pro dedinho apontando, com uma piscadela
        if (pointAt >= 0f && t >= pointAt) {
            pointAt = -1f
            if (anims.containsKey("point") && ((phase == Phase.WAVE && t - phaseStart > 1.2f) || phase == Phase.LIVE) && !busyBody) {
                setPhase(Phase.LIVE, t); play("point", t, 0.4f, false); nextLook = t + 8f; winkFrom = t + 0.62f; winkUntil = t + 1.10f
            }
        }
        val ch = character ?: return
        val tm = engine.transformManager

        // ---------- roteiro ----------
        when (phase) {
            Phase.SIT -> {
                //prestando atenção em alguma coisa, com a perna balançando; um tempinho depois do preto sumir ela percebe a pessoa
                play("sit_idle", t, 0f, true)
                //(se a sala abriu sem o preto da entrada, conta do começo da cena)
                val seen = max(CompanionRoomFade.clearFor(), t - 7f)
                if (seen > DISTRACTED && (seen > DISTRACTED + STARTLED_WAIT || runCatching { introReady() }.getOrDefault(true))) {
                    val scare = runCatching { startleScene() }.getOrDefault("stand_up").takeIf { anims.containsKey(it) && CompanionStartle.SCENES.containsKey(it) } ?: "stand_up"
                    startle = CompanionStartle.SCENES.getValue(scare)
                    setPhase(Phase.STAND, t); standAt = t + RISE_AT; play(scare, t, 0.22f, false)
                }
            }
            Phase.STAND -> {
                val u = t - phaseStart
                if (!startledSaid && u >= HUH_AT) { startledSaid = true; tell(onStartled) }
                if (!seenSaid && u >= SEEN_AT) { seenSaid = true; tell(onSeen) }
                //um pulinho termina de levantar; no pouso a poltrona congela e vira neve (CompanionSnow)
                //o aceno começa antes do fim do levantar e os dois se misturam: sem parada no meio
                //(e só com a voz pronta: acenar calada e falar depois não é se apresentar)
                if (curDone(t, 0.38f)) {
                    if (waveNow()) wave(t) else { setPhase(Phase.LIVE, t); play("idle", t, 0.5f, true); helloUntil = t + HELLO_WAIT; nextLook = helloUntil + 3f }
                }
            }
            Phase.WAVE -> {
                //um movimento só: sobe, dois tchauzinhos e desce (a fala continua com a animação de falar)
                if (curDone(t, 0.25f)) { setPhase(Phase.LIVE, t); play(afterGesture(t), t, 0.5f, true); nextLook = t + 3f + Random.nextFloat() * 2.5f }
            }
            Phase.LIVE -> if (errand.active) {
                pointAt = -1f; heartAt = -1f; reaction = null; reactRequest.set(null); lookRequest.set(false); poked.set(false)
                //o botão da palma também responde ao dedo da pessoa
                pendingTap.getAndSet(null)?.let { onButton(it[0], it[1])?.let { (x, y) -> errand.button.poke(x, y); tell(onButtonTouched) } }
                errand.step(dt, halfWidth()) { n -> anims[n]?.let { dur(it) } ?: 1f }
                if (errand.clip != errandClip) {
                    errandClip = errand.clip
                    //voltou pra tela do outro lado: o cabelo e a roupa recomeçam parados, sem chicotear
                    if (errand.fade <= 0f) { motion?.reset(); cur = -1 }
                    play(errandClip, t, errand.fade, errand.loop)
                }
                if (!errand.active) { errandClip = ""; play(afterGesture(t), t, 0.6f, true); nextLook = t + 3f }
            } else if (helloUntil >= 0f && !greeted && !talking && cur == anims["idle"] && waveNow()) {
                //a voz da apresentação ficou pronta: agora sim
                helloUntil = -1f; wave(t)
            } else {
                if (helloUntil >= 0f && (t > helloUntil || hello() == 2)) { helloUntil = -1f; greeted = true; nextLook = t + 3f; tell(onHelloMissed) }
                val curName = anims.entries.firstOrNull { it.value == cur }?.key ?: ""
                if (celebrateSoon) { celebrateSoon = false; poked.set(true) }
                val wantLook = lookRequest.getAndSet(false)
                reactRequest.getAndSet(null)?.let { if (anims.containsKey(it)) reaction = it }
                val tapAt = pendingTap.getAndSet(null)
                val hit = tapAt?.let { hitTest(it[0], it[1]) } ?: 0
                if (hit == CompanionHit.BODY) poked.set(true)
                when {
                    //reação de uma fala (bravinha, olhar o plano de fundo...)
                    reaction != null && curName !in JUMPS && curName !in CompanionTouch.SCENES -> {
                        val rn = reaction!!; reaction = null
                        play(rn, t, 0.45f, false); nextLook = t + 9f; markAnger(t)
                    }
                    curName in CompanionTouch.SCENES || curName == "look_back" -> { poked.set(false); if (curDone(t, 0.5f)) play(afterGesture(t), t, 0.8f, true) }
                    //tocou na cabeça ou num pé: cada toque tem a reação dele
                    hit in TOUCHED && curName !in JUMPS && touched(hit, t) -> Unit
                    poked.getAndSet(false) && curName !in JUMPS -> {
                        //mistura longa: o pulo começa com um instantinho parado, então vem macio de qualquer movimento (falando, olhando...)
                        lastJump = JUMPS.filter { it != lastJump && anims.containsKey(it) }.randomOrNull() ?: "jump"
                        play(lastJump, t, 0.5f, false); happyFrom = t + 0.2f; happyUntil = t + dur(anims[lastJump] ?: 0) - 0.2f
                    }
                    curName in JUMPS -> if (curDone(t, 0.4f)) play(afterGesture(t), t, 0.65f, true)
                    curName == "heart" -> if (curDone(t, 0.45f)) play(afterGesture(t), t, 0.7f, true)
                    curName == "point" -> if (curDone(t, 0.45f)) play(afterGesture(t), t, 0.7f, true)
                    //contando nos dedos: a fala "1, 2, 3" é dela mesma, não troca pra animação de falar
                    curName == "count" -> if (curDone(t, 0.6f)) { play(afterGesture(t), t, 0.9f, true); nextLook = t + 3.5f + Random.nextFloat() * 3f }
                    //falando: troca de gesto no fim de cada laço (nunca o mesmo duas vezes seguidas)
                    curName.startsWith("talk") -> {
                        val local = (t - curStart) % max(0.01f, dur(cur))
                        when {
                            loopEnd(t, 0.06f) -> { play(afterGesture(t, curName), t, 0.9f, true); if (!talking) nextLook = t + 3.5f + Random.nextFloat() * 2.5f }
                            //a fala acabou: o braço que está subindo termina o gesto antes de descer (nunca volta do meio do caminho)
                            !talking && (local < 0.10f || local > 0.95f) -> { play("idle", t, 0.8f, true); nextLook = t + 3.5f + Random.nextFloat() * 2.5f }
                        }
                    }
                    talking && curName == "idle" -> { val g = afterGesture(t); if (g != "idle") play(g, t, 0.7f, true) else nextLook = max(nextLook, t + 2f) }
                    talking -> { val g = afterGesture(t); play(g, t, 0.7f, true); if (g == "idle") nextLook = t + 3f }
                    curName in IDLE_EXTRAS -> if (curDone(t, 0.6f)) {
                        play("idle", t, 0.9f, true); nextLook = t + 3f + Random.nextFloat() * 3f
                    }
                    wantLook -> play("look_around", t, 0.7f, false)
                    t > nextLook -> {
                        //parada: de tempos em tempos faz um movimento aleatório (nunca o mesmo duas vezes seguidas)
                        //a contagem é falada: não vem logo depois de outra fala nem toda hora
                        val options = IDLE_EXTRAS.filter { anims.containsKey(it) && it != lastExtra && (it != "count" || (t > nextCount && t - lastTalk > 15f)) }
                        val pick = if (options.isEmpty()) "look_around" else options[Random.nextInt(options.size)]
                        lastExtra = pick
                        play(pick, t, 0.8f, false)
                        if (pick == "count") {
                            nextCount = t + 100f + Random.nextFloat() * 50f
                            val voice = runCatching { countBeats() }.getOrNull(); val w = BeatWarp.of(voice); countWarp = w
                            //a voz sai um tiquinho antes da batida para o som do "1" cair junto com o dedo
                            countSayAt = t + BeatWarp.BEATS[0] - (voice?.getOrNull(0) ?: 0f) - BeatWarp.SOUND
                            val two = t + (w?.beat(1) ?: BeatWarp.BEATS[1]); val three = t + (w?.beat(2) ?: BeatWarp.BEATS[2])
                            winkFrom = two - 0.02f; winkUntil = two + 0.46f; happyFrom = three - 0.06f; happyUntil = three + 1.05f
                        }
                        nextLook = t + 1000f
                    }
                    else -> play("idle", t, 0.8f, true)
                }
            }
        }
        if (phase != Phase.LIVE) { poked.set(false); pendingTap.set(null) }
        if (talking) lastTalk = t
        if (helloSayAt in 0f..t) { helloSayAt = -1f; greet() }
        if (countSayAt in 0f..t) {
            countSayAt = -1f
            if (anims.entries.firstOrNull { it.value == cur }?.key == "count") onCount?.let { cb -> android.os.Handler(android.os.Looper.getMainLooper()).post { cb() } }
        }
        if (touchSayAt in 0f..t) { touchSayAt = -1f; tell(onTouchSaid) }

        // ---------- corpo inteiro: arrastar gira em volta dela, livre (só de pé) ----------
        val d = pendingDrag.getAndSet(0f) * 0.4f
        val yawBefore = yaw
        if (errand.active) {
            yawVel = 0f; yaw = errand.yaw
        } else if (phase == Phase.LIVE && anims.entries.firstOrNull { it.value == cur }?.key in CompanionTouch.BEHIND) {
            //olhando por cima do ombro para quem mexeu no cabelo ou nas costas: até a animação acabar ninguém gira ela
            yaw += yawVel * dt; yawVel *= exp(-16f * dt)
        } else if (phase == Phase.LIVE) {
            if (d != 0f) {
                yaw += d
                if (dt > 0f) yawVel += (d / dt - yawVel) * 0.5f
            } else if (!dragging) {
                //soltou: continua girando um pouquinho e para macio
                yaw += yawVel * dt
                yawVel *= exp(-4.5f * dt)
            } else yawVel *= exp(-12f * dt)
        } else {
            //sentada no sofá ou acenando: volta de frente pelo caminho mais curto
            yawVel = 0f
            yaw = ((yaw + 180f) % 360f + 360f) % 360f - 180f
            yaw *= exp(-4f * dt)
        }
        if (yaw > 3600f || yaw < -3600f) yaw %= 360f
        val m = FloatArray(16)
        yawAround(m, yaw, STAND_Z)
        val rx = if (errand.active) errand.x else 0f; val rz = if (errand.active) errand.z else 0f
        m[12] += rx; m[14] += rz
        tm.setTransform(tm.getInstance(ch.root), m)

        // ---------- esqueleto ----------
        val a = ch.instance.animator
        if (cur >= 0) {
            //na cena do botão, a animação e o caminho do corpo andam no mesmo relógio: o pé não escorrega
            a.applyAnimation(cur, animTime(cur, if (errand.active) errand.clipTime else clock(t), curLoop))
        }
        //depois de uma volta inteira o giro recomeça do zero: é o mesmo lugar, não um giro ao contrário
        yawStep = yaw - yawBefore; if (yawStep > 180f) yawStep -= 360f; if (yawStep < -180f) yawStep += 360f
        if (kotlin.math.abs(yawStep) > 90f) yawStep = 0f
        if (dt > 0f) yawShown += (yawStep / dt - yawShown) * (1f - exp(-dt * 14f))
        motionScene.yawX = rx; motionScene.yawZ = STAND_Z + rz
        //a câmera antes do corpo: o dedo mira no ponto da tela que este quadro vai mostrar
        frameShot(dt)
        applyMotion(dt, clock(t), standAt < 0f || t - standAt < OFF_SOFA)
        a.updateBoneMatrices()
        updateProp(dt)

        updateFace(t, dt)
        snow.update(engine, scene, if (standAt < 0f || t < standAt) -1f else t - standAt)
        updateAnger(t)
    }

    /** Começa a reação de um toque; false = este modelo não tem a animação. */
    private fun touched(hit: Int, t: Float): Boolean {
        val spot = TOUCHED.getValue(hit); val behind = spot.behind
        if (behind) overSide = if (spot == HyokaLines.Spot.HEEL) CompanionTouch.heelSide(yaw, hit == CompanionHit.LEFT_HEEL) else CompanionTouch.side(yaw)
        val name = runCatching { touchScene(spot) }.getOrDefault("").let { if (behind) CompanionTouch.sided(it, overSide) else it }; val s = CompanionTouch.SCENES[name] ?: return false
        if (!anims.containsKey(name)) return false
        play(name, t, 0.35f, false); touchSayAt = t + s.voiceAt; nextLook = t + 9f; markAnger(t)
        return true
    }
    private fun markAnger(t: Float) { touchNow?.mark?.let { angerFrom = t + it.start; angerUntil = t + it.endInclusive } }

    private fun updateAnger(t: Float) {
        val a = when {
            t < angerFrom || t > angerUntil + 0.3f -> 0f
            t < angerFrom + 0.15f -> (t - angerFrom) / 0.15f
            t > angerUntil -> 1f - (t - angerUntil) / 0.3f
            else -> 1f
        }
        if (a <= 0f || headEntity == 0) { if (angerMark.value != null) angerMark.value = null; return }
        val tm = engine.transformManager
        val w = FloatArray(16); tm.getWorldTransform(tm.getInstance(headEntity), w)
        val r = rot3(w)
        //testa, do lado direito da tela (lado esquerdo dela), um pouco pra frente
        //(olhando por cima do ombro, do lado que a pessoa está vendo)
        val ox = if (touchNow != null && touchNow in CompanionTouch.BEHIND.values) 0.062f * overSide else 0.062f; val oy = 0.165f; val oz = 0.07f
        val p = doubleArrayOf(
            (w[12] + r[0] * ox + r[3] * oy + r[6] * oz).toDouble(),
            (w[13] + r[1] * ox + r[4] * oy + r[7] * oz).toDouble(),
            (w[14] + r[2] * ox + r[5] * oy + r[8] * oz).toDouble()
        )
        val view = DoubleArray(16).also { camera.getViewMatrix(it) }
        val proj = DoubleArray(16).also { camera.getProjectionMatrix(it) }
        val eye = DoubleArray(3).also { camera.getPosition(it) }
        //o símbolo é da testa: de lado ele vai sumindo, e de costas a cabeça fica na frente dele
        val shown = a * facing(doubleArrayOf(p[0] - w[12] - r[3] * 0.14f, p[1] - w[13] - r[4] * 0.14f, p[2] - w[14] - r[5] * 0.14f), doubleArrayOf(eye[0] - p[0], eye[1] - p[1], eye[2] - p[2]))
        if (shown <= 0f) { if (angerMark.value != null) angerMark.value = null; return }
        val c = toScreen(p, view, proj) ?: run { angerMark.value = null; return }
        val up = toScreen(doubleArrayOf(p[0], p[1] + 0.045, p[2]), view, proj) ?: return
        //pulsando (o "tique" de raiva de anime) e aparecendo com um pulinho
        val pop = if (t - angerFrom < 0.25f) 0.6f + 0.4f * ((t - angerFrom) / 0.25f) else 1f
        val pulse = 1f + 0.16f * sin((t - angerFrom) * 11f)
        angerMark.value = floatArrayOf(c[0], c[1], kotlin.math.abs(c[1] - up[1]) * pop * pulse, shown)
    }

    /** 1 = virado para a câmera, 0 = escondido atrás da cabeça */
    private fun facing(out: DoubleArray, eye: DoubleArray): Float {
        fun len(v: DoubleArray) = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-9)
        val d = ((out[0] * eye[0] + out[1] * eye[1] + out[2] * eye[2]) / (len(out) * len(eye))).toFloat()
        val u = ((d - 0.04f) / 0.26f).coerceIn(0f, 1f); return u * u * (3f - 2f * u)
    }

    private fun tell(cb: (() -> Unit)?) { if (cb != null) android.os.Handler(android.os.Looper.getMainLooper()).post { cb() } }

    private fun waveNow() = runCatching { hello() }.getOrDefault(1) == 1
    private fun wave(t: Float) {
        setPhase(Phase.WAVE, t)
        val name = runCatching { helloScene() }.getOrNull(); val own = name?.takeIf { anims.containsKey(it) }?.let { CompanionHello.SCENES[it] }
        if (own == null) { play("wave", t, 0.45f, false); greet(); return }
        //uma animação só para esta fala: a voz entra quando o primeiro gesto está chegando
        val voice = runCatching { helloBeats() }.onFailure { Logger.warning(tag, "greeting timing unavailable", it) }.getOrNull()
        play(name, t, 0.45f, false)
        helloNow = own; helloWarp = own.warp(voice?.first, voice?.second ?: 0f); helloSayAt = t + own.voiceAt(voice?.first)
    }

    private fun greet() {
        if (greeted) return
        greeted = true
        tell(onGreeting)
    }

    // ---------------------------------------------------------------------------------------------
    // rosto: piscar sempre, boca com a voz, carinha feliz nos pulinhos

    private fun updateFace(t: Float, dt: Float) {
        if (faceEntities.isEmpty()) return
        voiceMouth[0] = 0f; voiceMouth[1] = 0f
        //a boca só segue o som de verdade da voz: em silêncio fica fechada
        if (talking) runCatching { mouthShape(voiceMouth) }
        //no susto ela abre os olhos e a boquinha, e aos poucos volta ao normal quando vê quem é
        var scared = 0f
        if (phase == Phase.STAND) {
            val u = t - phaseStart
            val w = startle.wideUntil; scared = if (u < 0.03f) 0f else if (u < w) 1f else (1f - (u - w) / 0.4f).coerceIn(0f, 1f)
            val gasp = (u - 0.05f) / 0.75f
            if (gasp in 0f..1f) { voiceMouth[0] = max(voiceMouth[0], 0.34f * sin(gasp * PI.toFloat())); if (!talking) voiceMouth[1] = -0.7f }
        }
        //o botão se abriu na frente dela: um "ó" de encanto
        if (errand.gasp > 0f) { voiceMouth[0] = max(voiceMouth[0], 0.42f * errand.gasp); if (!talking) voiceMouth[1] = -0.6f }
        val greeting = helloNow; val g = if (greeting != null) clock(t) else 0f
        val reacting = touchNow; val rt = if (reacting != null) clock(t) else 0f
        if (reacting?.wide(rt) == true) scared = max(scared, 0.8f)
        val mad = if (reacting?.mad(rt) == true) 1f else 0f
        val shut = t in eyesShutFrom..eyesShutUntil || reacting?.eyesShut(rt) == true || errand.eyesClosed || greeting?.eyesShut(g) == true ||
            (phase == Phase.STAND && (t - standAt in SHAKE_FROM..SHAKE_TO || startle.eyesShut(t - phaseStart)))
        val glad = t in happyFrom..happyUntil || errand.glad || greeting?.happy(g) == true || reacting?.joy(rt) == true
        val winking = t in winkFrom..winkUntil || errand.aiming || greeting?.winking(g) == true || reacting?.winking(rt) == true
        if (!faceTried && face.ready) {
            faceTried = true
            faceLive = runCatching {
                val rm = engine.renderableManager
                val e = faceEntities.getValue("e0m0")
                face.bind(engine, rm.getMaterialInstanceAt(rm.getInstance(e), 0))
            }.onFailure { Logger.warning(tag, "animated face unavailable", it) }.getOrDefault(false)
            if (faceLive && faceKey != "e0m0") {
                scene.addEntity(faceEntities.getValue("e0m0")); faceEntities[faceKey]?.let { scene.remove(it) }; faceKey = "e0m0"
            }
        }
        if (faceLive) {
            val smile = if (mad > 0f) -1f else if (errand.aiming || greeting != null || (winkUntil >= 0f && t in winkFrom - 0.2f..winkUntil + 0.8f)) 0.9f else if (phase == Phase.LIVE) 0.45f else 0.2f
            face.update(engine, t, dt, voiceMouth[0], voiceMouth[1], glad, shut, winking, smile,
                //no tchauzinho, calada, é só um sorriso aberto: a boca parada bem aberta parecia fala sem som
                if (errand.glad) 0.34f else 0.62f, talking, scared, if (phase == Phase.SIT) 1f else 0f, mad, if (reacting?.sly(rt) == true) 1f else 0f)
            return
        }
        // ---------- reserva: uma malha por expressão ----------
        if (t >= nextBlink) {
            blinkEnd = t + 0.12f
            nextBlink = if (Random.nextFloat() < 0.18f) t + 0.32f else t + 2.2f + Random.nextFloat() * 3.6f
        }
        mouth += (voiceMouth[0] - mouth) * (1f - exp(-dt * 22f))
        val key = when {
            glad && !talking -> "happy"
            else -> "e${if (t < blinkEnd || shut) 1 else 0}m${when { mouth < 0.16f -> 0; mouth < 0.48f -> 1; else -> 2 }}"
        }
        if (key != faceKey) {
            val next = faceEntities[key] ?: return
            //coloca a expressão nova antes de tirar a velha: nunca fica um quadro sem rosto
            scene.addEntity(next)
            faceEntities[faceKey]?.let { scene.remove(it) }
            faceKey = key
        }
    }

    // ---------------------------------------------------------------------------------------------
    // o botão que ela traz

    /** Metade da largura que a câmera mostra na distância dela (metros). */
    private fun halfWidth(): Float = 0.249f * 3.86f * vpW / max(1, vpH)

    /** Começa a cena (só se ela já estiver de pé e à toa). */
    fun startErrand(tone: com.russoviller.cryogenic.assistant.Tone): Boolean {
        if (phase != Phase.LIVE || errand.active || !prop.ready || errand.paths.isEmpty() || !CompanionErrand.CLIPS.all { anims.containsKey(it) }) return false
        yaw = ((yaw + 180f) % 360f + 360f) % 360f - 180f
        errandClip = ""; errand.start(yaw, tone)
        return true
    }
    /** Abre a palma da mão com um botão para a pessoa tocar (só se ela já estiver de pé e à toa). */
    fun startOffer(): Boolean {
        if (phase != Phase.LIVE || errand.active || !prop.ready || !CompanionErrand.OFFER_CLIPS.all { anims.containsKey(it) }) return false
        yaw = ((yaw + 180f) % 360f + 360f) % 360f - 180f
        errandClip = ""; errand.offer(yaw)
        return true
    }
    /** Puxa do ar o menu das versões e passa a lista (só se ela já estiver de pé e à toa). */
    fun startMenu(ways: IntArray): Boolean {
        if (phase != Phase.LIVE || errand.active || !CompanionErrand.MENU_CLIPS.all { anims.containsKey(it) }) return false
        yaw = ((yaw + 180f) % 360f + 360f) % 360f - 180f
        errandClip = ""; errand.openMenu(yaw, ways)
        return true
    }
    val standing: Boolean get() = phase == Phase.LIVE && !errand.active
    /** a pessoa tocou no botão da palma */
    var onButtonTouched: (() -> Unit)? = null
    /** O dedo em (x, y) da tela está em cima do botão da palma? Devolve o ponto dele que foi tocado (metros, a partir do meio). */
    private fun onButton(x: Float, y: Float): Pair<Float, Float>? {
        if (errand.stage != CompanionErrand.Stage.HOLD && errand.stage != CompanionErrand.Stage.OFFER || errand.button.phase != 2) return null
        val view = DoubleArray(16).also { camera.getViewMatrix(it) }; val proj = DoubleArray(16).also { camera.getProjectionMatrix(it) }
        fun at(u: Float, v: Float) = toScreen(DoubleArray(3) { (propM[12 + it] + propM[it] * u + propM[4 + it] * v).toDouble() }, view, proj)
        return CompanionHit.within(x, y, at(0f, 0f), at(CompanionErrand.W / 2f, 0f), at(0f, CompanionErrand.H / 2f))?.let { (u, v) -> u * CompanionErrand.W / 2f to v * CompanionErrand.H / 2f }
    }
    /** Pulinho de comemoração assim que ela estiver no lugar. */
    fun celebrate() { celebrateSoon = true }
    @Volatile private var celebrateSoon = false

    /** Texto do botão agora ([next] = só no próximo clique, com a onda que sai do dedo). */
    fun propLabel(ink: android.graphics.Bitmap, next: Boolean) = prop.label(ink, next)

    private fun boneMatrix(name: String, out: FloatArray): Boolean {
        val tm = engine.transformManager
        tm.getWorldTransform(tm.getInstance(hitBones[name] ?: return false), out)
        return true
    }

    /** As mãos seguram e o dedo empurra de verdade: a posição dele sai dos ossos deste quadro. */
    private fun updateProp(dt: Float) {
        val b = errand.button
        val pointing = errand.active && !errand.browsing && boneMatrix("RightIndex2", finger)
        if (pointing) b.fingertip(finger, fingertip)
        //no menu quem mexe é a esquerda
        val browsing = errand.browsing && boneMatrix("LeftIndex2", finger)
        if (browsing) b.fingertip(finger, fingertip, left = true)
        val show = errand.active && b.visible && boneMatrix("LeftHand", handL) && boneMatrix("RightHand", handR) &&
            b.update(dt, handL, handR, if (pointing) fingertip else null, propM)
        prop.update(engine, scene, b, if (show) propM else null, errand.working, browsing, if (pointing || browsing) fingertip else null, dt)
    }

    /** Com o botão na palma a câmera chega mais perto, bem devagar, e volta quando ela guarda ele. */
    private var near = 0f
    private var nearVel = 0f
    /** Uma telinha dela está aberta, e onde ela fica enquanto isso (0 a 1, da esquerda para a direita). */
    @Volatile var menuShown = false
    @Volatile var besideMenu = 0.5f
    private var pan = 0f
    private var panVel = 0f
    private fun frameShot(dt: Float) {
        val to = if (errand.active && errand.close) 1f else 0f
        //ela mesma não anda: a câmera desliza, e ela vai parar em [besideMenu] com a telinha do lado
        val aside = if (menuShown || errand.browsing) errand.x + (0.5f - besideMenu) * VIEW_HEIGHT * vpW / vpH else 0f
        if (to == 0f && near == 0f && aside == 0f && pan == 0f) return
        run {
            val w = 4.6f; val e = exp(-w * dt); val d = pan - aside; val q = (panVel + w * d) * dt
            panVel = (panVel - w * q) * e; pan = aside + (d + q) * e
            if (aside == 0f && kotlin.math.abs(pan) < 0.0005f && kotlin.math.abs(panVel) < 0.001f) { pan = 0f; panVel = 0f }
        }
        //mola sem passar do ponto: sai e chega macia
        val w = 2.3f; val e = exp(-w * dt); val d = near - to; val q = (nearVel + w * d) * dt
        nearVel = (nearVel - w * q) * e; near = to + (d + q) * e
        if (to == 0f && near < 0.0005f && kotlin.math.abs(nearVel) < 0.001f) { near = 0f; nearVel = 0f }
        fun mix(a: Double, b: Double) = a + (b - a) * near
        camera.lookAt(pan + mix(0.0, 0.06), mix(0.98, 1.10), mix(4.2, 3.22), pan + mix(0.0, 0.06), mix(0.80, 0.97), mix(0.25, 0.28), 0.0, 1.0, 0.0)
    }

    /** Giro em Y em volta do ponto (0, 0, z). */
    private fun yawAround(out: FloatArray, yawDeg: Float, z: Float) {
        val r = Math.toRadians(yawDeg.toDouble())
        val c = cos(r).toFloat(); val sn = sin(r).toFloat()
        out.fill(0f)
        out[0] = c; out[2] = -sn
        out[5] = 1f
        out[8] = sn; out[10] = c
        out[12] = -sn * z; out[14] = z - c * z; out[15] = 1f
    }

    /** Recomeça a cena de entrada. */
    fun replay() {
        startNanos = 0L; lastNanos = 0L; greeted = false; startledSaid = false; seenSaid = false; helloUntil = -1f; helloNow = null; helloSayAt = -1f
        phase = Phase.SIT; phaseStart = 0f; nextCount = 0f; lastTalk = 0f; standAt = -1f; cur = -1; happyUntil = -1f; eyesShutUntil = -1f; touchSayAt = -1f;countSayAt = -1f; pointAt = -1f; heartAt = -1f; winkFrom = -1f; winkUntil = -1f; errand.cancel(); errandClip = ""; angerUntil = -1f; reaction = null; angerMark.value = null
        motion?.reset(); yawShown = 0f; near = 0.001f; nearVel = 0f
    }

    fun destroy() {
        pause()
        uiHelper.detach()
        character?.let { scene.removeEntities(it.entities); assetLoader.destroyAsset(it) }
        snow.leave(scene)
        sofa?.let { assetLoader.destroyAsset(it) }
        snow.destroy(engine)
        prop.leave(scene)
        prop.destroy(engine)
        errand.cancel()
        character = null; sofa = null
        face.destroy(engine)
        faceEntities.clear()
        resourceLoader.destroy()
        assetLoader.destroy()
        materials.destroyMaterials()
        materials.destroy()
        swapChain?.let { engine.destroySwapChain(it) }
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }
}
