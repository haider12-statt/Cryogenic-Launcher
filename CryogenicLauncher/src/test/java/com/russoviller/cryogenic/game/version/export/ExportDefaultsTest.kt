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

package com.russoviller.cryogenic.game.version.export

import com.russoviller.cryogenic.BuildKeys
import com.russoviller.cryogenic.game.version.export.data.FileSelectionData
import com.russoviller.cryogenic.game.version.export.data.Selected
import com.russoviller.cryogenic.game.version.export.data.getSelectedFiles
import com.russoviller.cryogenic.game.version.export.data.selectExportDefaults
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** O que já vem marcado na tela de exportar modpack. */
class ExportDefaultsTest {
    private fun dir(name: String, vararg children: String) = FileSelectionData(File(name), child = children.map { FileSelectionData(File(name, it)) })
    private fun file(name: String) = FileSelectionData(File(name))

    @Test
    fun onlyTheFour() {
        val chosen = listOf(dir(BuildKeys.LAUNCHER_IDENTIFIER, "version.config"), dir("config", "sodium.json"), dir("mods", "a.jar", "b.jar"), file("options.txt"))
        val rest = listOf(
            dir("resourcepacks", "x.zip"), dir("shaderpacks", "y.zip"), dir("saves", "level.dat"), dir("schematics", "z.litematic"), dir("logs", "latest.log"), dir(".fabric", "r.jar"), dir("mods_old", "c.jar"),
            dir("defaultconfigs", "d.toml"), file("servers.dat"), file("optionsof.txt"), file("optionsshaders.txt"), file("usercache.json")
        )
        val all = chosen + rest
        all.selectExportDefaults()
        assertEquals(5, runBlocking { FileSelectionData.refreshTreeSelect(all) })
        chosen.forEach { assertEquals(it.file.name, Selected.Selected, it.selected.value) }
        rest.forEach { assertEquals(it.file.name, Selected.Unselected, it.selected.value) }
        assertEquals(setOf("version.config", "sodium.json", "a.jar", "b.jar", "options.txt"), all.getSelectedFiles().map { it.name }.toSet())
    }
}
