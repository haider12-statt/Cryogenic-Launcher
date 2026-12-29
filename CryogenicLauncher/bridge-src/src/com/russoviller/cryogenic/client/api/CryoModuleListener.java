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

/**
 * API 4: a module of the mod (declared in menu/menu.json or added by the Android side) was turned
 * on/off or one of its settings changed in the Cryo-Mode menu. Game thread.
 */
public interface CryoModuleListener {
    void onModuleChanged(String moduleId, boolean enabled);

    /** A setting of the module changed (value as text: "true", "0.75", "#FF00FF", "Blue"...). */
    default void onSettingChanged(String moduleId, String key, String value) {}
}
