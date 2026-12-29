package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.MistClient;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.entity.StrangerRun;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import com.fimkov.witchsatelier.world.labyrinth.Mists;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The way into the labyrinth, played through by somebody who truly runs, on her own keys: {@code film_way_fog} from noticing him to
 * the open city, {@code film_way_fast} the same much faster, {@code film_way_gate} through one of the city's gates, {@code film_way_home} through the bank of mist that leads home,
 * {@code film_way_mist} through a window drawn in the city that would look out of it, and in {@code film_way_wait} she does not follow him. Every frame about a crossing is logged with what it took.
 */
final class WayShots {
    private WayShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final double G = 221;
    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};

    private static volatile StrangerEntity he;
    private static final List<Vec3> trail = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static int inAt = -1;
    private static float heading, turned;
    private static LabyrinthLives.Ready ready;
    private static volatile Vec3 gateIn, gateFrom;
    private static volatile boolean there, drawn;
    private static int waits;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("film_way_");
    }

    /** Whether one of these is being shot: then all that is heard is written down. */
    static boolean on() {
        return VisualCheck.now() != null && owns(VisualCheck.now());
    }

    static List<VisualCheck.Shot> shots() {
        return List.of(
                new VisualCheck.Shot("film_way_fog", 160, WayShots::town, new Vec3(-28.5, G + 1.62, 9.5), -80, 2, true, 980, WayShots::chase),
                new VisualCheck.Shot("film_way_fast", 160, WayShots::town, new Vec3(-28.5, G + 1.62, 9.5), -80, 2, true, 800, WayShots::chase),
                new VisualCheck.Shot("film_way_gate", 260, WayShots::lane, new Vec3(-14.5, G + 1.62, 9.5), -80, 2, true, 330, null),
                new VisualCheck.Shot("film_way_home", 260, WayShots::lane, new Vec3(-14.5, G + 1.62, 9.5), -80, 2, true, 330, null),
                new VisualCheck.Shot("film_way_mist", 300, WayShots::lane, new Vec3(-14.5, G + 1.62, 9.5), -80, 2, true, 420, null),
                new VisualCheck.Shot("film_way_wait", 120, WayShots::town, new Vec3(-20.5, G + 1.62, 9.5), -90, 2, true, 460, WayShots::chase));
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
    static void town(ServerLevel l) {
        he = null;
        trail.clear();
        inAt = -1;
        turned = 0;
        ready = null;
        gateIn = gateFrom = null;
        there = drawn = false;
        waits = 0;
        var lives = LabyrinthLives.of(l.getServer());
        lives.all().forEach(one -> lives.end(one, LabyrinthLives.Cause.COMMAND));
        VisualCheck.clear(l, B, 34);
        fill(l, -40, 1, -40, FAR, 14, 48, Blocks.AIR);
        fill(l, -40, -1, -40, FAR, -1, 48, Blocks.DIRT);
        fill(l, -40, 0, -40, FAR, 0, 48, Blocks.GRASS_BLOCK);
        fill(l, -34, 0, 8, FAR - 6, 0, 10, Blocks.DIRT_PATH);
        fill(l, 18, 0, -12, 20, 0, 10, Blocks.DIRT_PATH);
        fill(l, 4, 0, -12, 20, 0, -10, Blocks.DIRT_PATH);
        fill(l, 4, 0, -26, 6, 0, -10, Blocks.DIRT_PATH);
        house(l, "plains_small_house_1", -15, -1, Rotation.CLOCKWISE_180);
        house(l, "plains_small_house_4", -6, 0, Rotation.CLOCKWISE_180);
        house(l, "plains_medium_house_1", 4, -4, Rotation.CLOCKWISE_180);
        house(l, "plains_small_house_3", -17, 12, Rotation.NONE);
        house(l, "plains_big_house_1", -7, 12, Rotation.NONE);
        house(l, "plains_small_house_2", 9, 12, Rotation.NONE);
        house(l, "plains_small_house_5", 23, 0, Rotation.CLOCKWISE_180);
        house(l, "plains_small_house_7", 23, -6, Rotation.CLOCKWISE_90);
        house(l, "plains_medium_house_2", 9, -24, Rotation.NONE);
        house(l, "plains_small_house_6", -7, -20, Rotation.CLOCKWISE_90);
        house(l, "plains_small_house_8", 23, -16, Rotation.CLOCKWISE_90);
        String[] more = {"plains_small_house_1", "plains_medium_house_1", "plains_small_house_4", "plains_small_house_7", "plains_big_house_1", "plains_small_house_3", "plains_small_house_8"};
        for (int k = 0; 36 + k * 12 < FAR - 14; k++) {
            house(l, more[k % more.length], 36 + k * 12, k % 3 == 1 ? -4 : -2, Rotation.CLOCKWISE_180);
            house(l, more[(k + 3) % more.length], 30 + k * 12, 12 + k % 2, Rotation.NONE);
            house(l, more[(k + 5) % more.length], 34 + k * 13, -22, Rotation.CLOCKWISE_90);
            house(l, more[(k + 1) % more.length], 24 + k * 13, 30, Rotation.NONE);
        }
        // walls behind the houses, so that the lanes are the way
        for (int x = -40; x <= FAR; x++) for (int z : new int[]{-40, 48}) l.setBlock(B.offset(x, 1, z), Blocks.COBBLESTONE_WALL.defaultBlockState(), 3);
        for (int x = -40; x <= FAR; x++) for (int y = 0; y <= 10; y++) for (int z = -40; z <= 48; z++) {
            BlockPos at = B.offset(x, y, z);
            // what lies deeper than the ground in the houses' plans leaves pits
            if (y == 0 && l.getBlockState(at).isAir()) l.setBlock(at, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            if (l.getBlockState(at).is(Blocks.JIGSAW)) l.setBlock(at, y == 0 ? Blocks.DIRT_PATH.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        for (int[] q : new int[][]{{-18, 7}, {-8, 11}, {-2, 11}, {16, 11}, {22, -8}, {8, -13}, {2, -20}, {34, 11}, {47, 7}, {60, 11}, {74, 7}, {88, 11}, {102, 7}}) {
            fill(l, q[0], 1, q[1], q[0], 2, q[1], Blocks.SPRUCE_FENCE);
            l.setBlock(B.offset(q[0], 3, q[1]), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false), 3);
        }
        for (var e : l.getEntitiesOfClass(Entity.class, new AABB(B).inflate(170, 40, 60), e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
        l.setDayTime(13050);
        l.setWeatherParameters(12000, 0, false, false);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { mc.options.renderDistance().set(12); mc.options.fov().set(70); mc.options.autoJump().set(true); });
    }

    private static final int FAR = 126;

    /** Only so much of a place as the way home needs. */
    private static void lane(ServerLevel l) {
        town(l);
        ready = LabyrinthLives.of(l.getServer()).ready(l.getServer());
    }

    // ------------------------------------------------------------------------------------------------ on the server

    private static void chase(ServerLevel l, int t) {
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (t == 1) {
            for (var e : l.getEntitiesOfClass(StrangerEntity.class, new AABB(B).inflate(160))) e.discard();
            StrangerEntity s = ModEntities.STRANGER.get().create(l);
            s.moveTo(B.getX() - 13.5, G, B.getZ() + 8.6, 90, 0);
            s.setYHeadRot(90);
            s.setYBodyRot(90);
            s.debugSeat(StrangerEntity.STANDING, true);
            StrangerRun.begin(s, p);
            l.addFreshEntity(s);
            he = s;
            grounded(p);
            if (VisualCheck.now().name().endsWith("fast")) p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 1200, 2, false, false, false));
        }
        StrangerEntity s = he;
        // where he comes out of the mist a new trail begins
        if (s != null && !trail.isEmpty() && trail.get(trail.size() - 1).distanceTo(s.position()) > 5) trail.clear();
        if (s != null && s.isAlive() && (trail.isEmpty() || trail.get(trail.size() - 1).distanceTo(s.position()) > 0.7)) trail.add(s.position());
    }

    private static void grounded(ServerPlayer p) {
        p.getInventory().clearContent();
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.getChat().clearMessages(false));
        p.getAbilities().flying = false;
        p.onUpdateAbilities();
    }

    /** A window of the same witch, on that wall: two Columns in it, so that all of hers look at one another. */
    private static void window(ServerLevel l, BlockPos wall, net.minecraft.core.Direction out, ServerPlayer p) {
        var plane = com.fimkov.witchsatelier.glyph.surface.SurfacePlane.of(wall, out);
        var g = new com.fimkov.witchsatelier.gametest.GlyphSketch(plane.toUV(Vec3.atCenterOf(wall).relative(out, 0.5)), 2.0).ring(0, 362).centerSign(com.fimkov.witchsatelier.glyph.model.SignType.WINDOW, 1.1);
        for (int k = 0; k < 2; k++) g.signs(com.fimkov.witchsatelier.glyph.model.SignType.COLUMN, 1, com.fimkov.witchsatelier.glyph.model.Orientation.OUTWARD, 0.4, 90 + k * 180);
        com.fimkov.witchsatelier.glyph.GlyphService.inscribe(l, plane, g.strokes, p);
    }

    /** A bare wall of a house by the street with free ground before it, near her: the block in its middle, and the way it faces. */
    private static com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Direction> wall(ServerLevel lab, BlockPos from) {
        for (int r = 4; r < 60; r++) for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = -3; y <= 3; y++) {
            if (Math.max(Math.abs(x), Math.abs(z)) != r) continue;
            BlockPos at = from.offset(x, y + 1, z);
            for (var out : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                boolean fits = true;
                for (int u = -2; u <= 2 && fits; u++) for (int v = -1; v <= 2 && fits; v++) {
                    BlockPos b = at.relative(out.getClockWise(), u).above(v);
                    fits = lab.getBlockState(b).isSolidRender(lab, b) && lab.getBlockState(b.relative(out)).isAir();
                }
                for (int k = 1; k <= 9 && fits; k++) for (int u = -1; u <= 1 && fits; u++) for (int v = -2; v <= 1 && fits; v++) {
                    BlockPos b = at.relative(out, k).relative(out.getClockWise(), u).above(v);
                    fits = v == -2 ? lab.getBlockState(b).isSolidRender(lab, b) : lab.getBlockState(b).isAir();
                }
                if (fits) return com.mojang.datafixers.util.Pair.of(at, out);
            }
        }
        return null;
    }

    /** Before the film of a gate or of the way home: she is in the city, where it begins. */
    private static void inside(ServerLevel l, String which) {
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (there || ready == null || !ready.planned() || p == null) return;
        if (p.serverLevel() == l) {
            if (which.endsWith("mist") && p.isAlive()) {
                BlockPos at = B.offset(-20, 2, 4);
                for (int x = -3; x <= 3; x++) for (int y = -1; y <= 3; y++) l.setBlock(at.offset(x, y, 0), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                if (!drawn) window(l, at, net.minecraft.core.Direction.SOUTH, p);
                drawn = true;
            }
            LabyrinthLives.debugEnter(p, ready, new Vec3(1, 0, 0));
            return;
        }
        ServerLevel lab = p.serverLevel();
        LabyrinthPlan plan = Labyrinths.plan(lab, ready.cell);
        grounded(p);
        if (which.endsWith("mist")) {
            // all about her has to be there first
            if (++waits < 80) return;
            var found = wall(lab, p.blockPosition());
            if (found == null) {
                // none that is bare: then one across the street
                BlockPos at = p.blockPosition().offset(9, 1, 0);
                for (int u = -3; u <= 3; u++) for (int v = -1; v <= 3; v++) lab.setBlock(at.offset(0, v, u), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                WitchsAtelier.LOGGER.warn("[visualcheck] way: no bare wall for a window near {}", p.blockPosition());
                found = com.mojang.datafixers.util.Pair.of(at, net.minecraft.core.Direction.WEST);
            }
            window(lab, found.getFirst(), found.getSecond(), p);
            Vec3 out = Vec3.atLowerCornerOf(found.getSecond().getNormal()), at = Vec3.atBottomCenterOf(found.getFirst().below()).add(out.scale(8.5));
            p.teleportTo(lab, at.x, at.y, at.z, yaw(out.scale(-1)), 0);
            gateIn = out.scale(-1);
        } else if (which.endsWith("home")) {
            Vec3 on = Vec3.directionFromRotation(0, p.getYRot());
            Mists.bank(lab, p.position().add(on.scale(16)), 3000);
            gateIn = on;
        } else {
            var g = plan.gates.get(0);
            Vec3 in = new Vec3(-DX[g.side()], 0, -DZ[g.side()]), at = Vec3.atLowerCornerOf(ready.cell.corner()).add(g.x() + 0.5, g.y(), g.z() + 0.5).subtract(in.scale(11));
            p.teleportTo(lab, at.x, at.y, at.z, yaw(in), 0);
            gateIn = in;
        }
        there = true;
    }

    static float yaw(Vec3 d) {
        return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    // ------------------------------------------------------------------------------------------------ on her keys

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int t) {
        DragonMindShots.filmed(t);
        var p = mc.player;
        if (p == null || mc.level == null) return;
        var o = mc.options;
        boolean lab = p.level().dimension() == LabyrinthDragonEntity.LABYRINTH;
        if (now.name().endsWith("gate") || now.name().endsWith("home") || now.name().endsWith("mist")) {
            boolean home = now.name().endsWith("home");
            if (!there) mc.getSingleplayerServer().execute(() -> inside(mc.getSingleplayerServer().overworld(), now.name()));
            if (gateIn == null) return;
            if (t < 40) {
                p.setYRot(yaw(gateIn));
                p.setXRot(0);
            }
            if (now.name().endsWith("mist")) {
                // from the side first, then into it; and over there on for a while, and a look round
                if (inAt < 0 && t > 60 && p.position().distanceTo(gateFrom == null ? p.position() : gateFrom) > 40) inAt = t;
                if (t == 60) gateFrom = p.position();
                int k = inAt < 0 ? 0 : t - inAt;
                o.keyUp.setDown(t > 60 && (inAt < 0 || k < 115 && !p.horizontalCollision));
                if (k > 130) p.setYRot(p.getYRot() + 1.1f);
                return;
            }
            boolean on = t > 40 && t < now.film() - (home ? 120 : 60);
            o.keyUp.setDown(on);
            // over there she looks about once she is out in the open again
            if (t > now.film() - 60) p.setYRot(p.getYRot() + 1.2f);
            return;
        }
        StrangerEntity s = he;
        if (now.name().endsWith("wait")) {
            if (t < 1 || s == null) return;
            // she only looks after him
            Vec3 d = (s.isAlive() ? s.getEyePosition() : p.getEyePosition().add(9, 0, 0)).subtract(p.getEyePosition());
            p.setYRot(p.getYRot() + Mth.wrapDegrees(yaw(d) - p.getYRot()) * 0.15f);
            p.setXRot(p.getXRot() + ((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())) - p.getXRot()) * 0.15f);
            mc.options.fov().set(t < 60 ? 70 : 32);
            return;
        }
        if (t < 0) {
            // where the film before this one ended does not matter
            MistClient.debugClear();
            if (!lab && p.getEyePosition().distanceTo(now.eye()) > 3) mc.getSingleplayerServer().execute(() -> {
                ServerPlayer q = VisualCheck.player(mc.getSingleplayerServer());
                q.teleportTo(mc.getSingleplayerServer().overworld(), now.eye().x, G, now.eye().z, now.yaw(), 0);
            });
            return;
        }
        if (t >= now.film() - 5) {
            o.keyUp.setDown(false);
            o.keySprint.setDown(false);
            o.keyLeft.setDown(false);
            o.keyRight.setDown(false);
            return;
        }
        if (lab && inAt < 0) {
            inAt = t;
            heading = p.getYRot();
            WitchsAtelier.LOGGER.info("[visualcheck] way: in at film tick {}, {} s", t, FilmRecorder.clock());
        }
        Vec3 look = null;
        boolean runs = false;
        float turn = 0.2f;
        if (lab) {
            int k = t - inAt;
            runs = k < 230;
            // straight on, and round whatever comes out of the mist before her
            double ahead = open(p, 0);
            if (runs && MistClient.debugMisty(p.getEyePosition().add(Vec3.directionFromRotation(0, p.getYRot()).scale(14)))) heading += 6;
            else if (runs && ahead < 6) heading += open(p, 50) > open(p, -50) ? 5 : -5;
            else if (runs && k > 60) heading += open(p, 25) < 3.5 ? -2 : open(p, -25) < 3.5 ? 2 : 0;
            // then she looks about her, one way and the other
            if (k == 232) {
                // first to where most of it lies open before her
                float best = heading;
                double most = -1;
                for (int d = -180; d < 180; d += 15) {
                    double far = Math.min(open(p, d), Math.min(open(p, d - 25), open(p, d + 25)));
                    if (far > most + (Math.abs(d) > 100 ? 2 : 0.1)) {
                        most = far;
                        best = p.getYRot() + d;
                    }
                }
                heading = best;
            }
            if (k >= 262) heading += 0.7f * Mth.cos((k - 262) / 45f);
            p.setYRot(p.getYRot() + Mth.wrapDegrees(heading - p.getYRot()) * (k < 232 ? 0.2f : 0.07f));
            p.setXRot(p.getXRot() + ((k < 200 ? 6 : -4) - p.getXRot()) * 0.03f);
        } else if (inAt < 0) {
            if (s == null || t < 24) look = new Vec3(B.getX() - 10.5, G + 1.7, B.getZ() + 4);
            else if (t < 48 || s.runPhase() == StrangerRun.Phase.LOOK || s.runPhase() == StrangerRun.Phase.MEET) {
                look = s.getEyePosition();
                turn = 0.12f;
            } else {
                runs = true;
                boolean seen = s.isAlive() && MistClient.thickness() < 0.7f;
                // the furthest place on his way that she sees free before her
                if (seen && s.runPhase() != StrangerRun.Phase.SLIP) for (int i = trail.size() - 1; i >= 0; i--) if (free(p, trail.get(i))) {
                    look = trail.get(i).add(0, 1.4, 0);
                    for (int k = 0; k < i - 1; k++) trail.remove(0);
                    break;
                }
                // when nothing is seen of him any more she runs on as she ran
                if (look == null || look.distanceTo(p.getEyePosition()) < 1.5) look = p.getEyePosition().add(Vec3.directionFromRotation(2, p.getYRot()).scale(6));
                if (!seen && open(p, 0) < 3) look = p.getEyePosition().add(Vec3.directionFromRotation(2, p.getYRot() + (open(p, 50) > open(p, -50) ? 40 : -40)).scale(6));
                turn = 0.14f;
            }
        }
        if (look != null) {
            Vec3 d = look.subtract(p.getEyePosition());
            p.setYRot(p.getYRot() + Mth.wrapDegrees(yaw(d) - p.getYRot()) * turn);
            p.setXRot(p.getXRot() + (Mth.clamp((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())), -60, 50) - p.getXRot()) * turn);
        }
        o.keyUp.setDown(runs);
        o.keySprint.setDown(runs);
        // round a corner she has caught on
        boolean caught = runs && p.horizontalCollision, left = open(p, -50) > open(p, 50);
        o.keyLeft.setDown(caught && left);
        o.keyRight.setDown(caught && !left);
    }

    static void fly(net.minecraft.client.player.LocalPlayer p, Vec3 eye, Vec3 at, double soft) {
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

    /** Whether she can run straight to that place. */
    private static boolean free(net.minecraft.client.player.LocalPlayer p, Vec3 to) {
        Vec3 from = p.position().add(0, 0.6, 0), aside = to.subtract(from).cross(new Vec3(0, 1, 0)).normalize().scale(0.45);
        if (to.distanceTo(from) > 26) return false;
        for (int side = -1; side <= 1; side++) if (p.level().clip(new ClipContext(from.add(aside.scale(side)), to.add(0, 0.6, 0).add(aside.scale(side)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) return false;
        return true;
    }

    /** How far it is free before her, so many degrees aside. */
    private static double open(net.minecraft.client.player.LocalPlayer p, float aside) {
        Vec3 from = p.position().add(0, 0.8, 0), to = from.add(Vec3.directionFromRotation(0, p.getYRot() + aside).scale(20));
        return p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation().distanceTo(from);
    }

    /** One line for every frame that took long, and for all of them about a crossing. */
    static void frame(int t, long ns) {
        var p = Minecraft.getInstance().player;
        if (ns > 45e6 || MistClient.near()) WitchsAtelier.LOGGER.info("[visualcheck] way frame t={} film {} s, {} ms, eye {}, {}", t, String.format("%.2f", FilmRecorder.clock()), String.format("%.1f", ns / 1e6),
                p == null ? "-" : String.format("%.2f %.2f %.2f yaw %.1f walk %.2f bob %.3f", p.getX(), p.getEyeY(), p.getZ(), p.getYRot(), p.walkDist, p.bob), MistClient.debug());
    }
}
