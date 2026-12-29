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

package com.russoviller.cryogenic.music

/**
 * "O que está tocando agora" no player do Launcher.
 * O painel e o player flutuante leem tudo daqui.
 */
object CryoNowPlaying {
    enum class Source { PLAYER }

    val source: Source? get() = if (CryoPlayer.current != null) Source.PLAYER else null

    val key: String? get() = CryoPlayer.current?.id
    val title: String? get() = CryoPlayer.current?.title
    val artist: String? get() = CryoPlayer.current?.artist

    /** Capa embutida no arquivo da música (ou null). */
    val art: Any? get() = CryoPlayer.localArt
    val artSmall: Any? get() = CryoPlayer.localArt

    val playing: Boolean get() = CryoPlayer.playing
    val buffering: Boolean get() = CryoPlayer.buffering
    val durationMs: Long get() = CryoPlayer.durationMs

    fun positionMs(): Long = CryoPlayer.positionMs()
    fun togglePlay() = CryoPlayer.togglePlay()
    fun next() = CryoPlayer.next()
    fun previous() = CryoPlayer.previous()
    fun seekTo(ms: Long) = CryoPlayer.seekTo(ms)

    val volumeAvailable: Boolean get() = true

    /** Volume só da música, de 0 a 1 (não muda o som do jogo). */
    val volume: Float get() = CryoPlayer.volume
    fun setVolume(value: Float) = CryoPlayer.setVolumeLevel(value)
    fun saveVolume() = CryoPlayer.saveVolume()
}
