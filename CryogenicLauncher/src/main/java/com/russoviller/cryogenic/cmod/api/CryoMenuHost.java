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

import android.app.Activity;

import java.util.List;

/** API 4: what a custom Cryo-Mode menu ({@link CryoMenuRenderer}) can use. Main thread. */
public interface CryoMenuHost {
    Activity getActivity();

    /** Buttons of the menu, in order (built-in ones first, then mod ones). */
    List<CryoMenuEntry> getEntries();

    /** Opens the entry: shows its panel (drawn by the Launcher) or runs its action. */
    void open(String entryId);

    /** Closes the whole menu. */
    void close();

    /** The style set with CryoGameApi#setMenuStyle (or the default one). */
    CryoMenuStyle getStyle();
}
