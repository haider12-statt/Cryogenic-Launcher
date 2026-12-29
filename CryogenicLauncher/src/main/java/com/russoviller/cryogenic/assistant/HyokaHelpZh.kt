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

internal object HelpZh : HelpText() {
    override val easy = listOf("啊，这个简单！", "交给我吧，我来告诉你。", "你看哦，是这样的。", "过来，我给你指路。", "这个我背得出来！", "走，我带你弄！")
    override val calm = listOf("哎呀，真烦人！", "别急，我们一起解决。", "唉，我懂，这种事最让人着急了。", "嗯，让我来帮你看看。", "好，我们一起看看怎么回事。")
    override val think = listOf("问得好！", "好，我们来说说。", "嗯，让我想想……", "大家都爱问我这个！", "我跟你说实话哦。")
    override val sweet = listOf("当然可以呀，亲爱的！", "你真有礼貌，我喜欢！你看。", "满满的爱心来帮你！", "放心，我来帮你。")
    override val kind = listOf("当然啦，我的小天使！", "别担心，亲爱的！", "放心，我来帮你。", "别急，很简单的，亲爱的！")
    override val anyPack = "大型整合包"
    override val yourGpu = "你手机的显卡是 %g。"
    override val comma = '.'
    override val gap = ""
    override val shares = mapOf(
        2 to Share("700 到 900 MB", null, 0.9f, 0.9f), 3 to Share("1 GB，最多 1.2", null, 1.2f, 1.2f), 4 to Share("1 到 1.5 GB", "2 GB", 1.5f, 2f), 6 to Share("2 到 2.5 GB", "3 GB", 2.5f, 3f),
        8 to Share("3 GB 左右", "4 GB，最多 4.5", 3.5f, 4.5f), 12 to Share("4 GB 左右", "6 到 8 GB", 5f, 8f), 24 to Share("4 到 6 GB", "8 到 10 GB", 6f, 10f)
    )
    override val ramMine = listOf("你的手机有 %n GB 内存，我会给游戏分 %r。", "我看了一下，你有 %n GB 内存，这样的话 %r 就够游戏用了。", "你的手机是 %n GB 内存，最合适的是 %r。")
    override val ramPhone = listOf("%n GB 内存的手机，我会给游戏分 %r。", "有 %n GB 内存的话，最合适的是 %r。", "%n GB 的手机，分 %r 又好又稳。")

