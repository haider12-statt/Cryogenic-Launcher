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

import com.russoviller.cryogenic.assistant.AssistantIntent.InstallZalith

/**
 * Os mesmos pedidos de [AssistantIntent] e [PlayIntent], falados em chinês: "帮我安装 Zalith Optimized 26.4", "打开刚才安装的版本".
 * O chinês não separa as palavras com espaço nem conjuga os verbos, então aqui as regras procuram trechos.
 */
internal object ZhIntent {
    /** Palavras de Taiwan e Hong Kong → as que os trechos daqui usam. */
    private val regional = listOf("记忆体" to "内存", "解析度" to "分辨率", "滑鼠" to "鼠标", "游标" to "光标", "伺服器" to "服务器", "资料夹" to "文件夹", "档案" to "文件", "帐号" to "账号", "帐户" to "账户",
        "效能" to "性能", "更新率" to "刷新率", "设定" to "设置", "桌布" to "壁纸", "手把" to "手柄", "网路" to "网络", "影片" to "视频", "选单" to "菜单", "连线" to "联机", "布景主题" to "主题", "造型" to "皮肤")

    /** Simplificado, minúsculo, com números e pontuação comuns: "２６点４" e "26。4" também são 26.4. */
    fun plain(text: String): String = regional.fold(ZhScript.simplified(text).lowercase()
        .map { c -> if (c in '！'..'～') (c - 0xFEE0) else if (c == '　') ' ' else c }.joinToString("")
        .replace(Regex("(?<=\\d) ?[点點。·] ?(?=\\d)"), ".")) { s, (a, b) -> if (a in s) s.replace(a, b) else s }

    fun isZh(text: String): Boolean = ZhScript.has(text)
    private fun String.has(r: Regex) = r.containsMatchIn(this)

    private val pack = Regex("zal[a-z]*|optimi[sz]ed|优化(整合)?包|优化的?整合包|扎利|札利")
    private val modpack = Regex("整合包|模组包|modpack")
    private val install = Regex("安装|装(?!备|饰|甲|逼)|下载|install|download")
    private val no = Regex("(不要|不用|不想|不需要|别|不必|先不)(帮我|给我|再)?(安装|装|下载|打开|启动|开|进|点|按|玩)")
    private val never = Regex("^(不了|不用了?|不要了?|不是|不|算了|别|没事|取消|先不|等等|等会)")
    private val yes = Regex("^(是的?|对的?|好[的呀啊吧哦]?|好的|可以|行|嗯+|要|当然|来吧?|没问题|麻烦你?了?|请|拜托|就这个|就它|ok|okay|yes|开吧|装吧|冲|走起)")
    private val newest = Regex("最新|最近的版本|最高版本|随便|都行|都可以|哪个都|latest|newest")
    private val question = Regex("怎么|如何|哪里|哪儿|在哪|为什么|为啥|是什么|什么是|多少|能不能告诉|教我|教教")
    private val forMe = Regex("帮我|给我|替我|你(来|去|能|可以|会)|请|麻烦|拜托|能不能|可不可以|可以.*吗")
    private val wish = Regex("我?(想|要|想要|需要)(安装|装|下载)")
    /** outra coisa que também se instala */
    private val otherThing = Regex("材质|资源包|纹理|地图|存档|皮肤|披风|光影(?!版)|sodium|iris|optifine|原理图|投影|java|驱动|插件|模组(?!包)|mod(?!pack)|我的世界|minecraft|游戏本体|启动器")

    fun loader(text: String): String? = AssistantIntent.loader(text)
    fun version(text: String): String? = AssistantIntent.version(plain(text))
    fun latest(text: String): Boolean = plain(text).has(newest)
    private fun extras(q: String): Set<String> = LinkedHashSet<String>().apply {
        if (q.has(Regex("光影|shader"))) add("SHADER"); if (q.has(Regex("pvp|对战"))) add("PVP"); if (q.has(Regex("远景|视距|distant|\\bdh\\b"))) add("DH")
    }
    private fun words(q: String) = Regex("[a-z]{3,}").findAll(q).map { it.value }.toSet()

