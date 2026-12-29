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

/**
 * API 3: how a floating window in the game looks and behaves ({@link CryoGameApi#openWindow}
 * and {@link CryoGameApi#addWidget}). Every setter returns the same object, so you can chain:
 * <pre>new CryoWindowOptions("player").title("Music").size(340, 220).opacity(0.95f)</pre>
 * Sizes and positions are in dp. The window always stays inside the screen.
 */
public final class CryoWindowOptions {

    /** Position value meaning "center of the screen". */
    public static final int CENTER = Integer.MIN_VALUE;

    /** Unique id of the window inside your mod (letters, numbers, _ . -). */
    public final String id;
    public CharSequence title = "";
    /** Small round icon in the title bar (null = the mod icon). */
    public Bitmap icon;
    public int widthDp = 320;
    public int heightDp = 220;
    public int minWidthDp = 140;
    public int minHeightDp = 90;
    /** Left edge (dp from the left of the screen), or {@link #CENTER}. */
    public int xDp = CENTER;
    /** Top edge (dp from the top of the screen), or {@link #CENTER}. */
    public int yDp = CENTER;
    /** The user can resize it (handle in the bottom right corner). */
    public boolean resizable = true;
    /** Shows the close button. */
    public boolean closable = true;
    /** Shows the minimize button (collapses to the title bar). */
    public boolean minimizable = true;
    /** Remembers where the user left the window (position, size, minimized) between games. */
    public boolean rememberBounds = true;
    /** 0.2 .. 1 */
    public float opacity = 1f;
    /** Hides the title bar: the content fills the whole window (drag it from a View of yours with
     *  {@link CryoGameWindow#startDrag}). */
    public boolean frameless = false;

    public CryoWindowOptions(String id) {
        this.id = id;
    }

    public CryoWindowOptions title(CharSequence title) { this.title = title; return this; }
    public CryoWindowOptions icon(Bitmap icon) { this.icon = icon; return this; }
    public CryoWindowOptions size(int widthDp, int heightDp) { this.widthDp = widthDp; this.heightDp = heightDp; return this; }
    public CryoWindowOptions minSize(int widthDp, int heightDp) { this.minWidthDp = widthDp; this.minHeightDp = heightDp; return this; }
    public CryoWindowOptions position(int xDp, int yDp) { this.xDp = xDp; this.yDp = yDp; return this; }
    public CryoWindowOptions resizable(boolean value) { this.resizable = value; return this; }
    public CryoWindowOptions closable(boolean value) { this.closable = value; return this; }
    public CryoWindowOptions minimizable(boolean value) { this.minimizable = value; return this; }
    public CryoWindowOptions rememberBounds(boolean value) { this.rememberBounds = value; return this; }
    public CryoWindowOptions opacity(float value) { this.opacity = value; return this; }
    public CryoWindowOptions frameless(boolean value) { this.frameless = value; return this; }
}
