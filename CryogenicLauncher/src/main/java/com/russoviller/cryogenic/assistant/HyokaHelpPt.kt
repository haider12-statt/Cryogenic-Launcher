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

import com.russoviller.cryogenic.assistant.HyokaHelp.Share

internal object HelpPt : HelpText() {
    override val easy = listOf("Ahh, essa é fácil!", "Deixa comigo, eu te explico.", "Olha só, é assim.", "Vem cá que eu te mostro o caminho.", "Essa eu sei de cor!", "Bora lá!")
    override val calm = listOf("Poxa, que chato!", "Calma, a gente resolve.", "Ai, eu sei como isso irrita.", "Hum, deixa eu te ajudar com isso.", "Eita, vamos ver isso juntos.")
    override val think = listOf("Boa pergunta!", "Então, vamos lá.", "Hum, deixa eu pensar...", "Essa todo mundo me pergunta!", "Olha, vou ser sincera com você.")
    override val sweet = listOf("Claro, meu bem!", "Que educação, adorei! Olha só.", "Com todo carinho!", "Pode deixar, eu te ajudo.")
    override val kind = listOf("Claro, meu anjinho!", "Não se preocupa, meu bem!", "Pode deixar, eu te ajudo.", "Calma que é facinho, meu bem!")
    override val anyPack = "modpack pesado"
    override val yourGpu = "A placa de vídeo do seu celular é a %g."
    override val shares = mapOf(
        2 to Share("de 700 a 900 MB", null, 0.9f, 0.9f), 3 to Share("1 GB, no máximo 1,2", null, 1.2f, 1.2f), 4 to Share("de 1 a 1,5 GB", "2 GB", 1.5f, 2f), 6 to Share("de 2 a 2,5 GB", "3 GB", 2.5f, 3f),
        8 to Share("uns 3 GB", "4 GB, no máximo 4,5", 3.5f, 4.5f), 12 to Share("uns 4 GB", "de 6 a 8 GB", 5f, 8f), 24 to Share("de 4 a 6 GB", "de 8 a 10 GB", 6f, 10f)
    )
    override val ramMine = listOf("O seu celular tem %n GB de RAM, então eu colocaria %r para o jogo.", "Pelo que eu vi aqui, você tem %n GB de RAM. Nesse caso, com %r o jogo já fica tranquilo.", "Com os %n GB do seu celular, o ideal é %r.")
    override val ramPhone = listOf("Num celular de %n GB, eu colocaria %r para o jogo.", "Para quem tem %n GB de RAM, o ideal é %r.", "Com %n GB, %r é uma quantia boa e segura.")

