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

package com.russoviller.cryogenic.agent;

import java.lang.instrument.Instrumentation;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.List;

public final class CryoKeyAgent {
    private static final String KEY_HOLDER = "moe.yushi.authlibinjector.transform.support.YggdrasilKeyTransformUnit";

    private CryoKeyAgent() {
    }

    public static void premain(String args, Instrumentation inst) {
        addKeys(args);
    }

    public static void agentmain(String args, Instrumentation inst) {
        addKeys(args);
    }

    @SuppressWarnings("unchecked")
    private static void addKeys(String args) {
        if (args == null || args.trim().isEmpty()) return;
        try {
            Class<?> holder = Class.forName(KEY_HOLDER, true, ClassLoader.getSystemClassLoader());
            List<PublicKey> keys = (List<PublicKey>) holder.getField("PUBLIC_KEYS").get(null);
            KeyFactory factory = KeyFactory.getInstance("RSA");
            for (String part : args.split(",")) {
                String encoded = part.trim();
                if (encoded.isEmpty()) continue;
                byte[] der = Base64.getDecoder().decode(encoded);
                PublicKey key = factory.generatePublic(new X509EncodedKeySpec(der));
                if (!keys.contains(key)) keys.add(key);
            }
            System.out.println("[CryoKeyAgent] Trusted upstream Yggdrasil keys: " + keys.size());
        } catch (Throwable t) {
            System.err.println("[CryoKeyAgent] Failed to add upstream Yggdrasil key: " + t);
        }
    }
}
