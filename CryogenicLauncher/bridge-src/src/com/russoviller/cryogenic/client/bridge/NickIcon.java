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
import com.russoviller.cryogenic.client.api.CryoCallback;
import com.russoviller.cryogenic.client.api.CryoHookCallback;
import com.russoviller.cryogenic.client.api.Ref;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * The launcher icon at the left of the nick of everyone who plays with Cryogenic Launcher (config "nick=1").
 *
 * <p>There is no server of ours: the game already tells the server which parts of the skin to show (one byte, 7 bits in use) and
 * the server repeats that byte to every player nearby. The free bit says "Cryogenic". The game itself ignores it, so nobody else
 * sees anything different.</p>
 *
 * <p>White icon = phone, blue icon = PC (config "device=pc"). Three signs tell them apart, and the PC version sends all of them:
 * the end of the chat session id; "cryoDevice" in the skin of who hosts the room; and the cape bit of that same byte, which means
 * nothing for who has no cape: off on the PC, on on the phone.</p>
 *
 * <p>The icon is a letter of a small font of ours, added to the game as one more resource pack in memory. So the game draws it with
 * the nick: same distance, same walls in front, same shaders.</p>
 */
final class NickIcon {
    static final NickIcon INSTANCE = new NickIcon();

    /** The bit of the skin parts that the game does not use. */
    static final int MARK = 0x80;
    /** The cape bit of the same byte. */
    static final int CAPE = 0x01;
    private static final int NONE = 0, PHONE = 1, PC = 2;
    private static final String[] LETTERS = {null, "\ue0c7", "\ue0c8"};
    private static final String FONT = "cryogenic:icon";
    private static final String[] FILES = {"assets/cryogenic/font/icon.json", "assets/cryogenic/textures/font/icon.png", "assets/cryogenic/textures/font/icon_pc.png"};
    private static final long REMEMBER_MS = 1000L;
    /** The last 16 bits of the chat session id of who plays on the PC. */
    private static final long SESSION_PC = 0xC0DEL;
    private static final String SKIN_CAPE = "\"CAPE\"", SKIN_PC = "\"cryoDevice\":\"pc\"";
    /** When to look for the player's own cape after entering a world, in ticks, and how many times. */
    private static final int CAPE_FIRST = 100, CAPE_EVERY = 100, CAPE_LOOKS = 6;

    /** Also show the player's own nick in third person. */
    boolean own;
    /** This is the PC version. */
    boolean pc;
    /** The player's cape comes from the Launcher and only exists on this device: for the others there is no cape. */
    boolean localCape;
    /** The account may have a cape of its own. */
    boolean capePossible = true;
    File dir;
    /** The font is in the game: without it the letter would be an empty box. */
    private volatile boolean fontReady;
    private final Object[] icons = new Object[PC + 1];
    private Object last;
    /** null = not known yet */
    private volatile Boolean hasCape;
    /** The parts the player chose to show, before our bits. */
    private volatile int chosen = 0x7F;
    private int worldTicks;
    private final Map<Object, long[]> known = new WeakHashMap<Object, long[]>();

    private NickIcon() {}

