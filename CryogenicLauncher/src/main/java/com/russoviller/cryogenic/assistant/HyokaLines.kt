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
 * As falas prontas dela fora das cenas: a entrada na sala, as reações e o que ela solta quando está à toa.
 *
 * Todas as falas fixas ([fixed]) já vêm gravadas na voz do aparelho em assets/companion/voice, e por isso saem na hora. Mudou um
 * texto? Sem o áudio novo ela continua falando, só que a voz é gerada no aparelho na primeira vez.
 */
internal object HyokaLines {
    /** Fala solta + a animação que vai junto (null = só olha em volta antes). Peso maior = mais comum. */
    class Remark(val text: String, val weight: Int, val anim: String?)

    /**
     * Uma apresentação: a fala e a animação feita só para ela ([scene]; null = o aceno com as mãos no peito e o dedinho apontando).
     * [marks] = onde começam, na fala, as palavras em que cada gesto da animação cai.
     */
    class Greeting(val text: String, val scene: String?, val marks: IntArray, val weight: Int)

    /** Apresentações: uma diferente a cada visita (nunca repete a da visita anterior). O ¦ marca a palavra de cada gesto. */
    fun greetings(name: String, lang: Lang): List<Greeting> = lang.of(listOf(
        "hi_curtsy" to "¦Olá querido, ¦bem vindo ao Cryogenic, ¦meu nome é $name e eu serei ¦sua assistente pessoal.",
        "hi_sweet" to "¦Olá meu bem, ¦eu me chamo $name, ¦no que posso te ajudar?",
        "hi_bro" to "¦Eai manooo!! ¦Eu me chamo $name, e tô aqui ¦pra te ajudar ¦no que você precisar.",
        "hi_shake" to "¦Olá querido, ¦eu sou a $name, ¦prazer em te conhecer.",
        "hi_room" to "¦Ohh, ¦bem vindo a minha sala meu bem, ¦eu sou a $name, ¦tô aqui pra te ajudar!",
        null to "Oiiieee, eu me chamo $name, sou sua assistente pessoal e sou todinha sua!",
        "hi_angel" to "¦Oiiii meu anjinho! ¦Eu me chamo $name, tá bom? ¦E eu tô aqui pra te ajudar ¦no que você precisar!",
        "hi_hug" to "¦Oii, meu amorzinho! ¦Vem cá me dar um abraço! ¦Eu sou a $name, ¦e vou cuidar direitinho de você!",
        "hi_happy" to "¦Que bom que você chegou! ¦Eu sou a $name, ¦e tava aqui te esperando!"
    ), listOf(
        "hi_curtsy" to "¦Hello dear, ¦welcome to Cryogenic, ¦my name is $name and I will be ¦your personal assistant.",
        "hi_sweet" to "¦Hi sweetie, ¦my name is $name, ¦how can I help you?",
        "hi_bro" to "¦Heyyy buddy!! ¦I'm $name, and I'm here ¦to help you ¦with whatever you need.",
        "hi_shake" to "¦Hello dear, ¦I'm $name, ¦nice to meet you.",
        "hi_room" to "¦Ohh, ¦welcome to my room sweetie, ¦I'm $name, ¦I'm here to help!",
        null to "Hiiiii, my name is $name, I'm your personal assistant and I'm all yours!",
        "hi_angel" to "¦Hiiii my little angel! ¦My name is $name, okay? ¦And I'm here to help you ¦with anything you need!",
        "hi_hug" to "¦Hiii, sweetheart! ¦Come here and give me a hug! ¦I'm $name, ¦and I'll take good care of you!",
        "hi_happy" to "¦Yay, I'm so glad you're here! ¦I'm $name, ¦and I was waiting for you!"
    ), listOf(
        "hi_curtsy" to "¦你好呀，亲爱的，¦欢迎来到 Cryogenic！¦我叫$name，以后我就是¦你的私人助手啦。",
        "hi_sweet" to "¦你好呀，亲爱的，¦我叫$name，¦有什么可以帮你的吗？",
        "hi_bro" to "¦嗨嗨！¦我叫$name，¦不管你需要什么，¦我都会来帮你的！",
        "hi_shake" to "¦你好，¦我是$name，¦很高兴认识你。",
        "hi_room" to "¦哦，¦欢迎来到我的小房间，亲爱的！¦我是$name，¦我来帮你啦！",
        null to "嗨——我叫$name，是你的私人助手，我全都是你的哦！",
        "hi_angel" to "¦嗨呀，我的小天使！¦我叫$name，好不好？¦我会一直在这里，¦你需要什么我都帮你！",
        "hi_hug" to "¦嗨，我的小宝贝！¦快过来，让我抱一下！¦我是$name，¦我会好好照顾你的！",
        "hi_happy" to "¦太好了，你终于来啦！¦我是$name，¦我一直在等你呢！"
    )).map { (scene, line) ->
        val marks = ArrayList<Int>(); val text = StringBuilder()
        for (c in line) if (c == '¦') marks += text.length else text.append(c)
        //a do "Oiiieee" é a preferida: sai em mais ou menos 1 de cada 3 visitas, e as outras dividem o resto por igual
        Greeting(text.toString(), scene, marks.toIntArray(), if (scene == null) FAVORITE else 10)
    }
    private const val FAVORITE = 90

