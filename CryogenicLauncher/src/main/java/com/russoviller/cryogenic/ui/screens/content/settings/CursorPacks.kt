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

package com.russoviller.cryogenic.ui.screens.content.settings

import android.app.DownloadManager
import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.russoviller.cryogenic.bridge.CursorShape
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.Normalizer

/**
 * Os packs de setas inteiros, com nome, para trocar de tema com um toque (ou pedindo para a Hyoka). Entra aqui todo pack baixado pelo
 * site e todo .zip importado no estilo do mouse. A ponta de cada seta continua sendo a que a pessoa ajustou ([CursorLibrary]).
 */
object CursorPacks {
    private const val TAG = "CursorPacks"
    private const val INFO = "pack.json"
    /** já procurou os packs baixados antes desta lista existir */
    private const val SEARCHED = ".searched"

    /** Um pack guardado: cada seta dele é um arquivo com o nome do tipo. */
    data class Pack(val id: String, val name: String, val time: Long, val images: Map<CursorShape, File>) {
        /** a imagem que representa o pack */
        val cover: File? get() = images[CursorShape.Arrow] ?: images.values.firstOrNull()
    }

    /** do mais recente para o mais antigo */
    var packs by mutableStateOf<List<Pack>>(emptyList()); private set
    /** o que está no mouse agora (null = as setas do Launcher, ou uma mistura) */
    var inUse by mutableStateOf<String?>(null); private set

    private val lock = Mutex()
    private var loaded = false
    /** (nos testes a pasta é outra) */
    internal var root: () -> File = { File(PathManager.DIR_MOUSE_POINTER, "packs") }

