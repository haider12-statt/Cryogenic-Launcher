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

/**
 * O chinês dela sem palavras soltas em inglês. Modelos de IA misturam ("先装一个 mod loader"), e a voz mudava de idioma no meio da
 * frase. [written] troca o vocabulário comum pelo que se diz em chinês e vale para a tela e para a voz; [spoken] é só para a voz:
 * os nomes próprios (que na tela ficam como a pessoa vai procurar) também são lidos em mandarim.
 */
internal object ZhWords {
    /** do jeito que se escreve em inglês (minúsculas) -> em chinês */
    private val words: Map<String, String> = HashMap<String, String>().apply {
        fun add(zh: String, vararg en: String) { for (e in en) put(e, zh) }
        //o jogo
        add("我的世界", "minecraft"); add("我的世界 Java 版", "minecraft java", "minecraft java edition", "minecraft: java edition"); add("Java 版", "java edition"); add("基岩版", "bedrock", "bedrock edition")
        add("模组", "mod", "mods"); add("整合包", "modpack", "modpacks", "mod pack", "mod packs"); add("模组加载器", "mod loader", "mod loaders", "modloader", "modloaders"); add("加载器", "loader", "loaders")
        add("光影", "shader", "shaders", "shaderpack", "shaderpacks", "shader pack", "shader packs"); add("材质包", "resource pack", "resource packs", "resourcepack", "resourcepacks", "texture pack", "texture packs")
        add("材质", "texture", "textures"); add("启动器", "launcher", "launchers"); add("渲染器", "renderer", "renderers"); add("渲染", "render", "rendering"); add("渲染距离", "render distance")
        add("模拟距离", "simulation distance"); add("视频设置", "video settings"); add("皮肤", "skin", "skins"); add("披风", "cape", "capes"); add("存档", "save", "saves", "save file"); add("世界", "world", "worlds")
        add("种子", "seed", "seeds"); add("服务器", "server", "servers"); add("多人游戏", "multiplayer"); add("单人游戏", "singleplayer", "single player"); add("生存模式", "survival", "survival mode")
        add("创造模式", "creative", "creative mode"); add("生物", "mob", "mobs"); add("方块", "block", "blocks"); add("物品", "item", "items"); add("村民", "villager", "villagers"); add("苦力怕", "creeper", "creepers")
        add("下界", "nether", "the nether"); add("末地", "the end"); add("末影人", "enderman", "endermen"); add("末影龙", "ender dragon"); add("凋灵", "wither"); add("红石", "redstone"); add("附魔", "enchantment", "enchant")
        add("药水", "potion", "potions"); add("合成", "craft", "crafting"); add("工作台", "crafting table"); add("区块", "chunk", "chunks"); add("快照", "snapshot", "snapshots"); add("正式版", "release"); add("原版", "vanilla")
        add("掉落", "drop", "drops"); add("刷怪笼", "spawner", "spawners"); add("生成", "spawn"); add("钻石", "diamond", "diamonds"); add("绿宝石", "emerald", "emeralds"); add("下界合金", "netherite"); add("玩家", "player", "players")
        //o aparelho e o Launcher
        add("帧率", "fps", "frame rate", "framerate"); add("帧", "frame", "frames"); add("内存", "ram", "memory"); add("显存", "vram"); add("处理器", "cpu"); add("显卡", "gpu"); add("性能", "performance"); add("优化", "optimization", "optimize", "optimized")
        add("画面", "graphics"); add("分辨率", "resolution"); add("延迟", "ping", "lag"); add("崩溃", "crash", "crashes", "crashed"); add("日志", "log", "logs"); add("错误", "error", "errors", "bug", "bugs"); add("驱动", "driver", "drivers")
        add("手机", "phone", "smartphone", "mobile", "device"); add("安卓", "android"); add("应用", "app", "apps"); add("手柄", "gamepad", "controller"); add("触屏", "touch", "touchscreen"); add("键盘", "keyboard"); add("鼠标", "mouse")
        add("下载", "download", "downloads", "downloading"); add("安装", "install", "installing", "installation"); add("更新", "update", "updates", "upgrade"); add("版本", "version", "versions"); add("设置", "settings", "setting", "config", "configs", "options")
        add("开始游戏", "play"); add("主页", "home"); add("账号", "account", "accounts"); add("登录", "login", "log in", "sign in"); add("密码", "password"); add("按钮", "button", "buttons"); add("菜单", "menu"); add("标签页", "tab", "tabs")
        add("文件", "file", "files"); add("文件夹", "folder", "folders"); add("导入", "import"); add("导出", "export"); add("链接", "link", "links"); add("网站", "website", "site"); add("浏览器", "browser"); add("网络", "internet", "network", "online")
        add("无线网络", "wifi", "wi-fi"); add("离线", "offline"); add("界面", "ui", "interface"); add("屏幕", "screen"); add("全屏", "fullscreen", "full screen"); add("默认", "default"); add("插件", "plugin", "plugins", "addon", "addons", "add-on")
        add("截图", "screenshot", "screenshots"); add("视频", "video", "videos"); add("直播", "live", "live stream", "livestream", "stream", "streaming"); add("聊天", "chat"); add("语音", "voice"); add("音乐", "music"); add("壁纸", "wallpaper"); add("主题", "theme", "themes")
        add("微软", "microsoft"); add("谷歌", "google"); add("百科", "wiki"); add("教程", "tutorial", "guide"); add("支持", "support"); add("兼容", "compatible", "compatibility"); add("稳定", "stable"); add("最新", "latest", "newest"); add("免费", "free")
        add("高级", "advanced", "premium"); add("自动", "auto", "automatic"); add("重启", "restart", "reboot"); add("缓存", "cache"); add("列表", "list"); add("搜索", "search"); add("收藏", "favorites", "favorite")
        //conversa
        add("好的", "ok", "okay", "alright", "sure"); add("你好", "hello", "hi", "hey"); add("拜拜", "bye", "goodbye", "bye bye"); add("谢谢", "thanks", "thank you", "thx"); add("对不起", "sorry"); add("请", "please"); add("是的", "yes", "yeah", "yep")
        add("不", "no", "nope"); add("哇", "wow", "whoa"); add("耶", "yay"); add("哎呀", "oops", "ouch"); add("可爱", "cute", "kawaii"); add("酷", "cool"); add("完美", "perfect"); add("超棒", "awesome", "amazing", "great", "nice"); add("好", "good")
        add("最好的", "best", "the best"); add("加油", "let's go", "lets go", "go go", "good luck", "come on"); add("朋友", "friend", "friends", "bro", "buddy"); add("亲爱的", "dear", "darling", "honey", "sweetie"); add("有趣", "fun", "funny"); add("开心", "happy")
        add("比如", "e.g", "for example"); add("或者", "or"); add("和", "and"); add("但是", "but"); add("所以", "so"); add("小贴士", "tip", "tips"); add("步骤", "step", "steps"); add("问题", "problem", "issue", "issues", "question"); add("游戏", "game", "games", "gameplay")
        add("简单", "easy", "simple"); add("快", "fast", "quick"); add("慢", "slow"); add("人工智能", "artificial intelligence"); add("助手", "assistant"); add("吉祥物", "mascot"); add("雪花", "snowflake", "snowflakes"); add("沙发", "sofa", "couch")
    }