    /** Um susto: a palavra e a animação que combina com ela. */
    class Startle(val text: String, val scene: String)
    /**
     * Distraída no sofá, ela leva um sustinho, e cada vez de um jeito. Tem que ser uma palavra de verdade, com uma consoante no meio:
     * um "hum" sai na voz como um gemido.
     */
    fun startles(lang: Lang): List<Startle> = lang.of(listOf(
        "stand_up" to "Eita!", "startle_b" to "Ai, que susto!", "startle_c" to "Caramba!", "stand_up" to "Nossa!",
        "startle_b" to "Ai, meu coração!", "startle_c" to "Minha nossa!", "startle_d" to "Que isso?!", "stand_up" to "Oxente!", "startle_d" to "Socorro!"
    ), listOf(
        "stand_up" to "Oh my!", "startle_b" to "You scared me!", "startle_c" to "Goodness!", "stand_up" to "Whoa!",
        "startle_b" to "Oh, my heart!", "startle_c" to "No way!", "startle_d" to "What was that?!", "stand_up" to "Oh dear!", "startle_d" to "Help!"
    ), listOf(
        "stand_up" to "哎呀！", "startle_b" to "吓我一跳！", "startle_c" to "我的天！", "stand_up" to "哇塞！",
        "startle_b" to "吓死我了！", "startle_c" to "天哪！", "startle_d" to "谁呀？！", "stand_up" to "哎哟！", "startle_d" to "救命呀！"
    )).map { (scene, line) -> Startle(line, scene) }
    fun startled(lang: Lang): List<String> = startles(lang).map { it.text }

    /** ...e, quando vê quem é, pede um instante para se levantar */
    fun seen(lang: Lang): List<String> = lang.of(listOf("Calmaê!", "Ah, é você! Calmaê!", "Opa! Calmaê!"), listOf("Hang on!", "Oh, it's you! Hang on!", "Whoops! One second!"), listOf("等等！", "啊，是你呀！等一下！", "有人来啦！等一下！"))

    /** Onde a pessoa tocou nela: cada lugar tem as reações dele. */
    enum class Spot {
        HEAD, HAIR, BACK, LEFT_FOOT, RIGHT_FOOT, HEEL;
        /** ela responde por cima do ombro, com uma animação para cada lado */
        val behind: Boolean get() = this == HAIR || this == BACK || this == HEEL
    }
    /** Uma reação ao toque: a fala e a animação ([scene]) que combina com ela. */
    class Touch(val text: String, val scene: String)

