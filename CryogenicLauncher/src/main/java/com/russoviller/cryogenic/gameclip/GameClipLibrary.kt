package com.russoviller.cryogenic.gameclip

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException

/** Public GameClip library stored in /storage/emulated/0/Movies/Clips via MediaStore. */
class GameClipLibrary(context: Context) {
    private val appContext = context.applicationContext

    data class Clip(
        val file: File,
        val name: String = file.name,
        val sizeBytes: Long = file.length(),
        val modifiedAt: Long = file.lastModified(),
        val contentUri: Uri? = null
    )

    /** Private staging directory; completed MP4s are published into the public Clips folder. */
    fun directory(): File {
        val movies = appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: File(appContext.filesDir, "movies")
        return File(movies, "GameClip-Staging").apply {
            if (!exists() && !mkdirs()) throw IOException("Could not create GameClip staging directory")
        }
    }

    fun publish(source: File): Clip {
        require(source.isFile && source.extension.equals("mp4", ignoreCase = true)) {
            "Invalid GameClip MP4"
        }
        val sourceSize = source.length()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val folder = File(Environment.getExternalStorageDirectory(), "Movies/Clips")
            if (!folder.exists() && !folder.mkdirs()) throw IOException("Could not create /storage/emulated/0/Movies/Clips")
            val destination = File(folder, source.name)
            if (!source.renameTo(destination)) {
                source.copyTo(destination, overwrite = false)
                source.delete()
            }
            return Clip(destination)
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/Clips/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = appContext.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Could not create MP4 in the public Clips folder")
        try {
            appContext.contentResolver.openOutputStream(uri, "w")?.use { output ->
                source.inputStream().use { input -> input.copyTo(output) }
            } ?: throw IOException("Could not open the public MP4 destination")
            val published = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            if (appContext.contentResolver.update(uri, published, null, null) <= 0) {
                throw IOException("Could not publish MP4 to the Clips folder")
            }
            source.delete()
            val file = File(Environment.getExternalStorageDirectory(), "Movies/Clips/${source.name}")
            return Clip(file = file, name = source.name, sizeBytes = sourceSize,
                modifiedAt = System.currentTimeMillis(), contentUri = uri)
        } catch (failure: Throwable) {
            runCatching { appContext.contentResolver.delete(uri, null, null) }
            throw if (failure is IOException) failure else IOException("Could not save MP4 to Clips", failure)
        }
    }

    private fun migrateLegacyClips() {
        val movies = appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: File(appContext.filesDir, "movies")
        val legacy = File(movies, "GameClip")
        listOf(legacy, directory()).distinct().forEach { folder ->
            folder.listFiles()
                ?.filter { it.isFile && it.extension.equals("mp4", ignoreCase = true) }
                ?.forEach { oldFile ->
                    runCatching { publish(oldFile) }
                }
        }
    }

    fun clips(): List<Clip> {
        migrateLegacyClips()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return File(Environment.getExternalStorageDirectory(), "Movies/Clips").listFiles()
                ?.filter { it.isFile && it.extension.equals("mp4", ignoreCase = true) }
                ?.sortedByDescending { it.lastModified() }
                ?.map(::Clip) ?: emptyList()
        }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED
        )
        val result = ArrayList<Clip>()
        appContext.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection,
            "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.MIME_TYPE}=?",
            arrayOf("Movies/Clips/", "video/mp4"),
            "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val modifiedColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val name = cursor.getString(nameColumn) ?: continue
                val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                val file = File(Environment.getExternalStorageDirectory(), "Movies/Clips/$name")
                result.add(Clip(
                    file = file,
                    name = name,
                    sizeBytes = cursor.getLong(sizeColumn),
                    modifiedAt = cursor.getLong(modifiedColumn) * 1000L,
                    contentUri = uri
                ))
            }
        }
        return result
    }

    fun delete(clip: Clip): Boolean {
        val uri = clip.contentUri
        if (uri != null) return appContext.contentResolver.delete(uri, null, null) > 0
        val root = File(Environment.getExternalStorageDirectory(), "Movies/Clips").canonicalFile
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
