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

import com.russoviller.cryogenic.R

/**
 * As dúvidas que ela responde de cabeça, sem depender de nenhuma IA: login do Ely.by, planos de fundo, salvar e exportar, logs, setas,
 * RAM, renderizadores e FPS. Primeiro entende o que exatamente a pessoa quer saber ([understand]) e depois monta a resposta
 * ([reply]) com uma abertura, uma explicação e um fechamento sorteados, sem repetir os últimos: a informação é sempre a mesma, o
 * jeito de falar não.
 *
 * Nome entre chaves = botão do Launcher ([labels]): sai do texto da própria tela, no idioma dela.
 */
internal object HyokaHelp {
    enum class Id { ELY, WALL, CONFIGS, PRESETS, LOGS, GAMELOG, ARROWS, RAM, RENDERER, FPS, DISCORD }
    enum class Gpu { ADRENO, MALI, XCLIPSE, POWERVR, OTHER }

    /** O aparelho da pessoa: RAM total e livre agora (GB) e o nome da placa de vídeo. */
    class Phone(val ram: Float = 0f, val free: Float = 0f, val gpu: String = "")
    /** O que foi perguntado: o assunto, a parte dele ([part]) e o que veio junto na frase. */
    data class Ask(val id: Id, val part: String, val ram: Int? = null, val want: Float? = null, val pack: String? = null, val gpu: Gpu? = null, val gpuName: String? = null, val shader: Boolean = false)
    /** [discord] = no fim ela oferece o botão da comunidade */
    class Answer(val ask: Ask, val text: String, val discord: Boolean = false)

    val labels: Map<String, Int> = LauncherGuideZh.labels + mapOf(
        "arrowSite" to R.string.cryo_web_arrows, "mouseStyle" to R.string.cryo_mouse_studio_title, "importArrows" to R.string.cryo_setas_import, "savedPacks" to R.string.cryo_packs_title,
        "configSave" to R.string.cryo_configs_save, "configExport" to R.string.cryo_configs_export, "configImport" to R.string.cryo_configs_import, "configApply" to R.string.cryo_configs_apply,
        "presetSave" to R.string.cryo_presets_save, "presetExport" to R.string.cryo_presets_export, "presetImport" to R.string.cryo_presets_import, "presetApply" to R.string.cryo_presets_apply,
        "crashLogs" to R.string.cryo_logs_tab_crash, "share" to R.string.cryo_logs_share, "saveLog" to R.string.cryo_logs_download, "clearLogs" to R.string.cryo_logs_clear,
        "elyLogin" to R.string.cryo_elyby_login
    )

    // ------------------------------------------------------------------------------------------------------------------------
    // entender

    private fun r(s: String) = Regex(s)
    private infix fun String.has(x: Regex) = x.containsMatchIn(this)

    private val asking = r("\\b(como|onde|aonde|cade|qual|quais|quant[oa]s?|quantia|por ?que|pq|sera|da pra|tem como|ajuda|me ajud|ensin|explic|me (diz|fala|mostra)|quero|queria|preciso|posso|devo|consigo|sei|recomend|ideal|melhor|bom|vale|serve|faz|faco|" +
        "how|where|what|which|why|can|should|could|help|teach|explain|tell|show|want|need|best|good|does|do|is)\\b|怎么|如何|哪|什么|为什么|多少|能不能|可以|想|要|帮|教|推荐|适合|合适|够|吗|呢")
    private val trouble = r("\\b(err[oa]|erros|nao (funciona|entra|loga|vai|abre|consigo|da|deixa|aceita|conecta|pega)|n (funciona|entra|loga|consigo)|falh[ao]u?|problemas?|bug|bugad[oa]|quebr|invalid[ao]?|incorret[ao]|recus|expir|cai|caiu|fora do ar|parou|" +
        "error|errors|fail(s|ed|ing)?|(not|isn t|doesn t|won t|can t|cannot|cant|dont|don t) (work|working|log|login|sign|connect|let|open|load)|problem|broken|wrong|down|refus)")
    private val troubleZh = r("错误|出错|报错|失败|登不上|登录不|进不去|不行|用不了|不能|没法|无法|问题|坏了|挂了|连不上")

