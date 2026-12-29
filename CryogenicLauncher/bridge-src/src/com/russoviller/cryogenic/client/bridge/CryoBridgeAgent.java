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

import java.lang.instrument.Instrumentation;

/**
 * -javaagent entry: "-javaagent:CryoBridge.jar=/path/to/bridge.cfg". Never stops the game: any
 * error here is only logged.
 */
public final class CryoBridgeAgent {
    private CryoBridgeAgent() {}

    public static void premain(String args, Instrumentation inst) {
        try {
            Bridge.start(args, inst);
        } catch (Throwable t) {
            System.out.println("[CryoBridge] Failed to start: " + t);
            t.printStackTrace(System.out);
        }
    }

    public static void agentmain(String args, Instrumentation inst) {
        premain(args, inst);
    }
}
