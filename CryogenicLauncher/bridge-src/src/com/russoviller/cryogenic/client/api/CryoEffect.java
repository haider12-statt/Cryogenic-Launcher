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

/** API 4: an active effect of the player (speed, strength...). */
public final class CryoEffect {
    /** Registry id, e.g. "minecraft:speed". */
    public final String id;
    /** 0 = level I, 1 = level II... */
    public final int amplifier;
    /** Ticks left (20 per second), -1 = infinite. */
    public final int duration;

    public CryoEffect(String id, int amplifier, int duration) {
        this.id = id == null ? "" : id;
        this.amplifier = amplifier;
        this.duration = duration;
    }

    public String getPath() {
        int i = id.indexOf(':');
        return i >= 0 ? id.substring(i + 1) : id;
    }

    /** "1:23" ("**:**" when infinite). */
    public String getDurationText() {
        if (duration < 0) return "**:**";
        int s = duration / 20;
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    @Override public String toString() { return id + " " + (amplifier + 1) + " " + getDurationText(); }
}
