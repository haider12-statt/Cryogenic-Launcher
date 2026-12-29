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

/** API 4: a registered hook. */
public interface CryoHook {
    /** True once at least one game method received this hook. */
    boolean isApplied();

    /** Turns the hook on/off without re-transforming the class (off = the callback is skipped). */
    void setEnabled(boolean enabled);

    boolean isEnabled();

    /** Removes the callback (the injected call stays, but does nothing). */
    void remove();
}
