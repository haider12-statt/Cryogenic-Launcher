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
 * O guia do Launcher em chinês: para cada assunto de [LauncherGuide], os trechos que a pessoa costuma escrever e a explicação. Os
 * nomes entre chaves são os botões: saem dos textos do próprio Launcher, então ficam iguais aos da tela no simplificado e no
 * tradicional.
 */
internal object LauncherGuideZh {
    class Entry(keys: String, val text: String) { val keys = keys.split(',').map { it.trim() }.filter { it.isNotEmpty() } }

    /** Como a tela chama cada coisa. */
    val labels: Map<String, Int> = mapOf(
        "home" to R.string.cryo_nav_home, "versions" to R.string.cryo_nav_versions, "download" to R.string.cryo_nav_download, "accounts" to R.string.cryo_nav_accounts,
        "settings" to R.string.cryo_nav_settings, "web" to R.string.cryo_nav_webpage, "donate" to R.string.cryo_nav_donate, "cryomods" to R.string.cryo_cmods_title,
        "live" to R.string.cryo_nav_live, "delchunk" to R.string.cryo_nav_chunks, "chunkbase" to R.string.cryo_nav_chunkbase, "files" to R.string.cryo_nav_files,
        "look" to R.string.settings_tab_launcher, "game" to R.string.settings_tab_game, "launcher" to R.string.settings_tab_launcher_extras, "graphics" to R.string.settings_tab_renderer,
        "touch" to R.string.settings_tab_control, "gamepad" to R.string.settings_tab_gamepad, "hud" to R.string.settings_tab_control_manage, "java" to R.string.settings_tab_java_manage,
        "about" to R.string.settings_tab_info_about,
        "dMinecraft" to R.string.download_category_game, "dOpt" to R.string.cryo_download_category_optimization, "dMods" to R.string.download_category_mod, "dShaders" to R.string.download_category_shaders,
        "dPacks" to R.string.download_category_modpack, "dRes" to R.string.download_category_resource_pack, "dSchem" to R.string.cryo_schem_title, "dSaves" to R.string.download_category_saves,
        "dFav" to R.string.download_category_favorites, "dId" to R.string.download_category_by_id,
        "wall" to R.string.cryo_tab_appearance, "savedWalls" to R.string.cryo_saved_wallpapers, "launcherBg" to R.string.settings_launcher_background_title, "reset" to R.string.generic_reset, "pickWall" to R.string.cryo_fm_wallpaper_pick,
        "useDefault" to R.string.cryo_hero_wallpaper_restore, "themes" to R.string.cryo_theme_studio_title, "applyTheme" to R.string.cryo_theme_apply, "liquid" to R.string.cryo_ui2_setting_title,
        "glow" to R.string.cryo_cat_glow, "transitions" to R.string.cryo_cat_transitions, "rest" to R.string.cryo_idle_title, "extras" to R.string.cryo_extras_title,
        "presets" to R.string.cryo_presets_title, "saveSettings" to R.string.cryo_configs_title, "language" to R.string.settings_launcher_language,
        "launcherFull" to R.string.settings_launcher_full_screen_title, "gameFull" to R.string.settings_renderer_full_screen_title, "discordShow" to R.string.cryo_discord_title,
        "cfKey" to R.string.cryo_cf_key_title, "launcherLogs" to R.string.cryo_logs_title, "memory" to R.string.settings_game_java_memory_title, "vConfig" to R.string.versions_settings_config,
        "globalRenderer" to R.string.settings_renderer_global_renderer_title, "renderer" to R.string.versions_config_renderer, "vulkan" to R.string.settings_renderer_global_vulkan_driver_title,
        "scale" to R.string.settings_renderer_resolution_scale_title, "maxRate" to R.string.cryo_settings_max_refresh_title, "autoJava" to R.string.settings_game_auto_pick_java_runtime_title,
        "jvmArgs" to R.string.settings_game_jvm_args_title, "overview" to R.string.versions_settings_overview, "shareLog" to R.string.cryo_ov_log_desc, "crashFolder" to R.string.versions_overview_crash_report_folder,
        "editHud" to R.string.control_manage_info_edit, "create" to R.string.control_manage_create_new, "general" to R.string.cryo_gamepad_page_general, "mapping" to R.string.cryo_gamepad_page_mapping,
        "test" to R.string.cryo_gamepad_page_test, "gyro" to R.string.settings_control_gyroscope_title, "gestures" to R.string.cryo_touch_play_title, "install" to R.string.download_install,
        "import" to R.string.generic_import, "importPack" to R.string.import_modpack, "exportPack" to R.string.versions_export, "vMods" to R.string.cryo_page_mods_title, "vShaders" to R.string.cryo_page_shaders_title,
        "vRes" to R.string.cryo_page_resource_title, "vSaves" to R.string.cryo_page_saves_title, "vServers" to R.string.cryo_page_servers_title, "vShots" to R.string.cryo_page_screens_title,
        "deleteVersion" to R.string.versions_manage_delete_version, "modify" to R.string.versions_modify_version, "startModify" to R.string.versions_modify_start, "addAccount" to R.string.account_add_new_account,
        "account" to R.string.cryo_home_account, "skins" to R.string.cryo_home_skins, "autoJoin" to R.string.versions_config_auto_join_server_ip_title, "launcherMods" to R.string.cryo_cmods_launcher_mods,
        "quick" to R.string.cryo_home_quick_settings, "play" to R.string.cryo_home_play
    )