    void install() {
        hook("net.minecraft.server.packs.repository.PackRepository", "openAllSelected", At.RETURN, new CryoHookCallback() {
            @Override public void call(CryoCallback ci) { addFont(ci); }
        });
        //quem usa o Launcher avisa: ClientInformation (1.20.2+) ou direto no pacote (antes)
        hook("net.minecraft.client.Options", "buildPlayerInformation", At.RETURN, new CryoHookCallback() {
            @Override public void call(CryoCallback ci) {
                Object marked = marked(ci.getReturnValue());
                if (marked != null) ci.setReturnValue(marked);
            }
        });
        hook("net.minecraft.network.protocol.game.ServerboundClientInformationPacket", "<init>", At.HEAD, new CryoHookCallback() {
            @Override public void call(CryoCallback ci) {
                if (ci.args().length >= 6 && ci.arg(0) instanceof String && ci.arg(4) instanceof Integer) ci.setArg(4, mark((Integer) ci.arg(4)));
            }
        });
        if (pc) hook("net.minecraft.network.chat.LocalChatSession", "create", At.RETURN, new CryoHookCallback() {
            @Override public void call(CryoCallback ci) {
                Object marked = markedSession(ci.getReturnValue());
                if (marked != null) ci.setReturnValue(marked);
            }
        });
        //o nick em cima da cabeça: 1.21.2+ pergunta o texto antes; até a 1.21.1 ele vem pronto para desenhar
        hook("net.minecraft.client.renderer.entity.EntityRenderer", "getNameTag", At.RETURN, new CryoHookCallback() {
            @Override public void call(CryoCallback ci) {
                Object name = decorated(ci.arg(0), ci.getReturnValue());
                if (name != null) ci.setReturnValue(name);
            }
        });
        hook("net.minecraft.client.renderer.entity.player.PlayerRenderer", "renderNameTag", At.HEAD, new CryoHookCallback() {
            @Override public void call(CryoCallback ci) {
                Object name = decorated(ci.arg(0), ci.arg(1));
                if (name == null) return;
                try { ci.setArg(1, name); } catch (IllegalArgumentException otherMod) { /* um texto próprio de outro mod: fica como ele quis */ }
            }
        });
        if (own) hook("net.minecraft.client.renderer.entity.LivingEntityRenderer", "shouldShowName", At.RETURN, new CryoHookCallback() {
            @Override public void call(CryoCallback ci) {
                if (!Boolean.TRUE.equals(ci.getReturnValue()) && ownNickVisible(ci.arg(0))) ci.setReturnValue(Boolean.TRUE);
            }
        });
    }

    private static void hook(String type, String method, At at, CryoHookCallback cb) {
        Bridge.addHook("bridge", type, method, null, at, cb);
    }

    private static Ref type(String name) {
        return RuntimeImpl.INSTANCE.type(name);
    }

    private static boolean has(String name) {
        return RuntimeImpl.INSTANCE.findClass(name) != null;
    }

    private static Ref minecraft() {
        return RefImpl.ofType(Bridge.minecraftClass != null ? Bridge.minecraftClass : RuntimeImpl.INSTANCE.findClass("net.minecraft.client.Minecraft")).call("getInstance");
    }

    // ------------------------------------------------------------------ a fonte com o ícone

    private void addFont(CryoCallback ci) {
        Object now = ci.getReturnValue();
        if (!(now instanceof List)) return;
        try {
            unpack();
            List<Object> packs = new ArrayList<Object>((List<?>) now);
            packs.add(pack());
            ci.setReturnValue(packs);
            Arrays.fill(icons, null);
            fontReady = true;
        } catch (Throwable t) {
            fontReady = false;
            Bridge.log("Nick icon not available on this version: " + t);
        }
    }

    private Object pack() {
        if (has("net.minecraft.server.packs.PackLocationInfo")) {
            Ref info = type("net.minecraft.server.packs.PackLocationInfo").create("cryogenic_nick", text("Cryogenic Launcher").raw(),
                type("net.minecraft.server.packs.repository.PackSource").get("BUILT_IN").raw(), Optional.empty());
            return type("net.minecraft.server.packs.PathPackResources").create(info, dir.toPath()).raw();
        }
        if (has("net.minecraft.server.packs.PathPackResources")) return type("net.minecraft.server.packs.PathPackResources").create("cryogenic_nick", dir.toPath(), true).raw();
        return type("net.minecraft.server.packs.FolderPackResources").create(dir).raw();
    }

