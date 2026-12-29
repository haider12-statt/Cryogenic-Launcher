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

import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.russoviller.cryogenic.filemanager.ui.components.HeroWallpaperStore
import com.russoviller.cryogenic.filemanager.ui.components.PortraitWallpaperStore
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.utils.image.isGifFile
import com.russoviller.cryogenic.utils.logging.Logger
import com.russoviller.cryogenic.viewmodel.BackgroundViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.apache.commons.io.FileUtils
import java.io.File

private const val TAG = "SavedWallpapers"

/** Os lugares do Launcher que têm o próprio menu de wallpapers salvos: o fundo, o cartão 16:9 e o cartão 9:16. */
enum class WallpaperSlot { MAIN, HERO, PORTRAIT }

/** Um wallpaper guardado num dos menus. */
@Serializable
data class SavedWallpaper(
    val id: String,
    val video: Boolean = false,
    val gif: Boolean = false,
    val bytes: Long = 0L,
    val addedAt: Long = 0L
)

/**
 * Tudo que a pessoa já colocou de wallpaper no Launcher, separado por lugar: o que ela escolheu na galeria e o que veio
 * nas predefinições que instalou.
 *
 * É independente das predefinições: pasta e lista próprias (`files/saved_wallpapers` e `saved_wallpapers.json`), com cópias
 * só destes menus. Apagar um wallpaper aqui não mexe em nenhuma predefinição nem no que está na tela.
 */
object SavedWallpapers {
    /** Espaço que sempre sobra no celular: sem ele, um wallpaper novo é usado mas não é guardado. */
    private const val KEEP_FREE = 300L * 1024 * 1024

    private val folder = WallpaperFolder("saved_wallpapers", thumbMax = 1080)
    private val indexFile: File get() = File(PathManager.DIR_FILES_PRIVATE, "saved_wallpapers.json")
    private val backupFile: File get() = File(PathManager.DIR_FILES_PRIVATE, "saved_wallpapers.json.bak")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Guardar, trocar e apagar rodam aqui: fechar a janela ou o menu não interrompe nada no meio. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    /** O que está num lugar: tamanho e data do arquivo dizem se ele mudou, sem precisar ler tudo de novo. */
    @Serializable
    private data class Shown(val id: String, val bytes: Long, val modified: Long)

    @Serializable
    private data class Index(
        val lists: Map<WallpaperSlot, List<SavedWallpaper>> = emptyMap(),
        /** apagados pela pessoa: só voltam se ela colocar de novo ou instalar uma predefinição com eles */
        val removed: Map<WallpaperSlot, Set<String>> = emptyMap(),
        val shown: Map<WallpaperSlot, Shown> = emptyMap(),
        /** os wallpapers das predefinições que já estavam instaladas antes destes menus existirem já entraram */
        val presetsAdded: Boolean = false
    )

    private var index: Index? = null

    /** Os wallpapers de cada menu, do mais novo para o mais antigo. */
    var lists by mutableStateOf<Map<WallpaperSlot, List<SavedWallpaper>>>(emptyMap())
        private set

    /** O wallpaper de cada menu que está na tela agora. */
    var shown by mutableStateOf<Map<WallpaperSlot, String>>(emptyMap())
        private set

    /** Lendo a lista ou copiando wallpapers para ela. */
    var busy by mutableStateOf(false)
        private set

    /** O último wallpaper não coube no celular. */
    var noSpace by mutableStateOf(false)
        private set

    fun thumb(item: SavedWallpaper): File = folder.thumb(item.id)

    private fun fileOf(slot: WallpaperSlot): File = when (slot) {
        WallpaperSlot.MAIN -> PathManager.FILE_LAUNCHER_BACKGROUND
        WallpaperSlot.HERO -> HeroWallpaperStore.file
        WallpaperSlot.PORTRAIT -> PortraitWallpaperStore.file
    }

    private fun refOf(preset: CryoPreset, slot: WallpaperSlot): WallpaperRef? = when (slot) {
        WallpaperSlot.MAIN -> preset.background
        WallpaperSlot.HERO -> preset.hero
        WallpaperSlot.PORTRAIT -> preset.portrait
    }

