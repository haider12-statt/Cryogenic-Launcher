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

package com.russoviller.cryogenic.components

import android.content.Context
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.utils.file.VerifiedFiles
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.CRC32

/**
 * Confere, byte a byte, os arquivos de um componente já extraído com os do APK.
 *
 * O arquivo "version" só diz qual pacote foi extraído, não se os arquivos estão inteiros: um .jar
 * corrompido ou cortado no armazenamento (ex.: MioLibPatcher.jar) passava na verificação e o Java
 * fechava ao abrir o jogo ("ClassNotFoundException: com.mio.libpatcher.MainAgent" ao carregar o
 * -javaagent). Usado só nos componentes pequenos que o jogo carrega como agente/classpath.
 */
object ComponentIntegrity {
    /**
     * Arquivos diferentes do APK (caminho relativo), vazio = tudo certo. [seen]: os que já bateram com este mesmo APK e não mudaram
     * desde então não são lidos de novo.
     */
    fun damagedFiles(context: Context, component: Components, seen: VerifiedFiles? = null): List<String> {
        val apk = "apk" + runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        val am = context.assets
        val root = File(PathManager.DIR_COMPONENTS, component.component)
        val out = ArrayList<String>()
        fun walk(assetPath: String, rel: String) {
            val children = am.list(assetPath).orEmpty()
            for (child in children) {
                val childAsset = "$assetPath/$child"
                val childRel = if (rel.isEmpty()) child else "$rel/$child"
                val assetStream = try { am.open(childAsset) } catch (_: IOException) { null }
                if (assetStream == null) {
                    walk(childAsset, childRel)
                    continue
                }
                val file = File(root, childRel)
                if (seen?.known(file, apk) == true) { assetStream.close(); continue }
                val (assetCrc, assetLen) = assetStream.use { crcOf(it) }
                if (!file.isFile || file.length() != assetLen) {
                    out += childRel
                    continue
                }
                val fileCrc = runCatching { file.inputStream().use { crcOf(it).first } }.getOrNull()
                if (fileCrc != assetCrc) out += childRel else seen?.remember(file, apk)
            }
        }
        walk(component.assetsDir, "")
        return out
    }

    private fun crcOf(input: InputStream): Pair<Long, Long> {
        val crc = CRC32()
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            crc.update(buf, 0, n)
            total += n
        }
        return crc.value to total
    }
}
