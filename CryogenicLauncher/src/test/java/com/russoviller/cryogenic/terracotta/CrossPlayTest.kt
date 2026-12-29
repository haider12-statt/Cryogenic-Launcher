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

package com.russoviller.cryogenic.terracotta

import com.google.gson.reflect.TypeToken
import com.russoviller.cryogenic.terracotta.profile.PlayerDevice
import com.russoviller.cryogenic.terracotta.profile.PlayerDevices
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** CrossPlay: quem está no PC e quem está no celular. Os estados são os que os dois núcleos mandaram numa sala de verdade. */
class CrossPlayTest {
    @get:Rule
    val dir = TemporaryFolder()

    private fun read(json: String) = TerracottaState.TerracottaStateGson
        .fromJson<TerracottaState.Ready>(json, object : TypeToken<TerracottaState.Ready>() {}.type)

    @Test
    fun pcAndMobileInTheSameRoom() {
        val asGuest = read("""{"index":5,"profile_index":1,"profiles":[{"kind":"LOCAL","machine_id":"1c0954ce29e28c88ef6df93fe0839291","name":"JogadorCelular","vendor":"Terracotta a57f15f, EasyTier v2.5.0-terracotta.2"},{"kind":"HOST","machine_id":"27cf4e97b6ea7fe1ce6cab974aa1917c","name":"JogadorPC","vendor":"Terracotta 0.4.2, EasyTier v2.5.0-terracotta.2"}],"state":"guest-ok","url":"127.0.0.1:25599"}""") as TerracottaState.GuestOK
        assertEquals(listOf(PlayerDevice.MOBILE, PlayerDevice.PC), asGuest.profiles!!.map { PlayerDevices.of(it) })
        assertEquals(listOf(true, false), asGuest.profiles!!.map { PlayerDevices.isCryogenic(it) })

        //criando a sala no celular a pessoa é HOST, sem LOCAL: vale a marca (ou a versão do núcleo)
        val asHost = read("""{"index":4,"profile_index":1,"profiles":[{"kind":"HOST","machine_id":"4352594db6ea7fe1ce6cab974aa1917c","name":"JogadorCelular","vendor":"Terracotta a57f15f, EasyTier v2.5.0-terracotta.2"},{"kind":"GUEST","machine_id":"42659496df58d8f2f99d3f93b7945f04","name":"JogadorPC","vendor":"Terracotta 0.4.2, EasyTier v2.5.0-terracotta.2"}],"room":"U/XZYU-SMBJ-GJKL-WQW5","state":"host-ok"}""") as TerracottaState.HostOK
        assertEquals(listOf(PlayerDevice.MOBILE, PlayerDevice.PC), asHost.profiles!!.map { PlayerDevices.of(it) })
        assertEquals(listOf(true, false), asHost.profiles!!.map { PlayerDevices.isCryogenic(it) })
    }

    @Test
    fun whoIsWho() {
        fun of(vendor: String?, id: String? = "00000000000000000000000000000000") = PlayerDevices.of(id, vendor)
        //FCL e Zalith (Android) / HMCL e Cryogenic de PC
        assertEquals(PlayerDevice.MOBILE, of("Terracotta 050b551, EasyTier v2.5.0-terracotta.2"))
        assertEquals(PlayerDevice.PC, of("Terracotta 0.4.2, EasyTier v2.5.0-terracotta.2"))
        assertEquals(PlayerDevice.PC, of("Terracotta 0.5.0, EasyTier v2.6.0"))
        assertEquals(PlayerDevice.PC, of("PCL CE 2.14.0, EasyTier v2.4.5"))
        //até o 0.4.1 os dois usavam o mesmo número: melhor não dizer nada do que dizer errado
        assertNull(of("Terracotta 0.4.1, EasyTier v2.5.0-terracotta.2"))
        assertNull(of("Terracotta 0.4.1-rc.2, EasyTier v2.4.5"))
        assertNull(of("Outro programa 1.0"))
        assertNull(of(null))
        assertNull(of(""))
        //a marca vale mais que a versão do núcleo
        assertEquals(PlayerDevice.PC, of("Terracotta abcdef0, EasyTier v2.5.0", "435259500102030405060708090a0b0c"))
        assertEquals(PlayerDevice.MOBILE, of("Terracotta 0.9.9, EasyTier v2.5.0", "4352594D0102030405060708090A0B0C"))
    }

    @Test
    fun theMarkKeepsTheRestOfTheId() {
        val file = File(dir.root, "rs/machine-id")
        PlayerDevices.markThisPhone(file) { it.fill(7) }
        val fresh = file.readBytes()
        assertEquals(16, fresh.size)
        assertEquals("CRYM", String(fresh, 0, 4, Charsets.US_ASCII))
        assertArrayEquals(ByteArray(12) { 7 }, fresh.copyOfRange(4, 16))

        //quem já jogava: só o começo muda, e só na primeira vez
        file.writeBytes(ByteArray(16) { (it + 1).toByte() })
        PlayerDevices.markThisPhone(file) { error("não sorteia de novo") }
        val marked = file.readBytes()
        assertEquals("CRYM", String(marked, 0, 4, Charsets.US_ASCII))
        assertArrayEquals(ByteArray(12) { (it + 5).toByte() }, marked.copyOfRange(4, 16))
        PlayerDevices.markThisPhone(file) { error("não sorteia de novo") }
        assertArrayEquals(marked, file.readBytes())

        //arquivo estragado: um número novo
        file.writeBytes(ByteArray(3))
        PlayerDevices.markThisPhone(file) { it.fill(9) }
        assertEquals(16, file.length())
        assertFalse(File(file.parentFile, "machine-id.new").exists())
    }

    @Test
    fun severalNodesLikeOnPc() {
        assertEquals(
            listOf("tcp://a.example:11010", "udp://b_c.example:11011", "https://d.example/node1"),
            parseCustomNodes(" tcp://a.example:11010, udp://b_c.example:11011;https://d.example/node1\ntcp://a.example:11010 ").map { it.toString() }
        )
        //texto que não é endereço não derruba nada
        assertTrue(parseCustomNodes("meu servidor").isEmpty())
        assertTrue(parseCustomNodes("tcp://com espaço ^^").none { it.toString().contains("^") })
        assertTrue(parseCustomNodes("").isEmpty())
    }
}