    /** palavras seguidas em inglês; coladas em ponto, barra, número ou sublinhado são arquivo, endereço ou versão, e ficam */
    private val run = Regex("(?<![A-Za-z\\d._/\\\\@#:%&=+~-])[A-Za-z][A-Za-z'’]*(?:-[A-Za-z'’]+)*(?:: ?[A-Za-z][A-Za-z'’]*)?(?: [A-Za-z][A-Za-z'’]*(?:-[A-Za-z'’]+)*)*(?![A-Za-z\\d_/\\\\@#=~-]|\\.[A-Za-z\\d])")
    private val launcherName = Regex("(?i)(?<![A-Za-z])(Cryogenic|Zalith|Pojav|Mojo|Fold ?Craft) Launcher(?![A-Za-z])")
    private val zalith = Regex("(?i)(?<![A-Za-z])Zalith Optimized(?![A-Za-z])")
    /** "模组（模组）": a explicação entre parênteses que virou a mesma palavra */
    private val echo = Regex("([\\u4e00-\\u9fff]{1,8})\\s*[（(]\\s*\\1\\s*[）)]")
    private val han = "\\u4e00-\\u9fff"
    private val gapBefore = Regex("(?<=[$han，。！？、；：「」]) +(?=[$han])")
    /** o fim que ainda pode mudar enquanto a IA escreve: uma palavra pela metade ou um parêntese aberto */
    private val tail = Regex(" *(?:[（(][^）)]{0,40}|[A-Za-z][A-Za-z\\d'’ :._-]*)$| +$")

    /** Um trecho em inglês: vira chinês só se todas as palavras dele são de vocabulário; nome próprio fica inteiro. */
    private fun inChinese(piece: String): String? {
        words[piece.lowercase()]?.let { return it }
        val w = piece.lowercase().split(' '); if (w.size > 5) return null
        val out = ArrayList<String>(); var i = 0
        while (i < w.size) {
            val n = (minOf(3, w.size - i) downTo 1).firstOrNull { w.subList(i, i + it).joinToString(" ") in words } ?: return null
            out += words.getValue(w.subList(i, i + n).joinToString(" ")); i += n
        }
        return out.joinToString("")
    }

