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

import java.util.List;

/**
 * API 4: ready-made game info for client mods (HUDs like coordinates, keystrokes, CPS, armor
 * durability). The bridge reads it from the game on every frame, on any Minecraft version, so a
 * mod does not need hooks or Mojang names for the common things. Values are a snapshot of the
 * last frame; any thread can read them. Without a world, {@link #inWorld()} is false and the
 * player values are 0/empty.
 */
public interface CryoGameStats {
    /** Key names for {@link #isKeyDown}. */
    String KEY_FORWARD = "forward", KEY_BACK = "back", KEY_LEFT = "left", KEY_RIGHT = "right",
        KEY_JUMP = "jump", KEY_SNEAK = "sneak", KEY_SPRINT = "sprint", KEY_ATTACK = "attack", KEY_USE = "use";

    boolean inWorld();

    double getX();
    double getY();
    double getZ();
    /** Rotation in degrees (yaw wrapped to -180..180). */
    float getYaw();
    float getPitch();
    /** "north", "east", "south" or "west". */
    String getFacing();

    int getFps();
    /** Left clicks (attack) in the last second. */
    int getCps();
    /** Right clicks (use) in the last second. */
    int getRightCps();
    /** True while the key of that action is held (keyboard, mouse or touch controls). */
    boolean isKeyDown(String key);

    /** Horizontal speed in blocks per second. */
    double getSpeed();
    float getHealth();
    float getMaxHealth();
    int getFood();
    /** Armor points (0..20+). */
    int getArmorPoints();
    int getXpLevel();

    /** Helmet, chestplate, leggings, boots (always 4, empty slots are {@link CryoItem#EMPTY}). */
    List<CryoItem> getArmor();
    CryoItem getMainHand();
    CryoItem getOffHand();
    List<CryoEffect> getEffects();

    /** "minecraft:plains" or "" when unknown. */
    String getBiome();
    /** "minecraft:overworld", "minecraft:the_nether"... */
    String getDimension();
    /** In-game day (0, 1, 2...). */
    long getDay();
    /** In-game clock "HH:MM" (06:00 is sunrise). */
    String getTimeOfDay();
    /** Latency to the server in ms (0 in singleplayer). */
    int getPing();
    /** Server address or "singleplayer". */
    String getServer();
}
