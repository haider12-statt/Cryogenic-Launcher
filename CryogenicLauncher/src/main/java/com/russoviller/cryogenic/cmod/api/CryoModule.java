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

/**
 * API 4: a module of a menu skin (a button of the Cryo-Mode menu that turns a feature on/off and
 * has settings): declared in menu/menu.json or added with {@link CryoGameApi#addModule}.
 * The state is saved in the mod settings (keys "module.&lt;id&gt;" and "module.&lt;id&gt;.&lt;setting&gt;"),
 * so the launcher side, the game side and the client side (inside Minecraft) all see it.
 */
public interface CryoModule {
    String getId();

    /** Id of the mod that declared it. */
    String getModId();

    String getName();

    boolean isEnabled();

    /** Turns it on/off (as if tapped in the menu): listeners and the client side are told. */
    void setEnabled(boolean enabled);

    /** Value of a setting as text ("true", "0.75", "#FF33AAFF", "Blue"), or def. */
    String getSetting(String key, String def);

    /** Changes a setting (as if changed in the menu). */
    void setSetting(String key, String value);
}
