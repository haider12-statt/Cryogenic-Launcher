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

package com.russoviller.cryogenic.terracotta.profile

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.russoviller.cryogenic.R
import java.io.File
import java.security.SecureRandom

/** De onde a pessoa está jogando, para o CrossPlay entre o Cryogenic de celular e o de PC. */
enum class PlayerDevice(@param:StringRes val textRes: Int, @param:DrawableRes val iconRes: Int) {
    MOBILE(R.string.terracotta_device_mobile, R.drawable.ic_cryo_phone),
    PC(R.string.terracotta_device_pc, R.drawable.ic_cryo_pc)
}

/**
 * O Terracotta não diz se a pessoa está no PC ou no celular: a sala só recebe o nome, a versão do núcleo e o número da máquina
 * (16 bytes, sorteados na primeira vez). Então:
 *
 * 1. o Cryogenic se identifica pelo começo do próprio número: "CRYM" no celular e "CRYP" no PC (os outros 12 bytes seguem
 *    sorteados, e nenhum outro launcher nota a diferença);
 * 2. para quem não tem a marca, vale a versão do núcleo. Os launchers de Android usam núcleos compilados à parte, com o código
 *    do commit no lugar da versão ("Terracotta 050b551"); os de PC usam o núcleo oficial ("Terracotta 0.4.2"). Antes do 0.4.2 os
 *    dois usavam os mesmos números, então não dá para saber e a pessoa fica sem etiqueta.
 */
object PlayerDevices {
    private const val ID_BYTES = 16
    private val MARK_MOBILE = "CRYM".toByteArray(Charsets.US_ASCII)
    private val HEX_MOBILE = hex(MARK_MOBILE)
    private val HEX_PC = hex("CRYP".toByteArray(Charsets.US_ASCII))

    private val CORE = Regex("""^Terracotta\s+v?([0-9A-Za-z.\-]+)""", RegexOption.IGNORE_CASE)
    private val COMMIT = Regex("""[0-9a-f]{7,40}""")
    private val RELEASE = Regex("""(\d+)\.(\d+)\.(\d+)""")
    private val FIRST_PC_ONLY = Triple(0, 4, 2)
    private val MOBILE_NAMES = listOf("android", "foldcraft", "zalith", "pojav", "amethyst")
    private val PC_NAMES = listOf("pcl", "hmcl", "windows", "linux", "macos")

    /** Joga pelo Cryogenic (só dá para afirmar de quem tem a marca). */
    fun isCryogenic(profile: TerracottaProfile): Boolean =
        profile.type == ProfileKind.LOCAL || marked(profile.machineID, HEX_MOBILE) || marked(profile.machineID, HEX_PC)

    /** null = não dá para saber. */
    fun of(profile: TerracottaProfile): PlayerDevice? =
        if (profile.type == ProfileKind.LOCAL) PlayerDevice.MOBILE else of(profile.machineID, profile.vendor)

    fun of(machineId: String?, vendor: String?): PlayerDevice? {
        if (marked(machineId, HEX_MOBILE)) return PlayerDevice.MOBILE
        if (marked(machineId, HEX_PC)) return PlayerDevice.PC
        val text = vendor?.trim()?.lowercase() ?: return null
        if (MOBILE_NAMES.any { it in text }) return PlayerDevice.MOBILE
        if (PC_NAMES.any { it in text }) return PlayerDevice.PC
        val core = CORE.find(text)?.groupValues?.get(1) ?: return null
        if (COMMIT.matches(core)) return PlayerDevice.MOBILE
        val (a, b, c) = RELEASE.matchEntire(core)?.destructured ?: return null
        val version = Triple(a.toIntOrNull() ?: return null, b.toIntOrNull() ?: return null, c.toIntOrNull() ?: return null)
        return if (compareValuesBy(version, FIRST_PC_ONLY, { it.first }, { it.second }, { it.third }) >= 0) PlayerDevice.PC else null
    }

    /**
     * Põe a marca do celular no número desta máquina. Tem que ser antes de o núcleo ler o arquivo (ele lê uma vez só).
     * O resto do número continua o mesmo, para a sala reconhecer a pessoa quando ela volta.
     */
    fun markThisPhone(file: File, random: (ByteArray) -> Unit = { SecureRandom().nextBytes(it) }) {
        val old = runCatching { file.readBytes() }.getOrNull()?.takeIf { it.size == ID_BYTES }
        if (old != null && MARK_MOBILE.indices.all { old[it] == MARK_MOBILE[it] }) return
        val id = old ?: ByteArray(ID_BYTES).also(random)
        MARK_MOBILE.copyInto(id)
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".new")
        tmp.writeBytes(id)
        if (!tmp.renameTo(file)) {
            file.writeBytes(id)
            tmp.delete()
        }
    }

    private fun marked(machineId: String?, mark: String) = machineId != null && machineId.startsWith(mark, ignoreCase = true)

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
}