    private val filler = Regex("版本|那个|这个|这|那|个|的|吧|呢|啊|呀|哦|嘛|了|我|你|要|想|帮|给|请|就|来|一下|一个|吗|用|选|换|成|是|好|可以|行|对|整合包|模组包|最新|安装|装|下载|hyoka|fabric|neoforge|forge|neo|[\\s\\p{Punct}，。！？、；：“”‘’（）…～]|\\d+(\\.\\d+)*")
    private fun rest(q: String) = q.replace(pack, "").replace(filler, "")

    private fun request(q: String, t: AssistantIntent.Topic?): InstallZalith {
        val v = version(q); val l = q.has(newest)
        return InstallZalith(v ?: if (l) null else t?.version, l || (v == null && t?.version == null && t?.latest == true), extras(q) + t?.extras.orEmpty(), loader(q) ?: t?.loader, words(q) + t?.words.orEmpty())
    }

    /** Pedido de instalar o Zalith Optimized (null = não é). Mesmo sentido de [AssistantIntent.understand]. */
    fun install(text: String, topic: AssistantIntent.Topic?): InstallZalith? {
        val q = plain(text)
        if (q.has(no)) return null
        val asks = q.has(install); val mine = q.has(forMe); val how = q.has(question) && !mine
        val says = version(q) != null || q.has(newest) || loader(q) != null || extras(q).isNotEmpty()
        if (topic?.asked == true && !how) {
            if (q.has(never) && !says) return null
            if (says && (asks || q.has(yes) || rest(q).length <= 2)) {
                val said = loader(q); val offered = topic.offer?.takeIf { said == null || said == it.loader }
                return request(q, topic.copy(version = offered?.version ?: topic.version))
            }
            if (q.has(yes) && rest(q).length <= 2) return topic.offer ?: InstallZalith(topic.version, topic.version == null, topic.extras, topic.loader, topic.words)
        }
        if (q.has(pack)) return if (how || !asks) null else request(q, topic?.takeIf { !it.installing })
        if (q.has(otherThing)) return null
        if (q.has(modpack) && asks && !how && (mine || q.has(wish)) && rest(q).length <= 2) return request(q, topic?.takeIf { !it.installing })
        if (topic == null || how) return null
        if (asks && says && rest(q).length <= 3) return request(q, topic.takeIf { !it.installing } ?: AssistantIntent.Topic())
        if (says && rest(q).isEmpty() && '?' !in q) return request(q, topic.takeIf { !it.installing } ?: AssistantIntent.Topic())
        return null
    }

    fun topicOf(text: String, before: AssistantIntent.Topic?): AssistantIntent.Topic? {
        val q = plain(text)
        if (!q.has(pack) && !(q.has(modpack) && q.has(Regex("优化|帧|流畅|性能|russo")))) return null
        return AssistantIntent.Topic(version(q) ?: before?.version?.takeIf { !before.installing }, q.has(newest), extras(q), loader(q), words(q))
    }

    /** A última pergunta da resposta dela. */
    private fun lastQuestion(answer: String): String? = Regex("[^。！!？?\\n]*[？?]").findAll(plain(answer).replace("?", "？")).lastOrNull()?.value

    fun topicOfReply(answer: String, before: AssistantIntent.Topic?): AssistantIntent.Topic? {
        val about = plain(answer).has(pack)
        if (!about && before == null) return null
        val ask = lastQuestion(answer)
        if (ask != null && (ask.has(install) || ask.has(Regex("(哪个|什么|哪一个)版本"))) && ask.has(Regex("要|想|需要|可以|哪|什么|好吗|行吗")) && !ask.has(Regex("教|告诉|讲解|说明")) && !ask.has(otherThing)) {
            val t = before?.takeIf { !it.installing } ?: AssistantIntent.Topic()
            val v = version(ask) ?: t.version; val l = loader(ask) ?: t.loader
            return t.copy(version = v, loader = l, asked = true, offer = InstallZalith(v, v == null && (t.latest || ask.has(newest)), t.extras + extras(ask), l, t.words))
        }
        return if (about && before == null) AssistantIntent.Topic() else null
    }

