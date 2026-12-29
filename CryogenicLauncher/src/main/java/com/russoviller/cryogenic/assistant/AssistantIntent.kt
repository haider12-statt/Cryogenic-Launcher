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

/** Pedidos que a Hyoka cumpre com as próprias mãos (em vez de só explicar o caminho). */
object AssistantIntent {
    const val FABRIC = "Fabric"
    const val FORGE = "Forge"
    const val NEOFORGE = "NeoForge"

    /**
     * Instalar o ZALITH OPTIMIZED. [version] = versão do Minecraft pedida (null = não disse), [latest] = "a mais nova",
     * [loader] = Fabric, Forge ou NeoForge (null = tanto faz), [extras] = o que ela pediu a mais (SHADER, PVP...),
     * [words] = as palavras do pedido, para achar edições pelo nome (Wonderland...).
     */
    data class InstallZalith(
        val version: String?, val latest: Boolean, val extras: Set<String> = emptySet(),
        val loader: String? = null, val words: Set<String> = emptySet()
    )

    /**
     * O modpack está em assunto: alguém falou dele há pouco, então "instala a 26.3 pra mim" já basta.
     * [asked] = ela fez uma pergunta e espera a resposta; [offer] = o que um "sim" quer dizer.
     */
    data class Topic(
        val version: String? = null, val latest: Boolean = false, val extras: Set<String> = emptySet(), val loader: String? = null,
        val words: Set<String> = emptySet(), val asked: Boolean = false, val offer: InstallZalith? = null, val installing: Boolean = false
    )

    private val pack = Regex("\\b(zal+[iy]?[a-z]{0,4}|zal[a-z]*th)\\b|\\b(optimized|otimized|optimizad[oa]|otimizad[oa] do russo)\\b")
    private val modpack = Regex("\\bmod ?pack[a-z]*\\b|\\bmod pack\\b")
    private val order = Regex("\\b(instal[ae]|baix[ae]|busc[ae]|busque|traz|traga|bot[ae]|coloc[ae]|coloque|poe|ponha|peg[ae]|pegue|manda|install|download)\\b")
    private val verb = Regex("\\b(instal[a-z]*|baix[aeo][a-z]*|bota|bote|botar|coloca|coloque|colocar|poe|ponha|por|manda|mandar|download|install|get|put|add|pega|pegue|pegar|busca|busque|buscar|traz|traga|trazer|procura|procure|procurar|acha|ache|achar|fetch|bring)\\b")
    private val howTo = Regex("\\b(como|onde|aonde|qual|quais|o que e|que e|por que|porque|pra que|how|where|what|which|why)\\b")
    private val forMe = Regex("\\b((pra|para|por|p) (mim|eu|min|nois|nos)|for me|(voce|vc|ce) (pode|consegue|poderia|instala|baixa)|pode (instalar|baixar|colocar|botar|por)|consegue (instalar|baixar|buscar)|tem como (voce|vc)|quero que (voce|vc)|preguica|can you|could you|please|por favor|pfv|pfvr|to com preguica|faz isso)\\b")
    /** "instala pra mim aí, tô com preguiça", sem dizer o quê: o que ela instala é o modpack */
    private val alone = Regex("\\b(instal[ae]|instalar|baix[ae]|baixar|busc[ae]|buscar|busque|traz|traga|install|download)\\b")
    private val wish = Regex("\\b(quero|queria|preciso|gostaria de) (de )?(instalar|baixar|colocar|botar|o zal|zal)|\\b(i want|i wanna|i need) ")
    private val want = Regex("\\b(quero|queria|prefiro|preciso|manda|vai|pode ser|bora|i want|i wanna|give me)\\b")
    private val no = Regex("\\b(nao|don t|dont|do not|never|nunca) (quero|precisa|preciso|instal|baix|want|install|download)")
    private val never = Regex("^(nao|nop|nope|no|nah|deixa|deixa pra la|esquece|cancela|cancel|forget it|never ?mind)\\b")
    private val yes = Regex("^(sim|s|ss|isso|isso mesmo|pode|pode ser|pode sim|quero|quero sim|claro|bora|ok|okay|beleza|blz|manda|manda ver|aham|uhum|vai|fechou|com certeza|por favor|yes|yep|yeah|sure|please|do it|go ahead)\\b")
    private val newest = Regex("\\b(mais nova|mais novo|mais recente|ultim[ao]|mais atual|qualquer|tanto faz|latest|newest|any|whatever)\\b")
    /** 1.21.11, 26.4, 26.4.1... */
    private val mc = Regex("(?<![\\d.])(1\\.\\d{1,2}(?:\\.\\d{1,2})?|[2-9]\\d\\.\\d{1,2}(?:\\.\\d{1,2})?)(?![\\d.]*\\d)")
    /** Pedido de outra coisa: mods soltos, texturas, o próprio Minecraft... */
    private val other = Regex("\\b(texturas?|resource|mapas?|mundos?|skins?|capas?|sodium|iris|optifine|schematics?|java|driver|plugins?)\\b|\\bmods?\\b(?! ?pack)|\\b(instal|baix)[a-z]* (o |um )?(minecraft|jogo|forge|fabric|neo ?forge|launcher|shaders?)\\b")

