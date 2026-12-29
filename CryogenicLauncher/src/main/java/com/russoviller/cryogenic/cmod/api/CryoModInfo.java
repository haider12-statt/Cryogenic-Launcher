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

/** API 2: information of an installed Launcher Mod (from its cmod.json). */
public final class CryoModInfo {
    private final String id, name, version, author, description, website;
    private final int apiVersion;
    private final boolean enabled, hasGameSide;

    public CryoModInfo(String id, String name, String version, String author, String description,
                       String website, int apiVersion, boolean enabled, boolean hasGameSide) {
        this.id = id;
        this.name = name;
        this.version = version;
        this.author = author;
        this.description = description;
        this.website = website;
        this.apiVersion = apiVersion;
        this.enabled = enabled;
        this.hasGameSide = hasGameSide;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getVersion() { return version; }
    public String getAuthor() { return author; }
    public String getDescription() { return description; }
    public String getWebsite() { return website; }
    public int getApiVersion() { return apiVersion; }
    public boolean isEnabled() { return enabled; }
    /** True if the mod also runs inside the game ("gameMain" in cmod.json). */
    public boolean hasGameSide() { return hasGameSide; }
}
