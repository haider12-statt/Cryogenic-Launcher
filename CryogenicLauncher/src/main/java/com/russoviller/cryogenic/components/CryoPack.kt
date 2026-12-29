/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.russoviller.cryogenic.components

import android.app.ActivityManager
import android.content.Context
import android.system.Os
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val TAG = "CryoPack"

/**
 * Lê os pacotes que juntam o Java (runtimes/java) e o LWJGL (app_runtime/lwjgl) no APK. Quem escreve é o cryopack.gradle.kts, que
 * também explica o formato: cada parte é um .xz com a tabela dos arquivos e, em seguida, os pedaços deles misturados. Um arquivo
 * pode continuar em outra parte, por isso as partes podem ser extraídas ao mesmo tempo.
 */
class CryoPack(private val context: Context, private val dir: String) {
    /** Uma parte e quantos bytes de cada grupo (jre-17, 3.4.1...) existem nela. */
    class Part(val name: String, val groups: Map<String, Long>)

    /** Para onde vai um grupo. [accept] escolhe arquivos (caminho, tamanho); [onBytes] = quanto acabou de ser gravado. */
    class Target(val dir: File, val accept: (String, Long) -> Boolean = { _, _ -> true }, val onBytes: (Int) -> Unit = {})

    /** Todas as partes do pacote (as "bin-" são de uma arquitetura só). */
    val parts: List<Part> by lazy {
        context.assets.open("$dir/index").bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() }.map { l ->
                val f = l.trim().split(' ')
                Part(f[0], f.drop(1).associate { it.substringBefore('=') to it.substringAfter('=').toLong() })
            }.toList()
        }
    }

    /** Extrai os grupos de [targets] das partes [from], várias ao mesmo tempo quando a memória deixa. */
    @Throws(IOException::class)
    suspend fun extract(from: List<Part>, targets: Map<String, Target>) {
        val needed = from.filter { p -> p.groups.keys.any { it in targets } }
        try { extract(needed, targets, lanes()) } catch (e: OutOfMemoryError) {
            //faltou memória para várias ao mesmo tempo: refaz uma por vez
            Logger.warning(TAG, "Not enough memory to unpack in parallel, trying one part at a time", e)
            extract(needed, targets, 1)
        }
    }

    private suspend fun extract(needed: List<Part>, targets: Map<String, Target>, lanes: Int) = coroutineScope {
        val gate = Semaphore(lanes.coerceAtMost(needed.size).coerceAtLeast(1))
        needed.map { p ->
            async(Dispatchers.IO) {
                gate.withPermit { context.assets.open("$dir/${p.name}.xz").use { read(it, targets) { isActive } } }
                ensureActive()
            }
        }.awaitAll()
        Unit
    }

    /** Cada parte precisa do dicionário inteiro na memória: num aparelho com pouca, vai uma ou duas por vez. */
    private fun lanes(): Int {
        val rt = Runtime.getRuntime(); val free = rt.maxMemory() - (rt.totalMemory() - rt.freeMemory())
        val low = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
        return minOf(rt.availableProcessors(), (free / 3 / LANE_BYTES).toInt(), if (low) 2 else 6).coerceAtLeast(1)
    }

    companion object {
        private const val MAGIC = 0x43525950
        private const val LANE_BYTES = 20L shl 20
        private const val JAR = 1; private const val LINK = 2; private const val DIR = 3

        private class Item(val group: String, val path: String, val kind: Int, val size: Long, val start: Long, val crc: Int, val link: String) {
            var left = 0
            var out: Sink? = null
            val sum = CRC32()
        }
        private class Sink(val stream: OutputStream, val zip: ZipOutputStream?, val raf: RandomAccessFile?)

        /**
         * Lê uma parte e grava o que [targets] pediu; para assim que o último arquivo pedido fica pronto.
         * @return quantos arquivos foram gravados
         */
        @Throws(IOException::class)
        internal fun read(raw: InputStream, targets: Map<String, Target>, running: () -> Boolean = { true }): Int {
            val input = DataInputStream(BufferedInputStream(XZInputStream(BufferedInputStream(raw, 64 * 1024)), 128 * 1024))
            if (input.readInt() != MAGIC) throw IOException("Not a CryoPack file")
            val align = input.readInt(); val table = ByteArray(input.readInt()); input.readFully(table)
            var pos = 12L + table.size
            fun pad() { while (pos % align != 0L) { input.readByte(); pos++ } }
            pad()
            val head = DataInputStream(table.inputStream())
            val groups = List(head.readUnsignedByte()) { head.readUTF() }
            val items = Array(head.readInt()) {
                val g = groups[head.readUnsignedByte()]; val path = head.readUTF(); val kind = head.readUnsignedByte(); val size = head.readLong(); val start = head.readLong(); val crc = head.readInt()
                Item(g, path, kind, size, start, crc, if (kind == LINK) head.readUTF() else "")
            }
            val n = head.readInt()
            fun column(): IntArray { val v = IntArray(n); repeat(4) { for (i in 0 until n) v[i] = (v[i] shl 8) or head.readUnsignedByte() }; return v }
            val ids = column(); val lens = column()
            val names = arrayOfNulls<String>(n); for (i in 0 until n) if (items[ids[i]].kind == JAR) names[i] = head.readUTF()

            val wanted = BooleanArray(items.size) { k -> val it = items[k]; ".." !in it.path && targets[it.group]?.accept?.invoke(it.path, it.size) == true }
            var pending = 0
            for (id in ids) { items[id].left++; if (wanted[id]) pending++ }
            var done = 0; var buffer = ByteArray(64 * 1024)
            try {
                for (i in 0 until n) {
                    if (pending == 0) break
                    if (i and 63 == 0 && !running()) throw CancellationException("CryoPack cancelled")
                    val len = lens[i]; val item = items[ids[i]]
                    if (!wanted[ids[i]]) { var skip = len.toLong(); while (skip > 0) { val s = input.skip(skip); if (s <= 0) { input.readByte(); skip-- } else skip -= s }; pos += len; pad(); continue }
                    val target = targets.getValue(item.group); val file = File(target.dir, item.path)
                    val sink = item.out ?: open(item, file).also { item.out = it }
                    if (buffer.size < len) buffer = ByteArray(maxOf(len, buffer.size * 2))
                    input.readFully(buffer, 0, len); pos += len; pad()
                    item.sum.update(buffer, 0, len)
                    if (sink != null) {
                        val zip = sink.zip
                        if (zip != null) { zip.putNextEntry(ZipEntry(names[i]).apply { time = JAR_TIME }); zip.write(buffer, 0, len); zip.closeEntry() }
                        else sink.stream.write(buffer, 0, len)
                    }
                    target.onBytes(len); pending--
                    if (--item.left == 0) {
                        sink?.close(); item.out = null
                        if (item.sum.value.toInt() != item.crc) throw IOException("${item.group}/${item.path} is corrupted (CRC)")
                        done++
                    }
                }
            } finally {
                //deu errado no meio: fecha o que ficou aberto
                items.forEach { it.out?.let { s -> runCatching { s.close() } } }
            }
            return done
        }

        private fun Sink.close() { stream.flush(); if (zip != null) zip.close() else stream.close(); raf?.close() }

        private fun open(item: Item, file: File): Sink? {
            if (item.kind == DIR) { file.mkdirs(); return null }
            file.parentFile?.mkdirs()
            if (item.kind == LINK) {
                if (file.exists()) file.delete()
                try { Os.symlink(item.link, file.absolutePath) } catch (e: Throwable) { Logger.warning(TAG, "Failed to create symbolic link: ${file.absolutePath} -> ${item.link} (${e.message})") }
                return null
            }
            if (item.kind == JAR) { val out = BufferedOutputStream(FileOutputStream(file), 64 * 1024); return Sink(out, ZipOutputStream(out), null) }
            //o mesmo arquivo pode estar sendo gravado por outra parte, em outro pedaço dele
            val raf = RandomAccessFile(file, "rw"); raf.setLength(item.size); raf.seek(item.start)
            return Sink(BufferedOutputStream(FileOutputStream(raf.fd), 64 * 1024), null, raf)
        }

        /** 1980-02-01: todo .jar sai igual, em qualquer dia e fuso */
        private const val JAR_TIME = 318_211_200_000L
    }
}

