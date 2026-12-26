package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.fx.LabyrinthFall;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The end of a labyrinth, truly played: she stands in one, the ring on the tower is cut, and what follows is filmed until she is home.
 * {@code film_end_collapse} with two others there, so that the drop is for one of them; {@code film_end_over} the same from a corner
 * high over the city; {@code film_end_drop} alone, with the drop, and {@code film_end_waking} finding the one it was for.
 */
final class EndShots {
    private EndShots() {}

    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};
    private static final Vec3 HOME = WayShots.WALL.before(1.3);

    private static LabyrinthLives.Ready ready;
    private static int waited;
    private static Vec3 bed;
    private static volatile Vec3 corner, face, eye;
    private static volatile LabyrinthLives.Life life;
    private static final List<UUID> others = new ArrayList<>();
    private static final java.util.Map<UUID, Vec3> going = new java.util.HashMap<>();
    private static final List<Long> frames = new ArrayList<>();

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("film_end_");
    }

    static List<VisualCheck.Shot> shots() {
        return List.of(film("collapse", 2, 780), film("low", 2, 780), film("weak", 2, 780), film("over", 2, 780), film("sleeper", 2, 780), film("drop", 0, 1000), film("waking", 1, 1200), film("skip", 0, 800),
                scene("scene", com.fimkov.witchsatelier.registry.ModItems.MIRROR_MANTLE.get().getDefaultInstance(), true), scene("scenecloak", com.fimkov.witchsatelier.registry.ModItems.IGUIN_CLOAK.get().getDefaultInstance(), true),
                scene("scenebare", net.minecraft.world.item.ItemStack.EMPTY, false));
    }

    /** The drop's scene by itself in other clothes, or none. */
    private static VisualCheck.Shot scene(String name, net.minecraft.world.item.ItemStack chest, boolean hat) {
        return new VisualCheck.Shot("film_end_" + name, 60, l -> alone(l, chest, hat), new Vec3(HOME.x, HOME.y + 1.62, HOME.z), 0, 0, false, LabyrinthEnd.HOME - LabyrinthEnd.DROP + 4, null);
    }

    private static VisualCheck.Shot film(String name, int more, int ticks) {
        return new VisualCheck.Shot("film_end_" + name, 1000, EndShots::town, new Vec3(HOME.x, HOME.y + 1.62, HOME.z), 0, 0, false, ticks, (l, t) -> during(l, t, name));
    }

    private static volatile LabyrinthPlan shown;

    /** The drop's scene by itself, without the labyrinth it ends: quick to look at. */
    private static void alone(ServerLevel l, net.minecraft.world.item.ItemStack chest, boolean hat) {
        ServerPlayer me = VisualCheck.player(l.getServer());
        dress(me);
        me.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest.copy());
        if (!hat) me.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.item.ItemStack.EMPTY);
        shown = com.fimkov.witchsatelier.world.labyrinth.Labyrinths.plan(LabyrinthLives.labyrinth(l.getServer()), com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell.at(5000, 5000));
    }

    private static void dress(ServerPlayer me) {
        Minecraft.getInstance().execute(() -> FilmSkin.apply(Minecraft.getInstance()));
        me.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, com.fimkov.witchsatelier.registry.ModItems.APPRENTICE_HAT.get().getDefaultInstance());
        me.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, com.fimkov.witchsatelier.registry.ModItems.MIRROR_MANTLE.get().getDefaultInstance());
    }

    private static boolean now(String name) {
        return name.endsWith("sleeper");
    }

    private static int more(String name) {
        return name.endsWith("drop") || name.endsWith("skip") ? 0 : name.endsWith("waking") ? 1 : 2;
    }

    private static void town(ServerLevel l) {
        for (UUID id : others) if (l.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer p) l.getServer().getPlayerList().remove(p);
        others.clear();
        going.clear();
        life = null;
        face = null;
        waited = 0;
        WayShots.town(l);
        ready = LabyrinthLives.of(l.getServer()).ready(l.getServer());
        frames.clear();
    }

    private static ServerPlayer join(MinecraftServer server, String name) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name), false);
        ServerPlayer p = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
        Connection c = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(c);
        server.getPlayerList().placeNewPlayer(c, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        others.add(p.getUUID());
        return p;
    }

    /** While the shot settles: as soon as there is a labyrinth all are put into it. */
    private static void prepare(MinecraftServer server, String name) {
        if (life != null || ready == null || ++waited < 20 || !ready.tick()) return;
        ServerPlayer me = VisualCheck.player(server);
        if (me == null) return;
        LabyrinthLives lives = LabyrinthLives.of(server);
        LabyrinthPlan plan = com.fimkov.witchsatelier.world.labyrinth.Labyrinths.plan(LabyrinthLives.labyrinth(server), ready.cell);
        corner = Vec3.atLowerCornerOf(ready.cell.corner());
        var f = plan.face;
        Vec3 spell = new Vec3(f.x() + 0.5, f.y() + 0.5, f.z() + 0.5);
        face = corner.add(spell);
        eye = corner.add(name.endsWith("over") ? new Vec3(Mth.clamp(f.x() + DX[f.side()] * 88 + DZ[f.side()] * 40, 44, 244), 92, Mth.clamp(f.z() + DZ[f.side()] * 88 + DX[f.side()] * 40, 44, 244)) : wide(plan, spell, name.endsWith("low")));
        Vec3 feet = eye.add(0, -1.62, 0);
        List<ServerPlayer> all = new ArrayList<>();
        for (int i = 0; i < more(name); i++) all.add(join(server, i == 0 ? "Coco" : "Agott"));
        LabyrinthLives.Life in = null;
        for (int i = 0; i < all.size(); i++) in = lives.debugEnter(all.get(i), ready, feet.subtract(face.subtract(eye).multiply(1, 0, 1).normalize().scale(2 + 1.5 * i)), 0, HOME);
        in = lives.debugEnter(me, ready, feet, WayShots.yaw(face.subtract(eye)), HOME);
        me.setGameMode(GameType.CREATIVE);
        me.getAbilities().flying = true;
        me.onUpdateAbilities();
        life = in;
        WitchsAtelier.LOGGER.info("[visualcheck] end: in at {}, the spell {}", eye.subtract(corner), spell);
        // a machine that can do little
        boolean weak = name.endsWith("weak");
        Minecraft.getInstance().execute(() -> {
            Minecraft.getInstance().options.renderDistance().set(weak ? 6 : 14);
            Minecraft.getInstance().options.particles().set(weak ? net.minecraft.client.ParticleStatus.MINIMAL : net.minecraft.client.ParticleStatus.ALL);
        });
    }

    /** A place to stand on from which one sees the spell and much of the city beside it. */
    private static Vec3 wide(LabyrinthPlan p, Vec3 spell, boolean low) {
        Vec3 best = spell;
        double most = -1;
        for (int x = 20; x < 268; x += 2) for (int z = 20; z < 268; z += 2) {
            double flat = Math.hypot(x + 0.5 - spell.x, z + 0.5 - spell.z);
            if (flat < 34 || flat > 78 || (x + 0.5 - spell.x) * DX[p.face.side()] + (z + 0.5 - spell.z) * DZ[p.face.side()] < flat * 0.45) continue;
            for (int y = low ? 34 : 46; y < (low ? 46 : 84); y++) {
                if (!p.walked(new LabyrinthPlan.Spot(x, y, z))) continue;
                Vec3 at = new Vec3(x + 0.5, y + 1.62, z + 0.5);
                double yaw = Math.atan2(spell.z - at.z, spell.x - at.x), sum = 0;
                if (free(p, at, spell.subtract(at).normalize(), flat) < flat - 4) continue;
                for (int i = -5; i <= 5; i++) for (double up : new double[]{-0.12, 0.05, 0.3}) sum += free(p, at, new Vec3(Math.cos(yaw + i * 0.17), up, Math.sin(yaw + i * 0.17)).normalize(), 70);
                if (sum > most) { most = sum; best = at; }
            }
        }
        return best;
    }

    private static double free(LabyrinthPlan p, Vec3 from, Vec3 way, double far) {
        for (double d = 0.5; d < far; d += 1) {
            Vec3 v = from.add(way.scale(d));
            if (v.x < 1 || v.z < 1 || v.x > 286 || v.z > 286 || v.y > 150 || v.y < 14 || p.at((int) v.x, (int) v.y, (int) v.z) != com.fimkov.witchsatelier.world.labyrinth.CityBlocks.AIR) return d;
        }
        return far;
    }

    private static void during(ServerLevel l, int t, String name) {
        MinecraftServer server = l.getServer();
        ServerLevel lab = LabyrinthLives.labyrinth(server);
        ServerPlayer me = VisualCheck.player(server);
        if (t == 1 && me != null) {
            me.getInventory().clearContent();
            dress(me);
            me.getInventory().add(new net.minecraft.world.item.ItemStack(com.fimkov.witchsatelier.registry.ModItems.CONJURING_INK.get(), 3));
            // all that ink can be kept in, which turns while she sees the cutscene
            var well = new net.minecraft.world.item.ItemStack(com.fimkov.witchsatelier.registry.ModItems.INKWELL.get());
            com.fimkov.witchsatelier.item.InkwellItem.setContents(well, new com.fimkov.witchsatelier.glyph.ink.LoadedInk(InkType.LASTING, 64));
            me.getInventory().add(com.fimkov.witchsatelier.registry.ModItems.INK_VIAL.get().full(InkType.LASTING));
            me.getInventory().add(well);
        }
        if (t == 2 && now(name) && life != null && lab.getEntity(life.dragon()) instanceof LabyrinthDragonEntity d) {
            com.fimkov.witchsatelier.spell.CloudBed.grow(lab, d.position(), new Vec3(0, 1, 0), 3.2, null, true);
            bed = d.position().add(0, 1.6, 0);
            d.setPos(bed);
        }
        if (t == 23 && now(name) && life != null && lab.getEntity(life.dragon()) instanceof LabyrinthDragonEntity d && bed != null) {
            d.setPos(bed);
            d.act(LabyrinthDragonEntity.Act.SLEEP);
        }
        // the ring is cut
        if (t == 24 && face != null) {
            BlockPos at = BlockPos.containing(face).above((int) Math.round(LabyrinthLives.SPELL_RADIUS));
            lab.destroyBlock(at, false);
            GlyphService.onBlocksRemoved(lab, List.of(at));
        }
        if (t > 700 && me != null && me.serverLevel() == l && me.getAbilities().flying) {
            me.getAbilities().flying = false;
            me.onUpdateAbilities();
        }
        // nobody sits before a screen for the others: they are led about here
        for (int i = 0; i < others.size(); i++) if (server.getPlayerList().getPlayer(others.get(i)) instanceof ServerPlayer p) {
            if (!LabyrinthEnd.aloft(p)) { going.remove(p.getUUID()); continue; }
            Vec3 to = corner.add(LabyrinthPlan.SIZE / 2.0 + 7 * Mth.cos(i * 2.4f + 1), LabyrinthEnd.SKY + i * 2, LabyrinthPlan.SIZE / 2.0 + 7 * Mth.sin(i * 2.4f + 1)), off = to.subtract(p.position());
            Vec3 was = going.getOrDefault(p.getUUID(), Vec3.ZERO), want = new Vec3(Mth.clamp(off.x * 0.018, -0.6, 0.6), Mth.clamp(off.y * 0.035, -0.2, 1.4), Mth.clamp(off.z * 0.018, -0.6, 0.6));
            Vec3 now = was.add(want.subtract(was).scale(0.035));
            going.put(p.getUUID(), now);
            p.setPos(p.position().add(now));
        }
    }

    static void frame(long nanos) {
        if (LabyrinthFall.debugAge() >= 0) frames.add(nanos);
    }

    private static int done;

    /** What somebody might do meanwhile: looks into her bags before and during it, clicks too early, holds on, lets go, and clicks when she may. */
    private static void hands(Minecraft mc, int age) {
        if (age < 0) {
            if (done > 0) WitchsAtelier.LOGGER.info("[visualcheck] skip: it is over after {}", done);
            done = 0;
            return;
        }
        if (age == done) return;
        done = age;
        int at = age - LabyrinthEnd.DROP, may = LabyrinthEnd.HURRY - LabyrinthEnd.DROP;
        if (at == -30) mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        if (at == 40) net.minecraft.client.KeyMapping.click(mc.options.keyInventory.getKey());
        if (at == 70) net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
        if (at == may - 20) mc.options.keyUse.setDown(true);
        if (at == may + 20) mc.options.keyUse.setDown(false);
        if (at == may + 30) net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
        if (at == -28 || at == -1 || at == 2 || at == 44 || at == 80 || at == may + 18 || at > may + 28) WitchsAtelier.LOGGER.info("[visualcheck] skip: {} screen {} {}", at, mc.screen, LabyrinthFall.debugState());
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int t) {
        var p = mc.player;
        var server = mc.getSingleplayerServer();
        if (p == null || server == null) return;
        DragonMindShots.filmed(t);
        String name = now.name();
        if (name.contains("scene")) {
            if (shown != null) com.fimkov.witchsatelier.client.fx.DropScene.debugAlone(p, shown.boxes, shown.posts, t);
            return;
        }
        if (t < 0) server.execute(() -> prepare(server, name));
        boolean lab = p.level().dimension() == LabyrinthDragonEntity.LABYRINTH;
        int age = LabyrinthFall.debugAge();
        if (name.endsWith("skip")) hands(mc, age);
        if (age >= 0 && age % 20 == 0 && !frames.isEmpty()) {
            List<Long> f = frames.stream().sorted().toList();
            WitchsAtelier.LOGGER.info("[visualcheck] end: {}; {} frames, the middle one {} ms, one in twenty over {} ms, the worst {} ms", LabyrinthFall.debugState(), f.size(),
                    String.format("%.1f", f.get(f.size() / 2) / 1e6), String.format("%.1f", f.get(f.size() * 19 / 20) / 1e6), String.format("%.1f", f.get(f.size() - 1) / 1e6));
            frames.clear();
        }
        if (!lab && t > 700 && name.endsWith("waking")) {
            // she goes and looks for the one who lies there
            Player who = null;
            for (var o : mc.level.players()) if (o != p) who = o;
            if (who == null) return;
            Vec3 to = who.position().add(0, 0.5, 0).subtract(p.getEyePosition());
            boolean near = who.position().subtract(p.position()).horizontalDistance() < 2.3;
            mc.options.keyUp.setDown(!near && t > 790 && t < 1190);
            p.setYRot(p.getYRot() + Mth.wrapDegrees(WayShots.yaw(to) - p.getYRot()) * 0.12f);
            p.setXRot(p.getXRot() + ((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())) - p.getXRot()) * 0.12f);
            return;
        }
        if (!lab || face == null || eye == null) return;
        Vec3 look = face.add(0, -2, 0);
        float turn = t < 2 ? 1 : 0.05f;
        if (name.endsWith("over")) {
            WayShots.fly(p, eye.add(0, Math.max(0, age - 260) * 0.25, 0), corner.add(LabyrinthPlan.SIZE / 2.0, 50, LabyrinthPlan.SIZE / 2.0), t < 2 ? 1 : 0.05);
            return;
        }
        if (age > 190) look = corner.add(LabyrinthPlan.SIZE / 2.0, 40, LabyrinthPlan.SIZE / 2.0).add(face.subtract(corner).multiply(1, 0, 1).subtract(LabyrinthPlan.SIZE / 2.0, 0, LabyrinthPlan.SIZE / 2.0).scale(0.4));
        LabyrinthDragonEntity d = null;
        for (var e : mc.level.entitiesForRendering()) if (e instanceof LabyrinthDragonEntity one) d = one;
        if (d != null && name.endsWith("sleeper")) look = d.position().add(0, 1, 0);
        if (d != null && age > 300) look = d.position().add(0, 2, 0);
        if (age > 470) look = p.getEyePosition().add(Vec3.directionFromRotation(30, p.getYRot() + 6).scale(20));
        Vec3 to = look.subtract(p.getEyePosition());
        p.setYRot(p.getYRot() + Mth.clamp(Mth.wrapDegrees(WayShots.yaw(to) - p.getYRot()) * turn, t < 2 ? -180 : -3, t < 2 ? 180 : 3));
        p.setXRot(p.getXRot() + (Mth.clamp((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())), -70, 70) - p.getXRot()) * turn);
    }
}