    private void unpack() throws Exception {
        for (String name : FILES) {
            InputStream in = NickIcon.class.getResourceAsStream("/cryogenic-nick/" + name);
            if (in == null) throw new IllegalStateException(name + " missing");
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            try {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) data.write(buf, 0, n);
            } finally {
                in.close();
            }
            File f = new File(dir, name);
            if (f.length() == data.size() && f.lastModified() > 0L && f.lastModified() >= jarTime()) continue;
            f.getParentFile().mkdirs();
            FileOutputStream out = new FileOutputStream(f);
            try { data.writeTo(out); } finally { out.close(); }
        }
    }

    private static long jarTime() {
        try {
            return new File(NickIcon.class.getProtectionDomain().getCodeSource().getLocation().toURI()).lastModified();
        } catch (Throwable t) {
            return Long.MAX_VALUE;
        }
    }

    // ------------------------------------------------------------------ o texto

    private static Ref text(String s) {
        if (has("net.minecraft.network.chat.TextComponent")) return type("net.minecraft.network.chat.TextComponent").create(s);
        return type("net.minecraft.network.chat.Component").call("literal", s);
    }

    private Object icon(int device) {
        if (icons[device] == null) {
            boolean identifier = has("net.minecraft.resources.Identifier");
            Ref id = type(identifier ? "net.minecraft.resources.Identifier" : "net.minecraft.resources.ResourceLocation").call("tryParse", FONT);
            Ref font = has("net.minecraft.network.chat.FontDescription$Resource") ? type("net.minecraft.network.chat.FontDescription$Resource").create(id) : id;
            icons[device] = text(LETTERS[device]).call("setStyle", type("net.minecraft.network.chat.Style").get("EMPTY").call("withFont", font)).raw();
        }
        return icons[device];
    }

    /** The nick with the icon in front, or null to leave it as it is. */
    private Object decorated(Object entity, Object name) {
        //o jogo tem duas entradas para o mesmo desenho (a de tipo genérico chama a outra)
        if (!fontReady || entity == null || name == null || name == last) return null;
        int device = device(entity);
        if (device == NONE) return null;
        last = text("").call("append", icon(device)).call("append", name).raw();
        return last;
    }

    // ------------------------------------------------------------------ quem usa o Launcher

    /** {@link #NONE}, {@link #PHONE} or {@link #PC}. */
    private int device(Object entity) {
        long now = System.currentTimeMillis();
        synchronized (known) {
            long[] k = known.get(entity);
            if (k != null && now - k[0] < REMEMBER_MS) return (int) k[1];
        }
        int device = NONE;
        try { device = look(entity); } catch (Throwable t) { if (known.isEmpty()) Bridge.log("Nick icon: could not read a player: " + t); }
        synchronized (known) { known.put(entity, new long[]{now, device}); }
        return device;
    }

    private int look(Object entity) {
        Ref e = Ref.of(entity);
        if (!e.is("net.minecraft.world.entity.player.Player")) return NONE;
        Ref minecraft = minecraft();
        if (entity == minecraft.get("player").raw()) return pc ? PC : PHONE;
        int parts = e.call("getEntityData").call("get", e.get("DATA_PLAYER_MODE_CUSTOMISATION").raw()).asInt(0);
        if ((parts & MARK) == 0) return NONE;
        //os NPCs dos servidores costumam vir com todos os bits ligados: eles não são jogadores da lista
        Object uuid = e.call("getUUID").raw();
        if (uuid instanceof UUID && ((UUID) uuid).version() == 2) return NONE;
        Ref info = minecraft.call("getConnection").call("getPlayerInfo", uuid);
        if (!info.exists()) return NONE;
        if (sessionOfPc(info)) return PC;
        String skin = skin(info);
        if (skin.contains(SKIN_PC)) return PC;
        return deviceOf(parts, skin.contains(SKIN_CAPE));
    }

    /** What the byte alone says. Who has a cape may simply have turned it off, so there it says nothing about the device. */
    static int deviceOf(int parts, boolean cape) {
        if ((parts & MARK) == 0) return NONE;
        return (parts & CAPE) == 0 && !cape ? PC : PHONE;
    }

    /** The parts to send: with our bit and, for who has no cape, with the cape bit saying where the game is running. */
    private int mark(int parts) {
        chosen = parts;
        Boolean cape = hasCape;
        return marked(parts, cape != null ? cape : capePossible, pc);
    }

    static int marked(int parts, boolean cape, boolean pc) {
        if (!cape) parts = pc ? parts & ~CAPE : parts | CAPE;
        return parts | MARK;
    }

    private static boolean sessionOfPc(Ref info) {
        try {
            if (!info.has("getChatSession")) return false;
            Ref session = info.call("getChatSession");
            Object id = session.exists() ? session.call("sessionId").raw() : null;
            return id instanceof UUID && (((UUID) id).getLeastSignificantBits() & 0xFFFFL) == SESSION_PC;
        } catch (Throwable t) {
            return false;
        }
    }

    /** LocalChatSession is a record (id, keys): the same keys, with an id that ends in {@link #SESSION_PC}. */
    private static Object markedSession(Object session) {
        if (session == null) return null;
        try {
            Ref r = Ref.of(session);
            Object id = r.call("sessionId").raw();
            if (!(id instanceof UUID)) return null;
            UUID marked = new UUID(((UUID) id).getMostSignificantBits(), ((UUID) id).getLeastSignificantBits() & ~0xFFFFL | SESSION_PC);
            return RefImpl.ofType(session.getClass()).create(marked, r.call("keyPair").raw()).raw();
        } catch (Throwable t) {
            Bridge.log("Nick icon: chat session left as it is: " + t);
            return null;
        }
    }

    /**
     * A few looks after entering a world: does the account have a cape that the others can see? The answer changes what the cape bit
     * may say, so the parts are sent again when it does.
     */
    void onTick(Object player) {
        if (player == null) {
            worldTicks = 0;
            return;
        }
        int t = ++worldTicks - CAPE_FIRST;
        if (t < 0 || t % CAPE_EVERY != 0 || t / CAPE_EVERY >= CAPE_LOOKS) return;
        try {
            Ref minecraft = minecraft();
            Ref info = minecraft.call("getConnection").call("getPlayerInfo", Ref.of(player).call("getUUID").raw());
            boolean cape = info.exists() && skin(info).contains(SKIN_CAPE) || !localCape && drawnCape(Ref.of(player));
            //a textura pode demorar a chegar: "não tem capa" só vale depois de olhar mais de uma vez
            boolean sure = cape || hasCape == null && !capePossible || t / CAPE_EVERY >= (hasCape == null ? 2 : 5);
            if (!sure || hasCape != null && hasCape == cape) return;
            int before = mark(chosen);
            hasCape = cape;
            if (mark(chosen) != before) minecraft.get("options").call("broadcastOptions");
        } catch (Throwable e) {
            worldTicks = Integer.MAX_VALUE / 2;
            Bridge.log("Nick icon: could not look for the cape: " + e);
        }
    }

    /** The skin data of a player in the list, as text ("" = none). */
    private static String skin(Ref info) {
        Ref profile = info.call("getProfile");
        Object all = profile.call(profile.has("getProperties") ? "getProperties" : "properties").call("get", "textures").raw();
        if (!(all instanceof Iterable)) return "";
        for (Object one : (Iterable<?>) all) {
            Ref property = Ref.of(one);
            String value = property.call(property.has("getValue") ? "getValue" : "value").asString();
            if (value != null) return new String(Base64.getMimeDecoder().decode(value), StandardCharsets.UTF_8);
        }
        return "";
    }

    private static boolean drawnCape(Ref player) {
        if (player.has("getCloakTextureLocation")) return player.call("getCloakTextureLocation").exists();
        if (!player.has("getSkin")) return false;
        Ref skin = player.call("getSkin");
        return skin.call(skin.has("capeTexture") ? "capeTexture" : "cape").exists();
    }

    /** ClientInformation is a record: the same values, with our bit. */
    private Object marked(Object info) {
        if (info == null) return null;
        Ref r = Ref.of(info);
        int parts = r.get("modelCustomisation").asInt(-1);
        if (parts < 0 || (parts & MARK) != 0) return null;
        List<Object> values = new ArrayList<Object>(9);
        for (String f : new String[]{"language", "viewDistance", "chatVisibility", "chatColors", "modelCustomisation", "mainHand", "textFilteringEnabled", "allowsListing", "particleStatus"}) {
            if (f.equals("particleStatus") && !r.has(f)) continue;
            values.add(f.equals("modelCustomisation") ? (Object) mark(parts) : r.get(f).raw());
        }
        return RefImpl.ofType(info.getClass()).create(values.toArray()).raw();
    }

    // ------------------------------------------------------------------ o próprio nick

    /** Third person, HUD on, and not the little doll of the inventory. */
    private boolean ownNickVisible(Object entity) {
        if (Bridge.minecraftClass == null) return false;
        Ref minecraft = minecraft();
        if (entity == null || entity != minecraft.get("player").raw()) return false;
        Object camera = minecraft.get("options").call("getCameraType").raw();
        if (!(camera instanceof Enum) || "FIRST_PERSON".equals(((Enum<?>) camera).name())) return false;
        if (Ref.of(entity).call("isInvisible").asBoolean(false)) return false;
        boolean modern = !minecraft.has("screen");
        Ref gui = minecraft.get("gui");
        if (modern ? gui.get("hud").call("isHidden").asBoolean(false) : minecraft.get("options").get("hideGui").asBoolean(false)) return false;
        Ref screen = modern ? gui.call("screen") : minecraft.get("screen");
        return !screen.is("net.minecraft.client.gui.screens.inventory.AbstractContainerScreen");
    }
}
