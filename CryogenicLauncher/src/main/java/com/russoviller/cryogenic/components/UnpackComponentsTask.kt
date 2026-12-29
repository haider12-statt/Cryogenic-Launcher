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

import android.content.Context
import com.russoviller.cryogenic.path.PathManager
import org.apache.commons.io.FileUtils
import java.io.File
import java.util.concurrent.atomic.AtomicLong

class UnpackComponentsTask(context: Context, val component: Components) : UnpackSingleTask(
    context = context,
    rootDir = PathManager.DIR_COMPONENTS,
    assetsDirName = component.assetsDir,
    fileDirName = component.component
) {
    override suspend fun copyFiles(dir: File) {
        val source = component.pack ?: return super.copyFiles(dir)
        shared.take(
            group = group(component),
            others = { siblings().filter { UnpackComponentsTask(context, it).checkState() != InstallableItem.State.FINISHED }.map(::group).toSet() },
            stillThere = { dir.list().orEmpty().isNotEmpty() },
            onProgress = ::updateProgress
        ) { groups, report ->
            val pack = CryoPack(context, source)
            val targets = groups.associateWith { g ->
                val folder = File(rootDir, siblings().first { group(it) == g }.component)
                FileUtils.deleteDirectory(folder)
                val total = pack.parts.sumOf { it.groups[g] ?: 0L }.coerceAtLeast(1L); val done = AtomicLong()
                CryoPack.Target(folder) { n -> report(g, (done.addAndGet(n.toLong()).toFloat() / total).coerceAtMost(1f)) }
            }
            pack.extract(pack.parts, targets)
        }
    }

    private fun siblings() = Components.entries.filter { it.pack == component.pack }
    private fun group(c: Components) = c.assetsDir.substringAfterLast('/')

    private companion object {
        val shared = SharedExtraction()
    }
}
