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
 * API 4: things that happen to the player of this phone (for effects: hit particles, damage
 * flash, jump circles, landing dust, footsteps...). Game thread. Implement only what you need.
 */
public interface CryoPlayerListener {
    /** The player hit an entity (sword, hand...). */
    default void onAttack(CryoEntity target) {}

    /** The player took damage (amount in health points, 2 = one heart; 0 when unknown). */
    default void onHurt(float amount) {}

    /** The player jumped. */
    default void onJump() {}

    /** The player landed (fall distance in blocks). */
    default void onLand(float fallDistance) {}

    /** About every block walked on the ground (footsteps). */
    default void onStep() {}

    /** An entity near the player was hurt (any cause, including the player's hits). */
    default void onEntityHurt(CryoEntity entity) {}
}