    override val lines = mapOf(
        "ELY.error" to listOf(
            "Ely.by 登录出错，差不多就两种原因：他们的网站出问题了，这很常见，或者你的账号有问题。想知道是哪一种，就用浏览器打开 Ely.by 的网站登录试试。那边也出错，就不是启动器的问题。那边能登录，就等几分钟，再到{accounts}里试一次。",
            "Ely.by 的网站经常有小毛病，所以不一定是你的错。不过也检查一下账号：邮箱或昵称和密码要跟他们网站上的一样，而且账号要先用邮件确认过。都没问题的话，等一会儿再试就好。",
            "可能是 Ely.by 的网站挂了，它有点小脾气，也可能是你的账号有问题。你可以这样测试：打开他们的网站，在那里登录。那边也出错？那改启动器也没用，只能在网站上解决，或者等它恢复。",
            "Ely.by 不稳定的时候，很多人都会遇到这个。启动器只是去问网站你的登录对不对，网站没有好好回答的话，密码对了也会出错。先在他们的网站登录试试，能进去的话，再回来试一次。"),
        "ELY.password" to listOf(
            "如果提示密码或邮箱不对，一般就是账号的问题。用同样的信息在 Ely.by 的网站登录试试：那边也不行，就在网站上重设密码，再用新的登录。如果是新账号，要先点他们发来的邮件确认。",
            "这种情况我会先检查账号。启动器用的登录信息和 Ely.by 网站是一样的，同一个邮箱或昵称。网站上能登录吗？能的话，可能是他们的网站出了问题，等一下再试。不能的话，就在那边重设密码。"),
        "ELY.code" to listOf(
            "如果你的账号开了两步验证，启动器会要一个 6 位数的验证码，在你的验证器应用里。它每 30 秒换一次，所以要快点输入。如果一直不对，看看手机时间是不是自动设置，验证码是跟着时间走的。",
            "这个验证码来自你绑定在 Ely.by 账号上的验证器应用，不是启动器给的。它是 6 位数，一直在变。把手机的日期和时间设成自动，再用一个新的验证码试试。还是不行的话，可能是他们的网站有问题。"),
        "ELY.down" to listOf(
            "Ely.by 的网站挂了的时候，启动器也没办法，因为登录要靠它来确认。只能等它恢复。这段时间可以用离线账号玩：{accounts}，{addAccount}。",
            "嗯，Ely.by 就是这样，网站有时候会消失一下。这不是你的错，也不是启动器的错。等一会儿再试，或者先在{accounts}里用离线账号。"),
        "ELY.how" to listOf(
            "点左侧菜单的{accounts}，再点{addAccount}，选{elyLogin}。然后用跟他们网站一样的邮箱或昵称和密码就行。还没有账号的话，先去 Ely.by 的网站注册一个。",
            "在左侧菜单打开{accounts}，然后点{addAccount}和{elyLogin}。登录信息和 Ely.by 网站完全一样。如果出错，先去网站上试试，因为有时候问题在那边。"),
        "WALL.wide" to listOf(
            "想换主页的 16 比 9 背景：在{home}找到那张大卡片，上面有个图片图标，点它，再点{pickWall}。照片、动图、视频都可以，从相册里选。",
            "在{home}，那张横着的主卡片上有个小小的图片按钮。点它，选{pickWall}，挑你喜欢的照片、动图或视频。想换回原来的，就点{useDefault}。"),
        "WALL.tall" to listOf(
            "9 比 16 的背景就是{home}里那个竖着的框。点它上面角落的图片图标，再点{pickWall}。照片、动图、视频都行，本来就是竖图的话会更好看。",
            "{home}里有个竖着的框，上面写着 9 比 16。它的角落有个图片图标：点一下，选{pickWall}就好了。它的透明度是单独的，也在同一个小窗口里。"),
        "WALL.both" to listOf(
            "两个都在{home}，各有各的图片图标。横着的大卡片换 16 比 9，竖着的框换 9 比 16。点你想换的那个图标，再点{pickWall}。",
            "两个方法是一样的：在{home}，点大卡片的图片图标换 16 比 9，或者点竖框的图标换 9 比 16，然后选{pickWall}。它们互不影响。"),
        "WALL.launcher" to listOf(
            "整个启动器的背景在{settings}的{launcher}标签页。打开{wall}，点{launcherBg}，然后选视频、动图或照片。同一个窗口还能调透明度、模糊和视频音量。",
            "点左侧菜单的{settings}，进{launcher}标签页，打开{wall}，再点{launcherBg}，从相册里随便挑。看腻了的话，旁边就有{reset}。"),
        "WALL.all" to listOf(
            "启动器有三个分开的背景。16 比 9 是{home}的大卡片，9 比 16 是那个竖着的框：两个都是点图片图标，再点{pickWall}。整个启动器的背景在{settings}，{launcher}标签页，{wall}。",
            "看你想换哪一个！{home}的横卡片或竖框，点它们各自的图片图标，选{pickWall}。最后面那层大背景，就去{settings}，{launcher}标签页，{wall}，{launcherBg}。"),
        "CONFIGS.save" to listOf(
            "在{home}往下滑到最下面的{extras}卡片，点{saveSettings}。起个名字，勾上想一起保存的按键布局，再点{configSave}。渲染器、驱动、内存、主题、按键什么的都会保存，只有壁纸不会。",
            "去{home}，最下面有{extras}卡片。打开{saveSettings}，写个名字，比如对战模式，再点{configSave}。可以存好几个，想换就换。"),
        "CONFIGS.export" to listOf(
            "在{home}往下滑到{extras}，打开{saveSettings}。在列表里选一个已经保存的，再点{configExport}。手机会问你文件放在哪里，然后发给另一台手机就行。",
            "要先有一个保存好的设置。在{home}最下面的{extras}里打开{saveSettings}，点你想要的那个，再点{configExport}。它会生成一个文件，可以当备份，也可以带到别的手机。"),
        "CONFIGS.import" to listOf(
            "在{home}往下滑到{extras}，打开{saveSettings}，点{configImport}。选好文件以后，别忘了点{configApply}，不然它只会留在列表里。",
            "和保存是同一个地方：{home}，{extras}卡片，{saveSettings}。点{configImport}，选你下载或收到的文件，最后点{configApply}。"),
        "CONFIGS.apply" to listOf(
            "在{home}的{extras}里打开{saveSettings}，点你想要的设置，再点{configApply}。有些东西，比如语言，要重新打开启动器才会变。",
            "打开{home}里{extras}的{saveSettings}，从列表选一个，点{configApply}。这样一切就回到你保存时的样子了。"),
        "PRESETS.save" to listOf(
            "预设保存的是你的外观：主题和四张壁纸。在{home}往下滑到{extras}，打开{presets}，起个名字，再点{presetSave}。",
            "先把启动器弄成你喜欢的样子，然后去{home}最下面的{extras}，打开{presets}，起个名字，点{presetSave}。以后点一下就能换外观。"),
        "PRESETS.export" to listOf(
            "在{home}往下滑到{extras}，打开{presets}。点你想要的预设，再点{presetExport}。手机会问放在哪里，文件里面带着主题和壁纸，还可以发给朋友。",
            "打开{home}的{extras}卡片里的{presets}，从列表选你的，点{presetExport}。一个文件就装下整个外观，想发给谁都行。"),
        "PRESETS.import" to listOf(
            "在{home}的{extras}里打开{presets}，点{presetImport}。选好文件以后再点{presetApply}，因为导入只是把它放进列表。",
            "很快的：{home}，{extras}卡片，{presets}，{presetImport}。在手机里选文件，看看预览，喜欢就点{presetApply}。"),
        "PRESETS.apply" to listOf(
            "在{home}的{extras}里打开{presets}，点一个看看预览，再点{presetApply}。",
            "打开{home}最下面{extras}里的{presets}。点你想要的，看好预览，再按{presetApply}。"),
        "LOGS.where" to listOf(
            "{home}的最下面有个{extras}卡片，在里面往下滑，就能找到{launcherLogs}。点一个就能看，用{share}发出去。如果是启动器自己关掉的，就看{crashLogs}。",
            "启动器的日志在{home}。往下滑到{extras}卡片，再把卡片滑到底，打开{launcherLogs}。列表最上面的就是最新的，崩溃的有单独的标签页，叫{crashLogs}。",
            "去{home}，在最下面找到{extras}。里面往下滑一点就是{launcherLogs}。在那里可以看、分享或下载任何一个，崩溃的在{crashLogs}里。"),
        "LOGS.share" to listOf(
            "去{home}，在最下面找{extras}，把这个卡片滑到底，打开{launcherLogs}。点出问题那个时间的日志，最新的在最上面，然后按{share}。",
            "在{home}往下找到{extras}，把卡片滑到底，打开{launcherLogs}。选列表里第一个，就是最新的，再点{share}。如果启动器是自己关掉的，就选{crashLogs}里的。",
            "是这样的：{home}，往下滑到{extras}，再滑到{launcherLogs}打开。点出问题那个时间的日志，再点{share}。想要文件的话，旁边就有{saveLog}。"),
        "LOGS.crash" to listOf(
            "启动器自己关掉的时候，会把原因记下来。重新打开它，在{home}往下找到{extras}，滑到{launcherLogs}，进入{crashLogs}。选列表里第一个，点{share}。",
            "原因就写在崩溃日志里。{home}，最下面的{extras}，{launcherLogs}，{crashLogs}标签页。最新的在最上面：点它，再点{share}。"),
        "LOGS.clear" to listOf(
            "在{home}的{extras}里打开{launcherLogs}，点{clearLogs}。它会一次全部删掉，只留下正在写的那个。",
            "打开{home}的{extras}卡片里的{launcherLogs}，点{clearLogs}。不过要先把需要的分享出去再删哦。"),
        "GAMELOG.share" to listOf(
            "游戏的日志是另外一个！它在{versions}：打开出问题的那个版本，进{overview}，点{shareLog}。",
            "要找我的世界的日志，就点左侧菜单的{versions}，打开那个版本，在{overview}标签页用{shareLog}。它保存的是你上次玩的那一次。"),
        "ARROWS.site" to listOf(
            "最简单的是在这里直接用 RussoViller 的网站：左侧菜单的{web}，{arrowSite}那一栏。选好主题包下载，下完以后光标会自动换上，而且主题包会保存在这里，想换随时可以换。",
            "打开左侧菜单的{web}，进{arrowSite}。在那里下载就什么都不用管了，启动器会自动应用，还会帮你存好。以后叫一声名字，我就帮你换！",
            "去{web}，{arrowSite}，喜欢哪个就下载哪个。它会马上生效，不用自己打开文件。要是你已经存了主题包，说出它的名字，我来帮你换上。"),
        "ARROWS.zip" to listOf(
            "如果你已经有压缩包，就去{settings}的{touch}标签页，打开{mouseStyle}，点{importArrows}。启动器会自己认出每个光标，少了哪个也会让你来选。",
            "压缩包在手机里的话：{settings}，{touch}，{mouseStyle}，{importArrows}。不过如果是 RussoViller 的主题包，在{web}里下载更方便，下完直接就换上了。"),
        "ARROWS.saved" to listOf(
            "从网站下载或者导入的主题包都会保存。它们在{settings}的{touch}标签页，{mouseStyle}里的{savedPacks}按钮。或者你告诉我名字，我亲自帮你换！",
            "你的主题包在{settings}的{touch}标签页，{mouseStyle}里面的{savedPacks}。不过不用跑那么远：跟我说名字，我在这里帮你找。"),
        "RAM.all" to listOf(
            "大概是这样：2 GB 的手机分 700 到 900 MB，3 GB 分 1 GB，4 GB 最多 1.5，6 GB 分 2 左右，8 GB 分 3 左右，12 GB 分 4 左右，16 GB 以上分 4 到 6。只有大型整合包才需要更多。",
            "给你看我的小抄！2 GB 的手机，给游戏不到 1 GB。4 GB 的，1 到 1.5。6 GB 的，2 到 2.5。8 GB 的，3 左右。12 GB 的，4 左右。16 GB 以上，4 到 6，整合包很大的话再多一点。"),
        "RAM.why" to listOf(
            "看起来不多，但是分太多反而更糟：安卓没有内存可用，就会把游戏关掉。",
            "剩下的不是浪费哦，安卓系统、显卡和 Java 自己也要用剩下的内存。",
            "还要看真正空闲的有多少：开着很多应用的话，就少分一点，或者先把它们关掉。"),
        "RAM.free" to listOf(
            "现在大概还有 %f GB 空闲，游戏只能用剩下的部分。要超过这个数，就先把别的应用关掉。",
            "这会儿大概有 %f GB 空闲，是开着我房间的时候。拿这个当参考：超过空闲的内存，安卓就会关掉游戏。",
            "如果游戏突然自己关掉，就调低一点。分太多比分太少还糟。"),
        "RAM.atm" to listOf(
            "%p 超级大，有好几百个模组。做 All the Mods 系列的人说，光游戏就要 8 到 12 GB，而且说的还是电脑。",
            "哎呀，%p 可不是闹着玩的！这个系列的作者说，光我的世界就至少要 8 GB。"),
        "RAM.pack" to listOf(
            "玩%p可以多分一点，不过要小心。ATM10、ATM11、RLCraft、Better MC、GT New Horizons 都很吃内存。",
            "玩%p就不一样了，因为要同时加载很多模组。可以调高内存，但是别太过分。"),
        "RAM.yes" to listOf(
            "%n GB 的手机可以试试 %h。先把别的应用都关掉，再一点一点试。",
            "你这个情况，%n GB 的话，我会分 %h。要是自己关掉了，就调低一点。"),
        "RAM.tight" to listOf(
            "%n GB 就很勉强了。把应用全关掉，试试 %h，不过玩到一半可能会关掉，所以先备份世界。",
            "%n GB 有点紧哦。我最多敢分 %h，后台什么都不能开。"),
        "RAM.no" to listOf(
            "%n GB 的手机我连试都不会试，因为安卓就没有内存可用了。玩轻一点的整合包吧，比如 ZALITH OPTIMIZED，会开心得多。",
            "说实话，%n GB 跑不动。还没到菜单就会关掉，或者卡得不行。轻一点的整合包在你那里会顺很多。"),
        "RAM.fine" to listOf(
            "可以呀！%n GB 的手机分 %w GB 没问题。普通玩的话，%r 一般就够了。",
            "%w GB 对 %n GB 的手机来说刚刚好。只有大型整合包才需要再高。"),
        "RAM.edge" to listOf(
            "可以，但是有点多。%n GB 的手机分 %w GB，只有玩大型整合包、关掉别的应用的时候才值得。普通玩的话，%r 就好。",
            "%w GB 对 %n GB 的手机来说已经接近上限了。不是大型整合包的话，%r 会更顺，因为安卓也有内存可用。"),
        "RAM.much" to listOf(
            "千万别！%n GB 的手机分 %w GB 太多了，安卓会把游戏关掉，免得整个手机卡死。分 %r 就好。",
            "%n GB 的内存分 %w GB 太夸张了。游戏不会变快，还可能自己关掉。分 %r，反而更顺。"),
        "RENDERER.ADRENO" to listOf(
            "骁龙手机的 Adreno 显卡选择最多。想要帧率，又要用 Sodium 这样的模组，就从 LTW 开始，支持 1.17 以上的版本。玩光影和大型整合包，用 MobileGlues 或者 Krypton Wrapper。Turnip 驱动和 Zink 也是为它准备的，不过很看具体型号。",
            "有 Adreno 就很幸福了。我会先试 LTW，帧率好；有模组或光影出问题，再换 MobileGlues。没有模组的老版本，GL4ES 飞快。Zink 要配对驱动才行，没有的话一般会闪退。"),
        "RENDERER.MALI" to listOf(
            "联发科和很多三星猎户座手机用的 Mali 显卡比较挑剔。我会先用 MobileGlues，它最兼容，再试试 LTW 看能不能提高帧率。重的光影可能会花屏或者闪退，要看手机的驱动。Turnip 不适合它，那个只给 Adreno 用。",
            "Mali 的话，先用 MobileGlues，第二选 LTW。没有模组的老版本，GL4ES 也不错。Zink 在它上面限制很多，有些老版本还打不开，所以我就不推荐了。"),
        "RENDERER.XCLIPSE" to listOf(
            "新款三星猎户座用的 Xclipse 显卡测试的人比较少，所以问题差别很大。先用最兼容的 MobileGlues，再和 LTW 比一比。",
            "这个和别的不一样，很少有人在上面测试。我会用 MobileGlues，想要更高帧率就换 LTW。Turnip 用不了，那个只给 Adreno 用。"),
        "RENDERER.POWERVR" to listOf(
            "PowerVR 显卡一般在比较入门的手机上。新版本试试 MobileGlues 和 LTW，老版本用很轻的 GL4ES。重的光影就别开了。",
            "PowerVR 的话，我会从 LTW 或 MobileGlues 开始，GL4ES 留给没有模组的老版本。先别开光影，看看跑得怎么样。"),
        "RENDERER.OTHER" to listOf(
            "要看显卡。骁龙手机的 Adreno 先用 LTW，联发科和很多三星猎户座的 Mali 先用 MobileGlues。GL4ES 最轻，但是只支持到 1.21.4，而且几乎不能用模组。",
            "对大多数手机来说，MobileGlues 最兼容，LTW 能兼顾帧率和 Sodium。Krypton Wrapper 玩光影一般不错，GL4ES 适合老版本。"),
        "RENDERER.shader" to listOf("你提到了光影，那就用 MobileGlues，想要更高帧率就用 Krypton Wrapper。", "玩光影的话，MobileGlues 最保险。"),
        "FPS.launcher" to listOf(
            "启动器对帧率几乎没有影响！它只负责准备和打开游戏，之后就全看我的世界了。真正有影响的是你分的内存、渲染器、模组，还有你的手机，特别是显卡。",
            "启动器本身没什么好优化的，因为游戏打开以后它几乎不工作。帧率看的是游戏：优化模组、渲染距离、渲染器、内存，还有手机的显卡。",
            "要是有人说这个启动器比那个帧率高，你就要小心了！渲染器、内存和模组都一样的话，差别几乎没有。关键是游戏的设置和你的手机。"),
        "FPS.phones" to listOf(
            "这很正常！同一个档次的两台手机，跑起来也可能差很多。差别最大的是显卡和它的驱动，因为游戏要经过渲染器，每种显卡合得来的渲染器都不一样。",
            "这更看处理器和显卡的类型，而不是手机的价格或性能。有时候便宜一点、用 Adreno 的手机，比更贵的别的显卡还顺。先换个渲染器试试再说。"),
        "FPS.more" to listOf(
            "最有用的是调游戏，不是启动器。在{download}的{dOpt}标签页安装 ZALITH OPTIMIZED，降低渲染距离，在{settings}的{graphics}里换个渲染器试试，再把{scale}调低一点。",
            "按这个顺序来：先装优化整合包，比如 ZALITH OPTIMIZED，然后降低渲染距离，再选适合你显卡的渲染器。内存别分太多，那样反而更卡。"),
        "DISCORD.go" to listOf("好啦！点我手上的按钮，我带你去 Discord！", "当当！点一下按钮，就能直接进社区啦。", "在这里，在我手上！点一下，我帮你打开 Discord。"),
        "DISCORD.after" to listOf("想发到 Discord 的话，点我手上的按钮就行！", "想找真人帮忙的话，点这里，我带你去 Discord！", "有什么事，Discord 里的大家都会帮你。点这里就好！"),
        "DISCORD.no" to listOf("没关系！改变主意了就跟我说。", "没问题，邀请一直有效哦！"),
        "PACKS.look" to listOf("让我在你的主题包里找找……", "等一下，我很快就能找到！", "好，我打开你的主题包。"),
        "PACKS.done" to listOf("好啦！%s的光标换上了。", "找到了！现在的光标是%s。", "搞定！你看%s的光标多好看。"),
        "PACKS.pick" to listOf("这些就是你的主题包！点你想要的。", "你看，这些是你有的。要哪一个呢？"),
        "PACKS.many" to listOf("我找到了好几个差不多的。点你想要的那个！", "嗯，不止一个呢。你来选好不好？"),
        "PACKS.picked" to listOf("好眼光！已经换上了。", "好啦，真好看！"),
        "PACKS.none" to listOf(
            "你还没有保存过光标主题包。去{web}的{arrowSite}下载一个吧，下完马上就会换上，还会存在这里。",
            "这里还没有主题包。去{web}的{arrowSite}看看吧。在那里下载会自动保存，以后跟我说名字就行。"),
        "PACKS.missing" to listOf(
            "哎呀，你的主题包里没有%s。看看{web}的{arrowSite}里有没有：在那里下载，马上就会换上。",
            "嗯，你还没有%s。去{web}的{arrowSite}找找。那边也没有的话，你已经有的都在{savedPacks}里。"),
        "PACKS.reset" to listOf("好了，换回启动器原来的光标了。你的主题包都还在。", "搞定！原来的光标回来了，你的主题包也好好的。")
    )

