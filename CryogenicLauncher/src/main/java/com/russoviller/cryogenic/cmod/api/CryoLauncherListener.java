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

/** API 2: Launcher events. Override only what you need. Main thread. */
public interface CryoLauncherListener {
    /** The game is starting with this version (the game opens in its own screen/process). */
    default void onGameLaunch(String versionName) throws Exception {}

    /** The Launcher came back to the screen. */
    default void onLauncherForeground() throws Exception {}

    /** The Launcher left the screen (home, another app or the game). */
    default void onLauncherBackground() throws Exception {}

    /** Another mod was enabled (it is already running). */
    default void onModEnabled(String modId) throws Exception {}

    /** Another mod was disabled. */
    default void onModDisabled(String modId) throws Exception {}

    /** The selected game version changed (null = none). */
    default void onGameVersionSelected(String versionName) throws Exception {}
}
