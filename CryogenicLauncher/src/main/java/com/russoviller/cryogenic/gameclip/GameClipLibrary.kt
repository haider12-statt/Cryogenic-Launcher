package com.russoviller.cryogenic.gameclip

import android.content.Context
import android.os.Environment
import java.io.File

/**
 * App-owned GameClip library. Clips remain private to Cryogenic and do not
 * require the standalone GameClip companion application.
 */
class GameClipLibrary(context: Context) {
    private val appContext = context.applicationContext

    data class Clip(
        val file: File,
        val name: String = file.name,
        val sizeBytes: Long = file.length(),
        val modifiedAt: Long = file.lastModified()
    )

    fun directory(): File {
        val movies = appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: File(appContext.filesDir, "movies")
        return File(movies, "GameClip").apply { mkdirs() }
    }

    fun clips(): List<Clip> = directory().listFiles()
        ?.asSequence()
        ?.filter { it.isFile && it.extension.equals("mp4", ignoreCase = true) }
        ?.sortedByDescending { it.lastModified() }
        ?.map(::Clip)
        ?.toList()
        ?: emptyList()

    fun delete(clip: Clip): Boolean {
        val root = directory().canonicalFile
        val target = clip.file.canonicalFile
        if (target.parentFile != root || target.extension != "mp4") return false
        return target.delete()
    }

    fun saveSettings(resolution: String, fps: Int, replaySeconds: Int) {
        require(resolution == "720p" || resolution == "1080p")
        require(fps in 15..60)
        require(replaySeconds in 30..120)
        appContext.getSharedPreferences("gameclip_settings", Context.MODE_PRIVATE).edit()
            .putString("resolution", resolution)
            .putInt("fps", fps)
            .putInt("replay_seconds", replaySeconds)
            .apply()
    }

    data class Settings(
        val resolution: String,
        val fps: Int,
        val replaySeconds: Int
    )

    fun settings(): Settings {
        val prefs = appContext.getSharedPreferences("gameclip_settings", Context.MODE_PRIVATE)
        return Settings(
            prefs.getString("resolution", "720p") ?: "720p",
            prefs.getInt("fps", 30).coerceIn(15, 60),
            prefs.getInt("replay_seconds", 60).coerceIn(30, 120)
        )
    }
}
