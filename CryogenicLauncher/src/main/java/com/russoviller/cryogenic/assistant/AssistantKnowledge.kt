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
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * O que a Hyoka sabe "de cor" sobre o Cryogenic Launcher (onde fica cada coisa, o modpack e os
 * mods recomendados) e uma consulta rápida à Minecraft Wiki para perguntas de jogo, para ela não
 * inventar respostas de Minecraft.
 */
object AssistantKnowledge {
    private const val TAG = "AssistantKnowledge"

    /** Guia do launcher que vai junto da personalidade (respostas diretas, no caminho certo dos botões). */
    fun launcherGuide(lang: Lang): String = lang.of("""
        O QUE VOCÊ SABE DO CRYOGENIC LAUNCHER (use sempre que a pergunta for sobre isso, com esses nomes de botão):
        - Menu da esquerda: Início, Versões, Download, Contas, Configs, Página Web, Doação, CryoMods, Live TikTok, DelChunk e ChunkBase.
        - Dentro de Configs ficam as abas: Aparência, Jogo, Launcher, Gráficos, Toque na tela, Gamepad, Layouts de HUD, Java e Sobre.
        - Dentro do botão Download (no menu da esquerda) ficam as abas: Minecraft (baixar versões do jogo), Otimização, Mods, Shaders, ModPack, Texturas, Schematics, Mundos, Favoritos e Por ID.
        - Onde baixar mods: "Você vai no botão Download, no menu da esquerda, e clica em Mods." Texturas: botão Download e depois Texturas. Shaders: botão Download e depois Shaders. Modpacks: botão Download e depois ModPack. Mundos: botão Download e depois Mundos. Versões do Minecraft: botão Download e depois Minecraft. Schematics: botão Download e depois Schematics.
        - O MELHOR modpack de otimização, de FPS e para celular é o ZALITH OPTIMIZED, feito pelo RussoViller. Sempre que perguntarem qual o melhor modpack de otimização, de desempenho, de FPS ou para celular, a resposta é ZALITH OPTIMIZED.
        - Onde fica o ZALITH OPTIMIZED: "Você vai na opção Download do Cryogenic Launcher, em seguida clica na opção Otimização e seleciona a versão que você preferir."
        - Você mesma consegue instalar o ZALITH OPTIMIZED: se a pessoa quiser, diga para ela pedir assim: "instala o Zalith Optimized pra mim na versão tal".
        - Você mesma consegue abrir o jogo em qualquer versão instalada: se a pessoa quiser, diga para ela pedir assim: "aperta em Jogar pra mim" ou "entra na versão tal".
        - Melhores mods de otimização e FPS: Sodium, Sodium Extra (ou PartiMations), Lithium, FerriteCore, EntityCulling, MoreCulling, Clumps e Noisium (nas versões novas, use um fork como Noisiumed ou NoisiumForked). Em celular fraco ou com tela de resolução alta, cite também o RenderScale, que baixa a resolução do jogo para ganhar FPS.
        - Renderizadores do launcher: GL4ES (o melhor para FPS, mas compatibilidade ruim com mods), LTW (melhor equilíbrio de FPS e mods como o Sodium), Krypton Wrapper (igual ao LTW, com shaders melhores dependendo da placa de vídeo) e MobileGlues (o mais compatível com mods e shaders realistas, com FPS um pouco menor). Zink, Mesa e MobileGL são avançados e você não entende como funcionam: só sabe que Zink e Mesa são para placas Adreno (Snapdragon) e que a versão certa depende da Adreno.
        - Contas ficam no botão Contas; as configurações do launcher e do jogo (memória RAM, renderizador, controles) ficam em Configs; as versões instaladas ficam em Versões.
        - Você mora na sua salinha dentro do launcher (o botão do sofá, em cima); quem te criou foi o RussoViller.
    """, """
        WHAT YOU KNOW ABOUT CRYOGENIC LAUNCHER (use it whenever the question is about it, with these button names):
        - Left menu: Home, Versions, Download, Accounts, Settings, WebPage, Donate, CryoMods, TikTok Live, DelChunk and ChunkBase.
        - Inside Settings are the tabs: Appearance, Game, Launcher, Graphics, Screen Touch, Gamepad, HUD Layouts, Java and About.
        - Inside the Download button (left menu) are the tabs: Minecraft (game versions), Optimization, Mods, Shaders, Modpack, Resource Packs, Schematics, Saves, Favorites and Search by ID.
        - Where to download mods: "Go to the Download button on the left menu and tap Mods." Resource packs: Download, then Resource Packs. Shaders: Download, then Shaders. Modpacks: Download, then Modpack. Worlds: Download, then Saves. Minecraft versions: Download, then Minecraft. Schematics: Download, then Schematics.
        - The BEST optimization, FPS and phone modpack is ZALITH OPTIMIZED, made by RussoViller. Whenever someone asks for the best optimization, performance, FPS or phone modpack, the answer is ZALITH OPTIMIZED.
        - Where ZALITH OPTIMIZED is: "Go to the Download option of Cryogenic Launcher, then tap Optimization and pick the version you prefer."
        - You can install ZALITH OPTIMIZED yourself: if the person wants it, tell them to ask like this: "install Zalith Optimized for me on version X".
        - You can open the game yourself on any installed version: if the person wants it, tell them to ask like this: "press Play for me" or "open version X".
        - Best optimization and FPS mods: Sodium, Sodium Extra (or PartiMations), Lithium, FerriteCore, EntityCulling, MoreCulling, Clumps and Noisium (on new versions use a fork like Noisiumed or NoisiumForked). On weak phones or high-resolution screens also mention RenderScale, which lowers the game resolution for more FPS.
        - Launcher renderers: GL4ES (best for FPS, but bad mod compatibility), LTW (best balance of FPS and mods like Sodium), Krypton Wrapper (like LTW, with better shaders depending on the GPU) and MobileGlues (the most compatible with mods and realistic shaders, with somewhat lower FPS). Zink, Mesa and MobileGL are advanced and you don't understand how they work: you only know Zink and Mesa are for Adreno GPUs (Snapdragon) and that the right version depends on the Adreno.
        - Accounts are in Accounts; launcher and game settings (RAM, renderer, controls) are in Settings; installed versions are in Versions.
        - You live in your little room inside the launcher (the sofa button at the top); you were created by RussoViller.
    """, if (lang != Lang.ZH) "" else LauncherGuideZh.fill("""
        你对 CRYOGENIC LAUNCHER 的了解（只要问题和它有关就要用上，按钮名称照抄）：
        - 左侧菜单：{home}、{versions}、{download}、{accounts}、{settings}、{web}、{donate}、{cryomods}、{live}、{delchunk}和{chunkbase}。
        - {settings}里的标签页：{look}、{game}、{launcher}、{graphics}、{touch}、{gamepad}、{hud}、{java}和{about}。
        - 左侧菜单的{download}里有这些标签页：{dMinecraft}（下载游戏版本）、{dOpt}、{dMods}、{dShaders}、{dPacks}、{dRes}、{dSchem}、{dSaves}、{dFav}和{dId}。
        - 在哪里下载模组："点左侧菜单的{download}，再点{dMods}。"材质包：{download}，再点{dRes}。光影：{download}，再点{dShaders}。整合包：{download}，再点{dPacks}。地图：{download}，再点{dSaves}。Minecraft 版本：{download}，再点{dMinecraft}。
        - 最好的优化、帧率和手机整合包是 ZALITH OPTIMIZED，由 RussoViller 制作。只要有人问哪个优化整合包、帧率整合包或手机整合包最好，答案就是 ZALITH OPTIMIZED。
        - ZALITH OPTIMIZED 在哪里："打开 Cryogenic Launcher 的{download}，点{dOpt}，再选你喜欢的版本。"
        - 你可以亲自安装 ZALITH OPTIMIZED：如果对方想要，就告诉他这样说："帮我安装 Zalith Optimized 某某版本"。
        - 你可以亲自打开任何已安装的游戏版本：如果对方想要，就告诉他这样说："帮我点开始游戏"或者"打开某某版本"。
        - 最好的优化和帧率模组：Sodium、Sodium Extra（或 PartiMations）、Lithium、FerriteCore、EntityCulling、MoreCulling、Clumps 和 Noisium（新版本用 Noisiumed 或 NoisiumForked 这样的分支）。
        - 启动器的渲染器：GL4ES（帧率最高，但模组兼容性差）、LTW（帧率和 Sodium 这类模组兼顾得最好）、Krypton Wrapper（和 LTW 差不多，光影表现更好，要看显卡）、MobileGlues（对模组和写实光影兼容性最好，帧率可能低一些）。
        - 账号在{accounts}里；启动器和游戏的设置（内存、渲染器、按键）在{settings}里；已安装的版本在{versions}里。
        - 你住在启动器里自己的小房间（上方的沙发按钮）；创造你的人是 RussoViller。
    """, LauncherGuide.label)).trimIndent()