    private val ely = r("\\b(ely|eli|ilai|elai|elly|ili) ?[. ]? ?(by|bai|bi|bye|buy)\\b|\\bely\\b|elyby")
    private val discord = r("\\bdiscord\\b|\\bdisc[oó]rdia\\b")
    private val presence = r("\\b(presence|atividade|mostrar|aparec|jogando|status|activity|show(ing)?|playing)")
    private val person = r("\\b(suporte|atendimento|falar com (alguem|o russo|russoviller|o dono|o criador|uma pessoa)|comunidade|grupo (oficial|do launcher|do russo)|support|talk to (someone|a person|the creator|russoviller)|community)\\b|客服|社区|交流群|作者")

    private val arrow = r("\\b(setas?|setinhas?|cursor(es)?|cursors?|ponteiros?|pointers?|arrows?|mouse)\\b|光标|鼠标|指针|箭头")
    private val pack = r("\\b(packs?|pacotes?|temas?|themes?|animad[ao]s?|animated|personalizad[ao]s?|custom|zip)\\b|主题|动态|动画|包|自定义")
    private val install = r("\\b(instal|baix|coloc|bot(a|o|ar)|p(or|oe|onho)|us(o|ar|e)\\b|troc|mud|import|adicion|aplic|install|download|put|use|add|import|apply|change|get|set)|安装|装|下载|导入|换|用|弄|设置")

    private val log = r("\\blogs?\\b|\\bregistros? (de erro|do launcher)\\b|日志|记录文件|崩溃报告")
    private val gameLog = r("\\b(jogo|minecraft|mine|game|versao|modpack|mundo)\\b|游戏|我的世界|版本")
    private val launcher = r("\\b(launcher|lancher|laucher|lanche|cryogenic|criogenic|app|aplicativo)\\b|启动器")
    private val crash = r("\\b(crash[a-z]*|fech(a|ou|ando)|trav(a|ou|ando)|caiu|cai|parou|close[sd]?|closing|clos)\\b|崩溃|闪退|退出")
    private val share = r("\\b(compartilh|mand|envi|pass|share|send|upload)|分享|发给|发送|发")
    private val clear = r("\\b(limp|apag|delet|exclu|clear|delete|remove|clean)|清空|清理|删")

    private val preset = r("\\b(predefinic[a-z]*|pre definic[a-z]*|presets?|\\.cryo)\\b|预设")
    private val config = r("\\b(config[a-z]*|cryoconf|ajustes|settings?|options)\\b|设置|配置")
    private val save = r("\\b(salv|guard|backup|sav(e|ing)\\b|store|keep)|保存|备份|存")
    private val export = r("\\b(export|passar? (para|pra|pro) outro|outro celular|levar|transfer|another phone)|导出|转移|另一")
    private val import = r("\\b(import|carregar|restaur|receb|load|restore)|导入|恢复|加载")
    private val apply = r("\\b(aplic|ativ|usar|voltar|apply|activate|switch)|应用|启用|切换")
    private val gameThing = r("\\b(jogo|minecraft|mod|mods|shader|shaders|grafico|video|opcoes|game|graphics)\\b|游戏|模组|光影|画质|视频")

    private val wall = r("\\b(plano ?s? de fundo|planos de fundo|papel de parede|wallpapers?|wall ?paper|fundos?|background|foto de fundo|video de fundo|imagem de fundo)\\b|壁纸|背景|桌布")
    private val change = r("\\b(troc|mud|coloc|bot(a|o|ar)|p(or|oe|onho)\\b|alter|escolh|personaliz|defin|ajust|tir|change|set|put|pick|choose|custom|replace|remove)|换|改|设置|设|选|弄|自定义")
    private val wide = r("\\b(16 ?(:|x|por|/|by)? ?9|dezesseis (por )?nove|cartao (principal|grande)|painel|tela inicial|horizontal|deitad[ao]|home( screen)?|main card|landscape)\\b|16[:：比]?9|主页|首页|横")
    private val tall = r("\\b(9 ?(:|x|por|/|by)? ?16|nove (por )?dezesseis|vertical|em pe|retrato|portrait|tall)\\b|9[:：比]?16|竖")
    private val elsewhere = r("\\b(live|lives|stream|streaming|transmiss[a-z]*|obs|overlay|tiktok|gerenciador|arquivos|celular|android|sala|room|file manager)\\b|直播|推流|文件管理|手机桌面")