    // ---------------- abrir o jogo ----------------
    private val open = Regex("打开|开启|启动|运行|进入|进(?=去|游戏|版本|到|这|那|刚|\\d|[a-z])|开(?=游戏|吧|一下|一次|一遍|这|那|刚|\\d|[a-z])|open|launch|start|run")
    private val press = Regex("(点|按|戳)(一下|击|下)?")
    private val playing = Regex("玩|开始游戏|play")
    private val want = Regex("我?(想|要|想要|准备)|来|走|带我|让我")
    private val just = Regex("(你|妳)?(刚刚?|刚才|才)(帮我|给我|你|替我)?(安装|装|下载|弄)(好)?(的|了|完)?|(你|妳)(帮我|给我|替我)?(安装|装|下载)(好)?的|新(安装|装)的|最后(安装|装)的|(我)?(让|叫)你(安装|装|下载)的")
    private val game = Regex("游戏|minecraft|我的世界|麦块|当个创世神|mc")
    private val mine = Regex("(我的|当前|现在的?|选中的?|这个|那个)版本")
    private val again = Regex("再(次|一次|来|打开|开|启动|进)|重新")
    private val elsewhere = Regex("设置|设定|菜单|页面|网站|网页|链接|地图|世界(?<!我的世界)|服务器|伺服器|直播|discord|qq|微信|youtube|b站|哔哩|抖音|tiktok|聊天|文件|音乐|歌|材质|光影|皮肤|账号|账户|商店|门|箱子|朋友|好友|联机|多人|录像|视频|浏览器|curseforge|modrinth|灯|窗|嘴|眼睛|书|红包")
    private val failed = Regex("(没|没有|不)(打开|启动|反应|开|进去|点)|打不开|没动静|什么都没发生")
    private val ordinal = listOf(0 to "第一个?|最开始|最早|一开始", 1 to "第二个?", 2 to "第三个?", 3 to "第四个?", 4 to "第五个?", PlayIntent.LAST to "最后一?个?|上一?个|刚才那个|同一个|同样的", PlayIntent.BEFORE to "上上个|再之前|倒数第二", PlayIntent.OTHER to "另一?个|另外")
        .map { (n, r) -> n to Regex(r) }
    private val asked = Regex("我(刚才?|之前|先|最先|第一次|最后)?(要求|让你|叫你|说|提|点|选|要|打开|玩)过?(你)?(打开|开|启动|进)?的")
    private val gaveUp = Regex("我?(刚才?|之前)?(取消|放弃)(了|掉)?的")
    private val put = Regex("(你|我)(刚才?|之前)?(安装|装|下载)过?的")

    /** Quanto do nome da versão apareceu no que a pessoa falou: por palavras (inglês) e por pares de letras (chinês). */
    private fun score(name: String, q: String): Float {
        val n = plain(name); val latin = Regex("[a-z]{3,}").findAll(n).map { it.value }.filter { it !in dull }.distinct().toList()
        val han = Regex("[\\u4e00-\\u9fff]+").findAll(n).map { it.value }.filter { it.length > 1 && it !in setOf("整合包", "模组包", "版本") }.toList()
        val pairs = han.flatMap { h -> (0 until h.length - 1).map { h.substring(it, it + 2) } }.distinct()
        val all = latin.size + pairs.size; if (all == 0) return 0f
        return (latin.count { it in q } + pairs.count { it in q }) / all.toFloat()
    }
    private val dull = setOf("fabric", "forge", "neoforge", "quilt", "optifine", "minecraft", "java", "mod", "mods", "modpack", "pack", "the", "and", "loader", "release", "client")
    fun match(names: List<String>, text: String): List<String> {
        val q = plain(text); val s = names.associateWith { score(it, q) }; val best = s.values.maxOrNull() ?: 0f
        if (best <= 0f) return emptyList()
        val top = s.filterValues { it >= best - 0.001f }.keys.toList()
        return if (best >= 0.34f || top.size == 1) top else emptyList()
    }

    private fun recallOf(q: String): PlayIntent.Recall? {
        val from = when { q.has(gaveUp) -> PlayIntent.Recall.From.CANCELLED; q.has(put) -> PlayIntent.Recall.From.INSTALLED; else -> PlayIntent.Recall.From.ASKED }
        val said = q.has(gaveUp) || q.has(put) || q.has(asked)
        val pos = ordinal.firstOrNull { q.has(it.second) }?.first
        if (!said && pos == null) return null
        return PlayIntent.Recall(from, pos ?: PlayIntent.LAST, said)
    }