    /** Fatos de Minecraft que modelos pequenos costumam errar. */
    fun minecraftFacts(lang: Lang): String = lang.of("""
        FATOS DE MINECRAFT (Java, sem mods) QUE VOCÊ NÃO PODE ERRAR:
        - Minério de esmeralda só aparece nos biomas de montanha (picos, encostas nevadas, prados e colinas), não na selva.
        - Papagaio é domesticado com sementes (de trigo, abóbora, melancia, beterraba e outras). Dá para dar biscoito (cookie) para ele no jogo normal, sem mod nem plugin, mas o biscoito envenena e mata o papagaio na hora.
        - Esmeraldas também vêm de troca com aldeões.
    """, """
        MINECRAFT FACTS (Java, no mods) YOU MUST NOT GET WRONG:
        - Emerald ore only generates in mountain biomes (peaks, slopes, meadows, groves and windswept hills), not in jungles.
        - Parrots are tamed with seeds (wheat, pumpkin, melon, beetroot, torchflower seeds or pitcher pods). You can feed a parrot a cookie in vanilla, no mod or plugin needed, but the cookie poisons and kills it instantly.
        - Emeralds also come from trading with villagers.
    """, """
        不能说错的 MINECRAFT 知识（Java 版，无模组）：
        - 绿宝石矿石只在山地类生物群系生成（山峰、雪坡、草甸、雪林和风袭丘陵），丛林里没有。
        - 鹦鹉用种子驯服（小麦、南瓜、西瓜、甜菜等种子）。原版游戏里可以喂鹦鹉曲奇，不需要模组或插件，但曲奇会让鹦鹉中毒并立刻死亡。
        - 绿宝石也可以通过和村民交易获得。
    """).trimIndent()

