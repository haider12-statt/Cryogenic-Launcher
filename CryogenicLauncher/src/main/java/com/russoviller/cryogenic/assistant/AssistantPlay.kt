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

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** Uma versão instalada, só com o que interessa para achar qual abrir. [time] = quando foi instalada (ms). */
data class InstalledGame(val name: String, val minecraft: String?, val loader: String?, val time: Long = 0L)

/** Uma versão que a pessoa pediu para abrir nesta conversa; a lista fica na ordem dos pedidos. */
data class Asked(val name: String, val cancelled: Boolean = false)

/** "Aperta Jogar pra mim", "entra na versão que você acabou de instalar", "abre a 26.4": o pedido de abrir o jogo. */
object PlayIntent {
    /**
     * [version] = versão do Minecraft citada; [just] = a que ela acabou de instalar; [words] = as palavras do pedido, para achar
     * a versão pelo nome; [pick] = escolheu pela posição na lista que ela falou (-1 = a última); [again] = pediu para instalar de
     * novo o que ela acabou de instalar; [recall] = uma versão lembrada ("a primeira que eu pedi"); [tell] = só quer saber qual foi,
     * não é para abrir; [which] = quer abrir uma versão, mas não deu pra saber qual: ela pergunta; [among] = as versões que
     * combinam com o nome falado, quando quem procurou já achou (o chinês não tem palavras separadas para [words]).
     */
    data class Play(
        val version: String? = null, val loader: String? = null, val just: Boolean = false, val words: Set<String> = emptySet(),
        val pick: Int? = null, val name: String? = null, val again: Boolean = false,
        val recall: Recall? = null, val tell: Boolean = false, val which: Boolean = false, val among: List<String> = emptyList()
    )

    /**
     * Uma versão apontada pela memória: [pos] 0 = a primeira, 1 = a segunda..., [LAST] = a última, [BEFORE] = a de antes dela,
     * [OTHER] = "a outra". [said] = a pessoa falou do pedido ("que eu pedi", "que você abriu"), não só "a primeira".
     */
    data class Recall(val from: From, val pos: Int, val said: Boolean) { enum class From { ASKED, CANCELLED, INSTALLED } }
    const val LAST = -1
    const val BEFORE = -2
    const val OTHER = -3

    /**
     * Abrir o jogo está em assunto. [offered] = a versão que um "sim" (ou um "aperta também") abre; [asked] = ela fez mesmo a
     * pergunta, então um "sim" solto vale; [choices] = as versões que ela acabou de listar; [opening] = o assunto é qual versão
     * abrir, então só o nome ("a de Survival Técnico") já é o pedido; [quiet] = ninguém está falando disso agora, mas ela instalou
     * [offered] há pouco: é essa que um "abre pra mim" quer.
     */
    data class Topic(val offered: String? = null, val asked: Boolean = false, val choices: List<String> = emptyList(), val opening: Boolean = false, val quiet: Boolean = false)

    private val open = Regex("\\b(abr[aei]|abrir|abri|inici[ae]|iniciar|inicializ[ae]|comec[ae]|rod[ae]|rodar|entr[ae]|entrar|execut[ae]|executar|ligu?[ae]|ligar|open|launch|start|run|enter|boot)\\b")
    private val press = Regex("\\b(apert[ae]|apertar|clica|clique|clicar|toc[ao]|toque|tocar|da play|de play|dar play|press|tap|click|hit)\\b")
    private val gameplay = Regex("\\b(jog[aeo]|jogue|jogar|play)\\b")
    private val want = Regex("\\b(quero|queria|bora|vamos|vamo|vou|deixa eu|me deixa|partiu|simbora|i want|i wanna|let s|let me|lets)\\b")
    private val justNow = Regex("\\b(acab(ou|aste|o|amos) de (instalar|baixar|colocar|por|botar)|(que|q) (voce |vc |ce |tu |a gente |ela )?(ja |agora |me )?(instalou|baixou|instalaste|botou|colocou)|recem (instalad|baixad)[ao]|(just|you|have) (just |ve |have )?(installed|downloaded)|(ultima|ultimo|last)( versao| one| version)? (instalad[ao]|(que|q) (voce |vc |ce )?instalou|installed)|(foi|ta|esta) (recem )?instalad[ao] agora" +
        "|(que|q) (eu |a gente )?(ja |te |lhe |acabei de |tinha )*(pedi|pedir|mandei|mandar|falei|disse|pedido) ((pra|para|p|de|pro) )?((voce|vc|ce|tu|ela|te|ti) )?(instalar|baixar|colocar|botar|por)|(i|you) (just )?(asked|told) (you |me )?to (install|download))\\b")
    private val installing = Regex("\\b(instal[ae]|instalar|reinstal[ae]|baix[ae]|baixar|install|download)\\b")
    private val game = Regex("\\b(jogo|joguinho|game|minecraft|mine|minezinho)\\b")
    private val mine = Regex("\\b(minha|meu|my) (versao|version|jogo|game|modpack|mine)\\b|\\b(versao|version) (atual|selecionada|de sempre|current)\\b|\\b(essa|esta|dessa|nessa|that|this) (versao|version|one)\\b")
    private val howTo = Regex("\\b(como|onde|aonde|qual|quais|o que e|que e|por que|porque|quando|how|where|what|which|why|when)\\b")
    private val polite = Regex("\\b((pra|para|por|p) (mim|eu|min|nois|nos|gente)|for me|(voce|vc|ce) (pode|consegue|poderia)|pode (abrir|iniciar|entrar|apertar|clicar|rodar)|consegue (abrir|iniciar|entrar|apertar|clicar|rodar)|tem como (voce|vc)|quero que (voce|vc)|can you|could you)\\b")
    private val no = Regex("\\b(nao|don t|dont|do not|never|nunca) (quero|precisa|preciso|abr|inici|entr|apert|cliqu|clic|rod|jog|want|open|launch|start|play|press)")
    private val never = Regex("^(nao|nop|nope|no|nah|deixa|deixa pra la|esquece|cancela|cancel|forget it|never ?mind|agora nao|depois)\\b")
    private val yes = Regex("^(sim|s|ss|isso|isso mesmo|pode|pode ser|pode sim|quero|quero sim|claro|bora|ok|okay|beleza|blz|manda|manda ver|aham|uhum|vai|fechou|com certeza|por favor|yes|yep|yeah|sure|please|do it|go ahead|let s go|lets go)\\b")
    /** Outras coisas que também se abrem: não é o jogo. */
    private val other = Regex("\\b(config[a-z]*|ajustes?|settings?|aba|abas|menu|tela|site|link|pagina|page|mapas?|mundos?|worlds?|servidor|servidores|server|servers|live|lives|discord|youtube|tiktok|chat|pastas?|folder|arquivos?|files?|musica|music|mods?|texturas?|shaders?|skins?|contas?|account|loja|portal|bau|porta|chest|door|amig[a-z]*|friends?|online|multiplayer|call|gravacao|video|navegador|browser|instagram|curseforge|modrinth|comigo|with me)\\b")
    private val filler = ("a o e as os um uma na no nas nos da do de das dos em com pra para pro por mim eu min me nos nois gente voce vc ce tu ela ele esse essa este esta isso aquele aquela dessa desse nessa nesse agora entao ai la aqui ja so logo sim " +
        "tambem tb tbm ta to tou te lhe ok pode ser consegue poderia quero queria que vai vou bora vamos vamo manda faz favor pfv pfvr plis please hyoka mano meu minha bem amor linda gata bb fofa cara vei veio ne hein botao tecla opcao " +
        "versao versoes edicao modpack mod pack minecraft mine java launcher jogo joguinho game cryogenic nela nele dela dele nova novo mais recente agr aq aki la mn mno man oh oi ei pf pfr porfavor obg obrigado obrigada valeu vlw princesa gatinha fofinha lindona amore vida bota bote botar poe ponha coloca coloque consegues dai newest latest new right fabric forge neo neoforge quilt acabou acabaste de instalar instalou instalada baixar baixou recem ultima ultimo mesma mesmo atual selecionada " +
        "partiu simbora deixa favorzinho rapidinho direto logo novo novamente outra vez again play the an of on in for with to it this that one version just installed downloaded you your can could want wanna need i my now then also and let s lets last button current pls").split(' ').toSet()

