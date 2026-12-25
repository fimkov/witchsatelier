package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.entity.StrangerRun;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.world.labyrinth.ArchWall;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan.Spot;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The way into the labyrinth, played through: {@code film_way_chase} is one run of it before the eyes of somebody who truly runs, on
 * her own keys, after him, in through the arch, about the city, through a gate and home again; {@code film_way_side} and
 * {@code film_way_arch} see him from outside, and in {@code film_way_wait} she does not follow.
 */
final class WayShots {
    private WayShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final double G = 221;
    private static final ArchWall WALL = new ArchWall(B.offset(5, 1, -27), Direction.SOUTH), NEAR = new ArchWall(B.offset(19, 1, -8), Direction.SOUTH);

    private static volatile StrangerEntity he;
    private static volatile List<Vec3> path = List.of();
    private static final List<Vec3> trail = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static int inAt = -1;
    private static volatile Vec3 gate, beyond, face, faceFrom;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("film_way_");
    }

    static List<VisualCheck.Shot> shots() {
        return List.of(
                new VisualCheck.Shot("film_way_chase", 120, WayShots::town, new Vec3(-14.5, G + 1.62, 9.5), -80, 2, true, 1650, (l, t) -> chase(l, t, WALL)),
                new VisualCheck.Shot("film_way_side", 120, l -> { town(l); fill(l, -16, 1, -8, 16, 12, 7, Blocks.AIR); fill(l, -16, 0, -8, 16, 0, 7, Blocks.GRASS_BLOCK); store(l, 13, -14); }, new Vec3(-12.5, G + 1.3, 1.9), 0, 4, false, 330, (l, t) -> chase(l, t, NEAR)),
                new VisualCheck.Shot("film_way_arch", 120, WayShots::town, new Vec3(2.5, G + 1.9, -20.5), 200, 4, false, 420, (l, t) -> chase(l, t, null)),
                new VisualCheck.Shot("film_way_wait", 120, WayShots::town, new Vec3(-9.5, G + 1.62, 9.5), -90, 2, true, 460, (l, t) -> chase(l, t, WALL)));
    }

    // ------------------------------------------------------------------------------------------------ the place

    private static void house(ServerLevel l, String name, int x, int z, Rotation turn) {
        l.getServer().getStructureManager().get(ResourceLocation.withDefaultNamespace("village/plains/houses/" + name)).ifPresent(t -> {
            BlockPos at = B.offset(x, 0, z);
            // set so that its north-western corner is there, however it is turned
            var box = t.getBoundingBox(new StructurePlaceSettings().setRotation(turn), BlockPos.ZERO);
            t.placeInWorld(l, at.offset(-box.minX(), 0, -box.minZ()), at, new StructurePlaceSettings().setRotation(turn).setIgnoreEntities(true), l.random, 2);
        });
    }

    private static void fill(ServerLevel l, int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) l.setBlock(B.offset(x, y, z), b.defaultBlockState(), 2);
    }

    /** Somebody's houses about a lane, at dusk. */
    private static void town(ServerLevel l) {
        he = null;
        trail.clear();
        inAt = -1;
        gate = face = null;
        var lives = LabyrinthLives.of(l.getServer());
        lives.all().forEach(one -> lives.end(one, LabyrinthLives.Cause.COMMAND));
        VisualCheck.clear(l, B, 34);
        fill(l, -34, 1, -34, 34, 16, 34, Blocks.AIR);
        fill(l, -34, -1, -34, 34, -1, 34, Blocks.DIRT);
        fill(l, -34, 0, -34, 34, 0, 34, Blocks.GRASS_BLOCK);
        fill(l, -24, 0, 8, 21, 0, 10, Blocks.DIRT_PATH);
        fill(l, 18, 0, -12, 20, 0, 10, Blocks.DIRT_PATH);
        fill(l, 4, 0, -12, 20, 0, -10, Blocks.DIRT_PATH);
        fill(l, 4, 0, -26, 6, 0, -10, Blocks.DIRT_PATH);
        house(l, "plains_small_house_1", -15, -1, Rotation.CLOCKWISE_180);
        house(l, "plains_small_house_4", -6, 0, Rotation.CLOCKWISE_180);
        house(l, "plains_medium_house_1", 4, -4, Rotation.CLOCKWISE_180);
        house(l, "plains_small_house_3", -17, 12, Rotation.NONE);
        house(l, "plains_big_house_1", -7, 12, Rotation.NONE);
        house(l, "plains_small_house_2", 9, 12, Rotation.NONE);
        house(l, "plains_small_house_5", 23, 3, Rotation.CLOCKWISE_90);
        house(l, "plains_small_house_7", 23, -6, Rotation.CLOCKWISE_90);
        house(l, "plains_medium_house_2", 9, -24, Rotation.NONE);
        house(l, "plains_small_house_6", -7, -20, Rotation.CLOCKWISE_90);
        house(l, "plains_small_house_8", 23, -16, Rotation.CLOCKWISE_90);
        // walls between the houses, so that the lanes are the way
        for (int x = -34; x <= 34; x++) if (x < 17 || x > 21) if (l.getBlockState(B.offset(x, 1, 2)).canBeReplaced()) l.setBlock(B.offset(x, 1, 2), Blocks.COBBLESTONE_WALL.defaultBlockState(), 3);
        // the store at the end of the lane, whose wall he runs to
        store(l, -1, -33);
        for (int x = -34; x <= 34; x++) for (int y = 0; y <= 10; y++) for (int z = -34; z <= 34; z++) {
            BlockPos at = B.offset(x, y, z);
            if (l.getBlockState(at).is(Blocks.JIGSAW)) l.setBlock(at, y == 0 ? Blocks.DIRT_PATH.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        for (int[] q : new int[][]{{-18, 7}, {-8, 11}, {3, 7}, {16, 11}, {22, -8}, {8, -13}, {2, -20}}) {
            fill(l, q[0], 1, q[1], q[0], 2, q[1], Blocks.SPRUCE_FENCE);
            l.setBlock(B.offset(q[0], 3, q[1]), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false), 3);
        }
        for (var e : l.getEntitiesOfClass(Entity.class, new AABB(B).inflate(60, 40, 60), e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
        l.setDayTime(13050);
        l.setWeatherParameters(12000, 0, false, false);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { mc.options.renderDistance().set(12); mc.options.fov().set(70); mc.options.autoJump().set(true); });
    }

    private static void store(ServerLevel l, int x0, int z0) {
        fill(l, x0, 1, z0, x0 + 12, 5, z0 + 5, Blocks.STONE_BRICKS);
        fill(l, x0 - 1, 6, z0 - 1, x0 + 13, 6, z0 + 6, Blocks.SPRUCE_SLAB);
        for (int x : new int[]{x0, x0 + 12}) fill(l, x, 1, z0 + 5, x, 5, z0 + 5, Blocks.STRIPPED_SPRUCE_LOG);
    }

    // ------------------------------------------------------------------------------------------------ on the server

    /** {@code to} is null when only the arch is filmed. */
    private static void chase(ServerLevel l, int t, ArchWall to) {
        boolean far = to == null;
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (t == 1) {
            for (var e : l.getEntitiesOfClass(StrangerEntity.class, new AABB(B).inflate(60))) e.discard();
            StrangerEntity s = ModEntities.STRANGER.get().create(l);
            s.moveTo(B.getX() + 1.5, G, B.getZ() + 8.6, 90, 0);
            s.setYHeadRot(90);
            s.setYBodyRot(90);
            s.debugSeat(StrangerEntity.STANDING, true);
            StrangerRun.begin(s, p, far ? WALL : to);
            l.addFreshEntity(s);
            he = s;
            if (to == NEAR) s.moveTo(B.getX() - 13.5, G, B.getZ() + 6.5, -90, 0);
            if (far) s.moveTo(B.getX() + 5.5, G, B.getZ() - 9.5, 180, 0);
            p.getInventory().clearContent();
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.getChat().clearMessages(false));
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
        StrangerEntity s = he;
        // the camera stands where he cannot be noticed from
        if (far && t == 30) s.hurt(l.damageSources().playerAttack(p), 1);
        if (s != null && s.isAlive() && (trail.isEmpty() || trail.get(trail.size() - 1).distanceTo(s.position()) > 0.7)) trail.add(s.position());
        ServerLevel lab = LabyrinthLives.labyrinth(l.getServer());
        if (p.serverLevel() != lab) return;
        var life = LabyrinthLives.of(l.getServer()).lifeOf(p.getUUID());
        if (life == null) return;
        LabyrinthPlan plan = Labyrinths.plan(lab, life.cell);
        Vec3 home = Vec3.atLowerCornerOf(life.cell.corner());
        if (path.isEmpty() && face == null) {
            BlockPos r = p.blockPosition().subtract(life.cell.corner());
            Spot at = new Spot(r.getX(), r.getY(), r.getZ());
            path = LabyrinthShots.onFoot(plan, at, plan.stairsFoot).stream().map(home::add).toList();
            var g = plan.gates.get(0);
            Vec3 in = new Vec3(-DX[g.side()], 0, -DZ[g.side()]);
            gate = home.add(g.x() + 0.5, g.y(), g.z() + 0.5).subtract(in.scale(4));
            beyond = in;
            var f = plan.face;
            face = home.add(f.x() + 0.5, f.y() + 0.5, f.z() + 0.5);
            faceFrom = face.add(DX[f.side()] * 15 + DZ[f.side()] * 4, -3, DZ[f.side()] * 15 + DX[f.side()] * 4);
            WitchsAtelier.LOGGER.info("[visualcheck] way: in at film tick {}, {} blocks to the stairs", t, path.size());
        }
        if (t == 1000) go(p, lab, gate, beyond);
        if (t == 1230) {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            go(p, lab, faceFrom, face.subtract(faceFrom));
        }
        // the ring is cut
        if (t == 1400) {
            BlockPos at = BlockPos.containing(face).above((int) Math.round(LabyrinthLives.SPELL_RADIUS));
            lab.destroyBlock(at, false);
            GlyphService.onBlocksRemoved(lab, List.of(at));
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
    }

    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};

    private static void go(ServerPlayer p, ServerLevel to, Vec3 at, Vec3 look) {
        p.teleportTo(to, at.x, at.y, at.z, yaw(look), (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
        p.setDeltaMovement(Vec3.ZERO);
    }

    private static float yaw(Vec3 d) {
        return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    // ------------------------------------------------------------------------------------------------ on her keys

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int t) {
        var p = mc.player;
        if (p == null) return;
        StrangerEntity s = he;
        if (now.name().endsWith("side")) {
            if (t < 1 || s == null) return;
            // beside him over open ground, and at last by the wall
            Vec3 at = s.isAlive() || trail.isEmpty() ? s.position() : trail.get(trail.size() - 1);
            int cut = at.x > B.getX() + 13 ? 2 : 1;
            Vec3 eye = cut == 2 ? new Vec3(B.getX() + 16.4, G + 1.9, B.getZ() - 2.6) : at.add(0.5, 1.3, -4.6);
            fly(p, eye, cut == 2 && !s.isAlive() ? NEAR.foot().add(0, 1.4, 0) : at.add(0, 1.2, 0), t < 3 || cut != inAt ? 1 : 0.22);
            inAt = cut;
            return;
        }
        if (now.name().endsWith("arch")) {
            if (t < 1 || s == null) return;
            fly(p, new Vec3(B.getX() + 2.4, G + 1.9, B.getZ() - 20.4), WALL.foot().add(0, 1.4, 0), t < 3 ? 1 : 0.1);
            return;
        }
        if (now.name().endsWith("wait")) {
            if (t < 1 || s == null) return;
            // she only looks after him
            Vec3 d = (s.isAlive() ? s.getEyePosition() : p.getEyePosition().add(9, 0, 0)).subtract(p.getEyePosition());
            p.setYRot(p.getYRot() + Mth.wrapDegrees(yaw(d) - p.getYRot()) * 0.15f);
            p.setXRot(p.getXRot() + ((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())) - p.getXRot()) * 0.15f);
            mc.options.fov().set(t < 60 ? 70 : 32);
            return;
        }
        var o = mc.options;
        if (t < 0) return;
        if (t >= 1640) {
            o.keyUp.setDown(false);
            o.keySprint.setDown(false);
            path = List.of();
            return;
        }
        boolean lab = p.level().dimension() == com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.LABYRINTH;
        if (lab && inAt < 0) inAt = t;
        Vec3 want = null, look = null;
        float turn = 0.2f;
        if (!lab && inAt < 0) {
            if (s == null || t < 24) look = new Vec3(B.getX() + 1.5, G + 1.7, B.getZ() + 4);
            else if (t < 48 || s.runPhase() == StrangerRun.Phase.LOOK || s.runPhase() == StrangerRun.Phase.MEET) { look = s.getEyePosition(); turn = 0.12f; }
            else {
                while (trail.size() > 1 && trail.get(0).subtract(p.position()).horizontalDistance() < 1.4) trail.remove(0);
                want = s.isAlive() || trail.size() > 1 ? trail.get(0) : WALL.before(0.2);
                Vec3 far = trail.size() > 4 ? trail.get(4) : s.isAlive() ? s.position() : WALL.foot();
                look = far.add(0, 1.55, 0);
            }
        } else if (lab && t < 1000) {
            int k = t - inAt;
            // she stands and turns round once to see where she is, then walks out into the street
            if (k > 50 && k < 130) {
                p.setYRot(p.getYRot() + 4f * Mth.sin((k - 40) / 90f * Mth.PI) * 1.57f * 0.9f);
                p.setXRot(p.getXRot() + (-8 - p.getXRot()) * 0.05f);
            } else if (k >= 130 && !path.isEmpty()) {
                List<Vec3> way = path;
                int near = 0;
                double least = 1e9;
                for (int i = 0; i < way.size(); i++) {
                    double d = way.get(i).distanceTo(p.position());
                    if (d < least) { least = d; near = i; }
                }
                want = way.get(Math.min(way.size() - 1, near + 1));
                look = way.get(Math.min(way.size() - 1, near + 5)).add(0, 1.9, 0);
                turn = 0.13f;
            }
        } else if (lab && t < 1230 && gate != null) {
            want = p.position().add(beyond.scale(3));
            look = p.getEyePosition().add(beyond.scale(9));
            if (t < 1030) want = null;
        } else if (lab && face != null) look = face;
        if (look != null) {
            Vec3 d = look.subtract(p.getEyePosition());
            p.setYRot(p.getYRot() + Mth.wrapDegrees(yaw(d) - p.getYRot()) * turn);
            p.setXRot(p.getXRot() + (Mth.clamp((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())), -60, 50) - p.getXRot()) * turn);
        }
        boolean run = !lab && want != null;
        o.keyUp.setDown(want != null);
        o.keySprint.setDown(run);
        if (want != null && look != null && lab) return;
        // the eyes are ahead, the feet after them
        if (want != null) {
            float off = Mth.wrapDegrees(yaw(want.subtract(p.position())) - p.getYRot());
            o.keyRight.setDown(off > 25);
            o.keyLeft.setDown(off < -25);
        } else {
            o.keyRight.setDown(false);
            o.keyLeft.setDown(false);
        }
    }

    private static void fly(net.minecraft.client.player.LocalPlayer p, Vec3 eye, Vec3 at, double soft) {
        p.getAbilities().flying = true;
        p.setDeltaMovement(Vec3.ZERO);
        p.xo = p.xOld = p.getX(); p.yo = p.yOld = p.getY(); p.zo = p.zOld = p.getZ();
        p.yRotO = p.getYRot(); p.xRotO = p.getXRot();
        Vec3 now = p.position().add(0, p.getEyeHeight(), 0), to = now.add(eye.subtract(now).scale(soft));
        p.setPos(to.x, to.y - p.getEyeHeight(), to.z);
        Vec3 d = at.subtract(to);
        p.setYRot(p.yRotO + Mth.wrapDegrees(yaw(d) - p.yRotO) * (float) Math.max(soft, 0.2));
        p.setXRot(p.xRotO + ((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())) - p.xRotO) * (float) Math.max(soft, 0.2));
    }
}