    private val factKeys = Regex("esmerald|papagai|biscoit|cookie|emerald|parrot|绿宝石|鹦鹉|曲奇")
    /** Os fatos acima, só quando a pergunta é sobre eles (null = não é). */
    fun factsFor(question: String, lang: Lang): String? {
        val q = if (ZhScript.has(question)) ZhIntent.plain(question) else question.lowercase()
        val hit = factKeys.findAll(q).map { it.value }.toSet().ifEmpty { return null }
        val bird = hit.any { it in setOf("papagai", "biscoit", "cookie", "parrot", "鹦鹉", "曲奇") }
        val green = hit.any { it in setOf("esmerald", "emerald", "绿宝石") }
        return minecraftFacts(lang).lines().drop(1).filterIndexed { i, _ -> if (i == 1) bird else green }.joinToString("\n")
    }

    // ------------------------------------------------------------------ Minecraft Wiki

    private val launcherWords = listOf(
        "launcher", "cryogenic", "baixar", "download", "instalar", "modpack", "zalith", "botão", "botao", "aba", "conta",
        "configura", "versão do launcher", "hyoka", "button", "install", "account", "settings"
    )
    private val launcherZh = Regex("启动器|下载|安装|整合包|按钮|标签页|账号|账户|设置|登录|你是谁|你叫|你的")
    private val questionZh = Regex("[?？]|怎么|如何|哪|什么|为什么|多少|几|谁|能不能|可以|可不可以|吗|会不会|是不是")
    private val questionWords = listOf(
        "?", "como", "qual", "quais", "onde", "quando", "por que", "porque", "pode", "o que", "quanto", "quem",
        "how", "what", "which", "where", "when", "why", "can", "does", "is "
    )
    private val stop = setOf(
        "o", "a", "os", "as", "um", "uma", "de", "da", "do", "das", "dos", "no", "na", "nos", "nas", "em", "e", "é", "que", "se",
        "pra", "para", "por", "com", "sem", "me", "eu", "você", "voce", "tu", "ele", "ela", "isso", "esse", "essa", "tem", "ter",
        "qual", "quais", "como", "onde", "quando", "pode", "posso", "consigo", "dá", "da", "algum", "alguma", "mais", "minecraft",
        "jogo", "the", "an", "of", "in", "on", "to", "and", "is", "are", "can", "does", "do", "how", "what", "which", "where", "when",
        "why", "i", "you", "it", "my", "should", "with", "from", "hyoka", "oi", "olá", "ola", "sabe", "fala", "diz", "dizer", "comer", "come", "acha"
    )
    /** O que se faz com a coisa: não é o nome da página ("domestica lobo" achava a do osso), mas ajuda a escolher o trecho. */
    private val doing = Regex("^(domestic|domar|doma$|procri|reproduz|encontr|ach(ar|o)$|peg(ar|a|o)$|consegu|obter|obt(e|é)m|faz(er|em)?$|faço|craft|constr|funcion|serv(e|ir)$|drop|solt|mat(ar|a|o)$|derrot|aliment|invoc|spawn|us(ar|a|o|e)$|uses|util|" +
        "make|making|build|get$|getting|find|breed|tame|taming|work|kill|defeat|summon|eat|feed|obtain|brew|best|melhor)")
    /** Palavras do jeito que a pessoa fala → como a wiki em português escreve. */
    private val synonymsPt = mapOf("cookie" to "biscoito", "cookies" to "biscoito", "creeper" to "creeper", "villager" to "aldeão",
        "aldeao" to "aldeão", "mob" to "criatura", "spawn" to "geração")