    /** Palavras que não dizem nada de novo: se só sobrar isso, a mensagem é só a versão (ou o loader). */
    private val filler = ("a o e as os um uma na no nas nos da do de das dos em com pra para pro por mim eu min me voce vc ce tu ela ele esse essa este esta isso aquele aquela dessa desse agora entao ai la " +
        "aqui ja so logo sim nao ok pode ser quero queria prefiro preciso vai bora manda faz favor pfv pfvr plis please hyoka mano meu bem amor linda gata bb moca fofa cara vei veio ne hein tambem ta to tou tu seu teu sua tua " +
        "versao versoes edicao modpack mod pack modpacks minecraft mine java launcher jogo mais nova novo recente ultima ultimo atual qualquer tanto fabric forge neo neoforge shader shaders pvp dh distant horizons opti " +
        "instala instale instalar baixa baixe baixar bota bote botar coloca coloque colocar poe ponha pega pegue pegar preguica russo russoviller otimizacao otimizado optimized melhor mesmo mesma outra outro que tem se der " +
        //o cansaço, a educação e o "sou novo" de quem pede também não mudam o pedido
        "busca busque buscar traz traga trazer procura procure procurar procurando acha ache achar consegue consigo cansado cansada cansadao cansando cansei exausto exausta sono deitado deitada cama paciencia saco animo vontade sem muito muita morrendo quero " +
        "sou novato novata iniciante sei nunca instalei mexer mexo ajuda ajude ajudar facilitar facil primeira vez perdido perdida comecando comecei hoje porfavor obrigado obrigada valeu gentileza querida princesa anjo anjinho hihi estou gostaria favorzinho " +
        "tired lazy sleepy bed new here help first time know how don t thanks thank " +
        "the an of on in for with to it this that one version edition latest newest any now then also and i me my you can could want wanna need give install download get put just yes sure ok okay minha meu").split(' ').toSet()

    fun plain(text: String): String = LauncherGuide.plain(
        //"26,4" e "26 ponto 4" também são 26.4
        text.replace(Regex("(?<=\\d),(?=\\d)"), ".").replace(Regex("(?i)(?<=\\d) ?(ponto|point|dot) ?(?=\\d)"), ".")
    )

    fun version(text: String): String? = mc.find(plain(text))?.value

    fun wantsLatest(text: String): Boolean = newest.containsMatchIn(plain(text))

    fun loader(text: String): String? {
        val q = plain(text)
        return when {
            Regex("\\bneo ?for[gj][a-z]{0,2}\\b|\\bneo\\b").containsMatchIn(q) -> NEOFORGE
            Regex("\\b(for[gj][ei]|forg|fordge)\\b").containsMatchIn(q) -> FORGE
            Regex("\\bfabri[ck]\\b").containsMatchIn(q) -> FABRIC
            else -> null
        }
    }

    /** O que ela pediu além do modpack normal, com os nomes usados nas publicações do CurseForge. */
    fun extras(text: String): Set<String> {
        val q = plain(text); val out = LinkedHashSet<String>()
        if (Regex("\\bshaders?\\b").containsMatchIn(q)) out += "SHADER"
        if (Regex("\\bpvp\\b").containsMatchIn(q)) out += "PVP"
        if (Regex("\\b(dh|distant horizons?)\\b").containsMatchIn(q)) out += "DH"
        return out
    }

    private fun words(q: String) = q.split(' ').filter { it.length > 2 && it.any(Char::isLetter) }.toSet()
    /** O que sobra tirando a versão e as palavras de enchimento. */
    private fun rest(q: String) = q.replace(mc, " ").split(' ', '.').filter { it.isNotEmpty() && it !in filler && !pack.matches(it) }

    private fun request(text: String, topic: Topic?): InstallZalith {
        val q = plain(text); val v = version(text); val l = wantsLatest(text)
        return InstallZalith(v ?: if (l) null else topic?.version, l || (v == null && topic?.version == null && topic?.latest == true),
            extras(text) + topic?.extras.orEmpty(), loader(text) ?: topic?.loader, words(q) + topic?.words.orEmpty())
    }

    /** Pedido completo, sem depender da conversa: "instala o Zalith Optimized pra mim na 26.4". */
    fun installZalith(text: String): InstallZalith? = understand(text, null)