    override val lines = mapOf(
        // ----- Ely.by -----
        "ELY.error" to listOf(
            "Quando o Ely.by dá erro no login, quase sempre é uma de duas coisas: o site deles está com problema, o que acontece bastante, ou tem algo na sua conta. Para descobrir, entra no site do Ely.by pelo navegador. Se lá também der erro, não é o Launcher. Se lá entrar normal, espera uns minutinhos e tenta de novo em {accounts}.",
            "Olha, o Ely.by vive tendo uns probleminhas no próprio site, então pode nem ser culpa sua. Mas confere a sua conta também: tem que ser o mesmo e-mail ou nick e a mesma senha do site deles, e a conta precisa estar confirmada pelo e-mail. Se estiver tudo certo, é esperar um pouco e tentar de novo.",
            "Pode ser o site do Ely.by fora do ar, ele é meio temperamental, ou alguma coisa na sua conta mesmo. Faz um teste: abre o site deles e tenta entrar por lá. Deu erro lá também? Então mexer no Launcher não adianta, o jeito é resolver no site ou esperar ele voltar.",
            "Isso acontece com muita gente quando o Ely.by fica instável. O Launcher só pergunta para o site se o seu login está certo, e se o site não responde direito, dá erro mesmo com a senha certinha. Tenta entrar no site deles primeiro: se funcionar lá, volta aqui e tenta de novo."),
        "ELY.password" to listOf(
            "Se ele reclama da senha ou do e-mail, aí costuma ser a conta. Tenta entrar no site do Ely.by com esses mesmos dados: se lá também não for, pede para trocar a senha por lá e usa a nova aqui. E se a conta é nova, confirma ela primeiro pelo e-mail que eles mandam.",
            "Nesse caso eu olharia a sua conta primeiro. O login do Launcher é o mesmo do site do Ely.by, com o mesmo e-mail ou nick. Testa no site: entrou lá? Então pode ser o site deles falhando com o Launcher, espera um pouquinho e tenta de novo. Não entrou? Troca a senha por lá."),
        "ELY.code" to listOf(
            "Se a sua conta tem a verificação em duas etapas, o Launcher pede um código de 6 números que aparece no seu aplicativo autenticador. Ele muda a cada 30 segundos, então digita rapidinho. Se der errado sempre, confere se a hora do celular está no automático, porque o código depende dela.",
            "Esse código vem do aplicativo autenticador que você ligou na conta do Ely.by, e não do Launcher. São 6 números que trocam toda hora. Deixa a data e a hora do celular no automático e tenta com um código novinho. Se nem assim for, pode ser o site deles com problema."),
        "ELY.down" to listOf(
            "Quando o site do Ely.by cai, não tem o que fazer no Launcher, porque é ele que confirma o seu login. O jeito é esperar voltar. Enquanto isso, dá para jogar com uma conta offline: {accounts}, {addAccount}.",
            "Ih, o Ely.by tem dessas mesmo, de vez em quando o site some. Nessa hora a culpa não é sua nem do Launcher. Espera um pouco e tenta mais tarde, ou usa uma conta offline em {accounts} até ele voltar."),
        "ELY.how" to listOf(
            "Vai em {accounts}, no menu da esquerda, toca em {addAccount} e escolhe {elyLogin}. Aí é só usar o mesmo e-mail ou nick e a mesma senha do site deles. Se ainda não tem conta, cria uma no site do Ely.by primeiro.",
            "No menu da esquerda, abre {accounts}, depois {addAccount} e {elyLogin}. O login é igualzinho ao do site do Ely.by. Se der erro, tenta entrar no site primeiro, porque às vezes o problema é lá."),
        // ----- planos de fundo -----
        "WALL.wide" to listOf(
            "Para trocar o fundo 16 por 9 da tela inicial, vai em {home} e procura o cartão grande. Nele tem um ícone de imagem: toca nele e depois em {pickWall}. Pode ser foto, GIF ou vídeo da sua galeria.",
            "Na tela {home}, o cartão principal, aquele deitado, tem um botãozinho com ícone de imagem. Toca ali, escolhe {pickWall} e pega a foto, o GIF ou o vídeo que você quiser. Se quiser voltar ao original, é em {useDefault}."),
        "WALL.tall" to listOf(
            "O fundo 9 por 16 é aquele quadro em pé da tela {home}. Toca no ícone de imagem que fica no canto de cima dele e depois em {pickWall}. Vale foto, GIF ou vídeo, e fica melhor se a imagem já for em pé.",
            "Na tela {home} tem um quadro em pé, com a etiqueta 9 por 16. No canto dele fica um ícone de imagem: toca, escolhe {pickWall} e pronto. A opacidade dele é separada das outras e fica nessa mesma janelinha."),
        "WALL.both" to listOf(
            "Os dois ficam na tela {home} e cada um tem o seu ícone de imagem. No cartão grande, o deitado, você troca o 16 por 9; no quadro em pé, o 9 por 16. Toca no ícone do que você quer mudar e depois em {pickWall}.",
            "É o mesmo jeitinho nos dois: na tela {home}, toca no ícone de imagem do cartão grande para o 16 por 9, ou no do quadro em pé para o 9 por 16, e escolhe {pickWall}. Um não mexe no outro."),
        "WALL.launcher" to listOf(
            "O fundo do Launcher inteiro fica em {settings}, na aba {launcher}. Abre {wall} e toca em {launcherBg}. Aí é só escolher um vídeo, um GIF ou uma foto. Na mesma janela dá para mexer na opacidade, no desfoque e no volume do vídeo.",
            "Vai em {settings}, no menu da esquerda, aba {launcher}, abre {wall} e toca em {launcherBg}. Escolhe o que quiser da galeria. Se enjoar, tem o botão {reset} ali mesmo."),
        "WALL.all" to listOf(
            "O Launcher tem três fundos separados. O 16 por 9 é o do cartão grande da tela {home}, e o 9 por 16 é o do quadro em pé: nos dois, toca no ícone de imagem e em {pickWall}. Já o fundo do Launcher inteiro fica em {settings}, aba {launcher}, {wall}.",
            "Depende de qual você quer! Para o cartão deitado ou o quadro em pé da tela {home}, toca no ícone de imagem que tem em cada um e escolhe {pickWall}. Para o fundo que fica atrás de tudo, vai em {settings}, aba {launcher}, {wall}, {launcherBg}."),
        // ----- salvar configurações -----
        "CONFIGS.save" to listOf(
            "Na tela {home}, desce até o cartão {extras}, lá embaixo, e toca em {saveSettings}. Dá um nome, marca os HUDs que quiser levar junto e toca em {configSave}. Ele guarda renderizador, driver, memória, tema, controles e tudo mais, só não guarda os wallpapers.",
            "Vai na tela {home}, lá embaixo tem o cartão {extras}. Abre {saveSettings}, escreve um nome, tipo Modo PvP, e toca em {configSave}. Dá para ter várias e trocar quando quiser."),
        "CONFIGS.export" to listOf(
            "Na tela {home}, desce até {extras} e abre {saveSettings}. Escolhe na lista a configuração que você já salvou e toca em {configExport}. O celular pergunta onde guardar o arquivo, e depois é só mandar ele para o outro aparelho.",
            "Primeiro você precisa ter uma configuração salva. Na tela {home}, lá embaixo em {extras}, abre {saveSettings}, toca na que você quer e depois em {configExport}. Ele cria um arquivo que serve de backup ou para levar para outro celular."),
        "CONFIGS.import" to listOf(
            "Na tela {home}, desce até {extras}, abre {saveSettings} e toca em {configImport}. Escolhe o arquivo, e depois não esquece de tocar em {configApply}, senão ela só fica guardada.",
            "É no mesmo lugar de salvar: tela {home}, cartão {extras}, {saveSettings}. Toca em {configImport}, pega o arquivo que você baixou ou recebeu, e termina em {configApply}."),
        "CONFIGS.apply" to listOf(
            "Na tela {home}, em {extras}, abre {saveSettings}, toca na configuração que você quer e depois em {configApply}. Algumas coisas, como o idioma, só mudam depois de reabrir o Launcher.",
            "Abre {saveSettings}, lá em {extras} na tela {home}, escolhe uma da lista e toca em {configApply}. Prontinho, tudo volta a ser como estava quando você salvou."),
        // ----- predefinições -----
        "PRESETS.save" to listOf(
            "As predefinições guardam o seu visual: o tema e os quatro wallpapers. Na tela {home}, desce até {extras}, abre {presets}, escolhe um nome e toca em {presetSave}.",
            "Deixa o Launcher do jeitinho que você gosta, aí vai na tela {home}, lá embaixo em {extras}, abre {presets}, dá um nome e toca em {presetSave}. Depois você troca de visual com um toque só."),
        "PRESETS.export" to listOf(
            "Na tela {home}, desce até {extras} e abre {presets}. Toca na predefinição que você quer e depois em {presetExport}. O celular pergunta onde guardar, e o arquivo vai com o tema e os wallpapers dentro. Dá até para mandar para um amigo.",
            "Abre {presets}, no cartão {extras} da tela {home}, escolhe a sua na lista e toca em {presetExport}. Sai um arquivo só, com o visual inteiro, que você manda para quem quiser."),
        "PRESETS.import" to listOf(
            "Na tela {home}, em {extras}, abre {presets} e toca em {presetImport}. Escolhe o arquivo e depois toca em {presetApply}, porque importar só coloca ela na lista.",
            "É rapidinho: tela {home}, cartão {extras}, {presets}, {presetImport}. Pega o arquivo no celular, olha a prévia e, se gostar, toca em {presetApply}."),
        "PRESETS.apply" to listOf(
            "Na tela {home}, em {extras}, abre {presets}, toca em uma para ver a prévia e depois em {presetApply}.",
            "Abre {presets}, lá embaixo na tela {home}, em {extras}. Toca na que você quer, confere a prévia e aperta {presetApply}."),
        // ----- logs -----
        "LOGS.where" to listOf(
            "Na tela {home}, bem lá embaixo, tem o cartão {extras}. Rolando ele você acha {launcherLogs}. Toca em um para ler, e em {share} para mandar para alguém. Se o Launcher fechou sozinho, olha em {crashLogs}.",
            "Os logs do Launcher ficam na tela {home}. Desce até o cartão {extras}, rola ele até o fim e abre {launcherLogs}. O primeiro da lista é sempre o mais novo, e tem uma aba só para os crashes, a {crashLogs}.",
            "Vai na tela {home}, lá embaixo procura {extras}. Dentro dele, rolando um pouquinho, tem {launcherLogs}. Lá você lê, compartilha ou baixa qualquer um, e os crashes ficam em {crashLogs}."),
        "LOGS.share" to listOf(
            "Você vai em {home}, lá embaixo procura por {extras}, desce até o fim desse cartão e abre {launcherLogs}. Toca no log do horário em que deu problema, que os mais novos ficam em cima, e aperta {share}.",
            "Na tela {home}, vai lá embaixo em {extras}, rola o cartão até o fim e abre {launcherLogs}. Escolhe o primeiro da lista, que é o mais novo, e toca em {share}. Se o Launcher fechou sozinho, pega o de {crashLogs}.",
            "É assim: tela {home}, desce até {extras}, rola até {launcherLogs} e abre. Toca no log do horário em que deu o problema e depois em {share}. Se preferir o arquivo, tem o {saveLog} do lado."),
        "LOGS.crash" to listOf(
            "Quando o Launcher fecha sozinho, ele guarda o motivo. Abre ele de novo, na tela {home} desce até {extras}, rola até {launcherLogs} e entra em {crashLogs}. Pega o primeiro da lista e toca em {share}.",
            "O motivo fica escrito no log de crash. Tela {home}, lá embaixo em {extras}, {launcherLogs}, aba {crashLogs}. O mais novo é o de cima: toca nele e em {share}."),
        "LOGS.clear" to listOf(
            "Na tela {home}, em {extras}, abre {launcherLogs} e toca em {clearLogs}. Ele apaga todos de uma vez, só o que está sendo escrito agora continua lá.",
            "Abre {launcherLogs}, no cartão {extras} da tela {home}, e toca em {clearLogs}. Só faz isso depois de compartilhar o que você precisa, tá?"),
        "GAMELOG.share" to listOf(
            "O log do jogo é outro! Ele fica em {versions}: abre a versão que deu problema, vai em {overview} e toca em {shareLog}.",
            "Para o log do Minecraft, vai em {versions}, no menu da esquerda, abre a versão, aba {overview}, e usa {shareLog}. Ele guarda o da última vez que você jogou."),
        // ----- setas -----
        "ARROWS.site" to listOf(
            "O jeito mais fácil é pelo site do RussoViller, aqui dentro mesmo: {web}, no menu da esquerda, seção {arrowSite}. Escolhe o pack e baixa. Quando termina, as setas já entram sozinhas no mouse, e o pack fica salvo aqui para você trocar quando quiser.",
            "Abre {web} no menu da esquerda e vai em {arrowSite}. Baixando por ali você não precisa fazer mais nada, o Launcher aplica o pack sozinho e ainda guarda ele. Depois é só me pedir pelo nome que eu troco para você!",
            "Vai em {web}, {arrowSite}, e baixa o que você gostar. Ele é aplicado na hora, sem precisar abrir o arquivo. E olha, se você já tem um pack salvo, é só falar o nome dele que eu coloco."),
        "ARROWS.zip" to listOf(
            "Se você já tem o arquivo zip, vai em {settings}, aba {touch}, abre {mouseStyle} e toca em {importArrows}. O Launcher reconhece cada seta sozinho, e se faltar alguma ele te mostra para escolher.",
            "Com o zip no celular: {settings}, {touch}, {mouseStyle}, {importArrows}. Mas se o pack for do RussoViller, baixar por {web} é mais fácil, porque ele já entra aplicado."),
        "ARROWS.saved" to listOf(
            "Todo pack que você baixa pelo site ou importa fica salvo. Eles estão em {settings}, aba {touch}, {mouseStyle}, no botão {savedPacks}. Ou então me fala o nome do pack que eu mesma aplico!",
            "Os seus packs ficam em {savedPacks}, dentro de {mouseStyle}, na aba {touch} de {settings}. Mas nem precisa ir até lá: me pede pelo nome que eu procuro aqui."),
        // ----- RAM -----
        "RAM.all" to listOf(
            "Mais ou menos assim: com 2 GB, de 700 a 900 MB. Com 3 GB, 1 GB. Com 4 GB, até 1,5. Com 6 GB, uns 2. Com 8 GB, uns 3. Com 12 GB, uns 4. E com 16 ou mais, de 4 a 6. Só modpack pesado pede mais que isso.",
            "Vou te passar a minha colinha! Celular de 2 GB, menos de 1 GB para o jogo. De 4 GB, de 1 a 1,5. De 6 GB, de 2 a 2,5. De 8 GB, uns 3. De 12 GB, uns 4. De 16 para cima, de 4 a 6, e um pouco mais se o modpack for pesado."),
        "RAM.why" to listOf(
            "Parece pouco, mas colocar demais piora: o Android fica sem ar e fecha o jogo.",
            "O resto não é desperdício, viu? O Android, a placa de vídeo e o próprio Java também usam a RAM que sobra.",
            "E olha o quanto está livre de verdade: se você tem muita coisa aberta, coloca menos ou fecha os outros apps antes."),
        "RAM.free" to listOf(
            "Agora mesmo ele tem uns %f GB livres, e o jogo só pode usar o que estiver sobrando. Se for passar disso, fecha os outros apps antes.",
            "Nesse momento tem uns %f GB livres aí, com a minha sala aberta. Usa isso de base: mais do que está livre, o Android fecha o jogo.",
            "Se o jogo fechar sozinho do nada, diminui um pouco. Colocar demais é pior do que colocar de menos."),
        "RAM.atm" to listOf(
            "O %p é gigante, são centenas de mods. Quem fez a série All the Mods pede de 8 a 12 GB só para o jogo, e isso pensando em computador.",
            "Ih, %p é coisa séria! Os criadores dessa série pedem no mínimo 8 GB só para o Minecraft."),
        "RAM.pack" to listOf(
            "Para %p dá para colocar mais, sim, mas com cuidado. ATM10, ATM11, RLCraft, Better MC e GT New Horizons comem muita memória.",
            "Com %p a conta muda, porque são muitos mods carregados ao mesmo tempo. Aí vale subir a RAM, mas sem exagerar."),
        "RAM.yes" to listOf(
            "Com %n GB dá para tentar com %h. Fecha todos os outros apps antes e vai testando aos poucos.",
            "No seu caso, com %n GB, eu iria de %h. Se fechar sozinho, baixa um pouquinho."),
        "RAM.tight" to listOf(
            "Com %n GB fica no limite. Tenta %h com tudo fechado, mas pode fechar no meio, então faz backup do mundo.",
            "Com %n GB é apertado, viu? O máximo que eu arriscaria é %h, sem nada aberto atrás."),
        "RAM.no" to listOf(
            "Num celular de %n GB eu nem tentaria, porque não sobra memória para o Android. Vai de um modpack leve, tipo o ZALITH OPTIMIZED, que você vai se divertir bem mais.",
            "Com %n GB não dá, vou ser sincera. Ele vai fechar antes do menu ou travar demais. Um modpack mais leve roda bem melhor aí."),
        "RAM.fine" to listOf(
            "Pode sim! %w GB num celular de %n GB é tranquilo. Para jogar normal, %r já costuma bastar.",
            "%w GB está ótimo para um celular de %n GB. Só sobe mais se for modpack pesado."),
        "RAM.edge" to listOf(
            "Dá, mas é bastante. %w GB num celular de %n GB só vale a pena para modpack pesado, e com os outros apps fechados. Para jogar normal, fica em %r.",
            "%w GB já é perto do limite para quem tem %n GB. Se não for modpack pesado, %r roda melhor, porque sobra memória para o Android."),
        "RAM.much" to listOf(
            "Não faz isso não! %w GB num celular de %n GB é demais, o Android fecha o jogo para não travar tudo. Fica em %r.",
            "%w GB é exagero para %n GB de RAM. O jogo não fica mais rápido e ainda pode fechar sozinho. Coloca %r que vai rodar melhor."),
        // ----- renderizadores -----
        "RENDERER.ADRENO" to listOf(
            "As Adreno, dos Snapdragon, são as que mais têm opção. Para FPS com mods como o Sodium, começa pelo LTW, do Minecraft 1.17 para cima. Para shader e modpack grande, MobileGlues ou Krypton Wrapper. E o driver Turnip e o Zink também são pensados para elas, só que aí depende muito do modelo.",
            "Com Adreno você está bem servido. Eu testaria o LTW primeiro, pelo FPS, e o MobileGlues se algum mod ou shader der problema. Em versão antiga e sem mods, o GL4ES voa. O Zink funciona nelas com o driver certo, sem ele costuma fechar o jogo."),
        "RENDERER.MALI" to listOf(
            "As Mali, dos MediaTek e de muitos Exynos, são mais chatinhas. Eu começaria pelo MobileGlues, que é o mais compatível, e depois testaria o LTW para ganhar FPS. Shader pesado pode dar bug visual ou fechar o jogo, depende do driver do celular. E o Turnip não serve para elas, é só para Adreno.",
            "Com Mali, vai de MobileGlues primeiro e LTW em segundo. Em versão antiga, sem mods, o GL4ES é uma boa. O Zink é limitado nelas e nem abre algumas versões antigas, então eu deixaria ele de lado."),
        "RENDERER.XCLIPSE" to listOf(
            "As Xclipse, dos Exynos mais novos, são menos testadas, então os bugs variam bastante. Começa pelo MobileGlues, que é o mais compatível, e depois compara com o LTW.",
            "Essa é diferente das outras e pouca gente testa nela. Eu iria de MobileGlues, e trocaria para o LTW se quiser mais FPS. Turnip não funciona, que é só para Adreno."),
        "RENDERER.POWERVR" to listOf(
            "As PowerVR costumam vir em celulares mais simples. Testa o MobileGlues e o LTW nas versões novas, e o GL4ES nas antigas, que é bem levinho. Shader pesado eu evitaria.",
            "Com PowerVR eu começaria pelo LTW ou pelo MobileGlues, e deixaria o GL4ES para versões antigas sem mods. Vai sem shader primeiro, para ver como ele se sai."),
        "RENDERER.OTHER" to listOf(
            "Depende da placa de vídeo. Nas Adreno, dos Snapdragon, começa pelo LTW. Nas Mali, dos MediaTek e de muitos Exynos, começa pelo MobileGlues. O GL4ES é o mais leve, mas só vai até a 1.21.4 e quase não aceita mods.",
            "Para a maioria dos celulares, MobileGlues é o mais compatível e LTW é o que junta FPS com Sodium. O Krypton Wrapper costuma ir bem com shaders, e o GL4ES em versões antigas."),
        "RENDERER.shader" to listOf("Como você falou de shader, vai de MobileGlues, ou de Krypton Wrapper se quiser mais FPS.", "Para shader, o MobileGlues é a aposta mais segura."),
        // ----- FPS -----
        "FPS.launcher" to listOf(
            "O Launcher não muda praticamente nada no FPS! Ele só prepara e abre o jogo, depois quem manda é o Minecraft. O que muda de verdade é a RAM que você aloca, o renderizador, os mods e o seu celular, principalmente a placa de vídeo.",
            "Não tem muito o que otimizar no Launcher em si, porque depois que o jogo abre ele quase não trabalha. O FPS vem do jogo: mods de otimização, distância de renderização, renderizador, memória e a placa de vídeo do celular.",
            "Se alguém te falou que um launcher dá mais FPS que outro, desconfia! Com o mesmo renderizador, a mesma RAM e os mesmos mods, a diferença é quase nada. O que pesa é a configuração do jogo e o seu celular."),
        "FPS.phones" to listOf(
            "É normal! Dois celulares do mesmo nível podem rodar bem diferente. O que mais muda é a placa de vídeo e o driver dela, porque o jogo passa por um renderizador, e cada placa se dá melhor com um.",
            "Isso depende mais do tipo do processador e da placa de vídeo do que do preço ou da força do celular. Às vezes um aparelho mais simples, com uma Adreno, roda melhor que um mais caro com outra placa. Testa outro renderizador antes de desistir."),
        "FPS.more" to listOf(
            "O que mais ajuda é o jogo, não o Launcher. Instala o ZALITH OPTIMIZED, em {download}, aba {dOpt}, diminui a distância de renderização, testa outro renderizador em {settings}, {graphics}, e baixa um pouco a {scale}.",
            "Vai nessa ordem: um modpack de otimização, tipo o ZALITH OPTIMIZED, depois distância de renderização menor, depois o renderizador certo para a sua placa de vídeo. E não coloca RAM demais, que isso atrapalha em vez de ajudar."),
        // ----- Discord -----
        "DISCORD.go" to listOf("Prontinho! Clica aqui na minha mão que eu te levo pro Discord!", "Tcharam! É só clicar no botão que você cai direto na comunidade.", "Aqui ó, na minha mão! Clica que eu abro o Discord pra você."),
        "DISCORD.after" to listOf("E se quiser mandar no Discord, é só clicar aqui na minha mão!", "Se preferir ajuda de gente de verdade, clica aqui que eu te levo pro Discord!", "Qualquer coisa, a galera do Discord te ajuda. É só clicar aqui!"),
        "DISCORD.no" to listOf("Tudo bem! Se mudar de ideia, é só me pedir.", "Sem problema, o convite continua de pé!"),
        // ----- packs de setas -----
        "PACKS.look" to listOf("Deixa eu procurar aqui nos seus packs...", "Espera aí que eu acho rapidinho!", "Tá, vou abrir os seus packs."),
        "PACKS.done" to listOf("Prontinho! Coloquei o pack %s.", "Achei! Agora as setas são do pack %s.", "Feito! Olha que lindo ficou o pack %s."),
        "PACKS.pick" to listOf("Aqui estão os seus packs! Toca no que você quiser.", "Olha, esses são os que você tem. Qual vai ser?"),
        "PACKS.many" to listOf("Achei mais de um parecido. Toca no que você quer!", "Hum, tem mais de um assim. Escolhe aí pra mim?"),
        "PACKS.picked" to listOf("Boa escolha! Já coloquei.", "Prontinho, ficou lindo!"),
        "PACKS.none" to listOf(
            "Você ainda não tem nenhum pack de setas salvo. Baixa um em {web}, na seção {arrowSite}, que ele já entra aplicado e fica guardado aqui.",
            "Ainda não tem nenhum pack aqui. Dá uma olhada em {web}, {arrowSite}. Baixando por lá ele fica salvo, e depois é só me pedir pelo nome."),
        "PACKS.missing" to listOf(
            "Poxa, não achei %s nos seus packs. Dá uma olhada se tem em {web}, na seção {arrowSite}: baixando por lá, ele já entra aplicado.",
            "Hum, %s você ainda não tem. Procura em {web}, {arrowSite}. Se não tiver lá, os packs que você já tem estão em {savedPacks}."),
        "PACKS.reset" to listOf("Pronto, voltei para as setas normais do Launcher. Os seus packs continuam salvos.", "Feito! Setas originais de volta, e os seus packs estão guardadinhos.")
    )