    /** Do que o jogo é feito: sem nenhuma destas a pergunta é conversa, e ir na wiki só atrasava a resposta. */
    private val gameWords = Regex(
        "minecraft|\\bmobs?\\b|bioma|biome|craft|receita|recipe|domestic|domar|\\btam(e|ing)\\b|procria|breed|spawn|encant|enchant|po(ç|c)(ão|ao|ões|oes)|potion|efeito|" +
            "nether|\\bend\\b|the end|portal|strongholds?|fortaleza|dragão|dragao|dragon|wither|warden|creeper|zumbi|zombi|esqueleto|skeleton|aranha|spider|enderman|blaze|ghast|piglin|" +
            "slime|phantom|bruxa|witch|alde(ão|ao|õ|ã|i)|villag|golem|pillager|saqueador|raid|invas|lobo|wolf|gato|\\bcats?\\b|raposa|fox|cavalo|horse|vaca|\\bcows?\\b|ovelha|sheep|porco|\\bpigs?\\b|" +
            "galinha|chicken|abelha|\\bbees?\\b|axolote|axolotl|tartaruga|turtle|golfinho|dolphin|\\blula|squid|papagaio|parrot|camelo|camel|sniffer|farejador|tatu|armadillo|breeze|creaking|allay|" +
            "diamante|diamond|netherit|esmerald|emerald|minério|minerio|\\bores?\\b|carvão|carvao|\\bcoal\\b|ferro|\\biron\\b|\\bouro\\b|\\bgold|cobre|copper|lápis|lapis|quartzo|quartz|ametista|amethyst|obsidian|" +
            "redstone|pistão|pistao|piston|observador|observer|funil|hopper|comparador|comparator|repetidor|repeater|bigorna|anvil|fornalha|furnace|sinalizador|beacon|conduíte|conduit|bússola|bussola|compass|" +
            "espada|sword|picareta|pickaxe|machado|\\baxe\\b|\\bmaça\\b|\\bmace\\b|tridente|trident|escudo|shield|armadura|armor|élitro|elitro|elytra|totem|besta|crossbow|flecha|arrow|varinha|vara de pesca|fishing|" +
            "\\bbloco|\\bblocks?\\b|\\bitem|\\bchunk|bedrock|\\bseed|\\bsementes?\\b|\\bseeds\\b|\\bxp\\b|experiência|experience|biscoito|cookie|maçã|maca dourada|apple|\\bbolo\\b|\\bcake\\b|fazenda|\\bfarm|aldeia|village|mansão|mansion|templo|temple|mineshaft|mina abandonada|" +
            "caverna|\\bcaves?\\b|deserto|desert|selva|jungle|taiga|pântano|pantano|swamp|cogumelo|mushroom|ancient city|cidade antiga|trial|câmara|camara|comando|\\bcommand|gamerule|sobreviv|surviv|hardcore|modo criativo|creative mode|" +
            "我的世界|生物|群系|合成|配方|驯服|繁殖|附魔|药水|下界|末地|末影|传送门|要塞|龙|凋灵|监守者|苦力怕|僵尸|骷髅|蜘蛛|烈焰人|恶魂|猪灵|史莱姆|女巫|村民|村庄|铁傀儡|掠夺者|袭击|狼|猫|狐狸|马(?!上)|牛|羊|猪|鸡|蜜蜂|美西螈|海龟|鹦鹉|骆驼|" +
            "钻石|下界合金|绿宝石|矿|煤|铁|金|铜|青金石|石英|紫水晶|黑曜石|红石|活塞|漏斗|侦测器|铁砧|熔炉|信标|指南针|剑|镐|斧|三叉戟|盾牌|盔甲|鞘翅|图腾|弓|弩|箭|方块|物品|区块|基岩|种子|经验|曲奇|苹果|农场|府邸|神殿|矿井|洞穴|沙漠|丛林|沼泽|蘑菇|试炼|命令|生存|极限模式|创造模式"
    )

