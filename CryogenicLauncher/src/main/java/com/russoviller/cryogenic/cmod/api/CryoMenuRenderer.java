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
 * API 4: replaces the whole Cryo-Mode menu (the bottom dock with the wings) with your own View.
 * The Launcher still draws the scrim behind it, the panels of the entries and handles the back
 * button. Register it with {@link CryoGameApi#setMenuRenderer}.
 */
public interface CryoMenuRenderer {
    /**
     * Creates the menu View each time the menu opens. Read the buttons from
     * {@link CryoMenuHost#getEntries()} and call {@link CryoMenuHost#open} when one is tapped.
     */
    View createMenu(CryoMenuHost host);

    /** The menu closed (the View is being removed). */
    default void onMenuClosed() {}
}