    // ---------------- "a primeira que eu pedi" ----------------
    private const val WHO = "(eu |a gente |nos |voce |vc |ce |tu |ela |i |you |we )?"
    private const val WHICH = "(qual|which|what) (versao|version|delas|one|modpack|jogo|game)? ?(did )?"
    private const val JUST = "(ja |te |lhe |tinha |havia |acabei de |acabou de |acabo de |had |just |first |last |already )*"
    private const val DID = "(pedi|pedir|pediu|pedido|falei|mandei|disse|citei|escolhi|mencionei|comentei|queria|abri|abrir|abriu|abrimos|iniciei|iniciar|iniciou|entrei|entrar|entrou|joguei|jogar|jogamos|rodei|rodou|asked|requested|said|mentioned|wanted|opened|launched|started|played)"
    private const val GAVE_UP = "(cancelei|cancelar|cancelou|desisti|desistir|fechei|fechar|cancelled|canceled|closed)"
    private const val PUT = "(instalei|instalou|baixou|baixei|installed|downloaded)"
    private const val TAIL = "( (pra|para|de|to|for)( (voce|vc|ce|tu|mim|eu|you|me))?( (abrir|iniciar|entrar|rodar|jogar|open|launch|start|play))?)?( (la )?(no|at the|in the) (comeco|inicio|start|beginning))?( (primeiro|antes|first|before))?"
    private val iAsked = Regex("\\b(que|q|that|which) $WHO$JUST$DID$TAIL\\b|\\b(i|you|we) $JUST(asked|requested|said|mentioned|opened|launched|started|played)$TAIL\\b|\\b(pedida|pedido|aberta|citada|requested|opened) (primeiro|antes|por mim|first|before)\\b|\\b$WHICH$WHO$JUST$DID$TAIL\\b")
    private val iGaveUp = Regex("\\b(que|q|that|which) $WHO$JUST$GAVE_UP\\b|\\b(i|you) $JUST(cancelled|canceled|closed)\\b|\\b(cancelada|cancelled) ?(antes|before)?\\b|\\b$WHICH$WHO$JUST$GAVE_UP\\b")
    private val iPut = Regex("\\b(que|q|that|which) $WHO$JUST$PUT\\b|\\b(i|you) $JUST(installed|downloaded)\\b")
    private val again = Regex("\\b(de novo|denovo|dnv|novamente|outra vez|mais uma vez|again|once more)\\b")
    private val places = listOf(
        LAST to Regex("\\b(a|o|essa|esse|na|no|da|nessa|nesse|the) (mesm[ao]|same)( one)?( de antes| as before)?\\b"),
        BEFORE to Regex("\\b(penultim[ao]|anterior|de antes|antes d[aeo]ss?[ae]?|antes|previous|before)\\b"),
        0 to Regex("\\b(primeir[ao]|1a|1o|1|first|(do|no|la do|la no) (comeco|inicio)|(the )?(start|beginning))\\b"),
        1 to Regex("\\b(segund[ao]|2a|2o|second)\\b"), 2 to Regex("\\b(terceir[ao]|3a|3o|third)\\b"),
        3 to Regex("\\b(quart[ao]|4a|4o|fourth)\\b"), 4 to Regex("\\b(quint[ao]|5a|5o|fifth)\\b"),
        LAST to Regex("\\b(ultim[ao]|last)\\b"),
        OTHER to Regex("\\b(outr[ao]|other( one)?)\\b(?! coisa| vez)")
    )

    /** Para qual versão da memória a frase aponta (null = nenhuma). */
    private fun recallOf(q: String): Recall? {
        //"a primeira vez que joguei" não é uma versão
        if (Regex("\\bvez(es)?\\b|\\btimes?\\b").containsMatchIn(q.replace(again, " "))) return null
        val c = iGaveUp.containsMatchIn(q); val i = !c && iPut.containsMatchIn(q); val a = !c && !i && iAsked.containsMatchIn(q)
        val said = a || c || i
        //a ordem ("primeira") pode estar dentro da própria frase do pedido: "a que eu pedi primeiro"
        val pos = places.firstOrNull { (_, r) -> r.containsMatchIn(q.replace(again, " ")) }?.first
        if (!said && pos == null) return null
        return Recall(if (c) Recall.From.CANCELLED else if (i) Recall.From.INSTALLED else Recall.From.ASKED, pos ?: LAST, said)
    }
    /** A frase sem a parte que aponta para a memória. */
    private fun bare(q: String): String = places.fold(q.replace(iGaveUp, " ").replace(iAsked, " ").replace(iPut, " ").replace(again, " ")) { s, (_, r) -> s.replace(r, " ") }.replace(Regex("\\s+"), " ").trim()

    /** "você não abriu", "não aconteceu nada": o pedido de antes não saiu. */
    private val failed = Regex("\\b(nao|n) (abriu|iniciou|entrou|apertou|clicou|rodou|foi|aconteceu( nada)?|fez nada)\\b|\\b(didn t|did not) (open|launch|start|press|work)\\b|\\bnothing happened\\b")
    private val fix = Regex("(?i)^\\s*(n[aã]o|nn?|nop|nope|no|nah|errou|errado|wrong)\\b\\s*(?:(?:[eéÉ]|era|foi|quero|that s|it s|not)\\s+(?:n[aã]o\\s+)?(?:ess[ae]|est[ae]|iss?o|a[ií]|that|this)(?:\\s+(?:a[ií]|n[aã]o|one|vers[aã]o))*)?\\s*[,.;:!…-]*\\s*(?:(?:[eéÉ]|era|eu quero|quero|eu falei|falei|i want|i meant)\\s+)?")

    private fun words(q: String) = q.split(' ').filter { it.length > 1 }.toSet()
    private fun rest(q: String): List<String> = q.split(' ').filter { w ->
        w.isNotEmpty() && w !in filler && !open.matches(w) && !press.matches(w) && !gameplay.matches(w) && w.none(Char::isDigit) }

    /** "...e abre pra mim": o pedido de instalar também quer que o jogo abra depois. */
    fun wantsOpenAfter(text: String): Boolean {
        if (ZhIntent.isZh(text)) return ZhIntent.wantsOpenAfter(text)
        val q = AssistantIntent.plain(text)
        return installing.containsMatchIn(q) && !no.containsMatchIn(q) &&
            Regex("\\b(e|depois|entao|and|then) (ja |tambem |depois |me |then )?(abr[ae]|abrir|inici[ae]|iniciar|entr[ae]|entrar|rod[ae]|apert[ae]|clica|clique|jog[ae]|open|launch|start|run|play|press)\\b").containsMatchIn(q)
    }

