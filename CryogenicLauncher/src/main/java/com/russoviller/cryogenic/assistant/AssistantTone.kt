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
 * O jeito como a pessoa pediu uma coisa para ela fazer (instalar, abrir o jogo): ela responde no mesmo clima.
 * [LAZY] só quando a própria pessoa falou em preguiça ou em cansaço: fora disso ela nunca chama ninguém de preguiçoso. Quem pede com
 * educação, ou não sabe fazer, ganha a versão mais carinhosa dela.
 */
enum class Tone {
    /** "instala a 26.4 pra mim", "aperta Jogar" */ PLAIN,
    /** "por favor", "meu amor", "obrigado" */ SWEET,
    /** "você consegue instalar?", "pode abrir pra mim?" */ ASK,
    /** "abre logo", "rápido", GRITANDO */ HURRY,
    /** "bora jogar", "partiu", "!!" */ PUMPED,
    /** "sou novo no Launcher", "não sei instalar", "me ajuda" */ NEW,
    /** "faz isso pra mim, tô com preguiça", "busca pra mim aí, tô cansado" */ LAZY;

    companion object {
        private val lazy = Regex("\\bpreguic(a|inha|ona)\\b|\\b(sou|to|tou|estou|fiquei|ando) (muito |meio |bem |um |uma |mo |mega |super )*preguicos[ao]\\b|\\b(i m|i am|im|feeling|being|i feel) (so |too |just |a bit |a little |kinda |really |very |super )*lazy\\b")
        /** "não é preguiça", "não sou preguiçoso", "I'm not lazy" (mas "não quero clicar, tô com preguiça" é preguiça mesmo) */
        private val notLazy = Regex("\\b(nao|n) (e|eh|era|foi|sou|to|tou|estou|ta|tenho|tem|fiquei|ando)( [a-z]+){0,2} preguic|\\b(sem|nada de|nenhuma) preguic|\\b(not|never|isn t|ain t) ([a-z]+ ){0,2}lazy\\b")
        /** cansaço e má vontade também são preguiça, mas só para quem não pediu com educação nem está começando agora */
        private val weary = Regex("\\b(cansad(a|o|ao|inh[ao])|cansando|cansei|exaust[ao]|sonolent[ao]|deitad(a|o|inh[ao])|largad[ao]|esparramad[ao]|folgad[ao]|acomodad[ao])\\b|\\b(com|morrendo de|maior|muito|mo) (sono|soninho|cansaco|canseira)\\b|\\b(na|da|minha) (cama|caminha)\\b" +
            "|\\b(sem|zero) (paciencia|saco|animo|vontade|coragem|pique|energia|disposicao)\\b|\\b(nao|n) (quero|to afim|to a fim|estou a fim|aguento|tenho (saco|paciencia|animo|vontade|coragem|forca|forcas))( (de|ter|que|ficar|mais|nem|me|ir))* (procurar|procurando|levantar|clicar|clicando|mexer|mexendo|buscar|buscando|fazer nada)\\b" +
            "|\\b(que|muito|da|mo|maior) (trabalho|trabalheira)\\b|\\b(tired|exhausted|sleepy|worn out|in bed|lying down|couch|can t be bothered|cant be bothered|don t feel like|dont feel like|too much work)\\b")
        /** não sabe, está começando ou pediu ajuda */
        private val fresh = Regex("\\b(sou|to|tou|estou|eu) (muito |bem |meio |ainda |tao |um |uma |totalmente )*(nov[ao]|novat[ao]|novinh[ao]|iniciante|leig[ao]|noob|perdid(a|o|inh[ao])|confus[ao]|aprendendo|comecando)\\b|\\b(novat[ao]|iniciante|leig[ao]|primeira vez)\\b" +
            "|\\b(nao|n|nunca) (sei|faco ideia|faco a minima|entendo|entendi|manjo|consigo|consegui|achei|acho|encontrei|encontro|mexi|instalei|usei|fiz|baixei|tenho (ideia|nocao))\\b" +
            "|\\b(me ajud[ae]|me ajudar|ajuda eu|uma ajuda|ajudinha|preciso de ajuda|me ensin[ae]|me ensinar|me da uma (luz|forca|mao))\\b|\\b(facilitar|facilita|mais facil|simplificar)\\b|\\b(comecei|cheguei) (agora|hoje|ontem|ha pouco)\\b" +
            "|\\b(e|eh|muito|meio|tao|bem|achei|acho|parece) (complicad[ao]|dificil|confus[ao])\\b" +
            "|\\b(i m|i am|im|still|kinda) (so |very |pretty |kinda |a |totally |really |just |still )*(new|newbie|beginner|noob|lost|confused|learning|starting)\\b|\\b(first time|newbie|beginner|no idea|no clue|not sure how)\\b" +
            "|\\b(don t|dont|do not|didn t|didnt|can t|cant|couldn t) (really |even )?(know|understand|get it|find|figure)\\b|\\bnever (installed|used|done|tried|played)\\b|\\bhelp( me| please)?\\b|\\b(easier|show me how|teach me)\\b")
        private val sweet = Regex("\\b(por ?favor(zinho)?|porfa|pf|pfv|pfvr|pfr|plis|pls|please|por gentileza|(um|esse|faz|faca) favor(zinho)?|obrigad[ao]|obg|brigad[ao]|valeu|vlw|agradeco|thanks|thank you|meu bem|(meu |mo )?amor(zinho)?|amore|minha (linda|querida|flor|vida|princesa|rainha|fofa)|linda|lindona|querida|fofa|fofinha|princesa|gatinha|anjinho|meu anjo|coracao|te amo|te adoro|sweetie|honey|darling|my love|dear)\\b")
        private val hurry = Regex("\\b(logo|rapido|rapidinho|rapidao|ligeiro|depressa|correndo|corre|anda|agiliza|acelera|urgente|imediatamente|com pressa|sem demora|sem enrolar|para de enrolar|quickly?|hurry|faster|asap|right now)\\b")
        private val pumped = Regex("\\b(bora|borimbora|simbora|partiu|vamos|vamo|vambora|animad[ao]|ansios[ao]|empolgad[ao]|doid[ao] pra|louc[ao] pra|nao vejo a hora|quero muito|finalmente|ebaa*|uhu+l?|let s go|lets go|can t wait|cant wait|so excited|hyped|finally)\\b")
        private val asking = Regex("\\b((voce|vc|ce|tu) (pode|consegue|poderia|conseguiria|sabe|faria)|(pode|consegue|poderia|sera que) (me |voce |vc )?[a-z]+r\\b|tem como|da pra (voce|vc|instalar|abrir|baixar)|can you|could you|would you|will you|are you able)\\b")

        private val lazyZh = Regex("懒")
        private val notLazyZh = Regex("(并不|不是|不|没有|没)(因为)?(很|太|那么)?懒|(别|不要|不许|不准)[^，。！？!?]{0,6}懒")
        private val wearyZh = Regex("(?<!积)累(?!计|积)|好困|犯困|不想(动|找|点|起|翻)|躺着|躺平|没力气|没精神|没耐心")
        private val freshZh = Regex("新手|萌新|小白|新来|刚来|刚开始|刚下载|第一次|(?<!会)不会|不懂|不太懂|不知道|不清楚|不明白|搞不(懂|定)|没用过|没装过|没玩过|找不到|帮帮我|教教我|教我|方便一点|简单一点")
        private val sweetZh = Regex("请(?!问)|拜托|麻烦|谢谢|多谢|辛苦|亲爱的|宝贝|宝宝|小可爱|美女|爱你|好不好")
        private val hurryZh = Regex("快(点|一点|些|速|来|帮|给|开|打)|赶快|赶紧|马上|立刻|速度|急")
        private val pumpedZh = Regex("走起|出发|冲(?!突)|开玩|太棒|好期待|等不及|迫不及待|终于|来吧|燥起来")
        private val askingZh = Regex("能不能|可不可以|可以.{0,12}吗|能.{0,12}吗|会.{0,8}吗|行不行")

        private fun clauses(text: String) = text.split(Regex("[,.;:!?\\n，。；：！？、]+"))

        fun of(text: String): Tone {
            //duas exclamações já são empolgação; frase inteira em maiúsculas é pressa
            val loud = Regex("[!！]{2,}").containsMatchIn(text)
            if (ZhIntent.isZh(text)) {
                val q = ZhIntent.plain(text)
                return when {
                    clauses(q).any { lazyZh.containsMatchIn(it) && !notLazyZh.containsMatchIn(it) } -> LAZY
                    sweetZh.containsMatchIn(q) -> SWEET
                    freshZh.containsMatchIn(q) -> NEW
                    wearyZh.containsMatchIn(q) -> LAZY
                    hurryZh.containsMatchIn(q) -> HURRY
                    pumpedZh.containsMatchIn(q) || loud -> PUMPED
                    askingZh.containsMatchIn(q) -> ASK
                    else -> PLAIN
                }
            }
            val q = AssistantIntent.plain(text); val letters = text.filter { it.isLetter() }
            val shouting = letters.length >= 10 && letters.count { it.isUpperCase() } >= letters.length * 0.8f
            return when {
                clauses(text).map { AssistantIntent.plain(it) }.any { lazy.containsMatchIn(it) && !notLazy.containsMatchIn(it) } -> LAZY
                sweet.containsMatchIn(q) -> SWEET
                fresh.containsMatchIn(q) -> NEW
                weary.containsMatchIn(q) -> LAZY
                hurry.containsMatchIn(q) || shouting -> HURRY
                pumped.containsMatchIn(q) || loud -> PUMPED
                asking.containsMatchIn(q) -> ASK
                else -> PLAIN
            }
        }
    }
}

