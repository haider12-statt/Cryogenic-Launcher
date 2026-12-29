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

internal object HelpEn : HelpText() {
    override val easy = listOf("Ooh, that's an easy one!", "Leave it to me, I'll explain.", "Look, it goes like this.", "Come here, I'll show you the way.", "I know this one by heart!", "Let's do it!")
    override val calm = listOf("Aw, that's annoying!", "Don't worry, we'll sort it out.", "Oh, I know how frustrating that is.", "Hmm, let me help you with that.", "Okay, let's look at it together.")
    override val think = listOf("Good question!", "Okay, here we go.", "Hmm, let me think...", "Everyone asks me this one!", "I'll be honest with you.")
    override val sweet = listOf("Of course, sweetie!", "So polite, I love it! Look.", "With all my heart!", "Sure thing, I'll help you.")
    override val kind = listOf("Of course, my little angel!", "Don't worry, sweetie!", "Leave it to me, I'll help you.", "It's easy, sweetie, you'll see!")
    override val anyPack = "a heavy modpack"
    override val yourGpu = "Your phone's GPU is the %g."
    override val comma = '.'
    override val shares = mapOf(
        2 to Share("700 to 900 MB", null, 0.9f, 0.9f), 3 to Share("1 GB, 1.2 at most", null, 1.2f, 1.2f), 4 to Share("1 to 1.5 GB", "2 GB", 1.5f, 2f), 6 to Share("2 to 2.5 GB", "3 GB", 2.5f, 3f),
        8 to Share("around 3 GB", "4 GB, 4.5 at most", 3.5f, 4.5f), 12 to Share("around 4 GB", "6 to 8 GB", 5f, 8f), 24 to Share("4 to 6 GB", "8 to 10 GB", 6f, 10f)
    )
    override val ramMine = listOf("Your phone has %n GB of RAM, so I'd give the game %r.", "From what I see here, you have %n GB of RAM. In that case, %r is comfortable for the game.", "With your phone's %n GB, the ideal is %r.")
    override val ramPhone = listOf("On a %n GB phone, I'd give the game %r.", "For someone with %n GB of RAM, the ideal is %r.", "With %n GB, %r is a good and safe amount.")