/**
 * Vários itens da tela de instalação vêm do mesmo pacote. O primeiro que chega extrai o que todos precisam, e os outros só esperam e
 * usam o que já está pronto (em vez de cada um ler o pacote inteiro de novo).
 */
class SharedExtraction {
    private val lock = Mutex()
    private val ready = HashSet<String>()
    private var round = 0
    private var failure: IOException? = null
    private val listeners = java.util.concurrent.ConcurrentHashMap<String, (Float) -> Unit>()

    /**
     * Garante que [group] foi extraído agora. [others] = os outros grupos que também precisam ser instalados; [run] extrai de uma vez
     * os grupos que recebe, avisando o progresso de cada um. [stillThere] = o que já foi extraído continua no lugar?
     */
    @Throws(IOException::class)
    suspend fun take(group: String, others: () -> Set<String>, stillThere: () -> Boolean, onProgress: (Float) -> Unit, run: suspend (Set<String>, (String, Float) -> Unit) -> Unit) {
        listeners[group] = onProgress
        val asked = round
        try {
            lock.withLock {
                if (ready.remove(group) && stillThere()) { onProgress(1f); return }
                //a extração que ele estava esperando deu errado: é o mesmo erro para todos (quem quiser tenta de novo)
                failure?.let { if (round != asked) throw IOException(it.message, it) }
                val all = others() + group
                try {
                    run(all) { g, p -> listeners[g]?.invoke(p) }
                    failure = null; ready += all - group
                } catch (e: IOException) { failure = e; throw e } finally { round++ }
            }
        } finally { listeners.remove(group) }
    }
}