    /** Lê a lista e confere o que está na tela. Na primeira vez, junta também o que veio nas predefinições já instaladas. */
    fun refresh(): Job = scope.launch {
        WallpaperSlot.entries.forEach { slot -> step { look(slot) } }
        var first = false
        step { first = !read().presetsAdded }
        if (!first) return@launch
        CryoPresets.load()
        CryoPresets.presets.forEach { addAll(it, again = false) }
        step { write(read().copy(presetsAdded = true)) }
    }

    /** Um wallpaper novo acabou de ser colocado em [slot] pela pessoa. */
    fun keep(slot: WallpaperSlot): Job = scope.launch { step { look(slot, byPerson = true) } }

    /** Uma predefinição acabou de ser instalada: os wallpapers dela entram nos menus. */
    fun keep(preset: CryoPreset): Job = scope.launch { addAll(preset, again = true) }

    /** Uma predefinição acabou de ser aplicada: os wallpapers dela são os que estão na tela. */
    fun applied(preset: CryoPreset): Job = scope.launch {
        WallpaperSlot.entries.forEach { slot -> step { look(slot, knownId = refOf(preset, slot)?.id) } }
    }

    /** Coloca [item] em [slot]. */
    fun use(slot: WallpaperSlot, item: SavedWallpaper, background: BackgroundViewModel?): Job {
        shown = shown + (slot to item.id)
        return scope.launch { step {
            val target = fileOf(slot)
            //já é o que está na tela: não recarrega (um vídeo voltaria para o começo)
            if (read().shown[slot]?.let { it.id == item.id && it.bytes == target.length() && it.modified == target.lastModified() } == true) return@step
            if (folder.restore(WallpaperRef(item.id, item.video), target)) {
                write(read().let { it.copy(shown = it.shown + (slot to Shown(item.id, target.length(), target.lastModified()))) })
                when (slot) {
                    WallpaperSlot.MAIN -> background?.reload()
                    WallpaperSlot.HERO -> HeroWallpaperStore.refresh()
                    WallpaperSlot.PORTRAIT -> PortraitWallpaperStore.refresh()
                }
            } else {
                //o arquivo sumiu da pasta: tira da lista em vez de deixar um quadro que não faz nada
                write(read().let { it.copy(lists = it.lists + (slot to it.list(slot).filterNot { w -> w.id == item.id })) })
                look(slot)
            }
        } }
    }

    /** Apaga [item] só do menu de [slot]. O que está na tela e as predefinições ficam como estão. */
    fun delete(slot: WallpaperSlot, item: SavedWallpaper): Job {
        lists = lists + (slot to lists[slot].orEmpty().filterNot { it.id == item.id })
        return scope.launch { step {
            val now = read()
            val after = now.copy(
                lists = now.lists + (slot to now.list(slot).filterNot { it.id == item.id }),
                removed = now.removed + (slot to now.removed[slot].orEmpty() + item.id)
            )
            write(after)
            //o mesmo arquivo pode estar no menu de outro lugar
            if (after.lists.values.none { list -> list.any { it.id == item.id } }) folder.remove(item.id)
            withContext(Dispatchers.Main) { noSpace = false }
        } }
    }

    // ------------------------------------------------------------------

    private fun Index.list(slot: WallpaperSlot) = lists[slot].orEmpty()