    private val playFiller = Regex("版本|游戏|开始|那个|这个|这|那|它|她|他|个|的|吧|呢|啊|呀|哦|嘛|了|我|你|要|想|帮|给|请|就|来|一下|吗|也|再|去|到|现在|马上|快|直接|可以|能|能不能|可不可以|麻烦|拜托|亲爱的|宝贝|hyoka|整合包|模组包|minecraft|我的世界|按钮|按|点|击|下|玩|好|让|带|准备|[\\s\\p{Punct}，。！？、；：“”‘’（）…～]|\\d+(\\.\\d+)*")
    private fun left(q: String) = q.replace(just, "").replace(open, "").replace(press, "").replace(playFiller, "")

    /** Pedido de abrir o jogo (null = não é). Mesmo sentido de [PlayIntent.understand]. */
    fun play(text: String, topic: PlayIntent.Topic?, names: List<String>, before: List<Asked>): PlayIntent.Play? {
        val q = plain(text); if (q.isBlank()) return null
        val near = (topic != null && !topic.quiet) || before.isNotEmpty()
        val v = version(q); val l = loader(q); val hits = match(names, q); val named = hits.isNotEmpty()
        fun make(name: String? = hits.singleOrNull(), pick: Int? = null, isJust: Boolean = false) = PlayIntent.Play(v, l, isJust, name = name, pick = pick, among = hits.takeIf { it.size > 1 }.orEmpty())
        if (near && q.has(failed) && !q.has(question)) return if (hits.size == 1) make() else if (topic?.offered != null || before.isNotEmpty()) PlayIntent.Play(name = topic?.offered, recall = PlayIntent.Recall(PlayIntent.Recall.From.ASKED, PlayIntent.LAST, true)) else null
        if (q.has(no)) return null
        val isJust = q.has(just)
        val opens = q.has(open); val presses = q.has(press) && q.has(Regex("开始|玩|游戏|按钮|play|它")); val plays = q.has(playing)
        val recall = if (named || v != null || isJust) null else recallOf(q)
        if (q.has(Regex("哪个|哪一个|什么")) && q.has(Regex("版本|游戏")) && recall?.said == true && before.isNotEmpty()) return PlayIntent.Play(recall = recall, tell = true)
        if (q.has(question)) return null
        //"再装一次刚才那个": já está instalada, ela oferece abrir
        if (isJust && q.replace(just, "").has(Regex("安装|再装|重装"))) return make(isJust = true).copy(again = true)
        if (!isJust && q.has(install) && !opens) return null
        val away = q.replace(just, "").has(elsewhere)
        if (recall?.said == true && !away && (opens || presses || plays || near)) return PlayIntent.Play(loader = l, recall = recall)
        if (topic != null) {
            if (q.has(never) && v == null && !named) return null
            if (topic.choices.isNotEmpty()) {
                ordinal.firstOrNull { (n, r) -> (n in 0..4 || n == PlayIntent.LAST) && q.has(r) }?.let { return make(pick = if (it.first == PlayIntent.LAST) -1 else it.first) }
                if (v != null || l != null || named) return make()
            }
            if (topic.offered != null && v == null && recall == null && !isJust && !named && !away) {
                if ((opens || presses || plays) && left(q).length <= 2) return make(name = topic.offered)
                if (topic.asked && q.has(yes) && left(q).length <= 2) return make(name = topic.offered)
            }
            if (topic.opening && !away) {
                if ((named || v != null || l != null) && left(q).length <= 12) return make()
                if (recall != null && (recall.said || before.isNotEmpty())) return PlayIntent.Play(recall = recall)
            }
        }
        if (away && !named && !isJust) return null
        if (near && opens && !named && v == null) {
            if (recall != null) return PlayIntent.Play(loader = l, recall = recall)
            if (q.has(again)) return PlayIntent.Play(loader = l, name = topic?.offered, recall = PlayIntent.Recall(PlayIntent.Recall.From.ASKED, PlayIntent.LAST, false))
        }
        val precise = isJust || v != null || named
        if ((opens || presses) && precise) return make(isJust = isJust)
        if ((presses || q.has(Regex("开始游戏|启动游戏|打开游戏|进入?游戏"))) && left(q).length <= 2) return make()
        if (opens && (q.has(game) || q.has(mine)) && left(q).length <= 2) return make()
        if (plays && (q.has(want) || q.has(forMe) || (precise && left(q).isEmpty())) && (precise || left(q).length <= 1) && !Regex("你(也|平时|喜欢)?(玩|会玩)").containsMatchIn(q)) return make(isJust = isJust)
        if (opens && q.has(Regex("版本|整合包|模组包|实例"))) return make().copy(which = true)
        return null
    }

