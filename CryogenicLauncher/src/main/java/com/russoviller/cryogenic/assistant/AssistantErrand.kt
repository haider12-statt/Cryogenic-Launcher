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

package com.russoviller.cryogenic.assistant

import com.russoviller.cryogenic.assistant.voice.SpeechText
import com.russoviller.cryogenic.game.download.assets.platform.Platform
import com.russoviller.cryogenic.game.download.assets.platform.PlatformVersion
import com.russoviller.cryogenic.game.download.assets.platform.getProject
import com.russoviller.cryogenic.game.download.assets.platform.getVersions
import com.russoviller.cryogenic.ui.screens.NestedNavKey
import com.russoviller.cryogenic.ui.screens.content.download.assets.elements.initAll
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** O palco 3D visto pelo assistente: ele dá as ordens, ela atua. */
interface StageActor {
    /** Ela está de pé e livre para sair. */
    val standing: Boolean
    /** Faz o gesto que combina com o jeito do pedido e sai da tela. */
    fun begin(tone: Tone): Boolean
    fun comeBack(withButton: Boolean)
    fun press()
    /** O botão que ela apertou vira o menu das versões; [ways] = as passadas na lista até achar (ver [HerMenu.ways]). */
    fun turnMenu(ways: IntArray): Boolean
    /** Puxa do ar o menu das versões, sem botão nenhum. */
    fun openMenu(ways: IntArray): Boolean
    /** Toca no que achou no menu; [bye] = já emenda no tchauzinho, [kiss] = com um beijinho antes. */
    fun pick(bye: Boolean, kiss: Boolean)
    /** Fecha a mão do menu e fica no lugar em que está. */
    fun settle()
    fun finish()
    fun celebrate()
    /** O texto do botão que ela vai trazer. */
    fun label(text: String)
    /** Abre a palma da mão, com o botão surgindo dela, e espera a pessoa tocar nele ("touch"). */
    fun offer(): Boolean
    /** O botão da comunidade no Discord. */
    fun discordLabel()
    /** Avisos da cena: "away", "ready", "tap", "rest", "offer", "touch", "end"; e os do menu: "menu", "swipe", "found", "aim", "pick", "bye". */
    var onCue: ((String) -> Unit)?
}

/** Procura a versão certa do ZALITH OPTIMIZED no CurseForge (o mesmo projeto da aba Otimização). */
object ZalithFinder {
    /** [missing]: o que a pessoa pediu a mais (shader, PvP...) e não existe nessa versão do jogo. */
    class Found(val version: PlatformVersion, val game: String, val label: String, val missing: Set<String> = emptySet())
    /** Não tem para essa versão do jogo; [games] = as que têm (já com o loader pedido, se houver). */
    class NotFound(val games: List<String>, val loader: String?) : Exception("version not available")
    /** Tem para essa versão do jogo, mas não com o loader pedido; [games] = onde esse loader existe; [has] = os que [game] tem. */
    class WrongLoader(val game: String, val loader: String, val games: List<String>, val has: List<String>) : Exception("loader not available")

    private const val PROJECT = NestedNavKey.DownloadModPack.OPTIMIZATION_MODPACK_ID
    private val cache = java.util.concurrent.atomic.AtomicReference<Pair<Long, List<PlatformVersion>>?>(null)

    /** Uma publicação já entendida: para que jogo, com que loader e o que tem a mais. */
    internal class Entry(val version: PlatformVersion, val games: List<String>, val loader: String, val extras: Set<String>)

    /** Todas as publicações, da mais recente para a mais antiga. O initAll vem antes de tudo: sem ele o arquivo do CurseForge não tem dados. */
    private suspend fun all(): List<PlatformVersion> {
        cache.get()?.let { (at, list) -> if (System.currentTimeMillis() - at < 5 * 60_000L) return list }
        val list = withContext(Dispatchers.IO) { getVersions(PROJECT, Platform.CURSEFORGE).initAll(PROJECT) }
        if (list.isEmpty()) throw java.io.IOException("CurseForge returned no files")
        cache.set(System.currentTimeMillis() to list)
        return list
    }

    /** O ícone do modpack, para a versão instalada ficar com ele (sem ele a instalação segue do mesmo jeito). */
    suspend fun icon(): String? = withTimeoutOrNull(12_000) {
        var url: String? = null
        withContext(Dispatchers.IO) { getProject<Unit>(PROJECT, Platform.CURSEFORGE, onSuccess = { url = it.platformIconUrl() }, onError = { _, _ -> }) }
        url
    }

    /** Tudo o que há no CurseForge, da versão mais nova do Minecraft para a mais antiga, com a [pack] achada. */
    suspend fun menu(pack: Found): VersionMenu = menu(read(all()), pack)

    internal fun menu(list: List<Entry>, pack: Found): VersionMenu {
        fun game(e: Entry) = if (pack.game in e.games) pack.game else e.games.maxWithOrNull(::compare).orEmpty()
        val sorted = list.sortedWith { a, b -> compare(game(b), game(a)) }
        val rows = sorted.map { e -> VersionMenu.Row(e.version.platformId(), listOf("Zalith Optimized", game(e)).filter { it.isNotEmpty() }.joinToString(" "),
            (listOf(e.loader, packVersion(e.version, game(e))) + e.extras.sorted().map { "+ $it" }).joinToString(" • "), null) }
        return VersionMenu(VersionMenu.Kind.PACK, rows, sorted.indexOfFirst { it.version === pack.version }.coerceAtLeast(0))
    }

    /** Versões do Minecraft que têm o modpack (com o [loader], se pedido), da mais nova para a mais antiga. */
    suspend fun games(loader: String? = null): List<String> = games(read(all()), loader)

    internal fun games(list: List<Entry>, loader: String? = null): List<String> =
        list.filter { loader == null || it.loader == loader }.flatMap { it.games }.distinct().sortedWith { a, b -> compare(b, a) }

    /** A publicação mais recente que atende ao pedido. */
    suspend fun find(request: AssistantIntent.InstallZalith): Found = choose(read(all()), request)

    internal fun read(list: List<PlatformVersion>): List<Entry> = list.map { v ->
        val name = v.platformDisplayName()
        //o nome manda: há arquivo marcado como 26.3 no site que na verdade é da 26.1.2
        val named = GAME.find(name)?.value
        val tags = v.platformLoaders().map { it.getDisplayName() }
        Entry(v, if (named != null) listOf(named) else v.platformGameVersion().toList(), loaderOf(name, tags), extrasOf(name))
    }

