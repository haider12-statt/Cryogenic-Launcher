# Cryogenic Launcher — source code and building

Minecraft: Java Edition launcher for Android. Main author: RussoViller.

## Authorship, license and origin

**Cryogenic Launcher was created by RussoViller**, with its own name, visual identity, screens and features. Official repository: https://github.com/RussoViller/Cryogenic-Launcher

The launcher uses the code of [Zalith Launcher 2](https://github.com/ZalithLauncher/ZalithLauncher2) (Copyright © 2025-2026 MovTery and contributors, [GNU GPL v3](LICENSE)) as its base, plus code and ideas from other projects listed in the credits. Because of that, following the Zalith Launcher 2 terms, it is identified as an unofficial modified version of it. It is not affiliated with or endorsed by the Zalith Launcher 2 developers.

In short (details in [`NOTICE`](NOTICE) and [`RVCLapk1.2.md`](RVCLapk1.2.md)):

1. **The code is under GPL-3.0.** You may use, modify, redistribute and sell it, following that license.
2. **Keep the notices.** Copyright and license notices stay in the files, and the attribution "Cryogenic Launcher — created by RussoViller" stays among the legal notices the program displays.
3. **Mark modified versions as modified.** Another name is fine. "Based on Cryogenic Launcher by RussoViller." is a suggested note.
4. **The original materials are separate.** Replace the mascot, the logo and the artwork of RussoViller in modified versions, or ask for permission.
5. **The Zalith Launcher 2 terms still apply** to its code: a name different from the original, a notice that it is an unofficial modified version, and keeping the copyright notices.

## Building

Requirements:
- JDK 21
- Android SDK (platform 37.2, build-tools 37) and NDK 25.2.9519653
- Rust with `cargo-ndk` and the `aarch64-linux-android` and `armv7-linux-androideabi` targets (PetLib module)

```bash
# arm64-v8a APK
./gradlew :CryogenicLauncher:assembleRelease -Darch=arm64
# armeabi-v7a APK
./gradlew :CryogenicLauncher:assembleRelease -Darch=arm
# "IS" version (game files in internal storage)
./gradlew :CryogenicLauncher:assembleRelease -Darch=arm64 -Dstorage=is
```

- Without the official keystore (`CryogenicLauncher/cryogenic_launcher.jks`, not included in the repository), the APK is not signed with the official signature: sign it with your own key.
- Microsoft account login: set the `OAUTH_CLIENT_ID` environment variable (or a `.oauth_client_id.txt` file in the root).

## Automatic debug APKs

Every update to the source code on `main` builds the debug APKs (arm64-v8a, armeabi-v7a and the IS versions) with GitHub Actions: open **Actions › Debug APKs › (latest run) › Artifacts**. Debug APKs install alongside the official version (package `.debug` / `.is.debug`) and are signed with a public CI debug key (`.github/ci/debug.keystore`), not the official key.

## Launcher Mods (.cmod)

To make mods for the launcher itself, see [`CryoMod-Tutorial.txt`](CryoMod-Tutorial.txt), the [`cmod-sdk`](cmod-sdk) folder and the ready-made example [`CryoMod-Example.cmod`](CryoMod-Example.cmod).

## CryoBridge (client side of CryoMods)

`CryogenicLauncher/src/main/assets/components/launcher/CryoBridge.jar` is built from [`CryogenicLauncher/bridge-src`](CryogenicLauncher/bridge-src): the `-javaagent` that runs the client side of CryoMods (API 4) inside Minecraft Java (Mojang names → runtime names, method hooks, drawing layers, link with the launcher). Rebuild it with `CryogenicLauncher/bridge-src/build.sh` (JDK 11+ and the ASM 9.10.1 jars from the Gradle cache, or `ASM_DIR=`). ASM is bundled under `com.russoviller.cryogenic.shaded.asm` so it never clashes with Fabric/Forge.