    /** [open] = a IA ainda está escrevendo: o finzinho que pode mudar espera. Texto que não é chinês volta igual. */
    fun written(text: String, open: Boolean = false): String {
        if (!ZhScript.has(text)) return if (open) "" .takeIf { text.length < 24 } ?: text else text
        var s = if (open) text.replace(tail, "") else text
        if (s.none { it in 'a'..'z' || it in 'A'..'Z' }) return s
        s = launcherName.replace(s) { it.groupValues[1] + "\u0001" }
        val kept = ArrayList<String>()
        s = zalith.replace(s) { kept += it.value; "\u0002" }
        s = run.replace(s) { m -> inChinese(m.value) ?: m.value }
        var k = 0
        s = s.replace("\u0001", " 启动器").replace(Regex("\u0002")) { kept[k++] }
        s = echo.replace(s, "$1")
        return gapBefore.replace(s, "")
    }

    // ------------------------------------------------------------------ só para a voz

    private val names: List<Pair<Regex, String>> = listOf(
        "cryogenic" to "克莱奥杰尼克", "cryo ?mods?" to "克莱奥模组", "cryo ?engine" to "克莱奥引擎", "zalith optimi[sz]ed" to "扎利斯优化版", "zalith" to "扎利斯", "hyoka" to "希优卡", "russo ?viller" to "鲁索维勒",
        "neo ?forge(?:d)?" to "尼欧福吉", "forge" to "福吉", "fabric" to "法布里克", "quilt" to "奎尔特", "opti ?fine" to "高清修复", "iris" to "艾瑞斯", "sodium extra" to "钠附加版", "sodium" to "钠模组", "lithium" to "锂模组",
        "mobile ?glues" to "莫拜尔格鲁斯", "krypton wrapper" to "克里普顿", "krypton" to "克里普顿", "zink" to "辛克", "mesa" to "梅萨", "turnip" to "特尼普", "vulkan" to "伍尔坎", "adreno" to "阿德雷诺", "mali" to "马里",
        "curse ?forge" to "科斯福吉", "modrinth" to "莫德林斯", "chunk ?base" to "区块基地", "del ?chunk" to "删除区块", "discord" to "迪斯科德", "tik ?tok" to "抖音国际版", "you ?tube" to "油管", "ely\\.by" to "伊莱", "ollama" to "欧拉玛",
        "chat ?gpt" to "恰特吉皮提", "claude" to "克劳德", "grok" to "格洛克", "x ?clipse" to "艾克斯克利普斯", "power ?vr" to "帕沃威阿", "immortalis" to "伊莫塔利斯", "all the mods" to "全模组系列", "rl ?craft" to "真实生存工艺", "better ?mc" to "更好的我的世界",
        "gt new horizons" to "格雷科技新视野", "vault hunters" to "宝库猎人", "prominence" to "普罗米嫩斯", "dawn ?craft" to "黎明工艺", "sky ?factory" to "天空工厂", "stone ?block" to "石头世界", "cobblemon" to "方块宝可梦", "enigmatica" to "伊尼格玛提卡", "nomi ?factory" to "诺米工厂",
        "java" to "加瓦", "pojav" to "波加夫", "mojo" to "莫乔", "gemini" to "双子星", "microsoft" to "微软", "minecraft" to "我的世界", "optimi[sz]ed" to "优化版", "launcher" to "启动器",
        "\\.cryoconf" to "克莱奥配置", "\\.cryo" to "克莱奥主题", "\\.cmod" to "克莱奥模组", "\\.jar" to "加瓦包"
    ).map { (from, to) -> Regex("(?i)(?<![A-Za-z\\d])$from(?![A-Za-z])") to to }
    /** "钠（Sodium）": o nome em inglês entre parênteses, logo depois do chinês, não é lido */
    private val gloss = Regex("(?<=[$han])\\s*[（(][\\sA-Za-z\\d.,/&+'’_-]*[A-Za-z][\\sA-Za-z\\d.,/&+'’_-]*[）)]")
    private val spaces = Regex("(?<=[$han]) +(?=[$han\\d])|(?<=\\d) +(?=[$han])")

    /** Como a frase é lida em voz alta. Sem chinês nenhum, volta igual. */
    fun spoken(text: String): String {
        if (!ZhScript.has(text)) return text
        var s = written(text)
        if (s.none { it in 'a'..'z' || it in 'A'..'Z' }) return s
        s = gloss.replace(s, "")
        for ((from, to) in names) s = from.replace(s, to)
        return spaces.replace(s, "")
    }
}
