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

import android.view.View;

/**
 * API 3: a floating widget that the user turns on/off in the game, in the CryoMods panel of the
 * Cryo-Mode menu (button next to the "CRYOGENIC" logo). Register it with
 * {@link CryoGameApi#addWidget}. The launcher creates the window, remembers if it was on and where
 * it was, and calls {@link #createView} every time the widget is shown.
 *
 * <p>Examples: a YouTube or Spotify player (use {@link CryoGameApi#createWebView}), a notes
 * pad, a chat, a timer, a map, a calculator... anything made of Android Views.</p>
 */
public interface CryoWidget {

    /** Creates the content of the widget. Main thread. */
    View createView(CryoGameWindow window);

    /** The widget was turned off or the game is closing: stop players, timers... Main thread. */
    default void onHidden(CryoGameWindow window) {
    }
}