    override val lines = mapOf(
        "ELY.error" to listOf(
            "When Ely.by gives a login error, it's almost always one of two things: their site is having problems, which happens a lot, or there's something with your account. To find out, open the Ely.by site in your browser. If it fails there too, it isn't the Launcher. If it works there, wait a few minutes and try again in {accounts}.",
            "Ely.by often has little problems on its own site, so it may not even be your fault. But check your account too: it has to be the same email or nickname and password as on their site, and the account must be confirmed by email. If all of that is right, just wait a bit and try again.",
            "It could be the Ely.by site being down, it's a bit moody, or something with your own account. Try this: open their site and sign in there. Error there too? Then changing things in the Launcher won't help, you have to fix it on the site or wait for it to come back.",
            "This happens to a lot of people when Ely.by gets unstable. The Launcher only asks the site if your login is right, and if the site doesn't answer properly you get an error even with the right password. Sign in on their site first: if it works there, come back and try again."),
        "ELY.password" to listOf(
            "If it complains about the password or email, it's usually the account. Try signing in on the Ely.by site with the same details: if it fails there too, reset the password there and use the new one here. And if the account is new, confirm it first through the email they send.",
            "In that case I'd check your account first. The Launcher login is the same as on the Ely.by site, with the same email or nickname. Does it work on the site? Then it may be their site failing, wait a little and try again. It doesn't? Reset the password there."),
        "ELY.code" to listOf(
            "If your account has two-step verification, the Launcher asks for a 6 digit code from your authenticator app. It changes every 30 seconds, so type it quickly. If it's always wrong, check that your phone's time is set to automatic, because the code depends on it.",
            "That code comes from the authenticator app you linked to your Ely.by account, not from the Launcher. It's 6 digits that keep changing. Set the date and time to automatic and try a fresh code. If it still fails, their site may be having problems."),
        "ELY.down" to listOf(
            "When the Ely.by site goes down there's nothing to do in the Launcher, because the site is what confirms your login. You just have to wait. Meanwhile you can play with an offline account: {accounts}, {addAccount}.",
            "Yeah, Ely.by does that, sometimes the site just disappears. It isn't your fault or the Launcher's. Wait a bit and try later, or use an offline account in {accounts} until it's back."),
        "ELY.how" to listOf(
            "Go to {accounts} on the left menu, tap {addAccount} and choose {elyLogin}. Then use the same email or nickname and password as on their site. If you don't have an account yet, create one on the Ely.by site first.",
            "On the left menu, open {accounts}, then {addAccount} and {elyLogin}. The login is exactly the same as on the Ely.by site. If you get an error, try the site first, because sometimes the problem is there."),
        "WALL.wide" to listOf(
            "To change the 16 by 9 background of the home screen, go to {home} and find the big card. It has an image icon: tap it and then {pickWall}. It can be a photo, GIF or video from your gallery.",
            "On {home}, the main card, the wide one, has a little image button. Tap it, choose {pickWall} and pick whatever photo, GIF or video you like. To go back to the original, use {useDefault}."),
        "WALL.tall" to listOf(
            "The 9 by 16 background is that tall frame on {home}. Tap the image icon in its top corner and then {pickWall}. Photos, GIFs and videos all work, and it looks better if the image is already tall.",
            "On {home} there's a tall frame with a 9 by 16 tag. There's an image icon in its corner: tap it, choose {pickWall} and done. Its opacity is separate from the others, in that same window."),
        "WALL.both" to listOf(
            "Both are on {home} and each has its own image icon. On the big wide card you change the 16 by 9 one; on the tall frame, the 9 by 16 one. Tap the icon of the one you want and then {pickWall}.",
            "It works the same way for both: on {home}, tap the image icon of the big card for 16 by 9, or the one on the tall frame for 9 by 16, and choose {pickWall}. One doesn't change the other."),
        "WALL.launcher" to listOf(
            "The background of the whole Launcher is in {settings}, {launcher} tab. Open {wall} and tap {launcherBg}. Then pick a video, a GIF or a photo. The same window has opacity, blur and video volume.",
            "Go to {settings} on the left menu, {launcher} tab, open {wall} and tap {launcherBg}. Pick anything from your gallery. If you get tired of it, {reset} is right there."),
        "WALL.all" to listOf(
            "The Launcher has three separate backgrounds. 16 by 9 is the big card on {home}, and 9 by 16 is the tall frame: on both, tap the image icon and {pickWall}. The background of the whole Launcher is in {settings}, {launcher} tab, {wall}.",
            "It depends on which one you want! For the wide card or the tall frame on {home}, tap the image icon on each one and choose {pickWall}. For the background behind everything, go to {settings}, {launcher} tab, {wall}, {launcherBg}."),
        "CONFIGS.save" to listOf(
            "On {home}, scroll down to the {extras} card at the bottom and tap {saveSettings}. Give it a name, mark the HUDs you want to keep with it and tap {configSave}. It keeps the renderer, driver, memory, theme, controls and everything else, just not the wallpapers.",
            "Go to {home}, at the bottom there's the {extras} card. Open {saveSettings}, type a name, like PvP mode, and tap {configSave}. You can have several and switch whenever you want."),
        "CONFIGS.export" to listOf(
            "On {home}, scroll down to {extras} and open {saveSettings}. Pick the settings you already saved from the list and tap {configExport}. The phone asks where to keep the file, then you just send it to the other device.",
            "First you need to have saved settings. On {home}, at the bottom in {extras}, open {saveSettings}, tap the one you want and then {configExport}. It makes a file you can keep as a backup or take to another phone."),
        "CONFIGS.import" to listOf(
            "On {home}, scroll down to {extras}, open {saveSettings} and tap {configImport}. Pick the file, and then don't forget to tap {configApply}, or it only stays in the list.",
            "It's in the same place where you save: {home}, {extras} card, {saveSettings}. Tap {configImport}, pick the file you downloaded or received, and finish with {configApply}."),
        "CONFIGS.apply" to listOf(
            "On {home}, in {extras}, open {saveSettings}, tap the settings you want and then {configApply}. Some things, like the language, only change after reopening the Launcher.",
            "Open {saveSettings}, in {extras} on {home}, choose one from the list and tap {configApply}. Done, everything goes back to how it was when you saved it."),
        "PRESETS.save" to listOf(
            "Presets keep your look: the theme and the four wallpapers. On {home}, scroll down to {extras}, open {presets}, choose a name and tap {presetSave}.",
            "Make the Launcher look just how you like, then go to {home}, at the bottom in {extras}, open {presets}, give it a name and tap {presetSave}. After that you change looks with a single tap."),
        "PRESETS.export" to listOf(
            "On {home}, scroll down to {extras} and open {presets}. Tap the preset you want and then {presetExport}. The phone asks where to keep it, and the file carries the theme and wallpapers inside. You can even send it to a friend.",
            "Open {presets}, in the {extras} card on {home}, choose yours from the list and tap {presetExport}. You get a single file with the whole look to send to anyone."),
        "PRESETS.import" to listOf(
            "On {home}, in {extras}, open {presets} and tap {presetImport}. Pick the file and then tap {presetApply}, because importing only puts it in the list.",
            "It's quick: {home}, {extras} card, {presets}, {presetImport}. Pick the file on your phone, look at the preview and, if you like it, tap {presetApply}."),
        "PRESETS.apply" to listOf(
            "On {home}, in {extras}, open {presets}, tap one to see the preview and then {presetApply}.",
            "Open {presets}, at the bottom of {home}, in {extras}. Tap the one you want, check the preview and press {presetApply}."),
        "LOGS.where" to listOf(
            "At the bottom of {home} there's the {extras} card. Scroll inside it and you'll find {launcherLogs}. Tap one to read it, and use {share} to send it. If the Launcher closed by itself, look in {crashLogs}.",
            "The Launcher logs are on {home}. Scroll down to the {extras} card, scroll it to the end and open {launcherLogs}. The first one on the list is always the newest, and there's a tab just for crashes, {crashLogs}.",
            "Go to {home} and look for {extras} at the bottom. Scrolling inside it a little you'll find {launcherLogs}. There you read, share or download any of them, and crashes are in {crashLogs}."),
        "LOGS.share" to listOf(
            "Go to {home}, look for {extras} at the bottom, scroll that card to the end and open {launcherLogs}. Tap the log from when the problem happened, the newest are on top, and press {share}.",
            "On {home}, go down to {extras}, scroll the card to the end and open {launcherLogs}. Pick the first one on the list, which is the newest, and tap {share}. If the Launcher closed by itself, take the one in {crashLogs}.",
            "Like this: {home}, scroll down to {extras}, then to {launcherLogs} and open it. Tap the log from the time of the problem and then {share}. If you'd rather have the file, {saveLog} is right next to it."),
        "LOGS.crash" to listOf(
            "When the Launcher closes by itself, it keeps the reason. Open it again, on {home} go down to {extras}, scroll to {launcherLogs} and enter {crashLogs}. Take the first one on the list and tap {share}.",
            "The reason is written in the crash log. {home}, at the bottom in {extras}, {launcherLogs}, {crashLogs} tab. The newest is on top: tap it and then {share}."),
        "LOGS.clear" to listOf(
            "On {home}, in {extras}, open {launcherLogs} and tap {clearLogs}. It deletes them all at once, only the one being written right now stays.",
            "Open {launcherLogs}, in the {extras} card on {home}, and tap {clearLogs}. Just do it after sharing what you need, okay?"),
        "GAMELOG.share" to listOf(
            "The game log is a different one! It's in {versions}: open the version that had the problem, go to {overview} and tap {shareLog}.",
            "For the Minecraft log, go to {versions} on the left menu, open the version, {overview} tab, and use {shareLog}. It keeps the one from your last session."),
        "ARROWS.site" to listOf(
            "The easiest way is RussoViller's site, right in here: {web} on the left menu, {arrowSite} section. Choose the pack and download it. When it finishes, the cursors go on the mouse by themselves, and the pack stays saved here so you can switch whenever you want.",
            "Open {web} on the left menu and go to {arrowSite}. Downloading there you don't need to do anything else, the Launcher applies the pack by itself and keeps it too. Then just ask me by name and I'll switch it for you!",
            "Go to {web}, {arrowSite}, and download whatever you like. It's applied right away, no need to open the file. And if you already have a pack saved, just say its name and I'll put it on."),
        "ARROWS.zip" to listOf(
            "If you already have the zip file, go to {settings}, {touch} tab, open {mouseStyle} and tap {importArrows}. The Launcher recognizes each cursor by itself, and if one is missing it lets you choose.",
            "With the zip on your phone: {settings}, {touch}, {mouseStyle}, {importArrows}. But if it's one of RussoViller's packs, downloading it in {web} is easier, because it's applied right away."),
        "ARROWS.saved" to listOf(
            "Every pack you download from the site or import stays saved. They're in {settings}, {touch} tab, {mouseStyle}, in the {savedPacks} button. Or just tell me the pack's name and I'll apply it myself!",
            "Your packs are in {savedPacks}, inside {mouseStyle}, in the {touch} tab of {settings}. But you don't even need to go there: ask me by name and I'll look for it here."),
        "RAM.all" to listOf(
            "More or less like this: with 2 GB, 700 to 900 MB. With 3 GB, 1 GB. With 4 GB, up to 1.5. With 6 GB, around 2. With 8 GB, around 3. With 12 GB, around 4. And with 16 or more, 4 to 6. Only heavy modpacks need more than that.",
            "Here's my little cheat sheet! A 2 GB phone, less than 1 GB for the game. 4 GB, 1 to 1.5. 6 GB, 2 to 2.5. 8 GB, around 3. 12 GB, around 4. 16 and up, 4 to 6, and a bit more if the modpack is heavy."),
        "RAM.why" to listOf(
            "It looks like little, but giving too much makes it worse: Android runs out of room and closes the game.",
            "The rest isn't wasted, you know? Android, the GPU and Java itself also use the RAM that's left.",
            "And check how much is really free: if you have a lot open, use less or close the other apps first."),
        "RAM.free" to listOf(
            "Right now it has about %f GB free, and the game can only use what's left over. If you'll go past that, close the other apps first.",
            "At this moment there's about %f GB free, with my room open. Use that as a base: past what's free, Android closes the game.",
            "If the game closes by itself out of nowhere, lower it a bit. Too much is worse than too little."),
        "RAM.atm" to listOf(
            "%p is huge, hundreds of mods. The people behind the All the Mods series ask for 8 to 12 GB just for the game, and that's thinking of a PC.",
            "Oh, %p is serious business! The creators of that series ask for at least 8 GB just for Minecraft."),
        "RAM.pack" to listOf(
            "For %p you can give more, yes, but carefully. ATM10, ATM11, RLCraft, Better MC and GT New Horizons eat a lot of memory.",
            "With %p the math changes, because there are many mods loaded at once. Then it's worth raising the RAM, just don't overdo it."),
        "RAM.yes" to listOf(
            "With %n GB you can try %h. Close every other app first and test little by little.",
            "In your case, with %n GB, I'd go with %h. If it closes by itself, lower it a little."),
        "RAM.tight" to listOf(
            "With %n GB it's at the limit. Try %h with everything closed, but it may close halfway, so back up your world.",
            "With %n GB it's tight. The most I'd risk is %h, with nothing open behind it."),
        "RAM.no" to listOf(
            "On a %n GB phone I wouldn't even try, because there's no memory left for Android. Go for a light modpack, like ZALITH OPTIMIZED, you'll have much more fun.",
            "With %n GB it won't work, I'll be honest. It will close before the menu or freeze too much. A lighter modpack runs way better there."),
        "RAM.fine" to listOf(
            "Yes, you can! %w GB on a %n GB phone is fine. For normal play, %r is usually enough.",
            "%w GB is great for a %n GB phone. Only go higher for a heavy modpack."),
        "RAM.edge" to listOf(
            "You can, but it's a lot. %w GB on a %n GB phone is only worth it for heavy modpacks, with the other apps closed. For normal play, stay at %r.",
            "%w GB is already near the limit for %n GB. If it's not a heavy modpack, %r runs better, because Android keeps some memory."),
        "RAM.much" to listOf(
            "Don't do that! %w GB on a %n GB phone is too much, Android will close the game so everything doesn't freeze. Stay at %r.",
            "%w GB is way too much for %n GB of RAM. The game doesn't get faster and may close by itself. Use %r, it will run better."),
        "RENDERER.ADRENO" to listOf(
            "Adreno, from Snapdragon phones, has the most options. For FPS with mods like Sodium, start with LTW, from Minecraft 1.17 up. For shaders and big modpacks, MobileGlues or Krypton Wrapper. The Turnip driver and Zink are also made with it in mind, but that depends a lot on the model.",
            "With an Adreno you're in good hands. I'd try LTW first, for FPS, and MobileGlues if some mod or shader has problems. On old versions without mods, GL4ES flies. Zink works on it with the right driver, without it the game usually closes."),
        "RENDERER.MALI" to listOf(
            "Mali, from MediaTek and many Exynos phones, is a bit pickier. I'd start with MobileGlues, the most compatible, and then try LTW for more FPS. Heavy shaders may have visual bugs or close the game, it depends on the phone's driver. And Turnip isn't for it, that's only for Adreno.",
            "With Mali, go MobileGlues first and LTW second. On old versions without mods, GL4ES is a good one. Zink is limited on it and doesn't even open some old versions, so I'd leave it aside."),
        "RENDERER.XCLIPSE" to listOf(
            "Xclipse, from newer Exynos phones, is less tested, so bugs vary a lot. Start with MobileGlues, the most compatible, and then compare it with LTW.",
            "That one is different and few people test on it. I'd go with MobileGlues, and switch to LTW for more FPS. Turnip doesn't work, it's only for Adreno."),
        "RENDERER.POWERVR" to listOf(
            "PowerVR usually comes in simpler phones. Try MobileGlues and LTW on new versions, and GL4ES on old ones, which is really light. I'd avoid heavy shaders.",
            "With PowerVR I'd start with LTW or MobileGlues, and leave GL4ES for old versions without mods. Go without shaders first, to see how it does."),
        "RENDERER.OTHER" to listOf(
            "It depends on the GPU. On Adreno, from Snapdragon phones, start with LTW. On Mali, from MediaTek and many Exynos phones, start with MobileGlues. GL4ES is the lightest, but it only goes up to 1.21.4 and takes almost no mods.",
            "For most phones, MobileGlues is the most compatible and LTW is the one that joins FPS with Sodium. Krypton Wrapper usually does well with shaders, and GL4ES on old versions."),
        "RENDERER.shader" to listOf("Since you mentioned shaders, go with MobileGlues, or Krypton Wrapper if you want more FPS.", "For shaders, MobileGlues is the safest bet."),
        "FPS.launcher" to listOf(
            "The Launcher changes practically nothing in FPS! It only prepares and opens the game, after that Minecraft is in charge. What really matters is the RAM you allocate, the renderer, the mods and your phone, especially the GPU.",
            "There isn't much to optimize in the Launcher itself, because once the game opens it barely works. FPS comes from the game: optimization mods, render distance, renderer, memory and the phone's GPU.",
            "If someone told you one launcher gives more FPS than another, be suspicious! With the same renderer, RAM and mods, the difference is almost nothing. What matters is the game's setup and your phone."),
        "FPS.phones" to listOf(
            "That's normal! Two phones of the same level can run very differently. What changes the most is the GPU and its driver, because the game goes through a renderer, and each GPU gets along better with a different one.",
            "It depends more on the type of processor and GPU than on the phone's price or power. Sometimes a simpler phone with an Adreno runs better than a pricier one with another GPU. Try another renderer before giving up."),
        "FPS.more" to listOf(
            "What helps the most is the game, not the Launcher. Install ZALITH OPTIMIZED, in {download}, {dOpt} tab, lower the render distance, try another renderer in {settings}, {graphics}, and lower the {scale} a bit.",
            "Go in this order: an optimization modpack, like ZALITH OPTIMIZED, then a lower render distance, then the right renderer for your GPU. And don't use too much RAM, that hurts instead of helping."),
        "DISCORD.go" to listOf("All set! Tap here on my hand and I'll take you to Discord!", "Ta-da! Just tap the button and you'll land right in the community.", "Right here, on my hand! Tap it and I'll open Discord for you."),
        "DISCORD.after" to listOf("And if you want to send it on Discord, just tap here on my hand!", "If you'd rather have help from real people, tap here and I'll take you to Discord!", "If you need anything, the Discord folks can help. Just tap here!"),
        "DISCORD.no" to listOf("That's okay! If you change your mind, just ask me.", "No problem, the invite still stands!"),
        "PACKS.look" to listOf("Let me look through your packs...", "Hang on, I'll find it in a second!", "Okay, opening your packs."),
        "PACKS.done" to listOf("All done! I put on the %s cursors.", "Found it! Your cursors are now %s.", "Done! Look how pretty the %s cursors are."),
        "PACKS.pick" to listOf("Here are your packs! Tap the one you want.", "Look, these are the ones you have. Which one will it be?"),
        "PACKS.many" to listOf("I found more than one like that. Tap the one you want!", "Hmm, there's more than one. Can you pick it for me?"),
        "PACKS.picked" to listOf("Nice choice! It's on.", "All done, it looks lovely!"),
        "PACKS.none" to listOf(
            "You don't have any cursor pack saved yet. Download one in {web}, {arrowSite} section, it gets applied right away and stays saved here.",
            "There's no pack here yet. Take a look at {web}, {arrowSite}. Downloading there keeps it saved, and then you just ask me by name."),
        "PACKS.missing" to listOf(
            "Aw, I couldn't find %s in your packs. See if it's in {web}, {arrowSite} section: downloading there, it gets applied right away.",
            "Hmm, you don't have %s yet. Look in {web}, {arrowSite}. If it isn't there, the packs you already have are in {savedPacks}."),
        "PACKS.reset" to listOf("There, I went back to the Launcher's normal cursors. Your packs are still saved.", "Done! Original cursors are back, and your packs are safe.")
    )