/** As falas de um momento da cena: as que servem para qualquer pedido ([any]) e as feitas para um jeito de pedir ([by]). */
internal class ToneLines(val any: List<String>, val by: Map<Tone, List<String>> = emptyMap()) {
    val all: List<String> get() = any + by.values.flatten()

    /**
     * Sorteia sem repetir as que estão em [used]. O clima do pedido manda: com muitas falas próprias ela usa só essas (e as gerais
     * quando acabarem); com poucas, mistura. As da preguiça nunca saem para quem não falou nela. [ready] = a voz desta já
     * está guardada: entre as que servem, sai uma que ela pode falar na hora.
     */
    fun pick(tone: Tone, used: Collection<String>, random: () -> Double = Math::random, ready: (String) -> Boolean = { true }): String {
        val own = by[tone].orEmpty()
        if (tone == Tone.LAZY && own.isNotEmpty()) return draw(own, used, random, ready)
        val fresh = own.filter { it !in used }; val general = any.ifEmpty { own }
        val mine = fresh.isNotEmpty() && (own.size >= MANY || any.isEmpty() || random() < MIX)
        return if (mine && (fresh.any(ready) || general.none { it !in used && ready(it) })) draw(fresh, used, random, ready) else draw(general, used, random, ready)
    }

    companion object {
        private const val MANY = 4
        private const val MIX = 0.6
        fun draw(l: List<String>, used: Collection<String>, random: () -> Double = Math::random, ready: (String) -> Boolean = { true }): String {
            //todas já saíram há pouco: sorteia entre as que ela falou há mais tempo
            val fresh = l.filter { it !in used }.ifEmpty { val said = used.toList(); l.sortedBy { said.lastIndexOf(it) }.take((l.size + 1) / 2) }
            val now = fresh.filter(ready).ifEmpty { fresh }
            return now[(random() * now.size).toInt().coerceIn(0, now.size - 1)]
        }
    }
}
