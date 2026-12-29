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

/** API 4: one page of a {@link CryoClientMenu}. Every method adds a row and returns the page. */
public interface CryoClientMenuPage {

    /** On/off switch saved under key. */
    CryoClientMenuPage toggle(String key, String label, boolean def);

    /** Slider saved under key (float). suffix is shown after the value (e.g. " chunks", "%"). */
    CryoClientMenuPage slider(String key, String label, float min, float max, float def, String suffix);

    /** "&lt; Option &gt;" selector saved under key (index of the option). */
    CryoClientMenuPage choice(String key, String label, String[] options, int def);

    /** A button; the listener gets the key with a null value. */
    CryoClientMenuPage button(String key, String label, String icon);

    /** Highlighted line with an info icon at the end of the page. */
    CryoClientMenuPage info(String text);

    /** Plain text block (title may be null). */
    CryoClientMenuPage text(String title, String body);

    /** Your own View as a row. */
    CryoClientMenuPage custom(View view);

    /** Current value of a control (Boolean, Float or Integer), as saved. */
    Object getValue(String key);

    /** Changes a control (saves it and updates the row; does not call the listener). */
    void setValue(String key, Object value);
}