    private val ram = r("\\bram\\b|\\b(memoria|alocar|alocacao|aloco|aloca|alocado|allocate|allocation|memory)\\b|\\b\\d+ ?(gb|gigas?)\\b.*\\b(jogo|minecraft|game)\\b|内存|运存|分配")
    private val notRam = r("\\b(armazenamento|espaco|sd|interna|storage|disk|disco|swap)\\b|存储|空间")
    private val gb = r("(\\d{1,2}(?:\\.\\d)?) ?(?:gbs?|gigas?|giga ?bytes?|g)\\b|(\\d{1,2}(?:\\.\\d)?) ?(?:g|个g|gb)")
    private val counts = listOf("dois|duas|two|两|二" to 2, "tres|three|三" to 3, "quatro|four|四" to 4, "seis|six|六" to 6, "oito|eight|八" to 8, "doze|twelve|十二" to 12, "dezesseis|sixteen|十六" to 16, "vinte e quatro|twenty four|二十四" to 24)
    private val wanted = r("\\b(?:aloc[a-z]*|coloc[a-z]*|bot(?:a|ar|o)|por|us(?:ar|o)|deix[a-z]*|dar|allocate|put|use|give|set) (?:uns |ate |so |o |about |up to |like )?(\\d{1,2}(?:\\.\\d)?)|分配 ?(\\d{1,2}(?:\\.\\d)?)|给游戏 ?(\\d{1,2}(?:\\.\\d)?)")
    private val every = r("\\b(cada (tipo|celular|aparelho|um)|tabela|todos os celulares|each phone|every phone|table)\\b|每种|各种|对照")
    private val heavy = r("\\b(modpacks? (pesad|grand|gigant|enorm)[a-z]*|pesad[ao]s?|(heavy|big|large|huge) (mod ?)?packs?|mod ?packs?)\\b|大型整合包|重型|整合包")
    private val packs = listOf(
        "\\batm ?(11|onze|eleven)\\b|all the mods (11|eleven)" to "ATM11", "\\batm ?(10|dez|ten)\\b|all the mods (10|ten)" to "ATM10", "\\batm ?(9|nove|nine)\\b|all the mods (9|nine)" to "ATM9",
        "\\batm\\b|all the mods" to "All the Mods", "\\brl ?craft\\b" to "RLCraft", "\\bbetter ?mc\\b|better minecraft" to "Better MC", "\\bgt ?nh\\b|gt new horizons|greg ?tech" to "GT New Horizons",
        "\\bprominence\\b" to "Prominence", "\\bvault hunters\\b" to "Vault Hunters", "\\bdawn ?craft\\b" to "DawnCraft", "\\bsky ?factory\\b" to "SkyFactory", "\\bstone ?block\\b" to "StoneBlock", "\\bftb\\b|feed the beast" to "FTB",
        "\\bcobblemon\\b|\\bcobbleverse\\b" to "Cobblemon", "\\benigmatica\\b" to "Enigmatica", "\\bnomi ?factory\\b" to "Nomifactory"
    ).map { (k, v) -> Regex(k) to v }

    private val renderer = r("\\b(renderizador(es)?|renderer?s?|rendereres|gl4es|ltw|mobile ?glues|krypton|zink|freedreno|driver|turnip)\\b|渲染器|渲染|驱动")
    private val card = r("\\b(gpu|placas? (de video|grafica)|placa|graphics card|chip(set)?|processador|processor|soc|meu (celular|aparelho|telefone)|my phone|compativ[a-z]*|compatibilidade|compatible|compatibility)\\b|显卡|处理器|芯片|我的手机|兼容|gpu")
    private val which = r("\\b(qual|quais|melhor|recomend|uso|usar|escolh|which|best|recommend|use|choose|pick)|哪|推荐|最好|该用|用什么")
    private val gpus = listOf(
        Gpu.ADRENO to r("\\b(adreno|snapdragon|qualcomm|snap)\\b|骁龙|高通"), Gpu.XCLIPSE to r("\\bx ?clipse\\b"), Gpu.POWERVR to r("\\bpower ?vr\\b|\\bge ?8\\d{3}\\b"),
        Gpu.MALI to r("\\b(mali|immortalis|media ?tek|mtk|dimensity|helio|kirin|tensor|exynos|unisoc)\\b|天玑|联发科|麒麟|猎户座")
    )
    private val gpuModel = r("\\b(adreno(?: tm)? ?\\d{3}|mali ?[gt] ?\\d{2,3}|immortalis ?g?\\d{3}|xclipse ?\\d{3}|(?:snapdragon|dimensity|helio|exynos|kirin) ?[a-z]?\\d{1,4}[a-z]?(?: gen ?\\d)?)")

