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
 * "Aplica as setas da Miku", "mostra os meus packs", "volta a seta normal": os pedidos sobre os packs de setas salvos, que a Hyoka
 * cumpre com as próprias mãos. Dúvidas ("como coloco setas?") não são pedidos: essas são do [HyokaHelp].
 */
internal object CursorIntent {
    sealed interface Order {
        /** [name] = o tema pedido (null = não disse qual) */
        data class Apply(val name: String?) : Order
        data object Menu : Order
        data object Reset : Order
    }

    private fun r(s: String) = Regex(s)
    private infix fun String.has(x: Regex) = x.containsMatchIn(this)

    private const val VERBS = "aplic[a-z]*|coloc[a-z]*|bot(?:a|ar|e|o)|por|poe|ponha|ponho|us(?:a|e|ar|o)|troc[a-z]*|mud(?:a|e|ar|o)|equip[a-z]*|ativ(?:a|e|ar)|quero|queria|vest[a-z]*|escolh[a-z]*|procur[a-z]*|ach(?:a|e|ar)|" +
        "apply|put|use|set|change|switch|swap|equip|wear|want|find|search|pick|choose"
    private const val ARROWS = "setas?|setinhas?|cursor(?:es|s)?|ponteiros?|pointers?|arrows?"
    private const val PACKS = "packs?|pacotes?"
    private const val THEMES = "temas?|themes?"
    private val verb = r("\\b($VERBS)\\b")
    private val arrow = r("\\b($ARROWS)\\b"); private val mouse = r("\\bmouse\\b"); private val pack = r("\\b($PACKS)\\b"); private val theme = r("\\b($THEMES)\\b")
    /** a frase é sobre outra coisa */
    private val other = r("\\b(textur[a-z]*|resource|shaders?|mods?|modpacks?|launcher|escuro|claro|dark|light|lives?|jogos?|games?|minecraft|vers(?:ao|oes)|versions?|fundo|wallpapers?|background|papel de parede|predefinic[a-z]*|presets?|config[a-z]*|ram|renderizador|renderer|skins?|musica|voz|som)\\b")
    private val device = r("\\b(tamanho|sensibilidade|velocidade|size|speed|sensitivity|bot(?:ao|oes)|buttons?|bluetooth|usb|fisico|physical|teclado|keyboard|scroll|gamepad|controle)\\b")
    private val doubt = r("\\b(como|onde|aonde|cade|how|where|por ?que|pq|why|baix[a-z]*|instal[a-z]*|import[a-z]*|export[a-z]*|download[a-z]*|erro|error|bug|nao|nunca|don t|doesn t|not|apag[a-z]*|delet[a-z]*|exclu[a-z]*|renomei[a-z]*|rename|remove from)\\b")
    private val list = r("\\b(mostr[a-z]*|ve|ver|vejo|list[a-z]*|quais|qual|que|abr(?:e|ir|a)|menu|show|open|which|what|see)\\b")
    private val mine = r("\\b(tenho|salv[a-z]*|guardad[a-z]*|meus?|minhas?|menu|baixei|have|saved|my|got|i ve)\\b")
    private val back = r("\\b(volt[a-z]*|tir(?:a|e|ar)|remov[a-z]*|desativ[a-z]*|reset[a-z]*|restaur[a-z]*|desfaz|remove|restore|go back|back to|disable|turn off)\\b")
    private val normal = r("\\b(normal|normais|padrao|original|originais|default|antigas?|de antes|do launcher|de fabrica)\\b")
    /** o que não faz parte do nome do tema */
    private val filler = r("\\b($VERBS|$ARROWS|$PACKS|$THEMES|mouse|o|a|os|as|um|uma|uns|umas|de|do|da|dos|das|d|pra|para|pro|pros|em|no|na|nos|nas|com|por favor|favor|pf|pfv|pfvr|pfvor|ai|aqui|la|agora|ja|so|tambem|entao|e|ei|oi|ola|hyoka|voce|vc|tu|pode|podia|poderia|consegue|" +
        "me|mim|eu|ela|ele|esse|essa|este|esta|aquele|aquela|desse|dessa|nome|chamad[oa]|personagem|character|animad[oa]s?|animated|personalizad[oa]s?|custom|nov[oa]s?|new|outr[oa]s?|other|another|salv[oa]s?|saved|meus?|minhas?|my|the|an|to|of|for|on|in|with|from|please|hey|hi|can|could|would|you|i|it|that|this|one|called|" +
        "obrigad[oa]|valeu|vai|dele|dela|gente|bem|amor|linda|tem|que|tenho)\\b")