    /**
     * null = não é um pedido para abrir o jogo. [names] = os nomes das versões instaladas; [asked] = o que já foi pedido para abrir
     * nesta conversa, em ordem ("a primeira que eu pedi", "a outra", "a que eu cancelei").
     */
    fun understand(text: String, topic: Topic?, names: List<String>, asked: List<Asked> = emptyList()): Play? {
        if (ZhIntent.isZh(text)) return ZhIntent.play(text, topic, names, asked)
        val q = AssistantIntent.plain(text.replace('ª', 'a').replace('º', 'o'))
        if (q.isEmpty()) return null
        val near = (topic != null && !topic.quiet) || asked.isNotEmpty()
        //"você não abriu!": tenta de novo a que estava em assunto
        if (near && failed.containsMatchIn(q) && !howTo.containsMatchIn(q) && !other.containsMatchIn(q)) {
            val hit = match(names, words(q))
            if (hit.size == 1) return Play(words = words(q), name = hit[0])
            if (topic?.offered != null || asked.isNotEmpty()) return Play(name = topic?.offered, recall = Recall(Recall.From.ASKED, LAST, true))
        }
        //"não, a de Survival Técnico": corrige qual é
        if (near) fix.find(text)?.takeIf { it.value.isNotBlank() && it.range.last + 1 < text.length }?.let { f ->
            pointer(AssistantIntent.plain(text.substring(f.range.last + 1)), topic, names, asked)?.let { return it }
        }
        if (no.containsMatchIn(q)) return null
        val just = justNow.containsMatchIn(q)
        val body = if (just) q.replace(justNow, " ") else q
        val version = AssistantIntent.version(text); val loader = AssistantIntent.loader(text)
        val all = words(q)
        fun play(pick: Int? = null, name: String? = null) = Play(version, loader, just, all, pick, name)

        //"instale a versão que você acabou de instalar": já está instalada, então ela avisa e oferece abrir
        if (installing.containsMatchIn(body)) return if (just && !howTo.containsMatchIn(q)) play().copy(again = true) else null

        //o nome inteiro (ou quase) vale sozinho; uma palavra só do nome vale se não for outra coisa ("abre o site do russo")
        val hits = match(names, all); val strong = names.any { score(it, all) >= 0.5f }
        val named = strong || (hits.isNotEmpty() && !other.containsMatchIn(body))
        //"a primeira que você instalou" não é a que ela acabou de instalar
        val recall = (if (named || version != null) null else recallOf(q))?.takeIf { !just || (it.pos != LAST && it.from == Recall.From.INSTALLED) }
        //os verbos da lembrança ("que eu pedi pra abrir") não são o pedido
        val told = if (recall?.said == true) bare(body) else body
        val opens = open.containsMatchIn(told) || (recall?.said == true && open.containsMatchIn(body) && !howTo.containsMatchIn(q)); val presses = press.containsMatchIn(told); val plays = gameplay.containsMatchIn(told)
        val asking = howTo.containsMatchIn(body) && !polite.containsMatchIn(q)
        if (asking) {
            //"qual foi a primeira versão que eu pedi?": ela lembra
            val versions = Regex("\\b(versao|version|jogo|game|modpack|abr[a-z]+|open[a-z]*)\\b").containsMatchIn(q)
            return if (recall?.said == true && recall.from != Recall.From.INSTALLED && versions && asked.isNotEmpty() && Regex("\\b(qual|which|what)\\b").containsMatchIn(q) && !Regex("\\bpor ?que|\\bwhy").containsMatchIn(q)) Play(recall = recall, tell = true) else null
        }
        //"você joga Minecraft?" é conversa, não pedido
        if (Regex("\\b(voce|vc|ce|tu|you) (ja |tambem |ever )?(jog[a-z]*|gosta|play|like)\\b").containsMatchIn(q)) return null

        //"a primeira versão que eu pedi", "abre a que eu cancelei"
        if (recall?.said == true && (opens || presses || plays || near) && rest(bare(q)).none { it !in vague }) return Play(loader = loader, words = all, recall = recall)

        //ela listou versões ou perguntou se pode abrir: a resposta pode ser curta
        if (topic != null) {
            if (never.containsMatchIn(q) && version == null && !named) return null
            val extra = rest(q).size
            if (topic.choices.isNotEmpty()) {
                position(q)?.let { return play(pick = it) }
                if (version != null || loader != null || named) return play()
            }
            if (topic.offered != null && extra == 0 && version == null && recall == null && !just) {
                if (presses || opens || (plays && !named)) return play(name = topic.offered)
                if (topic.asked && yes.containsMatchIn(q)) return play(name = topic.offered)
            }
            if (topic.asked && yes.containsMatchIn(q) && topic.choices.isEmpty() && topic.offered != null && extra <= 1 && !named) return play(name = topic.offered)
            //"abre logo pra mim jogar um pouquinho": sobrou uma palavra qualquer, mas ela não é o nome de outra coisa ("abre a porta")
            if (topic.offered != null && opens && !named && version == null && recall == null && !just && extra == 1 && !other.containsMatchIn(body) &&
                !Regex("\\b(o|a|os|as|um|uma|meu|minha|meus|minhas|seu|sua|teu|tua|esse|essa|the|an|my|your) ${Regex.escape(rest(q)[0])}\\b").containsMatchIn(q)) return play(name = topic.offered)
            //"a de Survival Técnico", "agora a outra": só apontou qual
            if (topic.opening) pointer(q, topic, names, asked)?.let { return it }
        }
        //"abre a outra", "abre a mesma de antes", "abre de novo"
        if (near && opens && !named && version == null && !other.containsMatchIn(body)) {
            if (recall != null && rest(bare(q)).none { it !in vague }) return Play(loader = loader, words = all, recall = recall)
            if (again.containsMatchIn(q) && rest(bare(q)).none { it !in vague }) return Play(loader = loader, words = all, name = topic?.offered, recall = Recall(Recall.From.ASKED, LAST, false))
        }
        //"aperta em Jogar", "clica no botão de jogar"
        if (presses && plays) return play()
        val precise = just || version != null || named
        if (opens && precise && !(other.containsMatchIn(body) && !just && !strong)) return play()
        if (opens && !other.containsMatchIn(body) && recall == null && (game.containsMatchIn(body) || mine.containsMatchIn(body)) && rest(q).isEmpty()) return play()
        //"quero jogar a 26.3", "bora jogar na que você instalou", "joga na 26.4 pra mim"
        if (plays && precise && !other.containsMatchIn(body) && (want.containsMatchIn(q) || polite.containsMatchIn(q) || rest(q).size <= 1)) return play()
        if (plays && want.containsMatchIn(q) && !other.containsMatchIn(body) && rest(q).isEmpty()) return play()
        //quer abrir uma versão, mas não deu pra saber qual: ela pergunta, em vez de deixar a IA prometer
        if (opens && !other.containsMatchIn(body) && Regex("\\b(versao|version|modpack|instancia|instance)\\b").containsMatchIn(body)) return play().copy(which = true)
        return null
    }

    /** Palavras que cercam o pedido sem dizer nada: "é a primeira versão, tá?" */
    private val vague = setOf("nao", "eh", "era", "foi", "sim", "mas", "mano", "moca", "aquela", "aquele", "coisa", "is", "was", "oxe", "ue", "po", "to", "com", "preguica", "essas", "dessas", "todas", "lista", "volta", "volte", "voltar", "pedi", "falei", "disse", "queria", "back", "go", "asked", "meant", "said")

    /** Só apontou uma versão, sem verbo: pelo nome, pelo número ou pela memória. Qualquer palavra a mais e já é outra conversa. */
    private fun pointer(q: String, topic: Topic?, names: List<String>, asked: List<Asked>): Play? {
        if (q.isEmpty() || (howTo.containsMatchIn(q) && !polite.containsMatchIn(q)) || no.containsMatchIn(q)) return null
        val all = words(q); val hits = match(names, all); val v = AssistantIntent.version(q); val l = AssistantIntent.loader(q)
        val left = rest(bare(q)).filter { it !in vague }
        if (hits.isNotEmpty() && left.all { w -> hits.any { h -> own(h).any { alike(it, w) } } }) return Play(v, l, words = all)
        if (left.isNotEmpty()) return null
        if (v != null || l != null) return if (topic?.opening == true) Play(v, l, words = all) else null
        if (topic?.choices?.isNotEmpty() == true) position(q)?.takeIf { recallOf(q)?.said != true }?.let { return Play(words = all, pick = it) }
        if (topic?.opening == true && again.containsMatchIn(q) && recallOf(q) == null) return Play(words = all, name = topic.offered, recall = Recall(Recall.From.ASKED, LAST, false))
        return recallOf(q)?.takeIf { it.said || asked.isNotEmpty() }?.let { Play(words = all, recall = it) }
    }

    /** A conversa é sobre as versões instaladas? */
    fun aboutVersions(text: String, topic: Topic?): Boolean = topic?.opening == true || (ZhIntent.isZh(text) && ZhIntent.aboutVersions(text)) ||
        Regex("\\b(vers(ao|oes)|versions?|modpacks?|instanc(e|es|ia|ias)|abr[a-z]+|open[a-z]*|launch|jogar|play)\\b").containsMatchIn(AssistantIntent.plain(text))

    // ---------------- o que a IA falou ----------------
    private val promise = Regex(
        "(?<!nao )\\b(vou|irei|to|tou|estou|deixa (que )?eu|pode deixar que eu)\\b[^.?!]{0,28}\\b(abr(ir|indo|o)|inici(ar|ando|o)|apert(ar|ando|o)|clic(ar|ando|o)|rod(ar|ando|o)|coloc(ar|ando))\\b" +
        "|\\b(abrindo|iniciando) (a|o|ela|ele|aqui|agora|sua|seu|pra|para)\\b|\\bta pronto\\b|\\bta na mao\\b|(?<!nao )\\b(abri|apertei|iniciei) (a|o|ela|ele|jogar|aqui|pra|para)\\b|\\bseparei (a|o)\\b" +
        "|\\b(i ll|i will|i m going to|i am going to|let me|i m)\\b[^.?!]{0,24}\\b(open(ing)?|launch(ing)?|start(ing)?|press(ing)?)\\b|\\b(opening|launching) (it|the|your)\\b|\\bare you ready\\b")

