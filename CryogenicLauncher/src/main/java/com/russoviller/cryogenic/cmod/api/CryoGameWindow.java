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

import android.view.MotionEvent;
import android.view.View;

/**
 * API 3: a floating window over the game, created with {@link CryoGameApi#openWindow} (or by the
 * launcher for a widget). The user can drag it by the title bar, resize it, minimize it and close
 * it. Touches inside the window go to your Views; touches outside go to the game.
 * All methods must be called on the main thread (use api.runOnUiThread).
 */
public interface CryoGameWindow {

    String getId();

    /** Replaces the content of the window. */
    void setContent(View view);

    View getContent();

    void setTitle(CharSequence title);

    /** Shows the window again after {@link #hide()} (and brings it to the front). */
    void show();

    /** Hides the window without destroying it. */
    void hide();

    boolean isShowing();

    /** Removes the window. Calls the close listener. A new openWindow with the same id makes a new one. */
    void close();

    boolean isClosed();

    void setMinimized(boolean minimized);

    boolean isMinimized();

    /** Size in dp. */
    void setSize(int widthDp, int heightDp);

    /** Position in dp (left, top). */
    void setPosition(int xDp, int yDp);

    /** 0.2 .. 1 */
    void setOpacity(float opacity);

    /** Brings the window above the other windows. */
    void bringToFront();

    /**
     * For frameless windows: call it from an ACTION_DOWN of your own View to start dragging the
     * window with that finger.
     */
    void startDrag(MotionEvent downEvent);

    /** Called when the window is closed (by the user or by {@link #close()}). */
    void setOnCloseListener(Runnable listener);
}