    /** a chave de fechar também leva barra: o Java do PC aceita sem, o Android recusa a expressão inteira */
    private val slot = Regex("\\{(\\w+)\\}")

    /** Troca {nome} pelo texto do botão. */
    fun fill(text: String, label: (Int) -> String): String = slot.replace(text) { m -> labels[m.groupValues[1]]?.let { "「" + label(it) + "」" } ?: m.value }

    val entries: Map<String, Entry> = mapOf(
        "wallpaper" to Entry("壁纸,背景,桌布,背景图,背景视频,换背景",
            "更换启动器背景：在{home}往下滑，打开{wall}卡片，再点{launcherBg}，然后从相册里选视频、GIF或图片就行。同一个窗口里还能调界面透明度、模糊和视频音量，点{reset}可以恢复默认背景。旁边的{savedWalls}保存着你用过的所有壁纸。"),
        "hero" to Entry("主页壁纸,首页壁纸,主页卡片,首页卡片,主卡片,主页背景,首页背景",
            "主页大卡片的壁纸和启动器背景是分开的：在{home}点卡片上的图片图标，再选{pickWall}。{useDefault}和透明度也在那里。长按卡片，就能看到用过的壁纸。点两个小箭头，它就和版本卡片左右换位置。竖版 9:16 的也一样。"),
        "theme" to Entry("主题,配色,颜色,换色,渐变,自定义颜色",
            "更换启动器颜色：在{home}往下滑，打开{themes}卡片。里面有现成的主题，也能自定义颜色，还能调饱和度、对比度和渐变，最后点{applyTheme}。"),
        "liquid" to Entry("液态玻璃,玻璃效果,liquid glass,毛玻璃",
            "{liquid}在{settings}的{launcher}标签页里。可以开关它，选择开启和关闭时的波浪效果，也能跳过过场动画。"),
        "glow" to Entry("发光,光晕,霓虹,边框发光",
            "发光和霓虹动画在{home}的{wall}卡片里，找到{glow}：可以开启，并调整等级、强度和霓虹的粗细。"),
        "transitions" to Entry("切换动画,转场,过渡动画,动画速度,关闭动画",
            "界面切换动画在{home}的{wall}卡片里，找到{transitions}：可以改风格、强度、速度，也可以关掉。"),
        "rest" to Entry("闲置,休息模式,待机,只显示壁纸,小眼睛",
            "{rest}会隐藏界面，只留下壁纸。点屏幕上方的眼睛按钮就能进入；自动进入的时间在{settings}的{launcher}标签页里设置。"),
        "presets" to Entry("预设,保存主题,保存外观,.cryo",
            "{presets}可以把主题和壁纸一起保存：在{home}的{extras}卡片里点{presets}，就能保存现在的外观、一键应用，还能用 .cryo 文件导入导出。"),
        "configs" to Entry("保存设置,备份设置,导出设置,导入设置,cryoconf",
            "想保存自己的设置（渲染器、驱动、内存、HUD）：{home}，{extras}卡片，{saveSettings}。可以存好几份，一键应用，也能导出成 .cryoconf。"),
        "language" to Entry("语言,换语言,改成中文,改成英文,简体,繁体",
            "启动器的语言在{settings}的{look}标签页，第一项{language}就是。"),
        "fullscreen" to Entry("全屏,导航栏,刘海,状态栏",
            "启动器全屏在{settings}的{look}标签页，选项叫{launcherFull}；游戏全屏在{graphics}标签页，选项叫{gameFull}。"),
        "discord" to Entry("discord,游戏状态",
            "想在 Discord 上显示正在玩什么：{settings}，{look}标签页，Discord，打开{discordShow}。"),
        "curseforge" to Entry("api密钥,api 密钥,curseforge密钥,密钥",
            "CurseForge 的 API 密钥不是必须的，在{settings}的{look}标签页，{cfKey}那张卡片里填写。"),
        "logs" to Entry("启动器日志,启动器闪退,启动器崩溃,启动器自己关",
            "启动器的日志在{home}的{extras}卡片里，点{launcherLogs}：有普通日志和崩溃日志，可以查看、分享或下载。"),
        "ram" to Entry("内存,运存,ram,分配内存,内存不足",
            "游戏内存在{settings}的{game}标签页，{memory}。只想改某个版本：{versions}，打开那个版本，{vConfig}。别全部分给游戏，要给安卓系统留一些，不然游戏会自己退出。"),
        "renderer" to Entry("渲染器,渲染,opengl,vulkanmod,哪个渲染,换渲染",
            "启动器自带的渲染器有 MobileGlues、LTW、Krypton Wrapper 和 GL4ES。GL4ES 帧率最高，但因为它的 OpenGL 比较旧，和模组的兼容性很差。LTW 是帧率和常用模组（比如 Sodium）兼顾得最好的选择。Krypton Wrapper 和 LTW 差不多，不过光影通常跑得更好，要看手机的显卡。MobileGlues 的帧率也不错，对模组、画面类模组和写实光影的兼容性强得多，只是帧率可能比其他几个低一点。另外还有 Zink、Mesa 和 MobileGL，它们更偏向高级用户。切换方法：{settings}，{graphics}标签页，{globalRenderer}。只改一个版本：{versions}，打开那个版本，{vConfig}，{renderer}。"),
        "gl4es" to Entry("gl4es",
            "GL4ES 是帧率最高的渲染器，但它的 OpenGL 比较旧，和模组的兼容性很差，在启动器里最高只支持到 Minecraft 1.21.4。如果你用 Sodium 这类模组，更推荐 LTW、Krypton Wrapper 或 MobileGlues。"),
        "ltw" to Entry("ltw",
            "LTW 是帧率和常用模组（比如 Sodium）兼顾得最好的选择，支持 Minecraft 1.17 及以上。如果你更看重光影，Krypton Wrapper 或 MobileGlues 通常表现更好。"),
        "krypton" to Entry("krypton",
            "Krypton Wrapper 和 LTW 差不多：帧率不错，也兼容 Sodium 这样的常用模组。区别是它对光影的兼容性通常更好，要看你手机的显卡。"),
        "mobileglues" to Entry("mobileglues,mobile glues",
            "想要不错的帧率，又想要更强的兼容性，MobileGlues 很合适：它能跑更多模组、画面类模组和写实光影。代价是帧率可能比 LTW、Krypton Wrapper 和 GL4ES 低。"),
        "rendershader" to Entry("光影渲染器,光影用什么渲染,渲染器光影,光影用哪个渲染,跑光影",
            "想用光影的话，兼容性最好的渲染器是 MobileGlues，写实光影尤其明显。Krypton Wrapper 也不错，要看手机的显卡，帧率可能还更高。"),
        "zinkmesa" to Entry("zink,mesa,freedreno",
            "Zink 和 Mesa 比较高级，其实我也不太懂它们的原理。我只知道它们是给骁龙处理器的 Adreno 显卡用的，而且该用哪个版本要看你是哪一款 Adreno。比如 Mesa 25.1.1 插件只支持 Adreno 750 及以下。"),
        "mobilegl" to Entry("mobilegl,mobile gl",
            "MobileGL 是比较高级的选项，我还不了解它是怎么工作的，就不乱说了。在我了解的几个里面，要帧率我选 LTW，要兼容性我选 MobileGlues。"),
        "renderdistance" to Entry("渲染距离,视距,可见区块",
            "渲染距离要在游戏里面改：选项，视频设置，渲染距离。数值越小，帧率越高。"),
        "driver" to Entry("驱动,turnip,vulkan驱动,vulkan 驱动",
            "Vulkan 驱动在{settings}的{graphics}标签页，{vulkan}。它是给 Adreno 显卡（骁龙）的手机用的，其他手机用系统驱动就好。"),
        "resolution" to Entry("分辨率,画面模糊,画面糊,清晰度",
            "游戏分辨率在{settings}的{graphics}标签页，{scale}。稍微调低一点帧率会更高，调到百分之百最清晰。"),
        "fps" to Entry("帧率,帧数,fps,卡顿,很卡,好卡,太卡,卡死,掉帧,流畅,优化,性能,延迟高",
            "想提高帧率，最好的办法是安装 ZALITH OPTIMIZED：{download}，{dOpt}标签页（你跟我说一声，我也可以帮你装）。另外在{settings}的{graphics}标签页，把{scale}调低，打开{maxRate}，再在游戏里把渲染距离调小。"),
        "refresh" to Entry("刷新率,120hz,144hz,90hz,高刷",
            "想在游戏里用屏幕的最高刷新率：{settings}，{graphics}标签页，{maxRate}。"),
        "java" to Entry("java,jre,jvm,jar文件,jar 文件,运行jar",
            "Java 环境在{settings}的{java}标签页，可以导入和删除，也能在那里运行 .jar 文件。启动器会自己选对的 Java：选项是{game}标签页里的{autoJava}，旁边就是{jvmArgs}。"),
        "gamelog" to Entry("游戏日志,游戏崩溃,游戏闪退,闪退,崩溃,进不去游戏,打不开游戏,启动失败,退出代码,错误代码",
            "如果游戏自己退出了：去{versions}，打开那个版本，在{overview}里点{shareLog}，{crashFolder}也在那里。把报错内容告诉我，我来帮你看。"),
        "hud" to Entry("hud,按键布局,控制布局,虚拟按键,屏幕按钮,按键设置,触屏按键",
            "屏幕上的按键在{settings}的{hud}标签页：点一个布局就能使用，点{editHud}可以修改，点{create}可以新建，也能转换 Zalith 1、Pojav 和 Mojo 的布局。"),
        "gamepad" to Entry("手柄,手把,蓝牙手柄,摇杆,xbox,ps手柄",
            "实体手柄在{settings}的{gamepad}标签页设置：有{general}、按键{mapping}、死区、视角灵敏度，还有{test}页面可以看每个按键发出的信号。"),
        "mouse" to Entry("鼠标,光标,指针,灵敏度",
            "虚拟鼠标和光标在{settings}的{touch}标签页：可以改样式、大小、灵敏度，还能给每种情况换自定义光标图片。从{web}下载的动态光标主题包会自动应用并保存，说出名字，希优卡就能帮你换上。"),
        "gyro" to Entry("陀螺仪,体感",
            "陀螺仪在{settings}的{touch}标签页，{gyro}，可以调灵敏度、平滑度和反转方向。"),
        "gestures" to Entry("手势,长按,点按,长按破坏",
            "游戏里的触摸操作在{settings}的{touch}标签页，{gestures}：开启后，长按破坏方块，点按攻击、放置方块或互动。"),
        "version" to Entry("下载版本,安装版本,安装minecraft,安装 minecraft,安装我的世界,下载我的世界,下载minecraft,下载 minecraft,fabric,forge,neoforge,quilt,optifine,模组加载器,装游戏",
            "安装 Minecraft 版本：左侧菜单的{download}，{dMinecraft}标签页。选好版本，如果要用模组，先勾选 Fabric、Forge、NeoForge 或 Quilt，再点{install}。"),
        "mods" to Entry("下载模组,安装模组,装模组,加模组,添加模组,模组在哪,模组怎么,下mod,装mod,mods",
            "下载模组：{download}，{dMods}标签页，选好模组和版本，再选要装到哪个游戏版本。如果文件已经在手机里：{versions}，打开那个版本，在{vMods}里导入。这个版本必须带有 Fabric、Forge、NeoForge 或 Quilt。"),
        "shaders" to Entry("光影,光影包,shader,iris,着色器",
            "光影：{download}，{dShaders}标签页。手机里已有的光影：{versions}，打开那个版本，在{vShaders}里导入。游戏里需要 Iris 或 OptiFine 才能打开。"),
        "textures" to Entry("材质,材质包,资源包,纹理,贴图",
            "材质包：{download}，{dRes}标签页。手机里已有的：{versions}，打开那个版本，在{vRes}里导入，然后在游戏的资源包菜单里启用。"),
        "modpack" to Entry("整合包,模组包,mrpack,导入整合包,导出整合包",
            "整合包：{download}，{dPacks}标签页。手里已经有文件：{versions}，{importPack}。想自己导出一个：{versions}，打开那个版本，{overview}，{exportPack}。"),
        "zalith" to Entry("zalith,optimized,优化包,优化整合包,最好的整合包,帧率整合包",
            "ZALITH OPTIMIZED 是手机上最好的优化整合包，由 RussoViller 制作：{download}，{dOpt}标签页，选好版本就行。或者直接跟我说\"帮我安装 Zalith Optimized 某某版本\"，我全都帮你弄好。"),
        "worlds" to Entry("下载地图,下载存档,导入存档,导入地图,备份存档,备份世界,存档在哪,地图,存档,种子",
            "现成的地图：{download}，{dSaves}标签页。你自己的存档在{versions}，打开那个版本，{vSaves}里面：可以导入、备份、分享，还能看种子。"),
        "schem" to Entry("原理图,投影,litematica,schematic,建筑文件",
            "原理图：{download}，{dSchem}标签页。某个版本的原理图在{versions}，打开那个版本，{dSchem}里面，点{import}。"),
        "favorites" to Entry("收藏,搜索id,按id",
            "{download}里有{dFav}标签页，放着你收藏的内容；还有{dId}标签页，可以用编号找项目。"),
        "versions" to Entry("我的版本,已安装的版本,切换版本,换版本,删除版本,卸载版本,重命名版本,版本图标",
            "你的版本都在左侧菜单的{versions}里。点一下就能使用；打开它，{overview}里可以改名、换图标、写描述、打开文件夹和{deleteVersion}，{vConfig}里可以单独改内存、渲染器和按键。"),
        "modify" to Entry("修改版本,添加fabric,添加 fabric,更新fabric,更新 fabric,更换加载器,换加载器",
            "给已安装的版本添加或更换模组加载器：{versions}，打开那个版本，{modify}，选好要改的内容，再点{startModify}。"),
        "accounts" to Entry("账号,账户,登录,登陆,微软,离线,正版,盗版,用户名,昵称",
            "账号在左侧菜单的{accounts}：{addAccount}里可以选微软账号（正版）、离线账号和外置登录服务器。"),
        "skin" to Entry("皮肤,披风,人物外观",
            "皮肤在{home}的{account}卡片，点{skins}；在{accounts}里也能找到。"),
        "servers" to Entry("服务器,进服,加服务器",
            "某个版本的服务器在{versions}，打开那个版本，{vServers}里面：可以添加、编辑，还能直接进入。{vConfig}里还有{autoJoin}。"),
        "multiplayer" to Entry("联机,和朋友玩,多人,一起玩,陶瓦,terracotta,局域网,跨平台",
            "想和朋友在你的世界里一起玩：在{home}，点版本卡片角落的圆形联机按钮。一个人创建房间，其他人用代码加入。用电脑版 Cryogenic 的朋友也能一起玩。"),
        "screenshots" to Entry("截图,截屏",
            "游戏截图在{versions}，打开那个版本，{vShots}里面，可以导出。"),
        "files" to Entry("文件管理,游戏文件夹,游戏目录,.minecraft,文件在哪",
            "启动器的文件管理器：点屏幕上方的{files}按钮。每个版本的文件夹也在{versions}，打开那个版本，{overview}里。"),
        "cmod" to Entry("启动器模组,cryomod,cmod,cryo模组,cryo 模组",
            "启动器模组（.cmod 文件）在{settings}的{launcher}标签页，{launcherMods}：可以导入、启用或停用。它们带来的功能会出现在左侧菜单的{cryomods}里。"),
        "live" to Entry("直播,开播,推流,tiktok,抖音",
            "想直播：点左侧菜单的{live}，填上服务器地址和 TikTok 给你的推流密钥。这个密钥千万别给别人看哦。"),
        "chunks" to Entry("删除区块,区块,损坏的区块,找结构,找村庄,chunkbase,delchunk",
            "左侧菜单的{delchunk}可以删除地图里的区块（记得先备份）。旁边的{chunkbase}可以用种子查找结构和生物群系。"),
        "web" to Entry("网页,网站,浏览器",
            "左侧菜单的{web}可以打开 RussoViller 的网站，也有启动器自带的浏览器。"),
        "donate" to Entry("捐助,捐赠,赞助,打赏,支持作者,支持项目",
            "想支持这个项目：点左侧菜单的{donate}。真的非常感谢你！"),
        "update" to Entry("更新启动器,启动器更新,启动器版本,启动器新版本,制作人员,检查更新",
            "启动器的版本和检查更新在{settings}的{about}标签页，制作人员名单也在那里。"),
        "shortcuts" to Entry("快捷方式,快速设置,快捷设置,铅笔图标",
            "主页的快捷方式在{quick}卡片里：点铅笔图标就能选择显示哪些。"),
        "hyokavoice" to Entry("你的声音,换声音,换个声音,你的语音,fish audio,换ai,换模型,人工智能模型,ai模型,ai 模型",
            "我的声音和用的 AI 就在我的房间里设置，点聊天框上面的齿轮就行。从适合 6G 内存手机的超轻量 AI，到最聪明的，那里都有。")
    )

    /** Perguntar ou pedir ajuda (sem isso, falar de um assunto não é querer o caminho dele). */
    val ask = Regex("怎么|如何|哪里|哪儿|在哪|哪个|什么|为什么|能不能|可以|想|要|帮|教|推荐|最好|区别|不同|关于|介绍|解释|说说|告诉|设置|更换|换|改|开启|打开|关闭|调|提高|吗|呢|[?？]")
}