    /**
     * A IA disse que está abrindo o jogo, mas falar não abre nada. Se a pessoa queria mesmo abrir uma versão, devolve o pedido de
     * verdade, para ela cumprir o que disse (ou perguntar qual); null = não prometeu nada.
     */
    fun promised(answer: String, text: String, topic: Topic?, names: List<String>, asked: List<Asked>): Play? {
        if (ZhIntent.isZh(answer)) return ZhIntent.promised(answer, text, topic, names, asked)
        if (!promise.containsMatchIn(AssistantIntent.plain(answer))) return null
        val q = AssistantIntent.plain(text)
        if (howTo.containsMatchIn(q) && !polite.containsMatchIn(q)) return null
        val hits = match(names, words(q)); val recall = if (asked.isEmpty()) null else recallOf(q)
        val a = words(AssistantIntent.plain(answer)); val told = match(names, a)
        //disse o nome da versão que ia abrir e a pessoa falou em jogar: também cumpre
        val byName = told.size == 1 && score(told[0], a) >= 0.5f && (open.containsMatchIn(q) || gameplay.containsMatchIn(q))
        val clear = rest(bare(q)).none { it !in vague } || Regex("\\b(versao|version|modpack|vontade|quero|queria|bora|want|wanna)\\b").containsMatchIn(q)
        val wanted = byName || ((open.containsMatchIn(q) || press.containsMatchIn(q) || gameplay.containsMatchIn(q)) && !other.containsMatchIn(q) && clear)
        if (!wanted && !(topic?.opening == true && (hits.isNotEmpty() || recall != null || AssistantIntent.version(text) != null)) && recall?.said != true) return null
        val v = AssistantIntent.version(text)
        if (hits.isNotEmpty() || v != null) return Play(v, AssistantIntent.loader(text), words = words(q))
        if (recall != null) return Play(words = words(q), recall = recall)
        return if (told.size == 1) Play(name = told[0]) else Play(which = true)
    }

    /** "a primeira", "a segunda", "a última": a posição na lista que ela falou. */
    private fun position(q: String): Int? = when {
        Regex("\\b(primeir[ao]|first)\\b").containsMatchIn(q) -> 0
        Regex("\\b(segund[ao]|second)\\b").containsMatchIn(q) -> 1
        Regex("\\b(terceir[ao]|third)\\b").containsMatchIn(q) -> 2
        Regex("\\b(quart[ao]|fourth)\\b").containsMatchIn(q) -> 3
        Regex("\\b(ultim[ao]|last)\\b").containsMatchIn(q) -> -1
        else -> null
    }

    /** Palavras que quase toda versão tem no nome: não servem para reconhecer uma. */
    private val common = setOf("fabric", "forge", "neoforge", "quilt", "optifine", "versao", "version", "minecraft", "java", "mod", "mods", "modpack", "pack", "com", "de", "do", "da", "para", "pra", "the", "and", "jogo", "game", "loader", "release", "client")
    private fun own(name: String): List<String> = AssistantIntent.plain(name).split(' ').filter { it.length > 2 && it.any(Char::isLetter) && it !in common && !Regex("v[\\d.]+").matches(it) }.distinct()

    /** O mesmo nome dito de outro jeito: "sobrevivência" é o Survival. */
    private val synonyms = mapOf("sobrevivencia" to "survival", "criativo" to "creative", "criativa" to "creative", "aventura" to "adventure", "otimizado" to "optimized", "otimizada" to "optimized", "magia" to "magic", "tecnica" to "tecnico", "technical" to "tecnico")
    /** A mesma palavra, com um errinho de digitação ou outra terminação ("survivel", "técnica"). */
    private fun alike(a: String, b: String): Boolean {
        val x = synonyms[a] ?: a; val y = synonyms[b] ?: b
        if (x == y) return true
        if (x.length < 5 || y.length < 5 || kotlin.math.abs(x.length - y.length) > 1) return false
        var i = 0; while (i < x.length && i < y.length && x[i] == y[i]) i++
        var j = 0; while (j < x.length - i && j < y.length - i && x[x.length - 1 - j] == y[y.length - 1 - j]) j++
        if (maxOf(x.length, y.length) - i - j <= 1) return true
        //duas letras trocadas de lugar
        return x.length == y.length && x.length - i - j == 2 && x[i] == y[i + 1] && x[i + 1] == y[i]
    }
    /** Quanto do nome da versão apareceu no pedido (0 a 1). */
    internal fun score(name: String, words: Set<String>): Float {
        val own = own(name); if (own.isEmpty()) return 0f
        return own.count { o -> words.any { alike(o, it) } } / own.size.toFloat()
    }
    /** As versões que combinam com o que foi dito; uma palavra só basta quando ela existe no nome de uma única versão ("a do técnico"). */
    internal fun match(names: List<String>, words: Set<String>): List<String> {
        val scores = names.associateWith { score(it, words) }; val best = scores.values.maxOrNull() ?: 0f
        if (best <= 0f) return emptyList()
        val top = scores.filterValues { it >= best - 0.001f }.keys.toList()
        return if (best >= 0.34f || top.size == 1) top else emptyList()
    }

    /** O assunto depois de uma resposta da IA: se ela perguntou "quer que eu abra o jogo?", um "sim" abre [current]. */
    fun topicOfReply(answer: String, current: String?): Topic? {
        if (ZhIntent.isZh(answer)) return ZhIntent.playTopicOfReply(answer, current)
        val question = answer.split('\n', '!').flatMap { it.split(Regex("(?<=\\?)|(?<!\\d)\\.|\\.(?!\\d)")) }.lastOrNull { it.trim().endsWith('?') }?.let { AssistantIntent.plain(it) } ?: return null
        //"qual versão você quer que eu abra?": o nome dela é a resposta; um "sim" não diz qual
        if (Regex("\\b(qual|which|what)\\b.*\\b(abr[a-z]*|inici[a-z]*|jog[a-z]*|open|launch|start|play)\\b").containsMatchIn(AssistantIntent.plain(answer)) && !other.containsMatchIn(question) && Regex("\\b(versao|version|delas|which one|modpack)\\b").containsMatchIn(AssistantIntent.plain(answer))) return Topic(opening = true)
        val offers = Regex("\\b(quer|quiser|posso|devo|bora|want|should|shall|can i)\\b.*\\b(abr[aei]|abrir|inici[ae]|iniciar|apert[ae]|apertar|entr[ae]|open|launch|start|press)\\b").containsMatchIn(question)
        if (!offers || other.containsMatchIn(question) || !(game.containsMatchIn(question) || gameplay.containsMatchIn(question) || mine.containsMatchIn(question) || "versao" in question)) return null
        return current?.let { Topic(offered = it, asked = true, opening = true) }
    }
}

/** Acha qual versão instalada a pessoa quer abrir. */
object PlayFinder {
    sealed interface Pick {
        data class One(val game: InstalledGame) : Pick
        /** Mais de uma serve: ela pergunta qual. */
        data class Many(val games: List<InstalledGame>) : Pick
        /** Nenhuma serve ([asked] = o que foi pedido); [games] = as que existem. */
        data class None(val asked: String?, val games: List<InstalledGame>) : Pick
        /** Não deu pra saber qual: ela pergunta. [recall] = a lembrança que não existe; [games] = as que ela oferece. */
        data class Ask(val recall: PlayIntent.Recall?, val games: List<InstalledGame>, val known: Boolean = false) : Pick
    }

