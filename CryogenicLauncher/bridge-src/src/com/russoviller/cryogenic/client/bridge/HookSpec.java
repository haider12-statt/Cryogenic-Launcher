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

package com.russoviller.cryogenic.client.bridge;

import com.russoviller.cryogenic.client.api.At;
import com.russoviller.cryogenic.client.api.CryoHook;
import com.russoviller.cryogenic.client.api.CryoHookCallback;

import java.util.concurrent.atomic.AtomicInteger;

/** One hook: Mojang target + callback. */
final class HookSpec implements CryoHook {
    private static final AtomicInteger IDS = new AtomicInteger(0);

    final int id = IDS.getAndIncrement();
    final String owner;        // dono do hook (id do mod ou "bridge")
    final String namedClass;   // internal name (Mojang)
    final String method;       // Mojang name
    final String namedDesc;    // null = todas as sobrecargas
    final At at;
    private volatile CryoHookCallback callback;
    private volatile boolean enabled = true;
    volatile boolean applied;
    private int errors;

    HookSpec(String owner, String namedClass, String method, String namedDesc, At at, CryoHookCallback callback) {
        this.owner = owner;
        this.namedClass = namedClass;
        this.method = method;
        this.namedDesc = namedDesc;
        this.at = at;
        this.callback = callback;
    }

    boolean active() {
        return enabled && callback != null;
    }

    void fire(Dispatcher.Info info) {
        CryoHookCallback cb = callback;
        if (cb == null) return;
        try {
            cb.call(info);
        } catch (Throwable t) {
            //erro do mod nunca derruba o jogo; depois de muitos erros o hook desliga
            int n = ++errors;
            if (n <= 5) Bridge.logFor(owner, "Hook " + namedClass.replace('/', '.') + "." + method + " failed: " + t);
            if (n == 200) {
                enabled = false;
                Bridge.logFor(owner, "Hook " + method + " disabled after too many errors");
            }
        }
    }

    @Override public boolean isApplied() { return applied; }
    @Override public void setEnabled(boolean enabled) { this.enabled = enabled; }
    @Override public boolean isEnabled() { return enabled; }
    @Override public void remove() { callback = null; }
}
