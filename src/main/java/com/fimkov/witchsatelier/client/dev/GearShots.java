package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.GearSeals;
import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.gametest.GearGameTests;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.attire.GearGlyphs;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Glyphs on armour and weapons for review ({@code gear_...} shots, made only when asked for by name):
 * <ul>
 * <li>{@code gear_draw_<helmet|chestplate|leggings|sword|axe>}: each drawing screen with a glyph nearly finished, the
 * pen on its last stroke;</li>
 * <li>for each look {@code v} of {@link GearSeals#look}: {@code gear_v<v>_armour} three witches in glyphed armour at
 * dusk, seen from the front, the back and the side; {@code gear_v<v>_sword_1p} and {@code _axe_1p} the glyphed weapon in
 * the hand; {@code gear_v<v>_flash_1p} the sword a moment after its glyph fired; and the film {@code film_gear_fight_v<v>},
 * a glyphed witch trading blows with a zombie;</li>
 * <li>films {@code film_gear_sword} (three linked rings drawn on a sword, then a fight) and {@code film_gear_helmet} (a
 * Lantern drawn on a helmet, put on at night).</li>
 * </ul>
 */
final class GearShots {
    private GearShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    private static final Vec3 EYE = new Vec3(0.5, 222.62, 0.5);
    private static final String[] DRAWN = {"helmet", "chestplate", "leggings", "sword", "axe"};

    private static final List<ServerPlayer> WEARERS = new ArrayList<>();
    private static Zombie zombie;
    private static int life;
    private static boolean hooked;
    /** The camera player's sword fires at the zombie on the next server tick (the flash stills). */
    private static volatile boolean strikeNow;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("gear_") || s.name().startsWith("film_gear_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("gear_")) return out;
        if (!hooked) {
            hooked = true;
            NeoForge.EVENT_BUS.addListener(GearShots::serverTick);
        }
        for (String k : DRAWN)
            out.add(new VisualCheck.Shot("gear_draw_" + k, 60, l -> stageDraw(l, k), EYE, 180, 10, true));
        for (int v = 1; v <= 3; v++) {
            out.add(new VisualCheck.Shot("gear_v" + v + "_armour", 50, l -> stageArmour(l), new Vec3(0.5, 222.75, 5.2), 180, 6, false));
            out.add(new VisualCheck.Shot("gear_v" + v + "_sword_1p", 40, l -> stageHeld(l, sword(), false), EYE, 180, 10, true));
            out.add(new VisualCheck.Shot("gear_v" + v + "_axe_1p", 40, l -> stageHeld(l, axe(), false), EYE, 180, 10, true));
            out.add(new VisualCheck.Shot("gear_v" + v + "_flash_1p", 40, l -> stageHeld(l, sword(), true), EYE, 180, 10, true));
            out.add(new VisualCheck.Shot("film_gear_fight_v" + v, 30, l -> stageFight(l), new Vec3(2.9, 222.9, 3.9), 145, 12, false, 170,
                    (l, t) -> fight(t)));
        }
        out.add(new VisualCheck.Shot("film_gear_sword", 30, l -> stageFilm(l, true), EYE, 180, 10, true,
                Math.round((OPEN_AT + SETTLE + drawnLength(SWORD_LINE) + 1.2f + 7.5f) * 20), null));
        out.add(new VisualCheck.Shot("film_gear_helmet", 30, l -> stageFilm(l, false), EYE, 180, 10, true,
                Math.round((OPEN_AT + SETTLE + drawnLength(HELMET_LINE) + 1.2f + 7f) * 20), null));
        WitchsAtelier.LOGGER.info("[visualcheck] gear shots: {}", out.size());
        return out;
    }

    // ---- what is worn and drawn ----------------------------------------------------------------------------------

    private static ItemStack sword() {
        return GearGameTests.with(new ItemStack(Items.DIAMOND_SWORD), GearGameTests.blade("fire_bolts", 3, true));
    }

    private static ItemStack axe() {
        return GearGameTests.with(new ItemStack(Items.IRON_AXE), GearGameTests.blade("gale_slash", 3, true));
    }

    private static void dress(ServerPlayer p, boolean sword) {
        p.setItemSlot(EquipmentSlot.HEAD, GearGameTests.with(new ItemStack(Items.IRON_HELMET), GearGameTests.drawn("lantern")));
        p.setItemSlot(EquipmentSlot.CHEST, GearGameTests.with(new ItemStack(Items.IRON_CHESTPLATE), GearGameTests.drawn("fire_bolts")));
        p.setItemSlot(EquipmentSlot.LEGS, GearGameTests.with(new ItemStack(Items.IRON_LEGGINGS), GearGameTests.drawn("warming_hearth")));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        if (sword) p.setItemSlot(EquipmentSlot.MAINHAND, sword());
    }

    private static ItemStack pen() {
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
        return pen;
    }

    private static Item drawnItem(String k) {
        return switch (k) {
            case "helmet" -> Items.IRON_HELMET;
            case "chestplate" -> Items.GOLDEN_CHESTPLATE;
            case "leggings" -> Items.LEATHER_LEGGINGS;
            case "sword" -> Items.IRON_SWORD;
            default -> Items.DIAMOND_AXE;
        };
    }

    /** The strokes for each drawing screen, in page units, in drawing order. */
    private static List<float[]> strokesFor(String k) {
        List<float[]> out = new ArrayList<>();
        GlyphPages.Page pg = switch (k) {
            case "helmet" -> GearGameTests.drawn("lantern");
            case "chestplate" -> GearGameTests.drawn("fire_bolts");
            case "leggings" -> GearGameTests.drawn("feather_fall");
            case "sword" -> GearGameTests.blade("fire_bolts", 3, true);
            default -> GearGameTests.blade("gale_slash", 2, true);
        };
        for (var s : pg.strokes()) out.add(s.pts().clone());
        return out;
    }

    // ---- staging ---------------------------------------------------------------------------------------------------

    private static void stage(ServerLevel l, long time) {
        leave();
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        l.setDayTime(time);
        l.setWeatherParameters(12000, 0, false, false);
        l.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false, l.getServer());
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
        p.setInvisible(false);
        var well = new ItemStack(ModItems.INKWELL.get());
        com.fimkov.witchsatelier.item.InkwellItem.setContents(well, new com.fimkov.witchsatelier.glyph.ink.LoadedInk(InkType.CONJURING, 4096));
        p.getInventory().setItem(20, well);
    }

    private static void stageDraw(ServerLevel l, String k) {
        stage(l, 6000);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(drawnItem(k)));
        p.setItemSlot(EquipmentSlot.OFFHAND, pen());
    }

    private static void stageArmour(ServerLevel l) {
        stage(l, 13200);
        var me = VisualCheck.player(l.getServer());
        if (me != null) me.setInvisible(true);
        // front, back and the right side towards the camera
        float[][] at = {{-1.3f, 0}, {0.5f, 180}, {2.3f, -90}};
        for (int i = 0; i < at.length; i++) {
            ServerPlayer w = join(l, "Gear" + i, new Vec3(BASE.getX() + at[i][0], BASE.getY() + 1, BASE.getZ() + 0.5), at[i][1]);
            dress(w, true);
        }
        life = 200;
    }

    private static void stageHeld(ServerLevel l, ItemStack held, boolean zombieToo) {
        stage(l, 13200);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.setItemSlot(EquipmentSlot.MAINHAND, held);
        GearGlyphs.ready(p);
        if (zombieToo) spawnZombie(l, new Vec3(0.5, BASE.getY() + 1, -4.5), 0);
        life = 200;
    }

    private static void spawnZombie(ServerLevel l, Vec3 at, float yaw) {
        zombie = EntityType.ZOMBIE.create(l);
        if (zombie == null) return;
        zombie.moveTo(at.x, at.y, at.z, yaw, 0);
        zombie.setYHeadRot(yaw);
        zombie.setYBodyRot(yaw);
        zombie.setNoAi(true);
        zombie.setPersistenceRequired();
        zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
        zombie.setHealth(1000);
        l.addFreshEntity(zombie);
    }

    /** A glyphed witch and a zombie face to face, seen from the front and to one side. */
    private static void stageFight(ServerLevel l) {
        stage(l, 13200);
        var me = VisualCheck.player(l.getServer());
        if (me != null) me.setInvisible(true);
        ServerPlayer w = join(l, "Gear0", new Vec3(BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() + 1.2), 180);
        dress(w, true);
        spawnZombie(l, new Vec3(BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() - 0.8), 0);
        life = 400;
    }

    /** The witch swings at the zombie every so often, and the zombie strikes back in between. */
    private static void fight(int t) {
        if (WEARERS.isEmpty() || zombie == null) return;
        ServerPlayer w = WEARERS.get(0);
        // both kept on their marks: knockback and fire would carry them off the picture
        w.teleportTo(BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() + 1.2);
        w.setYRot(180);
        w.setYHeadRot(180);
        w.setYBodyRot(180);
        w.setDeltaMovement(Vec3.ZERO);
        w.clearFire();
        w.setHealth(w.getMaxHealth());
        zombie.teleportTo(BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() - 0.8);
        zombie.setDeltaMovement(Vec3.ZERO);
        if (t % 40 == 10) {
            w.swing(InteractionHand.MAIN_HAND, true);
            w.attack(zombie);
            zombie.setHealth(1000);
        }
        if (t % 40 == 30) {
            zombie.swing(InteractionHand.MAIN_HAND, true);
            w.invulnerableTime = 0;
            w.hurt(w.damageSources().thorns(zombie), 0.5f);
            w.setHealth(w.getMaxHealth());
        }
    }

    private static void stageFilm(ServerLevel l, boolean sword) {
        stage(l, sword ? 13200 : 17000);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(sword ? Items.IRON_SWORD : Items.IRON_HELMET));
        p.setItemSlot(EquipmentSlot.OFFHAND, pen());
        GearGlyphs.ready(p);
        if (sword) spawnZombie(l, new Vec3(0.5, BASE.getY() + 1, -2.0), 0);
        life = 800;
    }

    @SuppressWarnings("removal")
    private static ServerPlayer join(ServerLevel l, String name, Vec3 at, float yaw) {
        var server = l.getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name), false);
        ServerPlayer p = new ServerPlayer(server, l, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        p.removeAllEffects();
        p.setHealth(p.getMaxHealth());
        p.deathTime = 0;
        p.clearFire();
        p.getInventory().clearContent();
        p.teleportTo(l, at.x, at.y, at.z, yaw, 0);
        p.setYHeadRot(yaw);
        p.setYBodyRot(yaw);
        GearGlyphs.ready(p);
        WEARERS.add(p);
        return p;
    }

    private static void leave() {
        for (ServerPlayer w : WEARERS) {
            w.getServer().getPlayerList().remove(w);
            w.discard();
        }
        WEARERS.clear();
        if (zombie != null) {
            zombie.discard();
            zombie = null;
        }
    }

    private static void serverTick(ServerTickEvent.Post e) {
        if (strikeNow) {
            strikeNow = false;
            var p = VisualCheck.player(e.getServer());
            if (p != null && zombie != null) {
                p.swing(InteractionHand.MAIN_HAND, true);
                GearGlyphs.struck(p, EquipmentSlot.MAINHAND, zombie);
            }
        }
        if (WEARERS.isEmpty() && zombie == null) return;
        // players made here are not ticked by a connection: their gear is ticked by hand
        for (ServerPlayer w : WEARERS) w.doTick();
        if (--life <= 0) leave();
    }

    // ---- films: the pen's way ------------------------------------------------------------------------------------

    private static final float OPEN_AT = 1.0f, SETTLE = 0.5f;

    private record Sample(float t, float u, float v, boolean down) {}

    private static final List<Sample> SWORD_LINE = timeline(strokesFor("sword"), 9f);
    private static final List<Sample> HELMET_LINE = timeline(withGap(GlyphLibrary.byName("lantern")), 6f);

    private static float drawnLength(List<Sample> line) {
        return line.isEmpty() ? 0 : line.get(line.size() - 1).t();
    }

    /** A glyph as a hand draws it: the ring left open, everything inside, then the stroke that closes the ring. */
    private static List<float[]> withGap(GlyphLibrary.Recipe recipe) {
        GlyphPages.Page pg = GlyphLibrary.draw(recipe, RandomSource.create(11), true, InkType.CONJURING);
        List<float[]> out = new ArrayList<>();
        for (var s : pg.strokes()) out.add(s.pts().clone());
        float[] ring = out.get(0);
        int n = ring.length / 2;
        double a0 = Math.atan2(ring[1], ring[0]), a1 = Math.atan2(ring[n * 2 - 1], ring[n * 2 - 2]);
        double r0 = Math.hypot(ring[0], ring[1]), r1 = Math.hypot(ring[n * 2 - 2], ring[n * 2 - 1]);
        while (a0 < a1) a0 += Math.PI * 2;
        int m = 18;
        float[] close = new float[m * 2];
        for (int i = 0; i < m; i++) {
            double t = i / (m - 1.0);
            double a = a1 - 0.12 + (a0 - a1 + 0.24) * t, rr = r1 + (r0 - r1) * t;
            close[i * 2] = (float) (Math.cos(a) * rr);
            close[i * 2 + 1] = (float) (Math.sin(a) * rr);
        }
        out.add(close);
        return out;
    }

    /** The pen's way through the strokes on a clock, at a steady hand's pace, squeezed into {@code limit} seconds at most. */
    private static List<Sample> timeline(List<float[]> strokes, float limit) {
        List<Sample> out = new ArrayList<>();
        float t = 0, u = 0.95f, v = -0.95f;
        final float travel = 4.2f, draw = 2.6f, dt = 1 / 90f;
        out.add(new Sample(0, u, v, false));
        for (float[] s : strokes) {
            int n = s.length / 2;
            if (n == 0) continue;
            float d = (float) Math.hypot(s[0] - u, s[1] - v), dur = Math.max(0.15f, d / travel);
            for (float x = dt; x < dur; x += dt) {
                float e = x / dur;
                e = e * e * (3 - 2 * e);
                out.add(new Sample(t + x, u + (s[0] - u) * e, v + (s[1] - v) * e, false));
            }
            t += dur;
            out.add(new Sample(t, s[0], s[1], false));
            t += 0.06f;
            out.add(new Sample(t, s[0], s[1], true));
            for (int i = 1; i < n; i++) {
                t += (float) Math.hypot(s[i * 2] - s[i * 2 - 2], s[i * 2 + 1] - s[i * 2 - 1]) / draw;
                out.add(new Sample(t, s[i * 2], s[i * 2 + 1], true));
            }
            u = s[n * 2 - 2];
            v = s[n * 2 - 1];
            t += 0.05f;
            out.add(new Sample(t, u, v, false));
        }
        float ru = 1.05f, rv = -0.75f;
        for (float x = dt; x < 0.4f; x += dt) {
            float e = x / 0.4f;
            e = e * e * (3 - 2 * e);
            out.add(new Sample(t + x, u + (ru - u) * e, v + (rv - v) * e, false));
        }
        if (t > limit) {
            float k = limit / (t + 0.4f);
            List<Sample> quick = new ArrayList<>();
            for (Sample p : out) quick.add(new Sample(p.t() * k, p.u(), p.v(), p.down()));
            return quick;
        }
        return out;
    }

    // ---- the client side ------------------------------------------------------------------------------------------

    private static String current;
    private static List<Sample> line;
    private static int fed, attacks;
    private static float drawStart;
    private static boolean opened, put, worn;

    private static int lookOf(String name) {
        int i = name.indexOf("_v");
        if (i < 0) return 1;
        try {
            return Integer.parseInt(name.substring(i + 2, i + 3));
        } catch (RuntimeException e) {
            return 1;
        }
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer, int filmTick) {
        String n = now.name();
        mc.getToasts().clear();
        if (!n.equals(current)) {
            current = n;
            fed = attacks = 0;
            opened = put = worn = false;
            line = null;
            PageScreen.debugFrame = null;
            GearSeals.look = lookOf(n);
            mc.options.fov().set(n.endsWith("_armour") ? 40 : n.startsWith("film_gear_fight") ? 50 : 70);
        }
        if (n.startsWith("gear_draw_")) {
            drawStill(mc, n.substring("gear_draw_".length()), timer);
            return;
        }
        if (n.endsWith("_flash_1p") && timer == 5) strikeNow = true;
        mc.gui.getChat().clearMessages(false);
        if (n.equals("film_gear_sword") || n.equals("film_gear_helmet")) film(mc, n.equals("film_gear_sword"), filmTick);
        if (filmTick < 0 && timer <= 2 && n.startsWith("gear_") && mc.screen != null) mc.setScreen(null);
    }

    /** A drawing screen with the glyph put on through the screen's own mouse handling, the last stroke half way. */
    private static void drawStill(Minecraft mc, String k, int timer) {
        int t = 110 - timer;
        if (t == 12 && !(mc.screen instanceof PageScreen)) mc.setScreen(new PageScreen(InteractionHand.MAIN_HAND));
        if (!(mc.screen instanceof PageScreen ps)) return;
        List<float[]> strokes = strokesFor(k);
        // the strokes go on one a tick from tick 24, the last one stopping half way with the pen still down
        int i = t - 24;
        if (i < 0 || i >= strokes.size()) return;
        float[] s = strokes.get(i);
        boolean last = i == strokes.size() - 1;
        int cnt = s.length / 2, end = last ? cnt / 2 : cnt;
        for (int j = 0; j < end; j++) ps.debugCursor(s[j * 2], s[j * 2 + 1], true);
        if (!last) ps.debugCursor(s[(cnt - 1) * 2], s[(cnt - 1) * 2 + 1], false);
    }

    private static void film(Minecraft mc, boolean sword, int filmTick) {
        if (filmTick < 0) {
            if (mc.screen instanceof PageScreen) mc.setScreen(null);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            return;
        }
        float c = FilmRecorder.clock();
        if (line == null) line = sword ? SWORD_LINE : HELMET_LINE;
        if (!opened && c >= OPEN_AT) {
            opened = true;
            drawStart = c + SETTLE;
            PageScreen.debugFrame = GearShots::frame;
            mc.setScreen(new PageScreen(InteractionHand.MAIN_HAND));
            return;
        }
        float end = drawStart + drawnLength(line) + 0.9f;
        if (opened && !put && c > end && mc.screen instanceof PageScreen ps) {
            put = true;
            ps.onClose();
        }
        if (!put || c < end + 0.6f) return;
        var server = mc.getSingleplayerServer();
        if (sword) {
            // swings at the zombie a little faster than the blade's glyph can follow: every other one fires
            float since = c - end - 0.6f;
            int want = Math.min(6, 1 + (int) (since / 1.1f));
            Zombie z = mc.level == null ? null : mc.level.getEntitiesOfClass(Zombie.class, mc.player.getBoundingBox().inflate(6)).stream().findFirst().orElse(null);
            while (attacks < want && z != null) {
                attacks++;
                mc.gameMode.attack(mc.player, z);
                mc.player.swing(InteractionHand.MAIN_HAND);
            }
        } else if (!worn && server != null) {
            worn = true;
            server.execute(() -> {
                var p = VisualCheck.player(server);
                if (p == null) return;
                p.setItemSlot(EquipmentSlot.HEAD, p.getMainHandItem().copy());
                p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            });
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        } else if (worn && mc.player != null) {
            // and a slow look round, so the light moves with her
            float since = c - end - 0.6f;
            mc.player.setYRot(180 + (float) Math.sin(since * 0.9f) * 35);
            mc.player.setXRot(8 + (float) Math.sin(since * 0.6f) * 6);
        }
    }

    private static void frame(PageScreen ps) {
        if (line == null) return;
        float s = FilmRecorder.clock() - drawStart;
        if (s < 0) {
            Sample first = line.get(0);
            ps.debugCursor(first.u(), first.v(), false);
            return;
        }
        while (fed < line.size() && line.get(fed).t() <= s) {
            Sample p = line.get(fed++);
            ps.debugCursor(p.u(), p.v(), p.down());
        }
    }
}
