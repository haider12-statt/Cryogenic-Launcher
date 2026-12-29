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

import com.russoviller.cryogenic.client.api.CryoClientPrefs;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;
import java.util.Set;

/** Same .properties file as the Android side (CryoModPrefs); re-read when it changes. */
final class PrefsImpl implements CryoClientPrefs {
    private final File file;
    private final Properties props = new Properties();
    private long stamp = -1;

    PrefsImpl(File file) {
        this.file = file;
    }

    private void load() {
        long now = file.isFile() ? file.lastModified() ^ file.length() : 0L;
        if (now == stamp) return;
        props.clear();
        if (file.isFile()) {
            try {
                FileInputStream in = new FileInputStream(file);
                try { props.load(in); } finally { in.close(); }
            } catch (Exception ignored) {}
        }
        stamp = now;
    }

    private void write() {
        try {
            file.getParentFile().mkdirs();
            File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try { props.store(out, null); } finally { out.close(); }
            if (!tmp.renameTo(file)) {
                file.delete();
                tmp.renameTo(file);
            }
            stamp = file.lastModified() ^ file.length();
        } catch (Exception ignored) {}
    }

    private synchronized String raw(String key) {
        load();
        return props.getProperty(key);
    }

    private synchronized void put(String key, String value) {
        load();
        if (value == null) props.remove(key);
        else props.setProperty(key, value);
        write();
    }

    @Override public String getString(String key, String def) { String v = raw(key); return v != null ? v : def; }
    @Override public int getInt(String key, int def) { try { return Integer.parseInt(raw(key)); } catch (Exception e) { return def; } }
    @Override public float getFloat(String key, float def) { try { return Float.parseFloat(raw(key)); } catch (Exception e) { return def; } }
    @Override public boolean getBoolean(String key, boolean def) {
        String v = raw(key);
        return "true".equals(v) ? true : "false".equals(v) ? false : def;
    }
    @Override public void putString(String key, String value) { put(key, value); }
    @Override public void putInt(String key, int value) { put(key, String.valueOf(value)); }
    @Override public void putFloat(String key, float value) { put(key, String.valueOf(value)); }
    @Override public void putBoolean(String key, boolean value) { put(key, String.valueOf(value)); }
    @Override public boolean contains(String key) { return raw(key) != null; }
    @Override public synchronized Set<String> keys() { load(); return props.stringPropertyNames(); }
}
