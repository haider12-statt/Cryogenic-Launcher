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

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Bridge config written by the Launcher (path = agent argument). One "key=value" per line:
 * port, token, mc, loader, ns, gameDir, mojang, srg, intermediary and one "mod=" per client mod
 * (id|jar|mainClass|modDir|dataDir).
 */
final class Config {
    static final String VERSION = "1.0";

    int port;
    String token = "";
    String mc = "?";
    String loader = "vanilla";
    String ns = "";
    String gameDir = "";
    String mojang = "";
    String srg = "";
    String intermediary = "";
    /** Send the game info stream (menu skins with HUD widgets). */
    boolean stats;
    /** Tell the Launcher what is under the crosshair (touch controls). */
    boolean aim;
    /** The launcher icon next to the nick of who uses the Launcher, and the player's own nick in third person. */
    boolean nick, ownNick;
    /** The PC version (device=pc): its nick icon is blue. */
    boolean pc;
    /** cape=local (only on this device), none, or maybe (the account may have one). */
    boolean localCape, capePossible = true;
    /** No client mod in this game: only the hooks and the names that the Launcher itself needs. */
    boolean lite;
    /** Folder of this config (the bridge keeps its own files there). */
    File dir = new File(System.getProperty("java.io.tmpdir", "."));
    final List<ModEntry> mods = new ArrayList<ModEntry>();

    static final class ModEntry {
        String id, jar, main, modDir, dataDir;
    }

    static Config read(String path) throws Exception {
        Config c = new Config();
        if (path == null || path.trim().isEmpty()) return c;
        if (new File(path.trim()).getAbsoluteFile().getParentFile() != null) c.dir = new File(path.trim()).getAbsoluteFile().getParentFile();
        BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(path.trim()), StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = r.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq <= 0 || line.startsWith("#")) continue;
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                if ("port".equals(k)) c.port = Integer.parseInt(v);
                else if ("token".equals(k)) c.token = v;
                else if ("mc".equals(k)) c.mc = v;
                else if ("loader".equals(k)) c.loader = v;
                else if ("ns".equals(k)) c.ns = v;
                else if ("gameDir".equals(k)) c.gameDir = v;
                else if ("mojang".equals(k)) c.mojang = v;
                else if ("srg".equals(k)) c.srg = v;
                else if ("intermediary".equals(k)) c.intermediary = v;
                else if ("stats".equals(k)) c.stats = "1".equals(v);
                else if ("aim".equals(k)) c.aim = "1".equals(v);
                else if ("nick".equals(k)) c.nick = "1".equals(v);
                else if ("ownNick".equals(k)) c.ownNick = "1".equals(v);
                else if ("device".equals(k)) c.pc = "pc".equals(v);
                else if ("cape".equals(k)) {
                    c.localCape = "local".equals(v);
                    c.capePossible = !c.localCape && !"none".equals(v);
                }
                else if ("lite".equals(k)) c.lite = "1".equals(v);
                else if ("mod".equals(k)) {
                    String[] p = v.split("\\|", -1);
                    if (p.length < 5) continue;
                    ModEntry m = new ModEntry();
                    m.id = p[0]; m.jar = p[1]; m.main = p[2]; m.modDir = p[3]; m.dataDir = p[4];
                    c.mods.add(m);
                }
            }
        } finally {
            r.close();
        }
        return c;
    }

    Mappings.Ns namespaceHint() {
        if ("intermediary".equals(ns)) return Mappings.Ns.INTERMEDIARY;
        if ("official".equals(ns)) return Mappings.Ns.OFFICIAL;
        if ("srg".equals(ns)) return Mappings.Ns.SRG;
        return Mappings.Ns.NAMED;
    }

    File mojangFile() {
        return mojang.isEmpty() ? null : new File(mojang);
    }

    File srgFile() {
        return srg.isEmpty() ? null : new File(srg);
    }

    /** Intermediary jar: from the config or found in the game classpath. */
    File findIntermediary() {
        if (!intermediary.isEmpty() && new File(intermediary).isFile()) return new File(intermediary);
        String cp = System.getProperty("java.class.path", "");
        for (String part : cp.split(File.pathSeparator)) {
            String n = new File(part).getName();
            if (n.startsWith("intermediary") && n.endsWith(".jar")) return new File(part);
        }
        throw new IllegalStateException("intermediary jar not found");
    }
}