    override val ends = mapOf(
        "ELY.error" to listOf("", "If it keeps happening, tell me what the error says.", "Meanwhile, you can play with an offline account."),
        "WALL" to listOf("", "", "Tell me how it turned out!"),
        "CONFIGS" to listOf("", "", "That way you never lose your setup."),
        "PRESETS" to listOf("", "", "I want to see yours!"),
        "LOGS.where" to listOf("If you don't understand what it says, send the file to an AI like ChatGPT, Claude or Grok and it will explain.", "To find the error, share it with an AI, like ChatGPT, Claude or Grok, or with the community on Discord."),
        "LOGS.share" to listOf("Then send it to an AI, like ChatGPT, Claude or Grok, and ask it to explain the error.", "You can send the file to ChatGPT, Claude or Grok, they read it and tell you what happened."),
        "LOGS.crash" to listOf("Send it to an AI, like ChatGPT, Claude or Grok, and it will find the reason for you.", "Then show the file to ChatGPT, Claude or Grok and ask what happened."),
        "LOGS.clear" to listOf(""),
        "GAMELOG" to listOf("Then send it to an AI, like ChatGPT, Claude or Grok, and ask why the game closed.", "If you don't understand any of it, ChatGPT, Claude or Grok can explain."),
        "ARROWS" to listOf("", "", "Just one detail: besides the normal arrow, the others only show up from Minecraft 1.21.9 on."),
        "RAM.phone" to listOf("You change it in {settings}, {game} tab, {memory}.", "", "The place to change it is {settings}, {game}, {memory}."),
        "RAM.all" to listOf("Change it in {settings}, {game} tab, {memory}.", "But if you have a lot open, use less."),
        "RAM.heavy" to listOf("Change it only for that version: {versions}, open it, {vConfig}.", ""),
        "RAM" to listOf("", "The place to change it is {settings}, {game}, {memory}."),
        "RENDERER" to listOf(
            "Bugs and FPS change from phone to phone, even with the same GPU, so test two or three in the same world. Switch in {settings}, {graphics}, {globalRenderer}.",
            "There's no best one for everybody: compatibility, bugs and FPS vary. Test and keep the one that runs best on yours. It's in {settings}, {graphics}, {globalRenderer}."),
        "FPS" to listOf("", "If you want, tell me your GPU and I'll say which renderer to start with.", "")
    )
}