    internal fun choose(list: List<Entry>, request: AssistantIntent.InstallZalith): Found {
        //edições com nome próprio (Wonderland...): valem se a pessoa falou o nome
        val extras = request.extras + list.flatMap { it.extras }.toSet().filter { it.lowercase() in request.words }
        val loader = request.loader
        val everywhere = games(list)
        val same = if (loader == null) list else list.filter { it.loader == loader }
        val games = games(same)
        fun match(g: String) = everywhere.firstOrNull { it == g } ?: everywhere.firstOrNull { it.startsWith("$g.") }
        val wanted = when (val g = request.version) {
            null -> games.firstOrNull { v -> same.any { v in it.games && it.extras == extras } } ?: games.firstOrNull() ?: throw NotFound(everywhere, loader)
            else -> {
                //"26.1" também aceita 26.1.2 se a 26.1 pura não existir
                val exact = games.firstOrNull { it == g } ?: games.firstOrNull { it.startsWith("$g.") }
                exact ?: match(g)?.let { real -> throw WrongLoader(real, loader ?: "", games, list.filter { real in it.games }.map { it.loader }.distinct()) }
                    ?: throw NotFound(games.ifEmpty { everywhere }, loader)
            }
        }
        //a lista já vem da mais recente para a mais antiga e o minWith fica com a primeira entre iguais. Sem pedir nada a
        //mais vai o modpack normal; sem dizer o loader vai o Fabric, se existir
        val e = same.filter { wanted in it.games }.minWith(compareBy(
            { (extras - it.extras).size * 10 + (it.extras - extras).size },
            { if (loader != null || it.loader == AssistantIntent.FABRIC) 0 else 1 }
        ))
        val tail = (if (e.loader == AssistantIntent.FABRIC) "" else " ${e.loader}") + e.extras.sorted().joinToString("") { " + $it" }
        return Found(e.version, wanted, "$wanted$tail - ${packVersion(e.version, wanted)}", extras - e.extras)
    }

    private val GAME = Regex("(?<![\\d.v])(1\\.\\d{1,2}(\\.\\d{1,2})?|[2-9]\\d\\.\\d{1,2}(\\.\\d{1,2})?)(?![\\d.]*\\d)")

    internal fun loaderOf(name: String, tags: List<String>): String {
        val n = name.uppercase()
        return when {
            tags.any { it.equals("NeoForge", true) } || Regex("\\bNEO(FORGE)?\\b").containsMatchIn(n) -> AssistantIntent.NEOFORGE
            tags.any { it.equals("Forge", true) } || Regex("\\bFORGE\\b").containsMatchIn(n) -> AssistantIntent.FORGE
            else -> AssistantIntent.FABRIC
        }
    }

    /** "ZALITH OPTIMIZED + WONDERLAND - FORGE - 1.20.1 • v1.0" → [WONDERLAND]; o modpack normal não tem nenhum. */
    internal fun extrasOf(name: String): Set<String> {
        val all = name.uppercase().substringAfter("OPTIMIZED", "")
        val head = GAME.find(all)?.let { all.substring(0, it.range.first) } ?: all.substringBefore(" • ")
        return head.split('+', ' ', '-').map { it.trim() }.mapNotNull { w ->
            when {
                w.isEmpty() || w.none(Char::isLetter) || w in PLAIN || Regex("V[\\d.]+").matches(w) -> null
                w.startsWith("SHADER") -> "SHADER"
                w.startsWith("DISTANT") || w.startsWith("HORIZON") -> "DH"
                else -> w
            }
        }.toSet()
    }
    private val PLAIN = setOf("OPTI", "FABRIC", "FORGE", "NEO", "NEOFORGE", "QUILT", "AND", "E")

    /** "ZALITH OPTIMIZED - 26.4 • v1.5" → "v1.5" */
    internal fun packVersion(v: PlatformVersion, game: String): String = packVersion(listOf(v.platformDisplayName(), v.platformFileName()), game)

    internal fun packVersion(names: List<String>, game: String): String {
        for (n in names) {
            val clean = n.removeSuffix(".zip").removeSuffix(".mrpack")
            Regex("(?i)\\bv\\.? ?(\\d+(?:\\.\\d+)*[a-z]?)").findAll(clean).map { it.groupValues[1] }.lastOrNull { it != game }?.let { return "v$it" }
            Regex("\\d+(?:\\.\\d+)+").findAll(clean).map { it.value }.lastOrNull { it != game }?.let { return "v$it" }
        }
        return names.first().take(24)
    }

    private fun compare(a: String, b: String): Int {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }; val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) { val d = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 }); if (d != 0) return d }
        return 0
    }
}

/** Uma instalação pronta para começar: a tela abre a instalação padrão de modpack do Launcher com ela. */
class InstallOrder(val version: PlatformVersion, val label: String, val icon: String?)

/**
 * "Instala o Zalith Optimized pra mim": ela responde no clima do pedido ([Tone]), sai da tela, volta com o botão Otimização, põe do lado
 * e aperta. O botão vira um menu com todas as versões do modpack; ela passa a lista até achar a pedida, toca nela, toca em Instalar e aí
 * começa a instalação padrão. A cena anda no ritmo da voz.
 */