    private val fps = r("\\b(fps|desempenho|performance|quadros|lag|lagad[oa]|lagando|travando|trava|travamento|lent[oa]|otimiz[a-z]*|optimi[sz][a-z]*|frames?|liso|rodar? melhor|mais rapido|laggy|slow|smooth)\\b|帧率|帧数|卡顿|卡|流畅|优化|性能")
    private val more = r("\\b(aument|ganh|melhor|mais|sub(ir|a)|baix[oa]|pouc[oa]|resolv|tir(ar|o)|dimin|more|increase|improve|boost|better|low|fix|reduce)|提高|提升|增加|更多|太低|解决|减少")
    private val others = r("\\b(outro celular|celular do meu|mesmo (nivel|preco|tipo)|mesma (potencia|ram)|celulares? (iguais|parecid|do mesmo)|meu amigo|another phone|same (phone|power|level|specs)|my friend s)\\b|别人的手机|朋友的手机|同样的手机|同级")

    private val follow = r("^(e|mas e|ta e|and|what about|ok and|那|那么|还有)\\b|^(那|还有)")

    /**
     * O que a pessoa quer saber, ou null se não é nenhuma dessas dúvidas. [before] = a última que ela respondeu há pouco: "e de 8 GB?",
     * "e pra importar?" continuam o mesmo assunto.
     */
    fun understand(text: String, before: Ask? = null): Ask? {
        val zh = ZhIntent.isZh(text); val q = if (zh) ZhIntent.plain(text) else LauncherGuide.plain(text.replace(':', ' ').replace(Regex("(?<=\\d),(?=\\d)"), "."))
        val raw = text.lowercase(); val question = '?' in text || '？' in text || q has asking; val bad = q has trouble || q has troubleZh
        val short = if (zh) q.length <= 14 else q.split(' ').size <= 7

        if ((q has discord && !(q has presence)) || (q has person && question && !(q has fps))) return Ask(Id.DISCORD, "go")
        if (q has ely) return Ask(Id.ELY, when {
            q has r("\\b(codigo|duas etapas|dois fatores|2fa|autenticador|code|two (step|factor)|authenticator)\\b|验证码|两步|二步") -> "code"
            q has r("\\b(senha|password|e ?mail|credenc|usuario|username)|密码|邮箱|用户名") && (bad || q has r("esquec|forgot|忘")) -> "password"
            q has r("\\b(fora do ar|caiu|offline|site|down|website|server)\\b|网站|服务器") && bad -> "down"
            bad -> "error"
            question || q has r("\\b(entr|log|adicion|us(o|ar)|add|sign|login)|登录|登陆|添加") -> "how"
            else -> return null
        })
        if (q has arrow && !(q has r("\\b(sensibilidade|tamanho|velocidade|sensitivity|size|speed)\\b|灵敏度|大小|速度"))) {
            if (question && (q has pack || q has install || bad)) return Ask(Id.ARROWS, if (q has r("\\b(zip|arquivo|celular|import[a-z]*|file)\\b|文件|导入")) "zip" else if (q has r("\\b(salv|guard|onde fic|sav(e|ed)|stored)|保存|存在")) "saved" else "site")
        }
        if (q has log) return if (q has gameLog && !(q has launcher)) Ask(Id.GAMELOG, "share") else Ask(Id.LOGS, if (q has clear) "clear" else if (q has crash) "crash" else if (q has share) "share" else "where")
        if (q has preset || q has config && !(q has preset) && raw.contains(".cryo") && !raw.contains("cryoconf")) return Ask(Id.PRESETS, file(q))
        if (q has config && !(q has gameThing) && (q has save || q has export || q has import || raw.contains("cryoconf"))) return Ask(Id.CONFIGS, file(q))
        if (q has wall && !(q has elsewhere) && (q has change || question)) return Ask(Id.WALL, place(q))
        if (q has renderer || (q has card && gpus.any { q has it.second } && question)) {
            val (g, name) = gpuOf(q); val mine = q has card
            if ((g != null || mine || q has which) && (question || bad) && !named(q)) return Ask(Id.RENDERER, if (g != null) "gpu" else "mine", gpu = g, gpuName = name, shader = q has r("\\bshaders?\\b|光影"))
        }
        if (q has ram && !(q has notRam)) {
            val sizes = sizes(q); val want = wanted.find(q)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toFloatOrNull()?.takeIf { it < 25 }
            val phone = sizes.firstOrNull { it.toFloat() != want } ?: sizes.firstOrNull()?.takeIf { want == null }
            val name = packs.firstOrNull { q has it.first }?.second
            if (question || want != null || phone != null || name != null) return Ask(Id.RAM, when { q has every -> "all"; name != null || q has heavy -> "heavy"; want != null -> "want"; else -> "phone" }, ram = phone, want = want, pack = name)
        }
        if (q has fps && (question || bad || q has more)) {
            if (q has others) return Ask(Id.FPS, "phones")
            if (q has launcher) return Ask(Id.FPS, "launcher")
            if (q has more && !zh || zh && q has more) return Ask(Id.FPS, "more")
        }
        //"e de 8 GB?", "e pra importar?", "e o 9:16?"
        if (before != null && short && (q has follow || question || q.split(' ').size <= 3)) when (before.id) {
            Id.RAM -> { val s = sizes(q).firstOrNull() ?: Regex("(?<![\\d.])(2|3|4|6|8|12|16|24)(?![\\d.])").find(q)?.value?.toInt(); val p = packs.firstOrNull { q has it.first }?.second; if (s != null || p != null) return before.copy(part = if (p != null || before.part == "heavy") "heavy" else "phone", ram = s ?: before.ram, pack = p ?: before.pack, want = null) }
            Id.CONFIGS, Id.PRESETS -> if (q has save || q has export || q has import || q has apply) return before.copy(part = file(q))
            Id.WALL -> if (q has wide || q has tall || q has launcher) return before.copy(part = place(q))
            Id.RENDERER -> gpuOf(q).let { (g, n) -> if (g != null) return before.copy(part = "gpu", gpu = g, gpuName = n) }
            Id.LOGS -> if (q has share || q has clear || q has crash) return before.copy(part = if (q has clear) "clear" else if (q has crash) "crash" else "share")
            else -> {}
        }
        return null
    }

