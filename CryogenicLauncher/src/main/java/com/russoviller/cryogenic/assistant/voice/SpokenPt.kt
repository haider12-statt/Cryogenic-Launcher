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

package com.russoviller.cryogenic.assistant.voice

/**
 * Como a voz offline em português deve ler nomes em inglês, siglas e versões. O espeak lê "mods" como "môds", "GL4ES"
 * como "gê-éle quatro és" e "26.4" sem o ponto. Só vale para a voz do aparelho: as vozes da nuvem recebem o texto original.
 */
internal object SpokenPt {
    private val names = listOf(
        "gl4es" to "gê éle quatro é ésse",
        "mobile ?glues" to "Mobail Glús",
        "mobile ?gl" to "Mobail gê éle",
        "krypton wrapper" to "Crípton Répper",
        "krypton" to "Crípton",
        "minecraft" to "Maincráft",
        "launcher" to "lóntcher",
        "launchers" to "lóntchers",
        "snapdragon" to "Esnépi drégon",
        "sodium" to "Sódium",
        "iris" to "Íris",
        "fabric" to "Fébric",
        "shaders" to "chêiders",
        "shader" to "chêider",
        "mods" to "móds",
        "mod" to "mód",
        "modpacks" to "módpéquis",
        "modpack" to "módpéqui",
        "calmaê" to "calma aí",
        "gpus" to "gê pê us",
        "gpu" to "gê pê u"
    ).map { (from, to) -> Regex("(?i)(?<![\\p{L}\\d])$from(?![\\p{L}\\d])") to to }

    /** Sozinhas entre pausas ("voltou atrás, é?", "Ô, meu bem"), a voz lia o nome destas letras: "é agudo", "ô circunflexo". */
    private val alone = Regex("(?i)(^|[,.!?…;:(]\\s*)([éêôíúà])(?=\\s*(?:[,.!?…;:)]|$))")
    private val sound = mapOf("é" to "éh", "ê" to "eh", "ô" to "oh", "í" to "ih", "ú" to "uh", "à" to "ah")

    //"26.4", "1.21.4", "25.1.1"; "1.000" continua sendo mil
    private val version = Regex("(?<![\\d.])\\d+(?:\\.\\d+)+(?![\\d])")

    fun of(text: String): String {
        var s = version.replace(text) { m ->
            if (Regex("\\d{1,3}(\\.\\d{3})+").matches(m.value)) m.value else m.value.replace(".", " ponto ")
        }
        s = alone.replace(s) { it.groupValues[1] + sound.getValue(it.groupValues[2].lowercase()) }
        for ((from, to) in names) s = from.replace(s, to)
        return s
    }
}
