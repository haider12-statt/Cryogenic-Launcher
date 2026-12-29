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
 * API 3: a modpack that your mod offers in the launcher's "Optimization" tab
 * ({@link CryoModApi#addModpack}). The user installs it with the launcher's own installer.
 *
 * <pre>
 * api.addModpack(CryoModpack.modrinth("fps-boost", "my-modpack-slug")
 *         .title("FPS Boost 1.21.1")
 *         .description("Sodium + Lithium + my configs for weak phones")
 *         .minecraft("1.21.1").loader("Fabric"));
 * </pre>
 */
public final class CryoModpack {

    public static final String CURSEFORGE = "curseforge";
    public static final String MODRINTH = "modrinth";
    /** Direct link to a .mrpack or CurseForge .zip file. */
    public static final String URL = "url";

    /** Unique id inside your mod. */
    public final String id;
    /** {@link #CURSEFORGE}, {@link #MODRINTH} or {@link #URL}. */
    public final String platform;
    /** CurseForge project id, Modrinth project id/slug, or the download link (https). */
    public final String target;
    public CharSequence title = "";
    public CharSequence description = "";
    public Bitmap icon;
    /** Only shown to the user (e.g. "1.21.1"). */
    public String minecraftVersion;
    /** Only shown to the user (e.g. "Fabric"). */
    public String loader;

    public CryoModpack(String id, String platform, String target) {
        this.id = id;
        this.platform = platform;
        this.target = target;
    }

    public static CryoModpack curseForge(String id, String projectId) { return new CryoModpack(id, CURSEFORGE, projectId); }
    public static CryoModpack modrinth(String id, String projectIdOrSlug) { return new CryoModpack(id, MODRINTH, projectIdOrSlug); }
    public static CryoModpack url(String id, String downloadUrl) { return new CryoModpack(id, URL, downloadUrl); }

    public CryoModpack title(CharSequence title) { this.title = title; return this; }
    public CryoModpack description(CharSequence description) { this.description = description; return this; }
    public CryoModpack icon(Bitmap icon) { this.icon = icon; return this; }
    public CryoModpack minecraft(String version) { this.minecraftVersion = version; return this; }
    public CryoModpack loader(String loader) { this.loader = loader; return this; }
}
