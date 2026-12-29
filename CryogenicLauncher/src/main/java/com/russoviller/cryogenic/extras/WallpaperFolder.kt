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

package com.russoviller.cryogenic.extras

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.os.Build
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.utils.image.isImageFile
import com.russoviller.cryogenic.utils.video.isVideoFile
import org.apache.commons.io.FileUtils
import java.io.File
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Uma pasta particular de wallpapers: cada um (imagem, GIF ou vídeo) é guardado uma única vez, pelo hash do conteúdo,
 * em `files/<pasta>/<id>.file`, com uma miniatura `<id>.thumb.jpg`.
 *
 * As predefinições ([CryoWallpaperLibrary]) e os menus de wallpapers salvos ([SavedWallpapers]) têm cada um a sua pasta,
 * com as próprias cópias: apagar de uma nunca mexe na outra.
 *
 * Todas as funções fazem E/S de disco: chame fora da thread principal.
 */
open class WallpaperFolder(private val folderName: String, private val thumbMax: Int = 640) {
    val dir: File get() = File(PathManager.DIR_FILES_PRIVATE, folderName)

    fun file(id: String) = File(dir, "$id.file")
    fun thumb(id: String) = File(dir, "$id.thumb.jpg")

    /** Lê o tipo do arquivo: null se não for imagem nem vídeo. */
    fun mediaKind(file: File): Boolean? = when {
        !file.isFile -> null
        file.isImageFile() -> false
        file.isVideoFile() -> true
        else -> null
    }

    /** Guarda [source] na biblioteca (se ainda não estiver lá) e devolve a referência. */
    fun store(source: File): WallpaperRef? {
        val video = mediaKind(source) ?: return null
        dir.mkdirs()
        val id = sha256(source)
        val target = file(id)
        if (!target.isFile || target.length() != source.length()) {
            copyAtomically(source, target)
        }
        if (!thumb(id).isFile) writeThumb(target, video, thumb(id))
        return WallpaperRef(id, video)
    }

    /**
     * Como [store], mas lê [source] uma vez só: a cópia sai inteira mesmo se o arquivo for trocado por outro no meio
     * (é o caso do wallpaper que está na tela).
     */
    fun take(source: File): WallpaperRef? {
        dir.mkdirs()
        val tmp = File(dir, "take-${System.nanoTime()}.tmp")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            source.inputStream().use { input ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        digest.update(buffer, 0, read)
                        out.write(buffer, 0, read)
                    }
                }
            }
            val video = mediaKind(tmp) ?: return null
            val id = hex(digest)
            val target = file(id)
            if (!target.isFile || target.length() != tmp.length()) {
                FileUtils.deleteQuietly(target)
                if (!tmp.renameTo(target)) FileUtils.copyFile(tmp, target)
            }
            if (!thumb(id).isFile) writeThumb(target, video, thumb(id))
            return WallpaperRef(id, video)
        } finally {
            FileUtils.deleteQuietly(tmp)
        }
    }

    /** Apaga o wallpaper [id] e a miniatura dele. */
    fun remove(id: String) {
        FileUtils.deleteQuietly(file(id))
        FileUtils.deleteQuietly(thumb(id))
    }

    /** Copia o wallpaper [ref] para [target] (ex.: o arquivo do fundo do Launcher). */
    fun restore(ref: WallpaperRef, target: File): Boolean {
        val source = file(ref.id)
        if (!source.isFile) return false
        copyAtomically(source, target)
        return true
    }

    /** Apaga da biblioteca tudo que não estiver em [keep]. */
    fun collectGarbage(keep: Set<String>) {
        dir.listFiles()?.forEach { f ->
            val id = f.name.substringBefore('.')
            if (id !in keep) FileUtils.deleteQuietly(f)
        }
    }

    /** Tamanho total ocupado pela biblioteca, em bytes. */
    fun sizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    /** Gera uma miniatura em memória (usada também para o visual atual, sem guardar nada). */
    fun decodeThumb(file: File, video: Boolean, maxSide: Int = thumbMax): Bitmap? = runCatching {
        if (video) videoFrame(file, maxSide) else decodeImage(file, maxSide)
    }.getOrNull()

    private fun writeThumb(file: File, video: Boolean, out: File) {
        val bmp = decodeThumb(file, video) ?: return
        runCatching {
            val tmp = File(out.parentFile, out.name + ".tmp")
            tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 86, it) }
            if (!tmp.renameTo(out)) {
                FileUtils.copyFile(tmp, out)
                FileUtils.deleteQuietly(tmp)
            }
        }
        bmp.recycle()
    }

    private fun decodeImage(file: File, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        return upright(scaleDown(bmp, maxSide), file)
    }

    /** Foto tirada com o celular em pé: o arquivo vem deitado, com a posição certa anotada nele. */
    private fun upright(bmp: Bitmap, file: File): Bitmap {
        val note = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val turn = Matrix()
        when (note) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> turn.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> turn.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> turn.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { turn.setRotate(90f); turn.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> turn.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { turn.setRotate(-90f); turn.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> turn.setRotate(270f)
            else -> return bmp
        }
        val turned = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, turn, true)
        if (turned != bmp) bmp.recycle()
        return turned
    }

    private fun videoFrame(file: File, maxSide: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val frame = if (Build.VERSION.SDK_INT >= 27) {
                retriever.getScaledFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxSide, maxSide)
            } else {
                retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } ?: retriever.frameAtTime
            frame?.let { scaleDown(it, maxSide) }
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleDown(bmp: Bitmap, maxSide: Int): Bitmap {
        val longest = max(bmp.width, bmp.height)
        if (longest <= maxSide) return bmp
        val scale = maxSide.toFloat() / longest
        val scaled = Bitmap.createScaledBitmap(
            bmp,
            (bmp.width * scale).roundToInt().coerceAtLeast(1),
            (bmp.height * scale).roundToInt().coerceAtLeast(1),
            true
        )
        if (scaled != bmp) bmp.recycle()
        return scaled
    }

    /** Copia para um arquivo temporário e só então troca pelo destino, para nunca deixar um arquivo pela metade. */
    private fun copyAtomically(source: File, target: File) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        FileUtils.deleteQuietly(tmp)
        FileUtils.copyFile(source, tmp)
        FileUtils.deleteQuietly(target)
        if (!tmp.renameTo(target)) {
            FileUtils.copyFile(tmp, target)
            FileUtils.deleteQuietly(tmp)
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(1 shl 16).use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return hex(digest)
    }

    private fun hex(digest: MessageDigest) = digest.digest().joinToString("") { "%02x".format(it) }.take(32)
}
