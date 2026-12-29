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

package com.russoviller.cryogenic.client.api;

/**
 * API 4: client side of a Launcher Mod, running INSIDE Minecraft Java (the game JVM), like a
 * Fabric/Forge client mod but loader independent. Declare the class in cmod.json as "clientMain"
 * and put the compiled jar in the .cmod as client/client.jar (the SDK build.sh does it from the
 * client-src/ folder).
 *
 * <p>Code here is plain Java (Java 8 bytecode) and runs in the game process: it can read and
 * change the game through {@link Ref} (Mojang names, any version 1.14.4+ and any loader), hook
 * game methods ({@link CryoClient#hook}), draw over the game ({@link CryoCanvas}) and talk to the
 * Android side of the same mod (gameMain) with {@link CryoClient#send}.</p>
 */
public interface CryoClientMod {
    /**
     * Called before Minecraft starts (the game classes are not loaded yet). Register hooks and
     * listeners here: hooks registered now are applied when the game classes load.
     */
    void onLoad(CryoClient client) throws Exception;

    /** Minecraft is running (first client tick). Called on the game thread. */
    default void onGameReady(CryoClient client) throws Exception {}

    /** The game is closing. */
    default void onGameExit() {}
}