    /**
     * Cabeça (pela frente): a primeira é a de quem não sabe quem foi; as outras são de quem já se cansou da brincadeira.
     * Cabelo (ela de costas): vira a cabeça para trás para falar com a pessoa.
     * Costas (de costas ou de lado): cutucada no ombro, empurrão, "tem um bicho aqui?" e a postura; também fala por cima do ombro.
     * Pés por trás: pisaram no calcanhar, "passou um ratinho?", o coice e a neve na bota; também fala por cima do ombro.
     * Pé esquerdo: sacode o pé e fica toda tsundere. Pé direito: pula para trás, sacode o pé e dá a bronca.
     */
    fun touches(spot: Spot, lang: Lang): List<Touch> = lines(spot, lang).map { (scene, line) -> Touch(line, scene) }
    private fun lines(spot: Spot, lang: Lang): List<Pair<String, String>> = when (spot) {
        Spot.HEAD -> lang.of(
            listOf("head_who" to "Oii? Quem tocou na minha cabeça?", "head_stop" to "Ei! Para de catucar minha cabeça!", "head_hide" to "Para de fazer isso, seu chato!"),
            listOf("head_who" to "Huh? Who touched my head?", "head_stop" to "Hey! Stop poking my head!", "head_hide" to "Stop doing that, you meanie!"),
            listOf("head_who" to "咦？谁碰了我的头呀？", "head_stop" to "喂！别再戳我的头啦！", "head_hide" to "别闹了，你好讨厌呀！")
        )
        Spot.HAIR -> lang.of(
            listOf(
                "hair_look" to "Hummm, eu deixei você tocar no meu cabelo? Se bem que eu gostei!",
                "hair_fix" to "Ei, eu tinha acabado de arrumar o meu cabelo! Agora eu vou ter que pentear tudo de novo.",
                "hair_jump" to "Ai, que susto! Avisa antes de mexer no meu cabelo!",
                "hair_soft" to "É macio, né? Eu cuido muito bem do meu cabelo!"
            ), listOf(
                "hair_look" to "Hmm, did I say you could touch my hair? Well, I did like it, though!",
                "hair_fix" to "Hey, I had just fixed my hair! Now I have to brush it all over again.",
                "hair_jump" to "Oh, you scared me! Warn me before you touch my hair!",
                "hair_soft" to "It's soft, right? I take really good care of my hair!"
            ), listOf(
                "hair_look" to "嗯？我让你碰我的头发了吗？不过，我还挺喜欢的！",
                "hair_fix" to "喂，我刚刚才把头发整理好！现在又得重新梳一遍了。",
                "hair_jump" to "哎呀，吓我一跳！碰我头发之前先说一声嘛！",
                "hair_soft" to "很柔软吧？我可是很用心地保养头发的！"
            )
        )
        Spot.BACK -> lang.of(
            listOf(
                "back_who" to "Oi? Me chamou? Era só falar o meu nome, bobinho!",
                "back_push" to "Opa, opa, opa! Sem empurrar! Eu quase caí, viu?",
                "back_bug" to "Ai! Tem um bicho nas minhas costas? Tira, tira, tira! Ah, era só você.",
                "back_straight" to "Tá bom, tá bom, já arrumei a postura! Melhor assim?"
            ), listOf(
                "back_who" to "Huh? Did you call me? You could have just said my name, silly!",
                "back_push" to "Whoa, whoa, whoa! No pushing! I almost fell, you know?",
                "back_bug" to "Oh no! Is there a bug on my back? Get it off, get it off! Oh, it was just you.",
                "back_straight" to "Okay, okay, I'm standing up straight! Is that better?"
            ), listOf(
                "back_who" to "咦？你叫我吗？直接喊我的名字就好啦，小笨蛋！",
                "back_push" to "哎哎哎！别推我呀！我差点就摔倒了，知道吗？",
                "back_bug" to "哎呀！我背上有虫子吗？快拿走，快拿走！啊，原来是你呀。",
                "back_straight" to "好啦好啦，我站直了！这样可以了吧？"
            )
        )
        Spot.HEEL -> lang.of(
            listOf(
                "heel_step" to "Ai! Você pisou no meu calcanhar! Quase que a minha bota sai do pé, viu?",
                "heel_mouse" to "Ai! Passou um ratinho no meu pé? Sai, sai, sai! Ué, cadê ele?",
                "heel_kick" to "Cuidado aí atrás, hein! Esse pé aqui dá coice!",
                "heel_snow" to "Já sei, já sei! Tem neve grudada na minha bota, né? Pronto, limpinha!"
            ), listOf(
                "heel_step" to "Ow! You stepped on my heel! My boot almost came off, you know?",
                "heel_mouse" to "Oh no! Did a mouse just run over my foot? Shoo, shoo, shoo! Huh, where did it go?",
                "heel_kick" to "Careful back there, okay? This foot kicks like a mule!",
                "heel_snow" to "I know, I know! There's snow stuck to my boot, right? There, all clean!"
            ), listOf(
                "heel_step" to "哎呀！你踩到我的脚后跟了！我的靴子差点就掉了，知道吗？",
                "heel_mouse" to "哎呀！刚才有小老鼠从我脚上跑过去吗？走开，走开，走开！咦，它去哪儿了？",
                "heel_kick" to "站在我后面可要小心哦！我这只脚会像小马一样踢人的！",
                "heel_snow" to "我知道，我知道！我的靴子上粘着雪，对吧？好了，干干净净！"
            )
        )
        Spot.LEFT_FOOT -> lang.of(
            listOf(
                "foot_left" to "Ei, meu pé não! E não é como se eu ligasse pra você, tá?",
                "foot_left" to "Tira a mão do meu pé, seu bobo! E eu não fiquei com vergonha, viu?",
                "foot_left" to "Quem deixou você mexer no meu pé? Só te perdoo porque é você, tá?"
            ), listOf(
                "foot_left" to "Hey, not my foot! And it's not like I care about you, okay?",
                "foot_left" to "Hands off my foot, you dummy! And I'm not embarrassed, got it?",
                "foot_left" to "Who said you could touch my foot? I only forgive you because it's you, okay?"
            ), listOf(
                "foot_left" to "喂，别碰我的脚！我才不是在意你呢，知道吗？",
                "foot_left" to "把手拿开，笨蛋！我才没有害羞呢，听到没有？",
                "foot_left" to "谁准你碰我的脚了？因为是你，我才原谅你的哦。"
            )
        )
        Spot.RIGHT_FOOT -> lang.of(
            listOf("foot_right" to "Ei, ei, ei, ei! Parou com isso, hein!", "foot_right" to "Opa, opa, opa! Meu pé não é brinquedo, hein!", "foot_right" to "Ai, ai, ai! Sai pra lá! Esse pé aqui é meu!"),
            listOf("foot_right" to "Hey, hey, hey, hey! Cut that out!", "foot_right" to "Whoa, whoa, whoa! My foot is not a toy!", "foot_right" to "No, no, no! Back off! This foot is mine!"),
            listOf("foot_right" to "喂喂喂喂！快点住手！", "foot_right" to "哎哎哎！我的脚可不是玩具！", "foot_right" to "不行不行不行！走开！这只脚是我的！")
        )
    }