    override val ends = mapOf(
        "ELY.error" to listOf("", "要是一直这样，告诉我错误里写了什么。", "这段时间可以先用离线账号玩。"),
        "WALL" to listOf("", "", "弄好了告诉我怎么样！"),
        "CONFIGS" to listOf("", "", "这样你的玩法就永远不会丢啦。"),
        "PRESETS" to listOf("", "", "我想看看你的是什么样子！"),
        "LOGS.where" to listOf("看不懂里面写的什么，就把文件发给 ChatGPT、Claude 或 Grok 这样的人工智能，它会给你解释。", "想知道是什么错误，可以分享给 ChatGPT、Claude 或 Grok 这样的人工智能，或者发到 Discord 社区。"),
        "LOGS.share" to listOf("然后发给 ChatGPT、Claude 或 Grok 这样的人工智能，让它给你解释错误。", "你可以把文件发给 ChatGPT、Claude 或 Grok，它们看完会告诉你发生了什么。"),
        "LOGS.crash" to listOf("发给 ChatGPT、Claude 或 Grok 这样的人工智能，它会帮你找到原因。", "然后把文件给 ChatGPT、Claude 或 Grok 看，问问发生了什么。"),
        "LOGS.clear" to listOf(""),
        "GAMELOG" to listOf("然后发给 ChatGPT、Claude 或 Grok 这样的人工智能，问问游戏为什么关掉了。", "里面看不懂的话，ChatGPT、Claude 或 Grok 都能给你解释。"),
        "ARROWS" to listOf("", "", "有个小细节：除了普通箭头，其他光标要 1.21.9 以上的版本才会出现。"),
        "RAM.phone" to listOf("在{settings}的{game}标签页，{memory}里改。", "", "要改的话，去{settings}，{game}，{memory}。"),
        "RAM.all" to listOf("在{settings}的{game}标签页，{memory}里改。", "不过开着很多应用的话，就少分一点。"),
        "RAM.heavy" to listOf("只给那个版本改就好：{versions}，打开它，{vConfig}。", ""),
        "RAM" to listOf("", "要改的话，去{settings}，{game}，{memory}。"),
        "RENDERER" to listOf(
            "每台手机的问题和帧率都不一样，显卡相同也一样，所以在同一个世界里试两三个。在{settings}的{graphics}里，{globalRenderer}。",
            "没有适合所有人的：兼容性、问题和帧率都不同。试一试，用在你手机上最顺的。在{settings}，{graphics}，{globalRenderer}。"),
        "FPS" to listOf("", "想的话，告诉我你的显卡，我告诉你先用哪个渲染器。", "")
    )
}
