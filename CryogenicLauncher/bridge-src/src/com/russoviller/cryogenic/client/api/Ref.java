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

import java.util.List;

/**
 * API 4: a game object read with Mojang names, on any version/loader.
 *
 * <pre>
 * Ref player = client.player();
 * if (player.exists()) {
 *     double x = player.call("getX").asDouble(0);
 *     float health = player.call("getHealth").asFloat(0);
 *     player.call("setSprinting", true);
 * }
 * client.options().get("gamma").call("set", 1.0);
 * Ref diamond = Ref.type("net.minecraft.world.item.Items").get("DIAMOND");
 * </pre>
 *
 * <p>Calling things on an empty Ref (null object) gives empty Refs (safe chains). A member that
 * does not exist throws {@link CryoRefException} with the class and the name.</p>
 */
public abstract class Ref {

    public static Ref of(Object object) {
        return runtime().ref(object);
    }

    /** Static access to a game class (Mojang name). */
    public static Ref type(String mojangClassName) {
        return runtime().type(mojangClassName);
    }

    private static CryoClientRuntime runtime() {
        CryoClientRuntime r = CryoClientRuntime.Holder.INSTANCE;
        if (r == null) throw new IllegalStateException("Cryogenic client bridge not running");
        return r;
    }

    /** The wrapped object (null when empty; for a type Ref, the Class). */
    public abstract Object raw();

    /** True when there is an object (or a class). */
    public abstract boolean exists();

    /** Mojang name of the object class (e.g. "net.minecraft.client.player.LocalPlayer"). */
    public abstract String typeName();

    /** Runtime class of the object. */
    public abstract Class<?> runtimeClass();

    /** True if the object is an instance of this Mojang class (or interface). */
    public abstract boolean is(String mojangClassName);

    /** True if the object (or type) has a field or method with this Mojang name. */
    public abstract boolean has(String memberName);

    /** Reads a field (Mojang name), including private and inherited ones. */
    public abstract Ref get(String field);

    /** Writes a field (also final instance fields). Returns this Ref. */
    public abstract Ref set(String field, Object value);

    /** Calls a method (Mojang name), picked by name and arguments. */
    public abstract Ref call(String method, Object... args);

    /** Calls the overload with this descriptor (Mojang names), e.g. "(DDD)V". */
    public abstract Ref callExact(String method, String descriptor, Object... args);

    /** Creates an object of this type: Ref.type("...Vec3").create(1.0, 2.0, 3.0). */
    public abstract Ref create(Object... args);

    /** Elements of a List/Collection/Iterable/array/Map values, each wrapped. */
    public abstract List<Ref> list();

    public abstract int asInt(int def);
    public abstract long asLong(long def);
    public abstract float asFloat(float def);
    public abstract double asDouble(double def);
    public abstract boolean asBoolean(boolean def);

    /** String.valueOf(object), or null when empty. For game Component texts: the plain text. */
    public abstract String asString();

    /** The object cast to a Java type (null when empty or not that type). */
    public abstract <T> T as(Class<T> type);

    @Override
    public String toString() {
        return "Ref(" + typeName() + ")";
    }
}