    /** Um passo por vez. Quem juntar vários wallpapers faz um passo para cada, para um toque no menu nunca esperar por todos. */
    private suspend fun step(block: suspend () -> Unit) = lock.withLock {
        withContext(Dispatchers.Main) { busy = true }
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.warning(TAG, "Could not update the saved wallpapers", e)
        } finally {
            withContext(NonCancellable + Dispatchers.Main) { busy = false }
        }
    }

    /** Confere o que está em [slot]; se for algo que ainda não está na lista, guarda uma cópia. [knownId]: quem trocou já sabe qual é. */
    private suspend fun look(slot: WallpaperSlot, byPerson: Boolean = false, knownId: String? = null) {
        val file = fileOf(slot)
        val now = read()
        if (!file.isFile) {
            if (slot in now.shown) write(now.copy(shown = now.shown - slot))
            return
        }
        val known = now.shown[slot]?.takeIf { it.bytes == file.length() && it.modified == file.lastModified() }
        if (known != null && !byPerson) return
        val stamp = file.length() to file.lastModified()
        if (knownId != null && (now.list(slot).any { it.id == knownId } || knownId in now.removed[slot].orEmpty())) {
            write(now.copy(shown = now.shown + (slot to Shown(knownId, stamp.first, stamp.second))))
            return
        }
        val item = copy(file, System.currentTimeMillis()) ?: return
        val hidden = item.id in now.removed[slot].orEmpty()
        val list = now.list(slot)
        write(
            now.copy(
                shown = now.shown + (slot to Shown(item.id, stamp.first, stamp.second)),
                lists = when {
                    //apagado pela pessoa, e quem trouxe de volta foi uma predefinição aplicada: continua fora da lista
                    hidden && !byPerson -> now.lists
                    byPerson -> now.lists + (slot to listOf(item) + list.filterNot { it.id == item.id })
                    list.any { it.id == item.id } -> now.lists
                    else -> now.lists + (slot to listOf(item) + list)
                },
                removed = if (hidden && byPerson) now.removed + (slot to now.removed[slot].orEmpty() - item.id) else now.removed
            )
        )
        if (hidden && !byPerson && read().lists.values.none { l -> l.any { it.id == item.id } }) folder.remove(item.id)
    }

    /** Os wallpapers de uma predefinição, cada um no menu do lugar dele. */
    private suspend fun addAll(preset: CryoPreset, again: Boolean) = WallpaperSlot.entries.forEach { slot ->
        step {
            val ref = refOf(preset, slot) ?: return@step
            val now = read()
            if (now.list(slot).any { it.id == ref.id } || (!again && ref.id in now.removed[slot].orEmpty())) return@step
            val source = CryoWallpaperLibrary.file(ref.id)
            if (!source.isFile) return@step
            val item = copy(source, preset.createdAt) ?: return@step
            write(
                now.copy(
                    lists = now.lists + (slot to (now.list(slot) + item).sortedByDescending { it.addedAt }),
                    removed = now.removed + (slot to now.removed[slot].orEmpty() - item.id)
                )
            )
        }
    }

    /** Uma cópia de [source] na pasta destes menus. */
    private suspend fun copy(source: File, addedAt: Long): SavedWallpaper? {
        folder.dir.mkdirs()
        if (folder.dir.usableSpace < source.length() + KEEP_FREE) {
            withContext(Dispatchers.Main) { noSpace = true }
            return null
        }
        withContext(Dispatchers.Main) { noSpace = false }
        val ref = folder.take(source) ?: return null
        val file = folder.file(ref.id)
        return SavedWallpaper(ref.id, ref.video, !ref.video && file.isGifFile(), file.length(), addedAt)
    }

    private suspend fun read(): Index = index ?: run {
        val saved = listOf(indexFile, backupFile).firstNotNullOfOrNull { f -> runCatching { json.decodeFromString(Index.serializer(), f.readText()) }.getOrNull() }
        //some da lista o que não tem mais arquivo e da pasta o que não está em nenhuma lista (cópia interrompida)
        val clean = (saved ?: Index()).let { it.copy(lists = it.lists.mapValues { (_, list) -> list.filter { w -> folder.file(w.id).isFile } }) }
        if (saved != null) folder.collectGarbage(clean.lists.values.flatten().map { it.id }.toSet())
        clean.also { publish(it) }
    }

    private suspend fun write(next: Index) {
        val tmp = File(indexFile.parentFile, indexFile.name + ".tmp")
        tmp.writeText(json.encodeToString(Index.serializer(), next))
        //a lista anterior fica guardada: se esta se estragar, os wallpapers não somem do menu
        if (indexFile.isFile) indexFile.renameTo(backupFile)
        if (!tmp.renameTo(indexFile)) {
            FileUtils.copyFile(tmp, indexFile)
            FileUtils.deleteQuietly(tmp)
        }
        publish(next)
    }

    private suspend fun publish(next: Index) {
        index = next
        withContext(Dispatchers.Main) {
            lists = next.lists
            shown = next.shown.mapValues { it.value.id }
        }
    }

    /** Esquece o que está na memória (os testes começam do zero). */
    @VisibleForTesting
    internal fun forget() {
        index = null
        lists = emptyMap()
        shown = emptyMap()
        noSpace = false
    }
}