    /** Não deu pra saber qual: o que ela pergunta. [names] = as versões, já por extenso. */
    fun askLine(ask: Pick.Ask, names: String, lang: Lang): String {
        val r = ask.recall ?: return lang.of("Claro! Mas qual delas eu abro? Você tem $names.", "Sure! But which one should I open? You have $names.", "好呀！不过要打开哪一个呢？你有$names。")
        val one = ask.games.size == 1
        return when (r.from) {
            PlayIntent.Recall.From.INSTALLED -> lang.of("Hum, eu ainda não instalei nenhuma nesta conversa. Você tem $names. Qual eu abro?", "Hmm, I haven't installed any in this chat yet. You have $names. Which one should I open?", "唔，这次聊天里我还没有装过版本呢。你有$names，要打开哪一个？")
            PlayIntent.Recall.From.CANCELLED -> lang.of("Hum, você não cancelou nenhuma ainda. Você tem $names. Qual eu abro?", "Hmm, you haven't cancelled any yet. You have $names. Which one should I open?", "唔，你还没有取消过哪个版本呢。你有$names，要打开哪一个？")
            PlayIntent.Recall.From.ASKED -> when {
                !ask.known -> lang.of("Hum, você ainda não me pediu pra abrir nenhuma nesta conversa. Você tem $names. Qual eu abro?", "Hmm, you haven't asked me to open any in this chat yet. You have $names. Which one should I open?", "唔，这次聊天里你还没让我打开过版本呢。你有$names，要打开哪一个？")
                one -> lang.of("Até agora você só me pediu a $names. Quer que eu abra ela?", "So far you only asked me for $names. Want me to open it?", "到现在为止你只让我打开过$names。要我打开它吗？")
                else -> lang.of("Até agora você me pediu $names. Qual delas eu abro?", "So far you asked me for $names. Which one should I open?", "到现在为止你让我打开过$names。要打开哪一个？")
            }
        }
    }

    /** "Qual foi a primeira que eu pedi?": a resposta dela. */
    fun tellLine(r: PlayIntent.Recall?, name: String, lang: Lang): String {
        val n = r?.pos ?: PlayIntent.LAST; val gone = r?.from == PlayIntent.Recall.From.CANCELLED
        val which = when (n) {
            0 -> lang.of("A primeira", "The first one", "第一个"); 1 -> lang.of("A segunda", "The second one", "第二个"); 2 -> lang.of("A terceira", "The third one", "第三个")
            3 -> lang.of("A quarta", "The fourth one", "第四个"); 4 -> lang.of("A quinta", "The fifth one", "第五个")
            PlayIntent.BEFORE -> lang.of("A de antes", "The one before", "再之前那个"); PlayIntent.OTHER -> lang.of("A outra", "The other one", "另一个")
            else -> lang.of("A última", "The last one", "最后一个")
        }
        return lang.of("$which que você ${if (gone) "cancelou" else "me pediu"} foi a $name. Quer que eu abra ela?", "$which you ${if (gone) "cancelled" else "asked me for"} was $name. Want me to open it?",
            "你${if (gone) "取消" else "让我打开"}的${which}是$name。要我打开它吗？")
    }

    /** A versão lembrada: [asked] e [installs] na ordem em que aconteceram. */
    private fun recall(list: List<InstalledGame>, r: PlayIntent.Recall, asked: List<Asked>, installs: List<String>, fresh: InstalledGame?): Pick {
        //"a última", "a que eu pedi": se depois disso ela só instalou uma, é essa (o pedido foi o de instalar)
        if (fresh != null && r.from == PlayIntent.Recall.From.ASKED && r.pos == PlayIntent.LAST) return Pick.One(fresh)
        val pool = when (r.from) {
            //ainda não pediu para abrir nenhuma: "a primeira que eu pedi" é a primeira que pediu para instalar
            PlayIntent.Recall.From.ASKED -> asked.map { it.name }.ifEmpty { installs }
            PlayIntent.Recall.From.CANCELLED -> asked.filter { it.cancelled }.map { it.name }
            PlayIntent.Recall.From.INSTALLED -> installs
        }.filter { n -> list.any { it.name == n } }
        //"a primeira" conta cada versão uma vez, na ordem em que apareceu; "a última" é o pedido mais recente
        val order = pool.distinct(); val recent = pool.asReversed().distinct()
        val name = when (r.pos) {
            PlayIntent.LAST -> recent.firstOrNull()
            PlayIntent.BEFORE -> recent.getOrNull(1) ?: recent.firstOrNull()
            PlayIntent.OTHER -> recent.getOrNull(1) ?: list.filter { it.name != recent.firstOrNull() }.singleOrNull()?.name
            else -> order.getOrNull(r.pos)
        }
        list.firstOrNull { it.name == name }?.let { return Pick.One(it) }
        val known = order.mapNotNull { n -> list.firstOrNull { it.name == n } }
        return Pick.Ask(r, known.ifEmpty { list }, known.isNotEmpty())
    }

    /**
     * [last] = a que ela instalou nesta conversa; [current] = a selecionada na tela inicial; [choices] = as que ela acabou de listar;
     * [asked] = os pedidos de abrir desta conversa; [installs] = o que ela instalou nesta conversa, em ordem; [fresh] = a que ela
     * instalou há pouco, se a pessoa ainda não partiu para outra: quando o pedido não diz qual, é essa, sem perguntar.
     */
    fun choose(list: List<InstalledGame>, play: PlayIntent.Play, last: String?, current: String?, choices: List<String> = emptyList(),
               asked: List<Asked> = emptyList(), installs: List<String> = emptyList(), fresh: String? = null): Pick {
        if (list.isEmpty()) return Pick.None(play.version, list)
        fun named(n: String?) = n?.let { x -> list.firstOrNull { it.name == x } }
        play.pick?.let { p -> named(choices.getOrNull(if (p < 0) choices.size - 1 else p))?.let { return Pick.One(it) } }
        named(play.name)?.let { return Pick.One(it) }
        val new = named(fresh)
        play.recall?.let { return recall(list, it, asked, installs, new) }
        if (play.which) return new?.let { Pick.One(it) } ?: Pick.Ask(null, list)
        val just = if (play.just) named(last) ?: list.maxByOrNull { it.time }?.takeIf { it.time > 0L } else null
        if (just != null && play.version == null && play.loader == null) return Pick.One(just)

        var left = list.filter { it.name in choices }.ifEmpty { list }
        var filtered = false
        //pelo nome
        val hits = play.among.ifEmpty { PlayIntent.match(left.map { it.name }, play.words) }.filter { n -> left.any { it.name == n } }; val best = left.maxOf { PlayIntent.score(it.name, play.words) }
        if (hits.isNotEmpty()) { left = left.filter { it.name in hits }; filtered = true }
        //pela versão do Minecraft: "26.1" também acha a 26.1.2 se não houver a 26.1 pura
        play.version?.let { v ->
            val exact = left.filter { it.minecraft == v }
            left = exact.ifEmpty { left.filter { it.minecraft?.startsWith("$v.") == true } }.ifEmpty { left.filter { Regex("(?<![\\d.])${Regex.escape(v)}(?![\\d])").containsMatchIn(it.name) } }
            if (left.isEmpty()) return Pick.None(v, list)
            filtered = true
        }
        play.loader?.let { l ->
            val same = left.filter { it.loader.equals(l, true) }
            if (same.isEmpty()) return Pick.None(listOfNotNull(play.version, l).joinToString(" "), list)
            left = same; filtered = true
        }
        if (just != null) left.firstOrNull { it.name == just.name }?.let { return Pick.One(it) }
        if (!filtered) return Pick.One(new ?: named(current) ?: named(last) ?: list.first())
        if (left.size == 1) return Pick.One(left[0])
        //"abre a 1.21.1" e existe uma que se chama exatamente assim
        if (play.loader == null && best < 0.34f) left.firstOrNull { it.name == play.version }?.let { return Pick.One(it) }
        //empate: a que ela acabou de instalar, a última que a pessoa abriu, a que ela instalou antes, depois a selecionada
        left.firstOrNull { it.name == fresh }?.let { return Pick.One(it) }
        asked.lastOrNull { a -> left.any { it.name == a.name } }?.let { a -> return Pick.One(left.first { it.name == a.name }) }
        left.firstOrNull { it.name == last }?.let { return Pick.One(it) }
        left.firstOrNull { it.name == current }?.let { return Pick.One(it) }
        return Pick.Many(left)
    }
}

/**
 * A cena de abrir o jogo: ela puxa do ar um menu com as versões da pessoa, passa a lista até achar a pedida, toca nela e já se despede;
 * poucos segundos depois o jogo começa a abrir. Se a pessoa tinha desistido e pediu de novo ([mood]), a primeira fala brinca com isso.
 */
