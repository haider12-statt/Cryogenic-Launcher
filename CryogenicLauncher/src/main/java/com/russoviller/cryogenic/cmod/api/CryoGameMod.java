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

package com.russoviller.cryogenic.cmod.api;

/**
 * API 2: in-game side of a Launcher Mod. Declare the class in cmod.json as "gameMain". It runs in
 * the game screen (the game process), not in the Launcher: it can draw over the game, press
 * keys, move the mouse, type in the chat, read the game log and react to it.
 *
 * <p>The same classes.dex is used, but it is a different process: static fields of the Launcher
 * side are not visible here. Use {@link CryoGameApi#getPreferences()} (shared file) to pass
 * settings from the Launcher side to the game side.</p>
 */
public interface CryoGameMod {
    /** The game screen opened (the game is starting). Main thread. */
    void onGameStart(CryoGameApi api) throws Exception;

    /** The game closed (exitCode 0 = normal). Main thread. Not called if the process is killed. */
    default void onGameExit(int exitCode) throws Exception {}
}