    override val ends = mapOf(
        "ELY.error" to listOf("", "Se continuar, me conta o que aparece no erro.", "Enquanto isso, dá para jogar com uma conta offline."),
        "WALL" to listOf("", "", "Depois me conta como ficou!"),
        "CONFIGS" to listOf("", "", "Assim você nunca perde o seu jeitinho de jogar."),
        "PRESETS" to listOf("", "", "Quero ver como ficou o seu!"),
        "LOGS.where" to listOf("Se não entender o que está escrito, manda o arquivo para uma IA como ChatGPT, Claude ou Grok, que ela te explica.", "Para descobrir o erro, compartilha com uma IA, tipo ChatGPT, Claude ou Grok, ou com a comunidade no Discord."),
        "LOGS.share" to listOf("Aí manda para uma IA, como ChatGPT, Claude ou Grok, e pede para ela te explicar o erro.", "Você pode mandar o arquivo para o ChatGPT, o Claude ou o Grok, eles leem e te falam o que aconteceu."),
        "LOGS.crash" to listOf("Manda para uma IA, como ChatGPT, Claude ou Grok, que ela acha o motivo para você.", "Aí é só mostrar o arquivo para o ChatGPT, o Claude ou o Grok e perguntar o que aconteceu."),
        "LOGS.clear" to listOf(""),
        "GAMELOG" to listOf("Aí manda para uma IA, como ChatGPT, Claude ou Grok, e pergunta por que o jogo fechou.", "Se não entender nada do que está lá, o ChatGPT, o Claude ou o Grok te explicam."),
        "ARROWS" to listOf("", "", "Só um detalhe: fora a seta normal, as outras só aparecem do Minecraft 1.21.9 para cima."),
        "RAM.phone" to listOf("Você muda em {settings}, aba {game}, {memory}.", "", "O lugar de mudar é {settings}, {game}, {memory}."),
        "RAM.all" to listOf("Muda em {settings}, aba {game}, {memory}.", "Mas se tiver muita coisa aberta, coloca menos."),
        "RAM.heavy" to listOf("Muda só nessa versão: {versions}, abre ela, {vConfig}.", ""),
        "RAM" to listOf("", "O lugar de mudar é {settings}, {game}, {memory}."),
        "RENDERER" to listOf(
            "Os bugs e o FPS mudam de um celular para outro, até com a mesma placa, então testa dois ou três no mesmo mundo. Troca em {settings}, {graphics}, {globalRenderer}.",
            "Não tem um melhor para todo mundo: compatibilidade, bugs e FPS variam. Testa e fica com o que rodar melhor no seu. É em {settings}, {graphics}, {globalRenderer}."),
        "FPS" to listOf("", "Se quiser, me fala qual é a sua placa de vídeo que eu te digo por qual renderizador começar.", "")
    )
}
