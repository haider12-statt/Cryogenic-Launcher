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

package com.russoviller.cryogenic.game.account.wardrobe

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Immutable
import com.russoviller.cryogenic.path.PathManager
import java.io.File
import java.security.MessageDigest
import java.util.UUID

object SkinLibrary {
    @Immutable
    data class Entry(val file: File, val model: SkinModelType)

    /** As skins salvas e, entre elas, a que a conta está usando agora (se estiver guardada). */
    @Immutable
    data class Shelf(val entries: List<Entry>, val inUse: File?)

    private val dir: File
        get() = File(PathManager.DIR_FILES_PRIVATE, "skin_library")

    /** Skins que o usuário apagou: servem só para a skin em uso não voltar sozinha para a lista. */
    private val removedDir: File
        get() = File(dir, "removed")

    private const val MAX_REMOVED = 100

    private fun pngsOf(folder: File): List<File> =
        folder.listFiles { f -> f.isFile && f.name.endsWith(".png") }?.toList().orEmpty()

    private fun baseOf(file: File) = file.nameWithoutExtension.substringBeforeLast("_")

    private fun hashOf(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun list(): List<Entry> {
        return pngsOf(dir).sortedByDescending { it.lastModified() }.map { file ->
            val model = if (file.nameWithoutExtension.endsWith("_slim")) SkinModelType.ALEX else SkinModelType.STEVE
            Entry(file, model)
        }
    }

    /** Pixels já lidos: comparar as skins não decodifica cada PNG de novo (a chave muda se o arquivo mudar). */
    private val pixelCache = object : LruCache<String, Pair<Int, IntArray>>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Pair<Int, IntArray>) = value.second.size * 4
    }

    private fun pixelsOf(file: File): Pair<Int, IntArray>? {
        //sem a data: usar uma skin só muda a data dela, e o nome já leva o hash do conteúdo
        val key = if (file.parentFile == dir || file.parentFile == removedDir) "${baseOf(file)}:${file.length()}" else null
        key?.let { pixelCache.get(it) }?.let { return it }
        return readPixels(file)?.also { if (key != null) pixelCache.put(key, it) }
    }

    private fun readPixels(file: File): Pair<Int, IntArray>? {
        val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        bitmap.recycle()
        return w to pixels
    }

    private fun sameSkin(a: Pair<Int, IntArray>, b: Pair<Int, IntArray>): Boolean {
        val (wa, pa) = a
        val (wb, pb) = b
        val baseA = if (pa.size == wa * wa / 2) pa.copyOf(wa * wa) else pa
        val baseB = if (pb.size == wb * wb / 2) pb.copyOf(wb * wb) else pb
        if (wa != wb || baseA.size != baseB.size) return false
        var compared = 0
        var different = 0
        val limit = minOf(pa.size, pb.size)
        for (i in 0 until limit) {
            val x = baseA[i]
            val y = baseB[i]
            val ax = x ushr 24
            val ay = y ushr 24
            if (ax == 0 || ay == 0) continue
            compared++
            val dr = kotlin.math.abs(((x shr 16) and 0xFF) - ((y shr 16) and 0xFF))
            val dg = kotlin.math.abs(((x shr 8) and 0xFF) - ((y shr 8) and 0xFF))
            val db = kotlin.math.abs((x and 0xFF) - (y and 0xFF))
            //já passou de 2% de tudo que ainda poderia ser comparado: são skins diferentes
            if ((dr > 8 || dg > 8 || db > 8) && ++different * 50 >= limit) return false
        }
        return compared > 0 && different * 50 < compared
    }

    private fun findSame(source: File, folder: File = dir): File? {
        val pixels = pixelsOf(source) ?: return null
        return pngsOf(folder).firstOrNull { other -> pixelsOf(other)?.let { sameSkin(pixels, it) } == true }
    }

    /**
     * Lista para a tela. A skin da conta entra sozinha na lista, a não ser que o usuário já a tenha apagado:
     * antes ela era salva de novo a cada leitura, e por isso não dava para apagar.
     */
    @Synchronized
    fun open(current: File?, model: SkinModelType): Shelf {
        dedupe()
        val skin = current?.takeIf { it.isFile }
        var inUse = skin?.let { findSame(it) }
        if (skin != null && model != SkinModelType.NONE && (inUse != null || findSame(skin, removedDir) == null)) {
            store(skin, model, touch = false)
            inUse = findSame(skin)
        }
        return Shelf(list(), inUse)
    }

    /** Guarda uma skin escolhida pelo usuário (baixada, importada ou aplicada). */
    @Synchronized
    fun save(source: File, model: SkinModelType) {
        if (!source.isFile) return
        store(source, model, touch = true)
        val pixels = pixelsOf(source) ?: return
        pngsOf(removedDir).filter { old -> pixelsOf(old)?.let { sameSkin(pixels, it) } == true }.forEach { it.delete() }
    }

    private fun store(source: File, model: SkinModelType, touch: Boolean) {
        val suffix = if (model == SkinModelType.ALEX) "slim" else "wide"
        val existing = findSame(source)
        if (existing != null) {
            val target = File(dir, "${baseOf(existing)}_$suffix.png")
            if (existing != target) existing.renameTo(target)
            if (touch) target.setLastModified(System.currentTimeMillis())
            return
        }
        dir.mkdirs()
        val target = File(dir, "${hashOf(source)}_$suffix.png")
        source.copyTo(target, overwrite = true)
        target.setLastModified(System.currentTimeMillis())
    }

    fun saveBytes(bytes: ByteArray, model: SkinModelType): File {
        val temp = File(PathManager.DIR_IMAGE_CACHE, "skin_add_${UUID.randomUUID()}.png")
        temp.parentFile?.mkdirs()
        temp.writeBytes(bytes)
        save(temp, model)
        return temp
    }

    @Synchronized
    fun dedupe() {
        val files = pngsOf(dir).sortedByDescending { it.lastModified() }
        val kept = ArrayList<Pair<Int, IntArray>>()
        files.forEach { file ->
            val pixels = pixelsOf(file) ?: return@forEach
            if (kept.any { sameSkin(pixels, it) }) file.delete() else kept.add(pixels)
        }
    }

    /** @return true se a skin saiu mesmo da lista */
    @Synchronized
    fun delete(entry: Entry): Boolean {
        val base = baseOf(entry.file)
        removedDir.mkdirs()
        val now = System.currentTimeMillis()
        pngsOf(dir).filter { baseOf(it) == base }.forEach { file ->
            runCatching { file.copyTo(File(removedDir, file.name), overwrite = true).setLastModified(now) }
            file.delete()
        }
        pngsOf(removedDir).sortedByDescending { it.lastModified() }.drop(MAX_REMOVED).forEach { it.delete() }
        return pngsOf(dir).none { baseOf(it) == base }
    }

    /** O cartão da lista que tem a mesma skin de [source]. */
    @Synchronized
    fun find(source: File): File? = findSame(source)

    /** Cópia para mostrar e aplicar sem mexer no arquivo original. */
    fun copyForPreview(source: File): File {
        val cache = File(PathManager.DIR_IMAGE_CACHE, "skin_pick_${UUID.randomUUID()}")
        cache.parentFile?.mkdirs()
        return source.copyTo(cache, overwrite = true)
    }

    fun prepare(entry: Entry): File = copyForPreview(entry.file).also { entry.file.setLastModified(System.currentTimeMillis()) }
}