    private fun file(q: String) = when { q has export -> "export"; q has import -> "import"; q has save -> "save"; q has apply -> "apply"; else -> "save" }
    private fun place(q: String): String { val w = q has wide; val t = q has tall; return when { w && t -> "both"; t -> "tall"; w -> "wide"; q has launcher -> "launcher"; else -> "all" } }
    /** citou renderizadores pelo nome sem falar de placa: aí é a comparação entre eles, que está no guia */
    private fun named(q: String) = q has r("\\b(gl4es|ltw|mobile ?glues|krypton|zink|freedreno|turnip|mobile ?gl)\\b") && gpus.none { q has it.second } && !(q has card)
    private fun gpuOf(q: String): Pair<Gpu?, String?> = gpus.firstOrNull { q has it.second }?.first to gpuModel.find(q)?.value?.let(::neat)
    private fun neat(s: String) = s.replace(" tm", "").replace(Regex("\\b(mali|adreno|immortalis|xclipse|snapdragon|dimensity|helio|exynos|kirin)\\b")) { it.value.replaceFirstChar(Char::uppercase) }.replace(Regex("(?<=Mali|Immortalis) ?([gt]) ?(?=\\d)")) { "-" + it.groupValues[1].uppercase() }.replace("gen", "Gen")
    private fun sizes(q: String): List<Int> = gb.findAll(q).mapNotNull { m -> m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.toFloatOrNull()?.toInt()?.takeIf { it in 1..32 } }.toList()
        .ifEmpty { counts.filter { (w, _) -> q has Regex("(\\b($w) (gb|gigas?|g)\\b)|(($w) ?(个)?(gb|g))") }.map { it.second } }