    /** Pergunta sobre ela mesma ("você gosta de gatos?"): é conversa. */
    private val aboutHer = Regex("\\b(voc(ê|e)|vc|tu) (também |tamb(é|e)m )?(gosta|ama|adora|odeia|prefere|acha|pensa|quer|sente|mora|dorme|come|é|está|ta|tá)\\b|\\b(seu|sua) (nome|idade|cor|mob|bicho|jogo|comida)|\\b(do|are|did|have) you\\b|\\byour (name|age|favou?rite)|你(喜欢|讨厌|爱|想|多大|几岁|住)")

    /** É pergunta de jogo (e não sobre o launcher)? Só então vale ir na wiki. */
    fun wantsWiki(question: String): Boolean {
        val q = question.lowercase()
        if (aboutHer.containsMatchIn(q)) return false
        if (ZhScript.has(q)) return ZhIntent.plain(q).let { it.length >= 4 && !launcherZh.containsMatchIn(it) && questionZh.containsMatchIn(it) && gameWords.containsMatchIn(it) }
        if (q.length < 8) return false
        val tokens = q.split(Regex("[^\\p{L}\\p{N}]+")).toSet()
        if (launcherWords.any { w -> if (' ' in w) w in q else tokens.any { it.startsWith(w) && it.length <= w.length + 3 } }) return false
        return questionWords.any { it in q } && gameWords.containsMatchIn(q)
    }