internal class ZalithErrand(
    private val lang: Lang,
    /** o jeito como a pessoa pediu: as falas e o gesto da saída seguem ele */
    val tone: Tone,
    private val actor: () -> StageActor?,
    /** fala (e escreve no chat) uma linha e volta quando ela terminou; o segundo parâmetro é chamado quando a voz começa */
    private val speak: suspend (String, () -> Unit) -> Unit,
    /** vai gerando a voz de uma linha que vem depois */
    private val prepare: (String) -> Unit,
    private val install: (InstallOrder) -> Unit,
    /** mostra o menu das versões (null = fecha) */
    private val show: (VersionMenu?) -> Unit,
    /** ela fez uma pergunta (essa versão não tem, quer outra?): a próxima mensagem é a resposta */
    private val ask: (AssistantIntent.Topic) -> Unit,
    /** a voz desta fala já está guardada no aparelho? */
    private val ready: (String) -> Boolean = { true },
    /** a pessoa já está esperando ouvir esta: passa na frente das outras */
    private val rush: (String) -> Unit = prepare
) {
    private var lastCue = HashMap<String, CompletableDeferred<Unit>>()
    private fun cue(name: String) = synchronized(lastCue) { lastCue.getOrPut(name) { CompletableDeferred() } }
    private suspend fun await(name: String, ms: Long) = withTimeoutOrNull(ms) { cue(name).await() } != null

    private suspend fun say(text: String) = speak(text) {}

    suspend fun run(scope: CoroutineScope, request: AssistantIntent.InstallZalith) {
        val stage = withTimeoutOrNull(14_000) { while (actor()?.standing != true) { if (actor() == null) return@withTimeoutOrNull null; delay(120) }; actor() }
        val search = scope.async { lookUp(request) }
        val icon = scope.async { ZalithFinder.icon() }
        val leave = pick(lang.of(leavePt, leaveEn, leaveZh)); rush(leave)
        //já dá pra saber que não tem? então nem sai do lugar: fala e oferece o que existe
        withTimeoutOrNull(1_300) { search.join() }
        if (search.isCompleted) refusal(request, search.await().exceptionOrNull())?.let { icon.cancel(); say(it); return }
        val back = pick(lang.of(backPt, backEn, backZh))
        val happy = pick(lang.of(donePt, doneEn, doneZh)); done = happy; home = pick(lang.of(homePt, homeEn, homeZh))
        prepare(back)
        var hand: MenuHand<VersionMenu>? = null
        stage?.onCue = { cue(it).complete(Unit); hand?.cue(it) }
        val acting = stage != null
        try {
            var walking = false
            val voice = CompletableDeferred<Unit>()
            val talk = scope.async { speak(leave) { voice.complete(Unit) } }
            if (acting) {
                //o gesto (o "ai ai ai", a mão no peito, o pulinho...) sai junto com a voz
                withTimeoutOrNull(4_500) { voice.await() }
                walking = stage.begin(tone)
                if (walking) { await("away", 14_000); delay(3_000) }
            }
            talk.await()
            //internet lenta: ela avisa lá de longe que ainda está procurando
            if (withTimeoutOrNull(6_000) { search.join() } == null) say(pick(lang.of(slowPt, slowEn, slowZh)))
            val found = search.await()
            val pack = found.getOrNull()
            if (pack == null) {
                val e = found.exceptionOrNull()
                Logger.warning("ZalithErrand", "Modpack lookup failed", e)
                if (walking) stage!!.comeBack(false)
                say(refusal(request, e) ?: failure(e))
                if (walking) { await("rest", 9_000); stage!!.finish() }
                return
            }
            val seen = lacking(pack) + pick(if (request.version == null) lang.of(showPt, showEn, showZh) else lang.of(seekPt, seekEn, seekZh)).replace("%", spoken(pack.label)); val go = pick(lang.of(goPt, goEn, goZh))
            prepare(seen); prepare(go)
            val menu = ZalithFinder.menu(pack)
            scope.launch { menu.icon = icon.await() }
            if (walking) {
                stage!!.label(ZhScript.shown(lang.of("Otimização", "Optimization", "优化")))
                stage.comeBack(true)
                val line = scope.async { delay(700); say(back) }
                await("ready", 12_000); line.await()
                stage.press(); await("tap", 5_000)
                delay(280)
            }
            //o botão vira o menu, e ela vai passando as versões enquanto fala
            val finger = MenuHand(if (walking) stage else null, menu, show); hand = finger
            finger.open { it.turnMenu(menu.ways) }
            val line = scope.async { say(seen) }
            finger.search(); line.await()
            finger.touch()
            menu.state = VersionMenu.State.PICKED
            delay(650)
            val spoken = CompletableDeferred<Unit>()
            val last = scope.async { speak(go) { spoken.complete(Unit) } }
            //"agora é só tocar em Instalar e...": o dedo encosta na hora das reticências
            withTimeoutOrNull(4_500) { spoken.await() }
            delay((300L + 52L * SpeechText.weight(go.substringBefore(if (lang == Lang.ZH) "……" else "...")) - (HerMenu.REACH * 1000).toLong()).coerceIn(80L, 2_600L))
            finger.touch()
            menu.state = VersionMenu.State.WORKING
            last.await(); delay(450)
            if (walking) stage!!.settle()
            //a comemoração do fim já fica com a voz pronta: o pulinho e a fala saem juntos
            prepare(home!!); prepare(happy)
            install(InstallOrder(pack.version, pack.label, icon.await()))
        } catch (t: Throwable) {
            show(null)
            stage?.finish()
            throw t
        }
    }

    /** Procura o modpack; se a conexão falhar no meio, tenta mais uma vez antes de desistir. */
    private suspend fun lookUp(request: AssistantIntent.InstallZalith): kotlin.Result<ZalithFinder.Found> {
        var last: Throwable? = null
        repeat(2) { n ->
            val r = runCatching { withTimeout(40_000) { ZalithFinder.find(request) } }
            r.onSuccess { return kotlin.Result.success(it) }
            val e = r.exceptionOrNull()
            if (e is ZalithFinder.NotFound || e is ZalithFinder.WrongLoader || (e is kotlinx.coroutines.CancellationException && e !is kotlinx.coroutines.TimeoutCancellationException)) return r
            Logger.warning("ZalithErrand", "Modpack lookup failed (attempt ${n + 1})", e)
            last = e
            delay(1_200)
        }
        return kotlin.Result.failure(last ?: IllegalStateException())
    }

    /** a comemoração sorteada no começo da cena */
    @Volatile private var done: String? = null
    @Volatile private var home: String? = null
    /** "Terminou! Deixa eu voltar pro meu lugar aqui." */
    fun homeLine(): String = home ?: pick(lang.of(homePt, homeEn, homeZh))
    /** Espera ela chegar no lugar dela. */
    suspend fun atHome(ms: Long) = await("end", ms)

    /** O que ela fala quando a instalação acaba. */
    fun ending(result: Result): String = when (result) {
        Result.DONE -> done ?: pick(lang.of(donePt, doneEn, doneZh))
        Result.FAILED -> pick(lang.of(failPt, failEn, failZh))
        Result.CANCELLED -> pick(lang.of(cancelPt, cancelEn, cancelZh))
    }

    enum class Result { DONE, FAILED, CANCELLED }

    /** Sorteia sem repetir as últimas que ela já usou. */
    private fun pick(l: List<String>): String = synchronized(used) { keep(ToneLines.draw(l, used, ready = ready)) }
    /** ...e no clima de quem pediu */
    private fun pick(l: ToneLines): String = synchronized(used) { keep(l.pick(tone, used, ready = ready)) }
    private fun keep(line: String) = line.also { used.addLast(it); while (used.size > 30) used.removeFirst() }
    private fun spoken(label: String) = label.replace(" - v", lang.of(", versão ", ", version ", "，整合包版本 ")).replace(" + ", lang.of(" com ", " with ", " 加 "))

    /** O pedido não existe no CurseForge: o que ela fala, já deixando a pergunta no ar (null = o erro foi outro). */
    private fun refusal(request: AssistantIntent.InstallZalith, e: Throwable?): String? = when (e) {
        is ZalithFinder.NotFound -> {
            val near = e.games.firstOrNull()
            ask(AssistantIntent.Topic(extras = request.extras, loader = request.loader, words = request.words, asked = true,
                offer = near?.let { AssistantIntent.InstallZalith(it, false, request.extras, request.loader, request.words) }))
            val kind = request.loader?.takeIf { it != AssistantIntent.FABRIC }?.let { " $it" }.orEmpty(); val list = e.games.take(4).joinToString(", ")
            when {
                near == null -> lang.of("Poxa, não achei nenhuma versão do Zalith Optimized agora.", "Aw, I found no Zalith Optimized version right now.", "哎呀，我现在一个 Zalith Optimized 版本都没找到。")
                lang == Lang.ZH -> "哎呀，亲爱的，${request.version} 还没有$kind Zalith Optimized 呢。不过 $list 有。要我帮你装 $near 的吗？"
                lang == Lang.PT -> "Poxa, meu bem, ainda não tem o Zalith Optimized$kind na ${request.version}. Mas tem na $list. Quer que eu instale na $near?"
                else -> "Aw sweetie, there's no Zalith Optimized$kind for ${request.version} yet. But there is one for $list. Want me to install the $near one?"
            }
        }
        is ZalithFinder.WrongLoader -> {
            val near = e.games.firstOrNull(); val has = e.has.joinToString(lang.of(" e ", " and ", "和")); val list = e.games.take(4).joinToString(", ")
            ask(AssistantIntent.Topic(version = e.game, extras = request.extras, words = request.words, asked = true,
                offer = if (near != null) AssistantIntent.InstallZalith(near, false, request.extras, e.loader, request.words) else AssistantIntent.InstallZalith(e.game, false, request.extras, null, request.words)))
            when {
                near == null -> lang.of("Hum, não tem Zalith Optimized ${e.loader} ainda. Na ${e.game} tem $has. Quer essa?", "Hmm, there's no ${e.loader} Zalith Optimized yet. For ${e.game} there's $has. Want that one?", "唔，Zalith Optimized 还没有 ${e.loader} 版呢。${e.game} 有 $has 版，要这个吗？")
                lang == Lang.ZH -> "你看哦，${e.game} 的 Zalith Optimized 只有 $has 版。${e.loader} 版有 $list 的。要 $near 的 ${e.loader} 版，还是就用 ${e.game} 的 $has 版？"
                lang == Lang.PT -> "Olha, na ${e.game} o Zalith Optimized só tem $has. De ${e.loader} tem na $list. Quer a $near ${e.loader}, ou prefere a ${e.game} $has mesmo?"
                else -> "Look, for ${e.game} Zalith Optimized only has $has. ${e.loader} exists for $list. Want the $near ${e.loader} one, or the ${e.game} $has one?"
            }
        }
        else -> null
    }

    /** Só culpa a internet quando o problema é mesmo a conexão. */
    private fun failure(e: Throwable?): String {
        val chain = generateSequence(e) { it.cause }.take(6).toList()
        return when {
            chain.any { it is java.net.UnknownHostException || it is java.net.ConnectException || it is java.net.NoRouteToHostException } ->
                lang.of("Ih, não consegui me conectar no CurseForge. Dá uma olhadinha na sua internet e me pede de novo, tá?",
                    "Oops, I couldn't connect to CurseForge. Check your internet and ask me again, okay?", "哎呀，我连不上 CurseForge。检查一下网络再叫我一次，好不好？")
            chain.any { it is java.io.IOException || it is kotlinx.coroutines.TimeoutCancellationException } ->
                lang.of("Ih, o CurseForge não está respondendo agora. Me pede de novo daqui a pouquinho, tá?",
                    "Oops, CurseForge isn't answering right now. Ask me again in a little while, okay?", "哎呀，CurseForge 现在没有回应。过一小会儿再叫我，好不好？")
            else ->
                lang.of("Ai, me atrapalhei aqui e deu erro do meu lado. Dessa vez vai em Download, aba Otimização, que lá funciona direitinho.",
                    "Oh no, I messed something up on my side. This time go to Download, Optimization tab, it works fine there.",
                    LauncherGuideZh.fill("哎呀，是我这边手忙脚乱出错了。这次你先去{download}，点{dOpt}，在那里装是没问题的。", LauncherGuide.label))
        }
    }

    /** Pediu com shader, PvP... e essa versão do jogo não tem: avisa que vai o que existe. */
    private fun lacking(pack: ZalithFinder.Found): String {
        if (pack.missing.isEmpty()) return ""
        val what = pack.missing.joinToString(lang.of(" e ", " and ", "和")) { if (lang == Lang.ZH) (if (it == "SHADER") "光影" else it) else it.lowercase() }
        return lang.of("Com $what não tem na ${pack.game}, então vou pegar a que tem. ", "There's none with $what for ${pack.game}, so I'll take what there is. ", "${pack.game} 没有带$what 的版本，那我就拿现有的啦。")
    }

    companion object {
        private val used = ArrayDeque<String>()
        /** As falas de cada momento: de cada grupo ela sempre tem algumas com a voz guardada. */
        fun groups(lang: Lang): List<List<String>> = lang.of(listOf(leavePt, backPt, donePt), listOf(leaveEn, backEn, doneEn), listOf(leaveZh, backZh, doneZh)).flatMap { listOf(it.any) + it.by.values } +
            lang.of(listOf(slowPt, goPt, homePt), listOf(slowEn, goEn, homeEn), listOf(slowZh, goZh, homeZh))
        /** Todas as falas desta cena (ver [HyokaLines.fixed]). */
        fun lines(lang: Lang): List<String> = lang.of(leavePt.all + backPt.all + slowPt + goPt + homePt + donePt.all + failPt + cancelPt, leaveEn.all + backEn.all + slowEn + goEn + homeEn + doneEn.all + failEn + cancelEn,
            leaveZh.all + backZh.all + slowZh + goZh + homeZh + doneZh.all + failZh + cancelZh)
        val leavePt = ToneLines(listOf(
            "Deixa comigo! Eu vou lá pegar e já volto, tá?",
            "É pra já, meu bem! Só um segundinho que eu vou buscar.",
            "Pode deixar! Fica à vontade aí que eu já volto com ele.",
            "Boa escolha! Espera só um pouquinho que eu vou buscar pra você.",
            "Combinado! Eu pego tudo lá e instalo rapidinho.",
            "Hihi, adoro quando você me pede as coisas! Já volto, tá?",
            "Missão aceita! Vou ali buscar e volto num instante.",
            "Opa, serviço pra mim! Guarda o meu lugar que eu já volto.",
            "Tá bom! Eu sei direitinho onde ele tá guardado. Já volto!",
            "Certinho! Relaxa aí, que dessa parte eu cuido."),
            mapOf(
                Tone.SWEET to listOf(
                    "Pra você eu faço com todo prazer, meu anjinho! Já volto, tá?",
                    "Awn, pedindo assim eu faço qualquer coisa! Já volto, meu amor.",
                    "Ai, que fofo! Com um pedido desses não tem como dizer não. Espera aí!",
                    "Claro, meu anjo! Você pede com tanto carinho que eu vou até correndo.",
                    "Com esse jeitinho, eu busco até um diamante pra você! Já volto, tá?",
                    "Que educação, hein? Assim eu fico toda boba! Já volto, meu bem.",
                    "Por você eu faço, meu amorzinho! Me espera só um pouquinho."),
                Tone.ASK to listOf(
                    "Consigo sim, meu anjinho! Me espera aqui que eu já volto.",
                    "É claro que eu faço, meu docinho! Só um segundinho.",
                    "Mas é claro que eu consigo, meu bem! Olha só, já volto.",
                    "Posso sim, com todo prazer! Espera só um pouquinho, tá?",
                    "Claro que sim! É pra isso que eu tô aqui, né? Já volto!",
                    "Hihi, é claro que eu consigo! Eu sou muito boa nisso, viu? Já volto.",
                    "Posso, posso sim! Eu vou buscar e instalo pra você."),
                Tone.HURRY to listOf(
                    "Já vou, já vou! Nem deu tempo de arrumar o cabelo... Volto num pulo!",
                    "Calma, calma! Eu sou rapidinha, quer ver? Já volto!",
                    "Eita, que pressa! Tá bom, tá bom, eu vou correndo.",
                    "Opa, modo turbo ligado! Conta até dez que eu já tô de volta.",
                    "Tô indo, tô indo! Pisca o olho que eu já voltei."),
                Tone.PUMPED to listOf(
                    "Bora! Adorei a animação! Segura aí que eu vou buscar.",
                    "Partiu! Hoje o jogo vai rodar lisinho, você vai ver! Já volto.",
                    "Eba, é disso que eu gosto! Espera aí que eu já trago.",
                    "Vamos nessa! Eu também já fiquei animada! Volto num instante.",
                    "Aí sim! Vai preparando a picareta que eu já volto."),
                Tone.NEW to listOf(
                    "Boas-vindas, meu anjinho! Não precisa saber nada, eu instalo pra você. Já volto!",
                    "Que fofura, tá começando agora! Deixa comigo, meu bem, que eu faço com todo carinho.",
                    "Não se preocupa, meu anjinho! Todo mundo começa um dia. Eu busco pra você, tá?",
                    "Pode contar comigo, meu docinho! É bem facinho, eu faço e você só olha. Já volto!",
                    "Claro que eu te ajudo, meu amorzinho! Espera só um pouquinho que eu vou buscar.",
                    "Fica de boa, meu bem, que eu cuido de tudo! Já volto com ele pra você."),
                Tone.LAZY to listOf(
                    "Hum, você é um preguiçoso mesmo, hein! Calma aí que eu já volto!",
                    "Aff, que preguiça é essa, hein? Espera aí que eu vou lá buscar!",
                    "Ai, ai... tudo eu, tudo eu! Fica aí quietinho, seu preguiçoso, que eu já volto!",
                    "Nossa, nem pra apertar um botãozinho? Que preguiçoso! Tá bom, eu vou lá.",
                    "Seu preguiçoso! São só três toques, sabia? Mas tá, deixa que eu pego.",
                    "Olha o folgado! Se preguiça desse FPS, seu jogo rodava liso. Já volto!",
                    "Atenção: preguiçoso nível máximo detectado! Fica aí que eu resolvo rapidinho.",
                    "Hmpf! Até um bicho-preguiça tem mais pique que você. Espera que eu já venho!",
                    "Você quer que eu jogue por você também, seu preguiçoso? Tá, tá, eu vou buscar!",
                    "Que preguiça, hein? Eu devia cobrar por isso... Já volto!",
                    "Ah, pronto! O preguiçoso chamou e lá vou eu de novo. Segura aí!",
                    "Preguiçoso, preguiçoso, preguiçoso! Pronto, falei. Agora espera que eu vou pegar.",
                    "Deixa eu adivinhar... você tá deitado, né? Preguiçoso! Fica aí que eu busco.",
                    "Se preguiça fosse minério, você era um bloco de diamante! Já volto, tá?",
                    "Eu sabia que ia sobrar pra mim, seu preguiçoso! Não sai daí, hein?",
                    "Tá com o dedo cansado, é? Preguiçoso! Deixa comigo, eu já volto.")))
        val leaveEn = ToneLines(listOf(
            "Leave it to me! I'll go get it and be right back, okay?",
            "Right away, sweetie! Just a second while I fetch it.",
            "You got it! Make yourself comfortable, I'll be back with it.",
            "Good choice! Wait just a little while I go get it for you.",
            "Hehe, I love it when you ask me for things! Be right back!",
            "Mission accepted! I'll grab it and be back in a moment.",
            "Okay! I know exactly where it is. Be right back!"),
            mapOf(
                Tone.SWEET to listOf(
                    "Aww, when you ask like that I'd do anything! Be right back, my love.",
                    "Oh, how sweet! I can't say no to that. Wait right there!",
                    "Of course, my angel! You ask so nicely that I'll even run.",
                    "Asking like that, I'd even bring you a diamond! Be right back, okay?"),
                Tone.ASK to listOf(
                    "Yes, I can, my little angel! Wait here, I'll be right back.",
                    "Of course I can, sweetie! Just watch, I'll be right back.",
                    "Sure, with pleasure! Wait just a little, okay?",
                    "Of course! That's what I'm here for, right? Be right back!",
                    "Hehe, of course I can! I'm really good at this, you know? Be right back."),
                Tone.HURRY to listOf(
                    "I'm going, I'm going! I didn't even get to fix my hair... Back in a flash!",
                    "Easy, easy! I'm quick, wanna see? Be right back!",
                    "Whoa, what a rush! Okay, okay, I'm running.",
                    "Turbo mode on! Count to ten and I'll be back."),
                Tone.PUMPED to listOf(
                    "Let's go! I love the energy! Hold on while I get it.",
                    "Yay, that's what I like! Wait there, I'll bring it.",
                    "Let's do this! Now I'm excited too! Back in a moment.",
                    "That's the spirit! Get your pickaxe ready, I'll be right back."),
                Tone.NEW to listOf(
                    "Welcome, my little angel! You don't need to know anything, I'll install it for you. Be right back!",
                    "Aww, you're just getting started! Leave it to me, sweetie, I'll do it with lots of care.",
                    "Don't worry, my little angel! Everyone starts somewhere. I'll get it for you, okay?",
                    "You can count on me, honey! It's super easy, I'll do it and you just watch. Be right back!",
                    "Of course I'll help you, my love! Wait just a little while I fetch it."),
                Tone.LAZY to listOf(
                    "Hmm, you really are lazy, huh! Hold on, I'll be right back!",
                    "Ugh, so lazy! Wait there, I'll go get it!",
                    "Oh my... it's always me! Stay right there, lazybones, I'll be back in a sec!",
                    "Wow, you can't even press one little button? So lazy! Fine, I'll go.",
                    "You lazybones! It's only three taps, you know? But okay, I'll get it.",
                    "If laziness gave FPS, your game would run perfectly. Be right back!",
                    "Warning: maximum laziness detected! Stay there, I'll sort it out.",
                    "Hmph! Even a sloth has more energy than you. Wait, I'm coming!",
                    "Want me to play for you too, lazy? Fine, fine, I'll go get it!",
                    "So lazy! I should charge for this... Be right back!",
                    "Lazy, lazy, lazy! There, I said it. Now wait while I get it.",
                    "Let me guess... you're lying down, right? Lazybones! I'll fetch it.",
                    "If laziness were an ore, you'd be a diamond block! Be right back, okay?")))
        val leaveZh = ToneLines(listOf(
            "交给我吧！我去拿，马上就回来哦。",
            "马上就办，亲爱的！等我一小会儿，我去拿。",
            "没问题！你先休息一下，我很快就带着它回来。",
            "选得真好！稍等一下，我去帮你拿。",
            "嘿嘿，我最喜欢你找我帮忙啦！马上回来！",
            "任务收到！我去拿一下，很快就回来。",
            "好呀！我知道它放在哪里。马上回来！"),
            mapOf(
                Tone.SWEET to listOf(
                    "哇，你这样说，我什么都愿意做！马上回来，亲爱的。",
                    "哎呀，你好温柔呀！这样我怎么能拒绝呢？等我一下！",
                    "当然可以，我的小天使！你这么有礼貌，我跑着去拿！",
                    "你这么会说话，我连钻石都给你找来！马上回来哦！"),
                Tone.ASK to listOf(
                    "可以的，我的小天使！在这里等我，马上回来。",
                    "当然可以啦，亲爱的！看我的，马上回来。",
                    "可以呀，我很乐意！稍等一下哦。",
                    "当然行！我就是来帮你的嘛。马上回来！",
                    "嘿嘿，这个我可拿手了！等着看吧，马上回来。"),
                Tone.HURRY to listOf(
                    "来了来了！我连头发都还没整理好呢……马上回来！",
                    "别急别急！我动作可快了，马上就回来！",
                    "哇，这么着急呀？好啦好啦，我跑着去！",
                    "加速模式启动！数到十，我就回来啦。"),
                Tone.PUMPED to listOf(
                    "走起！我喜欢你这股劲儿！等着，我去拿。",
                    "太好啦，我就喜欢这样！等我把它拿过来。",
                    "出发！连我都跟着兴奋起来了！马上回来。",
                    "这就对啦！先把镐子准备好，我马上回来。"),
                Tone.NEW to listOf(
                    "欢迎呀，我的小天使！你什么都不用懂，我帮你装。马上回来！",
                    "哇，原来你刚开始玩呀，好可爱！交给我吧，亲爱的，我会用心弄好的。",
                    "别担心，我的小天使！大家都是从头开始的。我去帮你拿，好不好？",
                    "放心交给我，小甜心！很简单的，我来做，你看着就好。马上回来！",
                    "我当然会帮你呀，亲爱的！稍等一下，我去拿。"),
                Tone.LAZY to listOf(
                    "唔，你可真是个小懒虫呀！等一下，我马上就回来！",
                    "哎哟，怎么这么懒呀？在这儿等着，我去给你拿！",
                    "唉……什么都要我来做！乖乖待着，小懒虫，我马上回来！",
                    "天哪，连一个小按钮都不想按？好懒哦！行吧，我去。",
                    "你这个懒虫！明明只要点三下而已，知道吗？算啦，我来拿。",
                    "要是懒能换成帧率，你的游戏早就流畅得飞起来了。马上回来！",
                    "警告：检测到最高等级的懒虫！待着别动，我来搞定。",
                    "哼！连树懒都比你有精神。等着，我这就去！",
                    "是不是还想让我替你玩呀，懒虫？好啦好啦，我去拿！",
                    "好懒哦！我真该收你跑腿费……马上回来！",
                    "懒虫，懒虫，大懒虫！好了，说完了。你等着，我去拿。",
                    "让我猜猜……你现在是躺着的，对吧？懒虫！我去帮你拿。",
                    "要是懒也算矿石，你就是一整块钻石！马上回来哦！")))
        val backPt = ToneLines(listOf(
            "Voltei, meu bem! Olha só o que eu trouxe pra você.",
            "Prontinho, achei o botão! Agora deixa que eu aperto.",
            "Cheguei! Sentiu saudade de mim? Olha, tá aqui o botão.",
            "Tcharam! Trouxe o botão certinho. Olha só como é fácil!",
            "Ufa, voltei! Ele tava lá no fundo, mas eu achei.",
            "Olha ele aqui! Agora é só apertar, presta atenção.",
            "Voltei! Demorei? Eu vim o mais rápido que eu pude."),
            mapOf(
                Tone.SWEET to listOf(
                    "Voltei, meu amor! Trouxe com todo carinho, só pra você.",
                    "Aqui, meu anjo! Pra quem pede com jeitinho, eu trago sorrindo."),
                Tone.ASK to listOf(
                    "Prontinho, meu bem! Achei o botão, agora é só apertar.",
                    "Viu só? Eu falei que conseguia! Olha o botão aqui."),
                Tone.HURRY to listOf(
                    "Voltei! Viu como eu fui rápida? Nem deu tempo de piscar."),
                Tone.PUMPED to listOf(
                    "Cheguei com tudo! Olha ele aqui, bora instalar!"),
                Tone.NEW to listOf(
                    "Voltei, meu anjinho! Olha, esse é o botão da Otimização. É só apertar que aparece tudo.",
                    "Cheguei, meu bem! Fica olhando como eu faço, assim da próxima vez você já sabe."),
                Tone.LAZY to listOf(
                    "Olha, não é pra ser assim, viu? Enfim, só porque eu sou boazinha, eu vou fazer isso pra você, tá bom, meu bem?",
                    "Voltei! Ó, você tá ficando muito mal acostumado comigo... mas tá bom, eu faço, só porque é você!",
                    "Prontinho, achei o botão! Da próxima vez é você que vai buscar, combinado?",
                    "Voltei, seu preguiçoso! Esse botão é pesado, sabia? Agora fica olhando como se faz.",
                    "Cheguei! E você nem se mexeu, né, preguiçoso? Deixa que eu aperto também...",
                    "Ufa, trouxe! Olha o trabalho que a sua preguiça me dá. Mas eu faço com carinho, tá?",
                    "Aqui, ó! Presta atenção, preguiçoso, que da próxima vez vai ser você, hein?")))
        val backEn = ToneLines(listOf(
            "I'm back, sweetie! Look what I brought you.",
            "There, I found the button! Now let me press it.",
            "I'm here! Did you miss me? Look, here's the button.",
            "Ta-da! I brought the right button. See how easy it is!",
            "Phew, I'm back! It was way in the back, but I found it."),
            mapOf(
                Tone.SWEET to listOf(
                    "I'm back, my love! I brought it with lots of care, just for you."),
                Tone.ASK to listOf(
                    "See? I told you I could do it! Here's the button."),
                Tone.HURRY to listOf(
                    "I'm back! See how fast I was? You didn't even have time to blink."),
                Tone.PUMPED to listOf(
                    "Here I am! Look, I've got it, let's install it!"),
                Tone.NEW to listOf(
                    "I'm back, my little angel! Look, this is the Optimization button. One tap and everything shows up.",
                    "Here I am, sweetie! Watch how I do it, so next time you'll already know."),
                Tone.LAZY to listOf(
                    "Look, it's not supposed to be like this, you know? Anyway, just because I'm nice, I'll do it for you, okay sweetie?",
                    "I'm back! You're getting way too used to this... but fine, I'll do it, just because it's you!",
                    "There, I found the button! Next time you go get it, deal?",
                    "I'm back, lazybones! This button is heavy, you know? Now watch how it's done.",
                    "Here I am! And you didn't even move, did you, lazy? Let me press it too...",
                    "Phew, got it! Look at the work your laziness gives me. But I do it with love, okay?")))
        val backZh = ToneLines(listOf(
            "我回来啦，亲爱的！看看我给你带了什么。",
            "好啦，按钮找到了！让我来按吧。",
            "到啦！有没有想我呀？你看，按钮在这里。",
            "锵锵！按钮拿来啦。你看，多简单！",
            "呼，回来啦！它放在最里面，不过还是被我找到了。"),
            mapOf(
                Tone.SWEET to listOf(
                    "我回来啦，亲爱的！这是我特意为你拿来的哦。"),
                Tone.ASK to listOf(
                    "你看吧？我就说我可以的！按钮在这里。"),
                Tone.HURRY to listOf(
                    "回来啦！我是不是很快？你都来不及眨眼呢。"),
                Tone.PUMPED to listOf(
                    "我来啦！你看，就是它，我们开始安装吧！"),
                Tone.NEW to listOf(
                    "我回来啦，我的小天使！你看，这就是优化按钮。点一下，什么都有啦。",
                    "到啦，亲爱的！看看我是怎么做的，下次你就会啦。"),
                Tone.LAZY to listOf(
                    "我跟你说哦，本来不应该这样的。不过看在我这么善良的份上，就帮你这一次，好不好，亲爱的？",
                    "我回来啦！你都快被我惯坏了……算啦，谁让是你呢，我来弄！",
                    "你看，按钮找到啦！下次换你去拿，说好了哦？",
                    "我回来了，小懒虫！这个按钮可重了，知道吗？好好看着我是怎么做的。",
                    "到啦！你一动都没动，对吧，懒虫？那我也顺便帮你按了吧……",
                    "呼，拿来啦！你看你的懒给我添了多少活儿。不过我是心甘情愿的哦！")))
        val donePt = ToneLines(listOf(
            "Prontinho, meu bem! O Zalith Optimized tá instalado. Agora é só escolher ele em Versões e jogar!",
            "Viu como eu sou eficiente? É só escolher ele em Versões e tocar em Jogar.",
            "Tudo pronto! O Zalith Optimized já tá nas suas Versões, te esperando.",
            "Instaladinho! Quer que eu aperte Jogar pra você também?",
            "Tarefa concluída! Ele já tá em Versões. Se quiser, é só pedir que eu abro.",
            "Deu tudo certo! Agora é só entrar e se divertir, meu bem."),
            mapOf(
                Tone.SWEET to listOf(
                    "Prontinho, meu amor! Instalei com todo carinho. Quer que eu abra pra você?"),
                Tone.HURRY to listOf(
                    "Pronto, num piscar de olhos! Já pode jogar. Quer que eu abra?"),
                Tone.PUMPED to listOf(
                    "Tá instalado! Bora jogar? É só falar que eu aperto o botão!"),
                Tone.NEW to listOf(
                    "Prontinho, meu anjinho! Tá tudo instalado. Quer que eu abra o jogo pra você também?",
                    "Deu tudo certo, meu bem! Qualquer dúvida é só me perguntar, que eu tô sempre aqui."),
                Tone.LAZY to listOf(
                    "Pronto, preguiçoso! Instalei tudinho. Agora só falta você apertar Jogar... ou quer que eu aperte também?",
                    "Tá na mão! O Zalith Optimized tá nas suas Versões. Pelo menos jogar você joga, né?")))
        val doneEn = ToneLines(listOf(
            "All done, sweetie! Zalith Optimized is installed. Just pick it in Versions and play!",
            "See how efficient I am? Pick it in Versions and tap Play.",
            "Everything's ready! Zalith Optimized is in your Versions, waiting for you.",
            "Installed! Want me to press Play for you too?",
            "It all worked out! Now just go in and have fun, sweetie."),
            mapOf(
                Tone.SWEET to listOf(
                    "All done, my love! I installed it with lots of care. Want me to open it for you?"),
                Tone.HURRY to listOf(
                    "Done, in the blink of an eye! You can play now. Want me to open it?"),
                Tone.PUMPED to listOf(
                    "It's installed! Shall we play? Just say so and I'll press the button!"),
                Tone.NEW to listOf(
                    "All done, my little angel! Everything's installed. Want me to open the game for you too?",
                    "It all worked out, sweetie! If you have any questions just ask me, I'm always here."),
                Tone.LAZY to listOf(
                    "There you go, lazybones! All installed. Now you just have to tap Play... or should I do that too?")))
        val doneZh = ToneLines(listOf(
            "搞定啦，亲爱的！Zalith Optimized 已经装好了。在版本里选中它就可以玩啦！",
            "看我多能干？在版本里选中它，再点开始游戏就行。",
            "全部搞定！Zalith Optimized 已经在你的版本里等着你啦。",
            "装好啦！要不要我也帮你点开始游戏？",
            "一切顺利！现在进去好好玩吧，亲爱的。"),
            mapOf(
                Tone.SWEET to listOf(
                    "好啦，亲爱的！我可是很用心地装好的哦。要我帮你打开吗？"),
                Tone.HURRY to listOf(
                    "眨眼间就好啦！现在就能玩了。要我打开吗？"),
                Tone.PUMPED to listOf(
                    "装好啦！开始玩吧？说一声，我就帮你按按钮！"),
                Tone.NEW to listOf(
                    "好啦，我的小天使！全都装好了。要我也帮你打开游戏吗？",
                    "一切顺利，亲爱的！有什么不懂的就问我，我一直都在。"),
                Tone.LAZY to listOf(
                    "好啦，小懒虫！全都装好了。现在只差你点一下开始游戏……还是说，这个也要我来？")))
        val slowPt = listOf("Só um minutinho, tô procurando aqui!", "Calma aí, tá demorando um pouquinho pra achar!")
        val slowEn = listOf("Just a minute, I'm still looking for it!", "Hold on, it's taking a little while to find!")
        //passando a lista: pediu a mais nova, ou uma versão certa
        val showPt = listOf("Deixa eu ver a mais nova... achei! É a %.", "Hum, a mais recente é essa aqui: %.", "Olha só, já tem a %!")
        val showEn = listOf("Let me see the newest one... found it! It's %.", "Hmm, the latest is this one: %.", "Look, there's already %!")
        val seekPt = listOf("Cadê, cadê... achei! É essa aqui: %.", "Deixa eu procurar na lista... olha ela: %!", "Tem um monte! Deixa eu ver... aqui, a %!", "Hum, só mais um pouquinho... prontinho, %!")
        val seekEn = listOf("Where is it, where is it... found it! Right here: %.", "Let me look through the list... there it is: %!", "There are so many! Let me see... here, %!", "Hmm, just a little more... there we go, %!")
        val goPt = listOf("Agora é só tocar em Instalar e... pronto, tá instalando!", "E... clique! Pode deixar que agora ele instala sozinho.", "Instalar, e... prontinho! Agora é só esperar um pouquinho.")
        val goEn = listOf("Now I just tap Install and... there, it's installing!", "And... click! Now it installs by itself.", "Install, and... done! Now just wait a little.")
        /** terminou a instalação e ela vai voltar pro meio: sai andando (ou girando, ou patinando) enquanto fala */
        val homePt = listOf("Terminou! Deixa eu voltar pro meu lugar aqui.", "Prontinho! Agora eu vou voltar pro meu cantinho.", "Acabou, acabou! Licença, que eu vou voltar pro meio.",
            "Tudo certo por aqui! Deixa eu me ajeitar no meu lugar.", "Missão cumprida! Abre espaço que eu tô voltando.", "Instalou tudinho! Agora, com licença, meu lugar é ali.", "Feito! Olha só o jeito que eu volto pro meu lugar.")
        val homeEn = listOf("It's done! Let me go back to my spot here.", "All set! Now I'm going back to my little corner.", "Finished, finished! Excuse me, coming through to the middle.",
            "Everything's good here! Let me get back to my place.", "Mission accomplished! Make room, I'm coming back.", "Done! Watch how I get back to my spot.")
        val homeZh = listOf("装好啦！让我回到我的位置上去。", "搞定！我要回我的小角落啦。", "完成啦！借过借过，我要回中间去。", "这边都好了！让我站回我的位置吧。", "任务完成！让一让，我回来啦。", "好啦！看我怎么回到我的位置。")
        val failPt = listOf("Ih, deu um probleminha na instalação. Dá uma olhada no aviso e depois me pede de novo, tá?")
        val failEn = listOf("Oops, something went wrong with the install. Check the message and ask me again later, okay?")
        val cancelPt = listOf("Ué, desistiu? Depois de todo esse meu trabalho? Tá bom, quando quiser é só pedir.")
        val cancelEn = listOf("Huh, you gave up? After all my work? Fine, just ask whenever you want.")
        val slowZh = listOf(
            "再等一小会儿，我还在找呢！",
            "别急别急，找起来有点花时间！")
        val showZh = listOf(
            "让我看看最新的……找到啦！是%。",
            "唔，最新的就是这个：%。",
            "你看，已经有%啦！")
        val seekZh = listOf(
            "在哪里，在哪里……找到啦！就是这个：%。",
            "让我在列表里找找……你看，%！",
            "有好多呀！让我看看……在这儿，%！",
            "唔，再往下一点点……好啦，%！")
        val goZh = listOf(
            "现在只要点一下安装……好啦，正在安装！",
            "然后……点一下！接下来它会自己装好的。",
            "安装……搞定！现在稍微等一下就好。")
        val failZh = listOf(
            "哎呀，安装的时候出了点小问题。看一下提示，然后再叫我一次，好不好？")
        val cancelZh = listOf(
            "咦，不装了？我忙活了这么半天呢！好吧，想装的时候再跟我说。")
    }
}