    /** Ela responde de cabeça, ou a pessoa contou uma história e é melhor a IA responder o conjunto? */
    fun direct(ask: Ask, text: String): Boolean = ask.id == Id.ELY || ask.id == Id.LOGS || (if (ZhIntent.isZh(text)) text.length <= 45 else text.trim().split(Regex("\\s+")).size <= 24)

    /** O que está escrito na caixa do celular: 7,3 GB para o Android = 8 GB. */
    fun nominal(ram: Float): Int = listOf(2, 3, 4, 6, 8, 12, 16, 18, 24).firstOrNull { ram <= it + 0.15f } ?: 24
    fun gpuOfDevice(name: String): Gpu = LauncherGuide.plain(name).let { q -> gpus.firstOrNull { q has it.second }?.first } ?: Gpu.OTHER

    // ------------------------------------------------------------------------------------------------------------------------
    // responder

    private val used = ArrayDeque<String>()
    /** Nunca a última, e de preferência nenhuma das recentes. A mais antiga não tem vez marcada: senão as três partes andariam em roda, sempre com as mesmas companhias. */
    private fun draw(l: List<String>, random: () -> Double): String = synchronized(used) {
        val kinds = l.distinct(); val recent = used.filter { it.isNotEmpty() && it in kinds }.asReversed().distinct().take(kinds.size / 2).toSet()
        val fresh = l.filter { it !in recent }.ifEmpty { l }
        fresh[(random() * fresh.size).toInt().coerceIn(0, fresh.size - 1)].also { used.addLast(it); while (used.size > 120) used.removeFirst() }
    }

    fun reply(ask: Ask, lang: Lang, phone: Phone, tone: Tone = Tone.PLAIN, label: (Int) -> String, random: () -> Double = Math::random): Answer {
        val t = lang.of(HelpPt, HelpEn, HelpZh) as HelpText
        fun d(l: List<String>) = draw(l, random)
        if (ask.id == Id.DISCORD) return Answer(ask, scene("DISCORD.go", lang, label, random = random), true)
        val hurry = tone == Tone.HURRY
        val open = when {
            hurry -> ""
            ask.id == Id.ELY && ask.part != "how" || ask.id == Id.LOGS && ask.part == "crash" -> d(t.calm)
            tone == Tone.SWEET -> d(t.sweet)
            tone == Tone.NEW -> d(t.kind)
            ask.id == Id.RAM || ask.id == Id.RENDERER || ask.id == Id.FPS -> d(t.think)
            else -> d(t.easy)
        }
        val body = when (ask.id) {
            Id.RAM -> ram(ask, t, phone, ::d)
            Id.RENDERER -> gpu(ask, t, phone, ::d)
            else -> d(t.lines.getValue("${ask.id}.${ask.part}"))
        }
        val end = if (hurry) "" else t.ends["${ask.id}.${ask.part}"]?.let(::d) ?: t.ends["${ask.id}"]?.let(::d) ?: ""
        val text = listOf(open, body, end).filter { it.isNotBlank() }.joinToString(if (lang == Lang.ZH) "" else " ").let { if (lang == Lang.EN) an.replace(it, "$1n ") else it }
        return Answer(ask, fill(text, lang, label), ask.id == Id.DISCORD || ask.id == Id.GAMELOG || ask.id == Id.LOGS && ask.part != "clear")
    }

    /** Uma fala curta das cenas dela (o botão do Discord, o menu dos packs); [name] = o pack de que ela está falando. */
    fun scene(key: String, lang: Lang, label: (Int) -> String, name: String = "", random: () -> Double = Math::random): String =
        fill(draw((lang.of(HelpPt, HelpEn, HelpZh) as HelpText).lines.getValue(key), random).replace("%s", name), lang, label)
    /** As falas das cenas que são sempre iguais: a voz delas já vem gravada no app. */
    fun fixed(lang: Lang): List<String> = (lang.of(HelpPt, HelpEn, HelpZh) as HelpText).lines.filterKeys { it.startsWith("DISCORD") || it.startsWith("PACKS") }.values.flatten().filter { '%' !in it && '{' !in it }