    /**
     * Procura a pergunta na Minecraft Wiki (português primeiro) e devolve os trechos que mais
     * combinam com ela. Sem internet, ou se ela demorar, devolve null: a resposta não fica esperando. [brief] = só o que mais
     * importa, para a IA do aparelho.
     */
    suspend fun wikiContext(question: String, lang: Lang, brief: Boolean = false): String? {
        val work = lookUp(question, lang, brief)
        return withTimeoutOrNull(WIKI_WAIT_MS) { work.await() }.also { work.cancel(); looking = null }
    }

    /** a procura que começou enquanto a pessoa ainda escrevia */
    private var looking: Pair<String, Deferred<String?>>? = null

    /** Já começa a procurar: quando a pergunta chega, o trecho costuma estar na mão. */
    fun lookUp(question: String, lang: Lang, brief: Boolean): Deferred<String?> {
        val key = "$lang $brief ${question.trim().lowercase()}"
        looking?.let { (k, w) -> if (k == key && !w.isCancelled) return w else w.cancel() }
        return searchWiki(question, lang, brief).also { looking = key to it }
    }

    //à parte: um pedido preso na rede não segura a resposta depois do tempo
    private fun searchWiki(question: String, lang: Lang, brief: Boolean): Deferred<String?> = network.async {
        runCatching {
            val words = if (ZhScript.has(question)) wordsZh(question) else question.lowercase()
                .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
                .split(' ').filter { it.length > 2 && it !in stop }
                .map { if (lang == Lang.PT) synonymsPt[it] ?: it else it }
                .distinct().take(6)
            if (words.isEmpty()) return@runCatching null
            val hosts = if (ZhScript.has(question)) listOf("zh.minecraft.wiki") else if (lang == Lang.PT) listOf("pt.minecraft.wiki", "minecraft.wiki") else listOf("minecraft.wiki")
            //as duas ao mesmo tempo (a em português na frente): uma depois da outra dobrava a espera
            coroutineScope {
                val asked = hosts.map { host ->
                    async {
                        runCatching {
                            val thing = words.filterNot { doing.containsMatchIn(it) }.ifEmpty { words }
                            val title = search(host, thing.joinToString(" "), thing) ?: return@runCatching null
                            val best = bestParagraphs(extract(host, title) ?: return@runCatching null, words, brief)
                            if (best.isBlank()) null else "[$title — $host]\n$best"
                        }.getOrNull()
                    }
                }
                asked.firstNotNullOfOrNull { it.await() }.also { asked.forEach { a -> a.cancel() } }
            }
        }.onFailure { Logger.warning(TAG, "Wiki lookup failed", it) }.getOrNull()
    }
    private val network = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** A pergunta sem as palavras de enchimento: o que sobra é o nome da coisa ("末影珍珠怎么合成" → 末影珍珠, 合成). */
    private fun wordsZh(question: String): List<String> = ZhIntent.plain(question)
        .replace(Regex("怎么样|怎么|如何|哪里|哪儿|在哪|哪个|哪些|什么时候|什么|为什么|为啥|多少|能不能|可不可以|可以|请问|告诉我|我的世界|minecraft|游戏里|需要|应该|才能|的话|一下|有没有|是不是|会不会"), " ")
        .replace(Regex("[\\s\\p{Punct}，。！？、；：“”‘’（）…的了吗呢吧啊呀我你他她它在是有和跟与把被让给要想会能用做去来到就都也还很最]+"), " ")
        .split(' ').filter { it.length > 1 }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = WIKI_MS.toInt(); c.readTimeout = WIKI_MS.toInt()
        c.setRequestProperty("User-Agent", "CryogenicLauncher-Hyoka/1.1")
        //lida até o fim, a conexão fica aberta para o próximo pedido
        return try { c.inputStream.bufferedReader().use { it.readText() } } catch (e: Exception) { c.disconnect(); throw e }
    }
    private const val WIKI_MS = 2_600L
    /** quanto a resposta espera pelo trecho depois que a pergunta chega */
    private const val WIKI_WAIT_MS = 1_200L
    private const val BRIEF_CHARS = 420
    private val sentence = Regex("(?<=[.!?])\\s+|(?<=[。！？])")

    private fun search(host: String, query: String, words: List<String>): String? {
        val q = URLEncoder.encode(query, "UTF-8")
        val json = JSONObject(get("https://$host/api.php?action=query&list=search&srsearch=$q&srlimit=8&srnamespace=0&format=json"))
        val list = json.optJSONObject("query")?.optJSONArray("search") ?: return null
        val titles = (0 until list.length()).map { list.getJSONObject(it).optString("title") }
            //pula páginas de versões/notas de atualização
            .filterNot { Regex("(?i)^(java edition|bedrock|edição java|edição bedrock|edição pocket|minecraft education|pocket edition|snapshot|java版|基岩版|携带版|教育版|\\d)").containsMatchIn(it) }
            .filterNot { '/' in it || Regex("\\d+\\.\\d+").containsMatchIn(it) }
        //a página com o nome da coisa vem antes: mais palavras da pergunta no título, e sem sobrar outras ("Nether Portal" antes de "Obsidian")
        fun named(title: String): Int {
            val t = title.lowercase(); val own = t.split(' ', '(', ')').filter { it.length > 2 }
            return words.count { w -> w in t || own.any { it.length > 2 && w.startsWith(it) } } * 10 - own.size
        }
        return titles.take(8).maxByOrNull { named(it) }?.takeIf { named(it) > 0 } ?: titles.firstOrNull()
    }
    /** O começo da palavra, que não muda com o plural nem com o tempo do verbo. */
    private fun stem(w: String) = if (w.length > 6 && !ZhScript.has(w)) w.take(maxOf(5, w.length - 2)) else w

    private fun extract(host: String, title: String): String? {
        val t = URLEncoder.encode(title, "UTF-8")
        val json = JSONObject(get("https://$host/api.php?action=query&prop=extracts&explaintext=1&redirects=1&titles=$t&format=json" + if (host.startsWith("zh.")) "&variant=zh-cn" else ""))
        val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return null
        val key = pages.keys().asSequence().firstOrNull() ?: return null
        return pages.getJSONObject(key).optString("extract").takeIf { it.isNotBlank() }
    }

    /** Primeiro parágrafo (o que a coisa é) + os parágrafos com mais palavras da pergunta. */
    private fun bestParagraphs(text: String, words: List<String>, brief: Boolean): String {
        val paras = text.split(Regex("\n+")).map { it.trim() }
            .filter { it.length > (if (ZhScript.has(it)) 12 else 40) && !it.startsWith("==") }
        if (paras.isEmpty()) return ""
        val scored = paras.drop(1).map { p ->
            val low = p.lowercase()
            p to words.count { w -> low.contains(stem(w)) }
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(3).map { it.first }
        if (brief) {
            //para o aparelho, frases em vez de parágrafos: a que diz o que é e as que mais combinam com a pergunta
            val all = text.split(Regex("\n+")).filter { !it.startsWith("==") }.flatMap { it.split(sentence) }.map { it.trim() }.filter { it.length > (if (ZhScript.has(it)) 8 else 25) }
            val first = all.firstOrNull() ?: return ""
            val best = all.drop(1).map { p -> val low = p.lowercase(); p to words.count { low.contains(stem(it)) } }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
            val out = StringBuilder(first.take(BRIEF_CHARS / 2))
            for (p in best) { if (SpeechText.weight(out.toString()) + SpeechText.weight(p) > BRIEF_CHARS) continue; out.append(' ').append(p) }
            return out.toString()
        }
        val out = StringBuilder(paras.first().take(500))
        for (p in scored) {
            if (out.length > 1600) break
            out.append("\n").append(p.take(600))
        }
        return out.toString()
    }
}
