package com.russoviller.cryogenic.gameclip

import android.content.Context
import java.io.File
import java.io.IOException

/**
 * Installs the launcher-bundled Fabric client mod into the selected instance.
 * Uses an atomic replacement so a failed update never leaves a truncated jar.
 */
object GameClipModInstaller {
    private const val ASSET_PATH = "gameclip/gameclip-mod.jar"
    private const val MOD_FILE = "gameclip-0.1.0-alpha.1.jar"

    @Throws(IOException::class)
    fun install(context: Context, gameDirectory: File): File {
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