    private val zhArrow = r("光标|指针|箭头|鼠标(?!键|灵敏|速度|大小)"); private val zhPack = r("主题包|主题|动态包"); private val zhVerb = r("换成|换上|换个|换|应用|使用|用上|用|设成|设为|设置成|装上|启用|切换到|切换|我要|想要|帮我找|找")
    private val zhOther = r("材质|光影|模组|整合包|启动器|深色|浅色|直播|游戏|版本|背景|壁纸|预设|配置|内存|渲染|皮肤|灵敏度|大小|速度|音乐|声音"); private val zhDoubt = r("怎么|如何|哪里|在哪|为什么|下载|安装|导入|导出|错误|不|没|删")
    private val zhBack = r("恢复|还原|默认|原来的|原版|原本|取消"); private val zhList = r("有哪些|有什么|看看|列表|菜单|打开|显示|给我看")
    private val zhFiller = r("换成|换上|换个|换|应用|使用|用上|用|设成|设为|设置成|装上|启用|切换到|切换|我要|想要|帮我找|帮我|找|光标|指针|箭头|鼠标|主题包|主题|动态包|请|把|给我|给|我的|我|你|能不能|可以|能|一下|这个|那个|成|的|吧|吗|呢|啊|呀|好不好|好吗|希优卡|样式|包|个|套|到|上|里")

    /** [known] = algum pack salvo tem mesmo esse nome? [choosing] = ela acabou de mostrar os packs e perguntar qual. */
    fun understand(text: String, choosing: Boolean = false, known: (String) -> Boolean): Order? {
        if (ZhIntent.isZh(text)) return chinese(ZhIntent.plain(text), choosing, known)
        val q = LauncherGuide.plain(text.replace(Regex("['’]"), " ")).replace('.', ' ').replace(Regex(" +"), " ").trim()
        if (q.isEmpty() || q.split(' ').size > 22) return null
        val about = q has arrow; val named = q has pack || q has theme
        if (about || q has mouse && (named || q has normal)) {
            if (q has device) return null
            if (q has back && !(q has doubt) || q has normal && (q has verb || q has back)) return Order.Reset
        }
        if ((about || named) && q has list && q has mine && !(q has other) && !(q has r("\\b(como|how|onde|where)\\b"))) return Order.Menu
        if (q has doubt) return null
        val name = filler.replace(q, " ").replace(Regex(" +"), " ").trim().ifEmpty { null }
        return when {
            about && q has verb -> Order.Apply(name)
            q has other || q has device -> null
            q has pack && q has verb && name != null -> Order.Apply(name)
            //"aplica o tema da Miku", "coloca a Miku": só se for mesmo um pack que a pessoa tem
            name != null && (q has verb || choosing && q.split(' ').size <= 5) && known(name) -> Order.Apply(name)
            else -> null
        }
    }

    private fun chinese(q: String, choosing: Boolean, known: (String) -> Boolean): Order? {
        if (q.length > 40) return null
        val about = q has zhArrow; val named = q has zhPack
        if (about && q has zhBack) return Order.Reset
        if (q has zhOther) return null
        if ((about || named) && q has zhList && !(q has zhDoubt)) return Order.Menu
        if (q has zhDoubt) return null
        val name = zhFiller.replace(q, " ").replace(Regex("[\\p{P}\\p{S}\\s]+"), " ").trim().ifEmpty { null }
        return when {
            about && q has zhVerb || "主题包" in q && q has zhVerb && name != null -> Order.Apply(name)
            name != null && (q has zhVerb || choosing && q.length <= 12) && known(name) -> Order.Apply(name)
            else -> null
        }
    }

    /** "hatsune miku" → "Hatsune Miku" */
    fun shown(name: String) = name.split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
}