    /** Entende o pedido usando o que já estava em assunto ([topic]); null = não é um pedido de instalação. */
    fun understand(text: String, topic: Topic?): InstallZalith? {
        if (ZhIntent.isZh(text)) return ZhIntent.install(text, topic)
        val q = plain(text)
        if (q.isEmpty()) return null
        if (no.containsMatchIn(q)) return null
        val named = pack.containsMatchIn(q)
        val mine = forMe.containsMatchIn(q)
        val asksFor = (order.containsMatchIn(q) || wish.containsMatchIn(q) || (mine && verb.containsMatchIn(q)))
        //"como eu instalo?" é pergunta: ela explica; "instala pra mim?" é pedido: ela faz
        val question = howTo.containsMatchIn(q) && !mine
        val says = version(text) != null || wantsLatest(text) || loader(text) != null || extras(text).isNotEmpty()

        //ela perguntou alguma coisa e esta é a resposta
        if (topic?.asked == true && !question) {
            if (never.containsMatchIn(q) && !says) return null
            if (says && (asksFor || want.containsMatchIn(q) || yes.containsMatchIn(q) || rest(q).size <= 1)) {
                //"pode ser a Fabric mesmo" responde a pergunta com o outro loader: vale a versão que ela tinha pedido, não a sugerida
                val said = loader(text); val offered = topic.offer?.takeIf { said == null || said == it.loader }
                return request(text, topic.copy(version = offered?.version ?: topic.version))
            }
            if (yes.containsMatchIn(q) && rest(q).size <= 1) return topic.offer ?: InstallZalith(topic.version, topic.version == null, topic.extras, topic.loader, topic.words)
        }
        if (named) {
            if (question || !verb.containsMatchIn(q) || !asksFor) return null
            return request(text, topic?.takeIf { !it.installing })
        }
        if (other.containsMatchIn(q)) return null
        if (modpack.containsMatchIn(q) && asksFor && !question && rest(q).isEmpty()) return request(text, topic?.takeIf { !it.installing })
        //"busca pra mim aí, tô cansado": não disse o quê, mas é só o modpack que ela instala; falta perguntar a versão
        if (topic == null && mine && !question && !says && alone.containsMatchIn(q) && rest(q).isEmpty()) return request(text, null)
        if (topic == null || question) return null
        //"instala a 26.3 pra mim", "agora baixa a neoforge": o modpack já estava em assunto
        if (asksFor && rest(q).size <= 1) return request(text, topic.takeIf { !it.installing } ?: Topic())
        //só a versão: "26.3", "e a 26.4 então?", "quero a neoforge"
        if (says && rest(q).isEmpty() && ('?' !in text || topic.installing || want.containsMatchIn(q))) return request(text, topic.takeIf { !it.installing } ?: Topic())
        return null
    }

    /** O assunto depois desta mensagem da pessoa (null = não falou do modpack; o anterior continua valendo por um tempo). */
    fun topicOf(text: String, before: Topic?): Topic? {
        if (ZhIntent.isZh(text)) return ZhIntent.topicOf(text, before)
        val q = plain(text)
        if (!pack.containsMatchIn(q) && !(modpack.containsMatchIn(q) && Regex("\\b(otimiza|optimiz|russo|fps|desempenho)").containsMatchIn(q))) return null
        return Topic(version(text) ?: before?.version?.takeIf { !before.installing }, wantsLatest(text), extras(text), loader(text), words(q))
    }

    private val offering = Regex("\\b(quer|quiser|gostaria|posso|devo|bora|want|should|shall|can i|would you)\\b.*\\b(instal|baix|download|coloq|bot[ea])|\\b(qual|que|which|what) (a |e a |das |of the )?(version|versao|versoes|edicao)\\b")
    private val teaching = Regex("\\b(ensin|mostr|expli|passo|tutorial|teach|show|explain|step|how|como)[a-z]*\\b")

    /**
     * O assunto depois da resposta da IA: se ela falou do modpack e terminou perguntando "quer que eu instale?" ou "qual
     * versão?", a próxima mensagem ("sim", "26.4") já é a resposta. null = não muda nada.
     */
    fun topicOfReply(answer: String, before: Topic?): Topic? {
        if (ZhIntent.isZh(answer)) return ZhIntent.topicOfReply(answer, before)
        val about = pack.containsMatchIn(plain(answer))
        if (!about && before == null) return null
        val question = answer.split('\n', '!').flatMap { it.split(Regex("(?<=\\?)|(?<!\\d)\\.|\\.(?!\\d)")) }.lastOrNull { it.trim().endsWith('?') }?.let { plain(it) }
        if (question != null && offering.containsMatchIn(question) && !teaching.containsMatchIn(question) && !other.containsMatchIn(question)) {
            val t = before?.takeIf { !it.installing } ?: Topic()
            val v = mc.find(question)?.value ?: t.version; val l = loader(question) ?: t.loader
            return t.copy(version = v, loader = l, asked = true, offer = InstallZalith(v, v == null && (t.latest || newest.containsMatchIn(question)), t.extras + extras(question), l, t.words))
        }
        return if (about && before == null) Topic() else null
    }

}