    suspend fun load(context: Context?) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (!loaded) { if (context != null) runCatching { findOld(context) }.onFailure { Logger.warning(TAG, "Old packs could not be read", it) }; loaded = true }
            refresh()
        }
    }

    private fun refresh() {
        packs = root().listFiles { f -> f.isDirectory }.orEmpty().mapNotNull(::read).sortedByDescending { it.time }
        inUse = runCatching { current() }.getOrNull()
    }

    private fun read(dir: File): Pack? = runCatching {
        val o = JSONObject(File(dir, INFO).readText())
        val images = CursorShape.entries.mapNotNull { s -> File(dir, s.name).takeIf { it.isFile }?.let { s to it } }.toMap()
        if (images.isEmpty()) null else Pack(dir.name, o.getString("name"), o.optLong("time"), images)
    }.getOrNull()

    /** Guarda um pack. O mesmo conteúdo com outro nome continua sendo um pack só; [again] = a pessoa corrigiu as setas deste mesmo pack. */
    suspend fun save(file: String, images: Map<CursorShape, ByteArray>, again: String? = null): Pack? = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching { store(file, images, System.currentTimeMillis(), again) }.onFailure { Logger.warning(TAG, "Pack could not be saved", it) }.getOrNull().also { refresh() }
        }
    }

    private fun store(file: String, images: Map<CursorShape, ByteArray>, time: Long, again: String? = null): Pack? {
        if (images.isEmpty()) return null
        val id = MessageDigest.getInstance("SHA-1").apply { for ((s, b) in images.toSortedMap(compareBy { it.ordinal })) { update(s.name.toByteArray()); update(b) } }.digest().joinToString("") { "%02x".format(it) }.take(20)
        val dir = File(root(), id); val old = read(dir)
        if (again != null && again != id) File(root(), again).deleteRecursively()
        dir.mkdirs()
        for ((s, b) in images) File(dir, s.name).writeBytes(b)
        File(dir, INFO).writeText(JSONObject().put("name", old?.name ?: free(tidy(file), id)).put("time", time).toString())
        return read(dir)
    }

    /** Dois packs diferentes com o mesmo nome: o segundo ganha um número. */
    private fun free(name: String, id: String): String {
        val taken = root().listFiles().orEmpty().filter { it.name != id }.mapNotNull { read(it)?.name?.lowercase() }.toSet()
        return if (name.lowercase() !in taken) name else (2..99).map { "$name $it" }.first { it.lowercase() !in taken }
    }

    /** Põe o pack inteiro no mouse virtual. Os tipos que ele não tem voltam para a seta do Launcher: não fica metade de outro tema. */
    suspend fun apply(pack: Pack): Int = withContext(Dispatchers.IO) {
        lock.withLock {
            var n = 0
            for (slot in pointerSlots) {
                CursorLibrary.saveCurrent(slot.shape, slot.file, slot.hotspot.getValue())
                val image = pack.images[slot.shape]
                if (image == null) { slot.file.delete(); continue }
                //pela lista de salvas: assim volta também a ponta que a pessoa tinha ajustado
                val item = CursorLibrary.save(slot.shape, image.readBytes(), null) ?: continue
                CursorLibrary.equip(item, slot.file, slot.hotspot); n++
            }
            refresh(); n
        }.also { CursorLibrary.changed() }
    }

    /** De volta às setas do Launcher; as que estavam em uso continuam salvas. */
    suspend fun reset() = withContext(Dispatchers.IO) {
        lock.withLock { for (s in pointerSlots) { CursorLibrary.saveCurrent(s.shape, s.file, s.hotspot.getValue()); s.file.delete() }; refresh() }
        CursorLibrary.changed()
    }

    suspend fun rename(pack: Pack, name: String) = withContext(Dispatchers.IO) {
        val clean = name.trim().take(40); if (clean.isEmpty()) return@withContext
        lock.withLock { File(File(root(), pack.id), INFO).writeText(JSONObject().put("name", clean).put("time", pack.time).toString()); refresh() }
    }

    suspend fun delete(pack: Pack) = withContext(Dispatchers.IO) { lock.withLock { File(root(), pack.id).deleteRecursively(); refresh() } }

    /** Qual dos packs é o que está no mouse: todas as setas dele, e nenhuma de fora. */
    private fun current(): String? {
        val now = pointerSlots.filter { it.file.isFile }.associate { it.shape to it.file }
        if (now.isEmpty()) return null
        return packs.firstOrNull { p -> p.images.keys == now.keys && p.images.all { (s, f) -> f.length() == now.getValue(s).length() && f.readBytes().contentEquals(now.getValue(s).readBytes()) } }?.id
    }

    /** Os packs que a pessoa já tinha baixado pelo site antes: o Android ainda lembra dos downloads do Launcher. */
    private fun findOld(context: Context) {
        val mark = File(root().apply { mkdirs() }, SEARCHED); if (mark.exists()) return
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        class Old(val id: Long, val name: String, val time: Long)
        val list = ArrayList<Old>()
        manager.query(DownloadManager.Query().setFilterByStatus(DownloadManager.STATUS_SUCCESSFUL))?.use { c ->
            val id = c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID); val url = c.getColumnIndexOrThrow(DownloadManager.COLUMN_URI)
            val title = c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE); val time = c.getColumnIndexOrThrow(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP)
            while (c.moveToNext()) {
                val link = c.getString(url).orEmpty(); val name = c.getString(title).orEmpty().ifBlank { link.substringAfterLast('/').substringBefore('?') }
                if (SetasAutoInstall.isPack(name, link, null, "")) list += Old(c.getLong(id), name, c.getLong(time))
            }
        }
        for (o in list) runCatching {
            val entries = ParcelFileDescriptor.AutoCloseInputStream(manager.openDownloadedFile(o.id)).use { readSetasZip(it) }
            store(o.name, classifySetas(entries).mapValues { it.value.bytes }, o.time)
        }.onFailure { Logger.info(TAG, "Old download is gone: ${o.name}") }
        mark.writeText("1")
    }

    // ------------------------------------------------------------------------------------------------------------------------ nomes

    private val noise = Regex("(?i)\\b(pack|pacote|setas?|setinhas?|cursor(es|s)?|pointers?|mouse|animad[ao]s?|animated|personalizad[ao]s?|custom|russo ?viller|cryogenic|by|zip|png|gif)\\b")
    /** "Setas_Hatsune-Miku (1).zip" → "Hatsune Miku" */
    internal fun tidy(file: String): String {
        val plain = runCatching { java.net.URLDecoder.decode(file, "UTF-8") }.getOrDefault(file)
        val base = plain.substringAfterLast('/').replace(Regex("(?i)\\.zip$"), "").replace(Regex("(?i)(?<![a-z\\d])v?\\d+(\\.\\d+)+"), " ").trim().replace(Regex("\\s*\\(\\d+\\)$"), "").replace(Regex("(?<=[a-z])(?=[A-Z])"), " ").replace(Regex("[_+.\\-]+"), " ").replace(Regex("\\s+"), " ").trim()
        val name = noise.replace(base, " ").replace(Regex("(?i)^\\s*(d[aeo]s?|of|the)\\b"), " ").replace(Regex("\\s+"), " ").trim().ifEmpty { base.ifEmpty { "Pack" } }
        return name.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }.take(40)
    }

    private fun words(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").split(Regex("[^\\p{L}\\d]+")).filter { it.isNotEmpty() }

    /** Os packs que a pessoa quis dizer, do mais parecido para o menos; vale nome pela metade, sem espaço e com um errinho. */
    fun find(asked: String, from: List<Pack> = packs, atLeast: Double = 0.45): List<Pack> {
        val want = words(asked); if (want.isEmpty()) return emptyList()
        val scored = from.map { p ->
            val have = words(p.name); val glued = have.joinToString("")
            p to want.sumOf { w -> have.maxOfOrNull { h -> alike(w, h) }.let { maxOf(it ?: 0.0, if (w.length >= 4 && w in glued) 0.8 else 0.0) } } / want.size + (if (want == have || want.joinToString("") == glued) 0.5 else 0.0)
        }.filter { it.second >= atLeast }.sortedByDescending { it.second }
        val best = scored.firstOrNull()?.second ?: return emptyList()
        return scored.filter { it.second >= best - 0.12 }.map { it.first }
    }

    private fun alike(a: String, b: String): Double = when {
        a == b -> 1.0
        a.length >= 3 && b.startsWith(a) || b.length >= 3 && a.startsWith(b) -> 0.8
        minOf(a.length, b.length) >= 4 && distance(a, b) <= minOf(a.length, b.length).let { if (it >= 9) 3 else if (it >= 7) 2 else 1 } -> 0.7
        else -> 0.0
    }
    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) { val next = IntArray(b.length + 1); next[0] = i; for (j in 1..b.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1); row = next }
        return row[b.length]
    }
}