    /** "安装好就直接打开": o pedido de instalar também quer que o jogo abra depois. */
    fun wantsOpenAfter(text: String): Boolean = plain(text).let { q -> q.has(install) && !q.has(no) && q.has(Regex("(然后|再|并|之后|以后|完|好|就|顺便)[^，。]{0,6}(打开|启动|开|进|玩|点开始)")) }

    fun aboutVersions(text: String): Boolean = plain(text).has(Regex("版本|整合包|模组包|打开|启动|开始|玩|进入"))

    private val promise = Regex("(我|这就|马上|现在|正在|立刻)[^，。！？!?]{0,8}(打开|启动|开启|点开始|按下|进入)|(打开|启动)(中|了|啦)|准备好了吗")
    /** A IA disse que está abrindo, mas falar não abre nada (ver [PlayIntent.promised]). */
    fun promised(answer: String, text: String, topic: PlayIntent.Topic?, names: List<String>, before: List<Asked>): PlayIntent.Play? {
        //"要我帮你打开吗？" é uma pergunta, não uma promessa
        val a = plain(answer).split(Regex("(?<=[。！？!?\\n])")).filter { !it.trimEnd().endsWith("?") || "准备好了吗" in it }.joinToString("")
        if (!a.has(promise) || a.has(Regex("(不能|没法|无法|不会)[^，。]{0,6}(打开|启动)"))) return null
        val q = plain(text); if (q.has(question) || q.has(elsewhere)) return null
        if (!(q.has(open) || q.has(playing) || q.has(press)) && topic?.opening != true) return null
        play(text, topic ?: PlayIntent.Topic(opening = true), names, before)?.let { return it }
        val told = match(names, answer)
        return if (told.size == 1) PlayIntent.Play(name = told[0]) else PlayIntent.Play(which = true)
    }

    fun playTopicOfReply(answer: String, current: String?): PlayIntent.Topic? {
        val ask = lastQuestion(answer) ?: return null
        if (ask.has(Regex("哪(个|一个)|什么"))) return if (ask.has(Regex("版本|整合包|打开|启动|玩")) && !ask.has(elsewhere)) PlayIntent.Topic(opening = true) else null
        val offers = ask.has(open) && ask.has(Regex("要|想|需要|可以|好吗|行吗")) && !ask.has(elsewhere)
        return if (offers) current?.let { PlayIntent.Topic(offered = it, asked = true, opening = true) } else null
    }

    // ---------------- a memória ----------------
    /** o que a pessoa contou de si */
    val aboutMe = Regex("我叫|我的名字|叫我|我是|我的(手机|设备|版本|启动器)|我(很|最|超|不)?(喜欢|爱|讨厌|想要|用|在用|玩|有)")
    /** Palavras-chave de um texto em chinês: os nomes em inglês e os pares de letras. */
    fun keys(text: String): Set<String> {
        val q = plain(text); val out = HashSet<String>(); out += Regex("[a-z0-9.]{3,}").findAll(q).map { it.value }
        for (h in Regex("[\\u4e00-\\u9fff]+").findAll(q)) for (i in 0 until h.value.length - 1) out += h.value.substring(i, i + 2)
        return out - setOf("什么", "怎么", "可以", "这个", "那个", "我的", "你的", "一个", "我们", "你们", "不是", "没有", "还有", "就是")
    }
}