    /** "a 8 GB phone" → "an 8 GB phone" */
    private val an = Regex("\\b([Aa]) (?=(?:8|11|18)\\b)")
    private val slot = Regex("\\{(\\w+)\\}")
    private fun fill(text: String, lang: Lang, label: (Int) -> String) = slot.replace(text) { m -> labels[m.groupValues[1]]?.let { val s = label(it); if (lang == Lang.ZH) "「$s」" else s } ?: m.value }

    /** Quanto reservar em cada tamanho de celular: o normal e o máximo para modpack pesado (null = não aguenta); em GB, até onde é tranquilo e o teto. */
    class Share(val normal: String, val heavy: String?, val easy: Float, val top: Float)
    private fun ram(a: Ask, t: HelpText, p: Phone, d: (List<String>) -> String): String {
        if (a.part == "all") return d(t.lines.getValue("RAM.all"))
        val own = p.ram > 0.5f; val n = nominal((a.ram ?: 0).toFloat().takeIf { it > 0 } ?: if (own) p.ram else 8f); val mine = a.ram == null && own
        val s = t.shares.entries.first { n <= it.key }.value; val big = a.pack in setOf("ATM9", "ATM10", "ATM11", "All the Mods")
        fun put(x: String) = x.replace("%n", "$n").replace("%r", s.normal).replace("%h", s.heavy ?: s.normal).replace("%p", a.pack ?: t.anyPack).replace("%w", a.want?.let { if (it % 1f == 0f) "${it.toInt()}" else "$it".replace('.', t.comma) } ?: "").replace("%f", String.format(java.util.Locale.ROOT, "%.1f", p.free).replace('.', t.comma))
        val head = put(d(if (mine) t.ramMine else t.ramPhone))
        return when (a.part) {
            "heavy" -> {
                val fits = if (big) (if (n >= 16) "yes" else if (n >= 12) "tight" else "no") else if (n >= 8) "yes" else if (n >= 6) "tight" else "no"
                listOf(put(d(t.lines.getValue(if (big) "RAM.atm" else "RAM.pack"))), put(d(t.lines.getValue("RAM.$fits")))).joinToString(t.gap)
            }
            "want" -> put(d(t.lines.getValue(if (a.want!! <= s.easy) "RAM.fine" else if (a.want <= s.top) "RAM.edge" else "RAM.much")))
            else -> listOf(head, put(d(t.lines.getValue(if (mine && p.free > 0.3f) "RAM.free" else "RAM.why")))).joinToString(t.gap)
        }
    }

    private fun gpu(a: Ask, t: HelpText, p: Phone, d: (List<String>) -> String): String {
        val mine = a.gpu == null; val g = a.gpu ?: gpuOfDevice(p.gpu)
        val name = if (mine) p.gpu.replace(Regex("\\s*\\((TM|R)\\)", RegexOption.IGNORE_CASE), "").trim() else a.gpuName
        val who = if (mine && g != Gpu.OTHER && !name.isNullOrBlank()) t.yourGpu.replace("%g", name) else ""
        return listOf(who, d(t.lines.getValue("RENDERER.$g")), if (a.shader) d(t.lines.getValue("RENDERER.shader")) else "").filter { it.isNotBlank() }.joinToString(t.gap)
    }
}

/** Os textos de um idioma. */
internal abstract class HelpText {
    abstract val easy: List<String>
    abstract val calm: List<String>
    abstract val think: List<String>
    abstract val sweet: List<String>
    /** para quem está começando ou pediu ajuda */
    abstract val kind: List<String>
    abstract val lines: Map<String, List<String>>
    abstract val ends: Map<String, List<String>>
    abstract val shares: Map<Int, HyokaHelp.Share>
    abstract val ramMine: List<String>
    abstract val ramPhone: List<String>
    abstract val yourGpu: String
    abstract val anyPack: String
    open val comma = ','
    open val gap = " "
}