internal class PlayErrand(
    private val lang: Lang,
    private val actor: () -> StageActor?,
    /** fala (e escreve no chat) uma linha e volta quando ela terminou; o segundo parâmetro é chamado quando a voz começa */
    private val speak: suspend (String, () -> Unit) -> Unit,
    private val prepare: (String) -> Unit,
    private val mood: Mood = Mood.FIRST,
    /** o jeito como a pessoa pediu */
    private val tone: Tone = Tone.PLAIN,
    /** a voz de uma linha já está pronta para sair na hora (ou ela vai ficar calada)? */
    private val voiced: (String) -> Boolean = { true },
    /** a voz desta fala já está guardada no aparelho? */
    private val stored: (String) -> Boolean = { true },
    /** mostra o menu das versões (null = fecha) */
    private val show: (VersionMenu?) -> Unit = {},
    private val launch: () -> Unit
) {
    /** O que veio antes: nada, a pessoa cancelou esta mesma versão (uma vez ou várias) ou cancelou outra e trocou. */
    enum class Mood { FIRST, BACK, BACK_AGAIN, SWITCHED }


    /** já tocou na versão: a desistência a partir daqui tem outra graça */
    @Volatile private var pressed = false

    /** [menu] = as versões da pessoa, com a pedida como alvo. */
    suspend fun run(scope: CoroutineScope, name: String, menu: VersionMenu) {
        val stage = withTimeoutOrNull(14_000) { while (actor()?.standing != true) { if (actor() == null) return@withTimeoutOrNull null; delay(120) }; actor() }
        val look = opening().replace("%", spoken(name)); val here = pick(lang.of(foundPt, foundEn, foundZh)); val bye = pick(lang.of(byePt, byeEn, byeZh))
        prepare(look); prepare(here); prepare(bye)
        val hand = MenuHand(stage, menu, show)
        stage?.onCue = hand::cue
        try {
            //o menu sai do ar junto com a voz, e ela já vai passando as versões
            val begun = CompletableDeferred<Unit>()
            val talk = scope.async { speak(look) { begun.complete(Unit) } }
            withTimeoutOrNull(4_500) { begun.await() }
            hand.open { it.openMenu(menu.ways) }
            hand.search(); talk.await()
            speak(here) {}
            //ela se despede assim que o dedo encosta: só toca quando a voz do tchau já está pronta
            withTimeoutOrNull(BYE_MS) { while (!voiced(bye)) delay(60) }
            hand.touch(bye = true, kiss = isKiss(bye))
            menu.state = VersionMenu.State.WORKING; pressed = true
            val line = scope.async { speak(bye) {} }
            //o tchauzinho aparece inteiro, mesmo com uma frase curtinha
            if (hand.waving()) delay(if (isKiss(bye)) 4_900L else 3_400L)
            line.await()
            delay(350)
            launch()
            //o jogo está abrindo por cima: ela fecha o menu e volta pro lugar
            delay(1_600)
        } finally {
            show(null)
            stage?.finish()
        }
    }

    /** O que ela fala abrindo o menu; se a pessoa tinha cancelado, ela brinca com isso. */
    private fun opening(): String = when (mood) {
        Mood.FIRST -> pick(lang.of(lookPt, lookEn, lookZh), tone)
        Mood.BACK -> pick(lang.of(backPt, backEn, backZh))
        Mood.BACK_AGAIN -> pick(lang.of(backAgainPt, backAgainEn, backAgainZh))
        Mood.SWITCHED -> pick(lang.of(switchedPt, switchedEn, switchedZh))
    }

    /** A pessoa cancelou: o que ela fala. */
    fun giveUp(): String = pick(lang.of(cancelPt, cancelEn, cancelZh) + if (pressed) lang.of(cancelLatePt, cancelLateEn, cancelLateZh) else lang.of(cancelSoonPt, cancelSoonEn, cancelSoonZh))

    /** Sorteia sem repetir as últimas que ela já usou. */
    private fun pick(l: List<String>): String = synchronized(used) { keep(ToneLines.draw(l, used, ready = stored)) }
    private fun pick(l: ToneLines, tone: Tone): String = synchronized(used) { keep(l.pick(tone, used, ready = stored)) }
    private fun spoken(name: String) = name.replace(Regex("\\s*[-+_|•]\\s*"), " ").trim()

    companion object {
        /** quanto ela espera pela voz do tchau */
        private const val BYE_MS = 6_000L
        /** As falas de cada momento (as que levam o nome da versão ficam de fora: a voz delas só existe na hora). */
        fun groups(lang: Lang): List<List<String>> = (lang.of(lookPt, lookEn, lookZh).let { listOf(it.any) + it.by.values } +
            lang.of(listOf(foundPt, byePt, backPt, switchedPt, cancelSoonPt), listOf(foundEn, byeEn, backEn, switchedEn, cancelSoonEn), listOf(foundZh, byeZh, backZh, switchedZh, cancelSoonZh))).map { g -> g.filter { '%' !in it } }
        /** Todas as falas desta cena (ver [HyokaLines.fixed]). */
        fun lines(lang: Lang): List<String> = lang.of(lookPt.all + foundPt + backPt + backAgainPt + switchedPt + byePt + cancelPt + cancelSoonPt + cancelLatePt,
            lookEn.all + foundEn + backEn + backAgainEn + switchedEn + byeEn + cancelEn + cancelSoonEn + cancelLateEn,
            lookZh.all + foundZh + backZh + backAgainZh + switchedZh + byeZh + cancelZh + cancelSoonZh + cancelLateZh)
        internal fun isKiss(line: String) = line.contains("beij", true) || line.contains("kiss", true) || "亲亲" in line || "么么" in line
        private val used = ArrayDeque<String>()
        private fun keep(line: String) = line.also { used.addLast(it); while (used.size > 24) used.removeFirst() }
        val lookPt = ToneLines(listOf(
            "Deixa comigo! Vou abrir as suas versões aqui.",
            "É pra já, meu bem! Deixa eu achar ela pra você.",
            "Opa, hora de jogar! Vamos ver as suas versões.",
            "Tcharam! Olha só, todas as suas versões. Deixa eu procurar...",
            "Só um segundinho... ela tá aqui em algum lugar.",
            "Hihi, essa parte eu adoro! Cadê, cadê...",
            "Abre-te, menu! Agora deixa eu ver onde ela tá.",
            "Eba, vamos jogar! Deixa eu passar a lista aqui.",
            "Pode deixar que eu acho rapidinho!",
            "Vem cá, listinha! Deixa eu ver qual delas é."),
            mapOf(
                Tone.SWEET to listOf(
                    "Claro, meu amor! Com esse carinho todo, eu acho num instante.",
                    "Awn, assim eu derreto! Deixa eu achar a sua versão, meu anjo.",
                    "Por você eu procuro até no fim da lista, meu bem!",
                    "Pedindo com jeitinho assim, é claro que eu abro! Deixa eu ver aqui."),
                Tone.ASK to listOf(
                    "Claro que eu posso! Olha só, vou abrir a lista das suas versões.",
                    "Posso sim, meu bem! Deixa eu achar ela aqui.",
                    "Com todo prazer, meu anjinho! Só um segundinho que eu procuro.",
                    "Consigo sim! Fica olhando como eu faço."),
                Tone.HURRY to listOf(
                    "Já vai, já vai! Tô procurando!",
                    "Calma, calma! Eu acho ela rapidinho, quer ver?",
                    "Modo turbo ligado! Cadê, cadê, cadê...",
                    "Eita, que vontade de jogar! Deixa eu achar logo."),
                Tone.PUMPED to listOf(
                    "Bora! O jogo tá te esperando! Deixa eu achar ele aqui.",
                    "Partiu Minecraft! Só falta eu achar a sua versão!",
                    "É hoje que você acha diamante! E eu acho a sua versão, olha só.",
                    "Vamos nessa! Eu já tô torcendo por você!"),
                Tone.NEW to listOf(
                    "Claro, meu anjinho! Olha, essa é a lista das suas versões. Eu procuro pra você.",
                    "Não se preocupa, meu bem, eu abro pra você! É só achar a versão e tocar nela.",
                    "Pode deixar comigo, meu docinho! Fica olhando que é bem facinho.",
                    "Eu te ajudo, meu amorzinho! Deixa eu achar a sua versão aqui."),
                Tone.LAZY to listOf(
                    "Nem pra escolher a versão, preguiçoso? Hihi, tá bom, eu procuro!",
                    "Que preguicinha gostosa, hein? Deixa que eu acho ela pra você.",
                    "Fica aí deitadinho, seu preguiçoso, que eu passo a lista por você.",
                    "Preguiça de tocar numa versão? Sorte sua que eu tô aqui!")))
        /** a lista parou na versão pedida */
        val foundPt = listOf(
            "Achei!",
            "Olha ela aqui!",
            "Aqui está ela!",
            "Prontinho, é essa!",
            "Te achei, danadinha!",
            "Arrá, achei você!")
        val foundEn = listOf(
            "Found it!",
            "Here it is!",
            "There you are!",
            "Yep, this one!",
            "Got you, little one!",
            "Aha, found you!")
        val foundZh = listOf(
            "找到啦！",
            "你看，在这儿！",
            "就是这个！",
            "原来你在这里呀！",
            "嘿嘿，抓到你啦！")
        val lookEn = ToneLines(listOf(
            "Leave it to me! I'll open your versions right here.",
            "Right away, sweetie! Let me find it for you.",
            "Oh, time to play! Let's see your versions.",
            "Ta-da! Look, all of your versions. Let me look for it...",
            "Just a second... it's here somewhere.",
            "Hehe, I love this part! Where is it, where is it...",
            "Open up, menu! Now let me see where it is.",
            "Yay, let's play! Let me go through the list.",
            "Don't worry, I'll find it in no time!"),
            mapOf(
                Tone.SWEET to listOf(
                    "Of course, my love! When you're this sweet, I'll find it in a flash.",
                    "Aww, you're melting me! Let me find your version, my angel.",
                    "For you, I'd search to the very end of the list, sweetie!",
                    "Asking so nicely, of course I'll open it! Let me see."),
                Tone.ASK to listOf(
                    "Of course I can! Look, I'll open the list of your versions.",
                    "Sure, sweetie! Let me find it here.",
                    "With pleasure, my little angel! Just a second while I look.",
                    "Yes, I can! Watch how I do it."),
                Tone.HURRY to listOf(
                    "Coming, coming! I'm looking for it!",
                    "Easy, easy! I'll find it really fast, wanna see?",
                    "Turbo mode on! Where is it, where is it...",
                    "Wow, you really want to play! Let me find it quickly."),
                Tone.PUMPED to listOf(
                    "Let's go! The game is waiting for you! Let me find it.",
                    "Off to Minecraft! I just have to find your version!",
                    "Today you'll find diamonds! And I'll find your version, just watch.",
                    "Let's do this! I'm already cheering for you!"),
                Tone.NEW to listOf(
                    "Of course, my little angel! Look, this is the list of your versions. I'll look for it.",
                    "Don't worry, sweetie, I'll open it for you! You just find the version and tap it.",
                    "Leave it to me, honey! Watch closely, it's really easy.",
                    "I'll help you, my love! Let me find your version here."),
                Tone.LAZY to listOf(
                    "Can't even pick the version, lazybones? Hehe, fine, I'll look for it!",
                    "Feeling cozy and lazy, huh? Let me find it for you.",
                    "Stay right there, lazybones, I'll go through the list for you.",
                    "Too lazy to tap a version? Lucky you, I'm here!")))
        //a pessoa tinha cancelado e pediu a mesma versão de novo
        val backPt = listOf(
            "Humm, voltou atrás, é? Tá bom, vamos de novo!",
            "Ué, não tinha desistido? Hihi, tá bom, eu procuro de novo!",
            "Eu sabia que você ia voltar atrás! Deixa eu achar ela outra vez.",
            "Ah, agora você quer, né? Tá bom, meu bem, lá vamos nós de novo!",
            "Se arrependeu, foi? Hihi, ainda bem que eu guardei o lugar dela na lista!",
            "Olha só quem mudou de ideia! Tá bom, abri o menu de novo pra você.",
            "Hum, bateu a vontade de jogar, é? Então vamos de novo, meu bem!",
            "De novo? Tá bom, mas só porque é você!",
            "Tá, mas dessa vez é pra valer, hein?")
        val backEn = listOf(
            "Hmm, changed your mind again, huh? Okay, let's go again!",
            "Huh, didn't you give up? Hehe, okay, I'll look for it again!",
            "I knew you'd come back! Let me find it once more.",
            "Oh, now you want it, huh? Okay sweetie, here we go again!",
            "Regretted it? Hehe, good thing I remember where it is on the list!",
            "Again? Fine, but only because it's you!",
            "Okay, but this time for real, alright?")
        //cancelou a mesma versão duas vezes ou mais
        val backAgainPt = listOf(
            "Outra vez? Assim eu vou gastar o dedo nesse menu, hein! Tá bom, vamos lá.",
            "Vai e volta, vai e volta... Você tá brincando comigo, né? Tá bom, lá vou eu.",
            "Humm, de novo voltou atrás? Se desistir mais uma vez eu faço biquinho, hein! Vamos lá.",
            "Você gosta mesmo é de me ver mexendo no menu, né? Hihi, pode falar!",
            "Lá vamos nós, mais uma vez! Agora vai, né, meu bem?")
        val backAgainEn = listOf(
            "Again? I'm going to wear my finger out on this menu! Okay, let's go.",
            "Back and forth, back and forth... You're teasing me, aren't you? Okay, here I go.",
            "Changed your mind again? If you give up one more time I'll pout, okay? Let's go.",
            "You just like watching me use the menu, don't you? Hehe, you can say it!")
        //cancelou uma e agora quer outra
        val switchedPt = listOf(
            "Ah, então agora é a %? Tá bom, vamos nessa!",
            "Trocou de versão, é? Tudo bem, essa também é boa!",
            "Hum, tá difícil escolher hoje, hein? Hihi, vamos de % então!",
            "Mudou de ideia? Sem problema, meu bem, deixa eu achar a %.")
        val switchedEn = listOf(
            "Oh, so now it's %? Okay, let's do it!",
            "Switched versions, huh? That's fine, this one is great too!",
            "Hmm, hard to choose today, huh? Hehe, % it is!")
        val byePt = listOf(
            "Tchauzinho, meu bem!",
            "Até logo, meu anjo!",
            "Tchauzinho, meu amor!",
            "Vai lá, meu amor! Bom jogo!",
            "Até já, meu docinho! Eu fico te esperando aqui, tá?",
            "Se diverte bastante, meu bem! Depois me conta tudo!",
            "Um beijinho, meu amor! Volta logo, hein?",
            "Até mais tarde, meu floquinho de neve!",
            "Tchauzinho, coração! Não esquece de mim, tá?",
            "Vai com cuidado, meu anjinho! Nada de cavar reto pra baixo, hein?",
            "Bom jogo, minha estrelinha! Vou ficar torcendo por você!",
            "Já tô com saudade... Tchauzinho, meu bem!",
            "Até logo, meu amorzinho! Traz um diamante pra mim?",
            "Beijinho, beijinho e tchau, tchau, meu bem!",
            "Vai lá e arrasa, meu amor! Eu acredito em você!",
            "Até daqui a pouquinho, meu dengo!",
            "Tchau, tchau, meu chuchuzinho! Cuidado com os creepers!",
            "Te vejo daqui a pouco, meu tesouro! Boa sorte!",
            "Um beijo bem gelado, meu anjo! Até já!",
            "Pode ir tranquilo, meu bem, que eu cuido de tudo aqui. Até logo!")
        val byeEn = listOf(
            "Bye-bye, sweetie!",
            "See you soon, my angel!",
            "Bye-bye, my love!",
            "Off you go, my love! Have fun!",
            "See you in a bit, sweetheart! I'll be waiting right here, okay?",
            "Have lots of fun! Tell me everything later!",
            "A little kiss, my love! Come back soon, okay?",
            "See you later, my little snowflake!",
            "Bye, sweetheart! Don't forget about me!",
            "Be careful, my angel! No digging straight down, okay?",
            "Have a good game, my little star! I'll be cheering for you!",
            "I miss you already... Bye-bye, sweetie!",
            "See you soon, my love! Bring me a diamond?",
            "Kiss, kiss and bye-bye, sweetie!",
            "Go get them, my love! I believe in you!",
            "Bye-bye, honey! Watch out for creepers!")
        //desistiu de abrir o jogo: em qualquer hora, antes de ela tocar na versão e depois de tocar
        val cancelPt = listOf(
            "Ué, desistiu? Depois de eu procurar na lista toda? Tá bom, quando quiser é só pedir.",
            "Ué, não vai mais jogar? Tudo bem, então fica aqui comigo mais um pouquinho.",
            "Hum, mudou de ideia, é? Tá bom, meu bem, quando der vontade é só me chamar.",
            "Desistiu? Nem jogar você quer mais? Hihi, tá bom, quando quiser eu abro.",
            "Cancelou? Poxa, e eu caprichei tanto! Tudo bem, quando quiser é só pedir.",
            "Ué, voltou atrás? Foi saudade de mim, né? Pode falar! Quando quiser jogar é só pedir.")
        val cancelSoonPt = listOf(
            "Ah, desistiu? E eu aqui, com o dedo quase na versão... Tá bom, fechei o menu.",
            "Ué, logo agora que eu ia tocar nela? Tá bom, tá bom, é só pedir de novo.",
            "Aff, me faz passar a lista inteira e depois desiste! Brincadeira, quando quiser eu abro de novo.",
            "Tá bom, parei! Olha, achar versão dá trabalho, viu? Quando quiser é só pedir.")
        val cancelLatePt = listOf(
            "Ué, desistiu? Eu já tinha até me despedido! Tá bom, quando quiser é só pedir.",
            "Ué, já voltou? Eu nem terminei de sentir saudade! Quando quiser jogar é só falar, tá?",
            "Desistiu na porta do jogo? Ai, ai... Tá bom, meu bem, quando quiser eu aperto de novo.",
            "Hum, me fez dar tchauzinho à toa, foi? Tudo bem, eu gosto quando você fica.")
        val cancelEn = listOf(
            "Huh, you gave up? After I went through the whole list? Fine, just ask whenever you want.",
            "Huh, not playing anymore? That's okay, stay here with me a little longer then.",
            "Hmm, changed your mind? Okay sweetie, just call me whenever you feel like it.",
            "Gave up? You don't even want to play now? Hehe, fine, I'll open it whenever you want.",
            "Cancelled? Aw, and I did my best! It's okay, just ask whenever you want.",
            "Huh, you came back? You missed me, didn't you? Just ask whenever you want to play.")
        val cancelSoonEn = listOf(
            "Oh, you gave up? And my finger was almost on it... Fine, I closed the menu.",
            "Huh, right when I was about to tap it? Okay, okay, just ask again.",
            "Hmph, you make me go through the whole list and then give up! Just kidding, I'll open it again whenever you want.")
        val cancelLateEn = listOf(
            "Huh, you gave up? I had already said goodbye! Fine, just ask whenever you want.",
            "Huh, back already? I didn't even have time to miss you! Just tell me when you want to play, okay?",
            "You made me wave goodbye for nothing? That's okay, I like it when you stay.")
        val lookZh = ToneLines(listOf(
            "交给我吧！我在这里打开你的版本列表。",
            "马上就来，亲爱的！我帮你找找看。",
            "哦，要玩游戏啦！来看看你的版本。",
            "锵锵！你看，你所有的版本都在这儿。让我找找……",
            "稍等一下下……它就在这里的某个地方。",
            "嘿嘿，我最喜欢这个环节啦！在哪里，在哪里……",
            "菜单，打开吧！让我看看它在哪儿。",
            "太好啦，要玩游戏咯！让我翻一翻列表。",
            "放心，我很快就能找到！"),
            mapOf(
                Tone.SWEET to listOf(
                    "当然啦，亲爱的！你这么温柔，我一下子就能找到。",
                    "哎呀，我的心都要化了！让我找找你的版本，我的小天使。",
                    "只要是你，翻到列表最底下我也愿意，亲爱的！",
                    "你这么有礼貌，我当然帮你打开啦！让我看看。"),
                Tone.ASK to listOf(
                    "当然可以！你看，我来打开你的版本列表。",
                    "可以呀，亲爱的！我在这里找找。",
                    "非常乐意，我的小天使！等我找一下。",
                    "没问题！看看我是怎么做的。"),
                Tone.HURRY to listOf(
                    "来了来了！我正在找呢！",
                    "别急别急！我很快就能找到，要不要看看？",
                    "加速模式启动！在哪里，在哪里……",
                    "哇，你真的很想玩呀！我赶快找一找。"),
                Tone.PUMPED to listOf(
                    "走起！游戏正等着你呢！让我找找看。",
                    "出发去我的世界！就差找到你的版本啦！",
                    "今天你一定能找到钻石！我呢，来找你的版本，看着哦。",
                    "我们开始吧！我已经在为你加油啦！"),
                Tone.NEW to listOf(
                    "当然啦，我的小天使！你看，这就是你的版本列表。我来帮你找。",
                    "别担心，亲爱的，我帮你打开！找到版本，点一下就好。",
                    "交给我吧，小甜心！看好了哦，很简单的。",
                    "我来帮你，亲爱的！让我找找你的版本。"),
                Tone.LAZY to listOf(
                    "连选版本都懒得选呀，小懒虫？嘿嘿，好吧，我来找！",
                    "懒洋洋的也很舒服，对吧？我来帮你找。",
                    "你躺着就好，小懒虫，我来帮你翻列表。",
                    "懒得点版本？还好有我在呀！")))
        val backZh = listOf(
            "哦？又改变主意啦？好吧，那我们再来一次！",
            "咦，刚才不是不玩了吗？嘿嘿，好呀，我再找一次！",
            "我就知道你会回来的！让我再把它找出来。",
            "哼，现在又想玩了是吧？好啦好啦，亲爱的，我们再来！",
            "后悔了吧？嘿嘿，还好我记得它在列表的哪里！",
            "又来？好吧，谁让是你呢！",
            "好，不过这次可是认真的哦？")
        val backAgainZh = listOf(
            "又来啦？再这样下去我的手指都要磨坏啦！好吧，走吧。",
            "一会儿玩一会儿不玩……你是在逗我吧？好啦，我来了。",
            "又改主意了？要是再反悔，我可要嘟嘴了哦！走吧。",
            "你就是喜欢看我翻菜单，对不对？嘿嘿！")
        val switchedZh = listOf(
            "哦，现在换成%啦？好，那就走吧！",
            "换版本了呀？没问题，这个也很好玩！",
            "唔，今天选起来好纠结呀？嘿嘿，那就%吧！")
        val byeZh = listOf(
            "拜拜，亲爱的！",
            "待会儿见，我的小天使！",
            "拜拜，我的宝贝！",
            "去吧，亲爱的！玩得开心哦！",
            "一会儿见啦！我就在这里等你，好不好？",
            "好好玩哦！回来要把有趣的事都告诉我！",
            "亲亲！要早点回来哦！",
            "回头见，我的小雪花！",
            "拜拜，小心肝！可别忘了我哦！",
            "小心一点哦，我的小天使！千万别垂直往下挖！",
            "祝你玩得开心，我的小星星！我会给你加油的！",
            "人家已经开始想你了……拜拜，亲爱的！",
            "待会儿见，宝贝！帮我带一颗钻石回来好不好？",
            "么么哒，拜拜啦，亲爱的！",
            "去大显身手吧！我相信你！",
            "拜拜，亲爱的！小心苦力怕哦！",
            "放心去玩吧，这里交给我就好。待会儿见！")
        val cancelZh = listOf(
            "咦，不玩了？我可是把整个列表都翻了一遍呢！好吧，想玩的时候再叫我。",
            "咦，不玩啦？没关系，那就再陪我待一会儿吧。",
            "唔，改主意了？好的亲爱的，想玩的时候叫我就好。",
            "放弃啦？连玩都不想玩了？嘿嘿，好吧，想玩了我再帮你开。",
            "取消啦？唉，我可是很用心的呢！没事，想玩的时候说一声就好。",
            "咦，你又回来啦？是不是想我了？想玩的时候跟我说哦。")
        val cancelSoonZh = listOf(
            "啊，不玩了？我的手指都快碰到它了……好吧，菜单我先关上。",
            "咦，我正要点呢？好啦好啦，想玩再跟我说。",
            "哼，让我翻了半天又说不要了！开玩笑的，想玩的时候我再帮你打开。")
        val cancelLateZh = listOf(
            "咦，不玩了？我都跟你说过再见了！好吧，想玩的时候再叫我。",
            "咦，这么快就回来啦？我都还没来得及想你呢！想玩的时候说一声哦。",
            "害我白白挥了手？没关系，你留下来我也很开心。")
    }
}
