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

import android.graphics.Bitmap;

/** API 4: one button of the Cryo-Mode menu (controls, resolution, ChunkBase, CryoMods...). */
public final class CryoMenuEntry {
    /** Where the built-in menu puts it. */
    public static final String GROUP_LEFT = "left";
    public static final String GROUP_RIGHT = "right";
    /** Second page of the right wing. */
    public static final String GROUP_MORE = "more";
    /** Round button in the center (CryoMods). */
    public static final String GROUP_CENTER = "center";
    /** Top action (force close). */
    public static final String GROUP_TOP = "top";

    public final String id;
    public final String title;
    public final Bitmap icon;
    public final String group;
    /** Shows a panel when opened (otherwise it runs an action). */
    public final boolean hasPanel;
    /** Something of it is running (e.g. the live, the floating menu). */
    public final boolean active;
    /** Dangerous action (force close). */
    public final boolean danger;

    public CryoMenuEntry(String id, String title, Bitmap icon, String group, boolean hasPanel, boolean active, boolean danger) {
        this.id = id;
        this.title = title;
        this.icon = icon;
        this.group = group;
        this.hasPanel = hasPanel;
        this.active = active;
        this.danger = danger;
    }
}
