package com.russoviller.cryogenic.gameclip

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/**
 * Installs the launcher-bundled Fabric client mod into the selected instance.
 * The currently bundled build targets Minecraft 1.21.11 / Fabric.
 */
object GameClipModInstaller {
    private const val ASSET_PATH = "gameclip/gameclip-mod.jar"
    private const val MOD_FILE = "gameclip-0.1.0-alpha.1.jar"
    private const val SUPPORTED_MINECRAFT_VERSION = "1.21.11"

    fun isSupportedMinecraftVersion(version: String): Boolean =
        version == SUPPORTED_MINECRAFT_VERSION

    /** Detect GameClip by mod id, even if the jar was renamed by the player. */
    fun isInstalled(gameDirectory: File): Boolean {
        val modsDirectory = File(gameDirectory, "mods")
        val jars = modsDirectory.listFiles { file ->
            file.isFile && file.extension.equals("jar", ignoreCase = true)
        } ?: return false
        return jars.any { jar ->
            runCatching {
                ZipFile(jar).use { zip ->
                    val metadata = zip.getEntry("fabric.mod.json") ?: return@use false
                    zip.getInputStream(metadata).bufferedReader().use { reader ->
                        Regex("\\"id\\"\\s*:\\s*\\"gameclip\\"").containsMatchIn(reader.readText())
                    }
                }
            }.getOrDefault(false)
        }
    }

    @Throws(IOException::class)
    fun install(context: Context, gameDirectory: File, minecraftVersion: String): File {
        if (!isSupportedMinecraftVersion(minecraftVersion)) {
            throw IOException("No compatible GameClip build is available for Minecraft $minecraftVersion")
        }
        val modsDirectory = File(gameDirectory, "mods")
        if (!modsDirectory.exists() && !modsDirectory.mkdirs()) {
            throw IOException("Could not create Minecraft mods directory")
        }
        val target = File(modsDirectory, MOD_FILE)
        val temporary = File(modsDirectory, "$MOD_FILE.tmp")
        try {
            context.assets.open(ASSET_PATH).use { input ->
                temporary.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            if (!temporary.isFile || temporary.length() < 1024L) {
                throw IOException("Bundled GameClip mod is missing or incomplete")
            }
            if (target.exists() && !target.delete()) {
                throw IOException("Could not replace previous GameClip mod")
            }
            if (!temporary.renameTo(target)) {
                throw IOException("Could not install GameClip mod")
            }
            return target
        } catch (failure: Throwable) {
            temporary.delete()
            if (failure is IOException) throw failure
            throw IOException("Could not install bundled GameClip mod", failure)
        }
    }
}