    /** contando nos dedos quando está à toa */
    fun count(lang: Lang): String = lang.of("1, 2, e 3!", "1, 2, and 3!", "一，二，三！")

    /** Falas soltas quando ela fica parada esperando (só voz). As duas últimas são bem raras. */
    fun remarks(lang: Lang): List<Remark> = lang.of(listOf(
        Remark("Humm, eu gostei do seu plano de fundo, ele é bem bonito.", 300, "look_back"),
        Remark("Você vai perguntar algo ou vai ficar no mundo da lua?", 300, null),
        Remark("Vai perguntar ou vai ficar me admirando?", 300, null),
        Remark("Pergunta algo logo seu besta!", 109, "angry"),
        Remark("Meu bem, você sabia que o Cryogenic é o melhor Launcher de Minecraft Java para celular?", 300, null),
        //a mais rara de todas (1 a cada 42 falas; o segredo é 1 a cada 27 e a bravinha, 1 a cada 11)
        Remark("Humm, querido, sabia que eu odeio quem tenta copiar o nosso Launcher?", 27, null),
        Remark("Ei, tem uns Launchers aí que, mano, não sei não, hein... Eu acho que eles tão copiando a gente!", 42, "secret")
    ), listOf(
        Remark("Hmm, I like your wallpaper, it's really pretty.", 300, "look_back"),
        Remark("Are you going to ask something or keep daydreaming?", 300, null),
        Remark("Gonna ask or just keep admiring me?", 300, null),
        Remark("Just ask something already, silly!", 109, "angry"),
        Remark("Sweetie, did you know Cryogenic is the best Minecraft Java launcher for phones?", 300, null),
        Remark("Hmm, sweetie, did you know I hate people who try to copy our Launcher?", 27, null),
        Remark("Hey, there are some launchers out there that, man, I don't know... I think they're copying us!", 42, "secret")
    ), listOf(
        Remark("唔，我喜欢你的壁纸，真好看。", 300, "look_back"),
        Remark("你是要问点什么，还是打算一直发呆呀？", 300, null),
        Remark("要问问题吗？还是想一直盯着我看呀？", 300, null),
        Remark("快点问我点什么嘛，笨蛋！", 109, "angry"),
        Remark("亲爱的，你知道吗？Cryogenic 是手机上最好的 Minecraft Java 启动器哦。", 300, null),
        Remark("唔，亲爱的，你知道吗？我最讨厌那些想抄袭我们启动器的人了。", 27, null),
        Remark("喂，外面有些启动器，哎呀，我也说不好……我觉得他们在抄我们哦！", 42, "secret")
    ))

    /** Todas as falas fixas dela (as que levam um nome de versão no meio ficam de fora). */
    fun fixed(name: String, lang: Lang): List<String> =
        (startled(lang) + seen(lang) + greetings(name, lang).map { it.text } + Spot.entries.flatMap { s -> touches(s, lang).map { it.text } } + remarks(lang).map { it.text } + HyokaHelp.fixed(lang) + PlayErrand.lines(lang) + ZalithErrand.lines(lang))
            .filter { '%' !in it }.distinct()
}
