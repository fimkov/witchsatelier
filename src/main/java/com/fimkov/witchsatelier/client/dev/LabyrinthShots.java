package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.world.labyrinth.CityBlocks;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan.Spot;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthSeal;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The labyrinth's city ({@code labyrinth_*}): stills from places its plan names, and one flight over and through it
 * ({@code film_labyrinth_flight}). The first number of a still is the labyrinth it is taken in.
 */
final class LabyrinthShots {
    private LabyrinthShots() {}

    record View(Vec3 eye, Vec3 at) {}

    private interface Pick { View of(LabyrinthPlan p); }

    private static LabyrinthDragonEntity dragon;
    private static List<Vec3> path = List.of(), looks = List.of();

    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};

    static boolean owns(VisualCheck.Shot s) {
        return s.name().contains("labyrinth_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        for (int c = 0; c < 4; c++) {
            int cell = c;
            // from a high roof over the city
            still(out, cell, "over", p -> new View(at(p.climb.get(p.climb.size() - 1)).add(0, 3, 0), new Vec3(144, 44, 144)));
            still(out, cell, "corner", p -> new View(new Vec3(34, 104, 34), new Vec3(150, 46, 150)));
            still(out, cell, "high", p -> new View(new Vec3(250, 118, 40), new Vec3(130, 44, 150)));
            still(out, cell, "court", p -> new View(at(p.bed).add(-17, 2.6, -17), at(p.bed).add(8, 7, 8)));
            still(out, cell, "stairs", p -> { Vec3 f = at(p.stairsFoot), up = at(p.stairsTop).subtract(f); return new View(f.add(up.multiply(0.02, 0, 0.02)).add(0, 2.2, 0), f.add(up.scale(0.8)).add(0, 1, 0)); });
            still(out, cell, "terrace", p -> { Vec3 f = at(p.stairsTop); return new View(f.add(0, 3.2, 0), at(p.bed).add(0, 9, 0)); });
            still(out, cell, "face", p -> new View(new Vec3(p.face.x() + 0.5 + DX[p.face.side()] * 21 + DZ[p.face.side()] * 7, p.face.y() + 2, p.face.z() + 0.5 + DZ[p.face.side()] * 21 + DX[p.face.side()] * 7), new Vec3(p.face.x() + 0.5, p.face.y(), p.face.z() + 0.5)));
            still(out, cell, "gate", p -> { var g = p.gates.get(cell % 4); return seenFrom(p, new Vec3(g.x() + 0.5 - DX[g.side()], g.y() + 8, g.z() + 0.5 - DZ[g.side()]), 13, 34); });
            still(out, cell, "ledge", p -> new View(new Vec3(p.face.x() + 0.5 + DX[p.face.side()] * 2.4 + DZ[p.face.side()] * 6, p.face.y() - 4.4, p.face.z() + 0.5 + DZ[p.face.side()] * 2.4 + DX[p.face.side()] * 6), new Vec3(p.face.x() + 0.5, p.face.y() + 1, p.face.z() + 0.5)));
            for (int n = 0; n < 4; n++) {
                int k = n;
                still(out, cell, "alley" + k, p -> roam(p, false, k));
                still(out, cell, "roof" + k, p -> roam(p, true, k));
            }
            still(out, cell, "far_dragon", p -> seenFrom(p, at(p.bed).add(0, 5, 0), 48, 60));
            for (int s = 0; s < 5; s++) {
                int n = s;
                still(out, cell, "street" + s, p -> street(p, n));
            }
            for (var scene : LabyrinthPlan.Scene.values()) still(out, cell, "food_" + scene.name().toLowerCase(java.util.Locale.ROOT), p -> food(p, scene));
            for (String thing : new String[]{"cross", "fountain", "loom", "hearth", "cart", "arcade", "niche", "beam"}) still(out, cell, "near_" + thing, p -> near(p, thing));
            still(out, cell, "arrival", p -> room(p, p.arrivals.get(0)));
        }
        // the same place in fair weather and while it storms outside
        still(out, 3, "calm_corner", p -> new View(new Vec3(34, 104, 34), new Vec3(150, 46, 150)));
        still(out, 3, "storm_corner", p -> new View(new Vec3(34, 104, 34), new Vec3(150, 46, 150)));
        out.add(new VisualCheck.Shot("film_labyrinth_walk", 500, l -> walk(l, 1), Vec3.ZERO, 0, 0, false, 1000, (l, t) -> {}));
        out.add(new VisualCheck.Shot("film_labyrinth_hunt", 500, l -> hunt(l, 2), Vec3.ZERO, 0, 0, false, 1000, LabyrinthShots::hunted));
        still(out, 0, "dragon", p -> seenFrom(p, at(p.bed).add(0, 6, 0), 22, 32));
        out.add(new VisualCheck.Shot("film_labyrinth_flight", 700, l -> flight(l, 0), Vec3.ZERO, 0, 0, false, 900, (l, t) -> {}));
        return out;
    }

    /** One block of the stone its outer line runs over goes: the spell is undone. */
    static void undo(ServerLevel lab, Cell cell) {
        LabyrinthPlan plan = Labyrinths.plan(lab, cell);
        int[] b = LabyrinthSeal.pieces(plan.face.side()).get(0).block(0, plan.face);
        var at = cell.corner().offset(b[0], b[1], b[2]);
        lab.destroyBlock(at, false);
        com.fimkov.witchsatelier.glyph.GlyphService.onBlocksRemoved(lab, List.of(at));
    }

    static Vec3 at(Spot s) {
        return new Vec3(s.x() + 0.5, s.y(), s.z() + 0.5);
    }

    /** Down one of the main streets from its end, at a person's height. */
    private static View street(LabyrinthPlan p, int n) {
        List<Spot> road = p.streets.get(n * 3 % p.streets.size());
        Spot best = road.get(0), to = road.get(1);
        double most = 0;
        for (int i = 0; i + 1 < road.size(); i++) {
            double d = at(road.get(i)).distanceTo(at(road.get(i + 1)));
            if (d > most) { most = d; best = road.get(i); to = road.get(i + 1); }
        }
        return new View(at(best).add(1.5, 1.7, 1.5), at(to).add(0, 5, 0));
    }

    private static View food(LabyrinthPlan p, LabyrinthPlan.Scene scene) {
        for (var f : p.food) if (f.scene() == scene) {
            Spot thing = f.at();
            double near = 99;
            List<Spot> things = new ArrayList<>();
            for (var h : p.held) things.add(new Spot(h.x(), h.y(), h.z()));
            for (var h : p.laid) things.add(new Spot(h.x(), h.y(), h.z()));
            for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) for (int y = -3; y <= 3; y++)
                if (CityBlocks.names().get(p.at(f.at().x() + x, f.at().y() + y, f.at().z() + z)).contains("berry_bush")) things.add(new Spot(f.at().x() + x, f.at().y() + y, f.at().z() + z));
            for (Spot h : things) {
                double d = at(h).distanceTo(at(f.at()));
                if (d < near) { near = d; thing = h; }
            }
            return looksAt(p, thing);
        }
        return new View(new Vec3(144, 90, 144), new Vec3(144, 40, 150));
    }

    private static String name(LabyrinthPlan p, int x, int y, int z) {
        return CityBlocks.names().get(p.at(x, y, z));
    }

    /** One of the mason's works, whichever of its kind is seen best by somebody on foot. */
    private static View near(LabyrinthPlan p, String thing) {
        View best = new View(new Vec3(144, 90, 144), new Vec3(144, 40, 150));
        double most = 0;
        for (int x = 20; x < 268; x++) for (int z = 20; z < 268; z++) for (int y = 36; y < 76; y++) {
            String here = name(p, x, y, z);
            boolean is = switch (thing) {
                case "cross" -> here.startsWith("chiseled_stone_bricks") && name(p, x, y + 2, z).startsWith("stone_brick_wall");
                case "fountain" -> here.startsWith("stone_brick_slab") && name(p, x, y - 1, z).startsWith("stone_brick_wall") && name(p, x, y - 2, z).startsWith("stone_brick_wall");
                case "loom" -> here.startsWith("loom");
                case "hearth" -> here.startsWith("cobbled_deepslate_slab") && name(p, x, y + 2, z).equals("stone_bricks") && name(p, x, y + 1, z).equals("air");
                case "cart" -> here.equals("witchsatelier:labyrinth_shutter[half=top]");
                case "beam" -> here.startsWith("witchsatelier:labyrinth_beam");
                case "niche" -> here.endsWith("_slab[type=top]") && name(p, x, y - 1, z).equals("air") && CityBlocks.kind(p.at(x, y - 2, z)) == CityBlocks.Kind.SOLID && CityBlocks.kind(p.at(x, y + 1, z)) == CityBlocks.Kind.SOLID && CityBlocks.kind(p.at(x, y - 3, z)) == CityBlocks.Kind.SOLID;
                case "arcade" -> here.equals("air") && (name(p, x - 1, y, z).endsWith("_stairs[facing=west,half=top]") && name(p, x + 1, y, z).endsWith("_stairs[facing=east,half=top]")
                        || name(p, x, y, z - 1).endsWith("_stairs[facing=north,half=top]") && name(p, x, y, z + 1).endsWith("_stairs[facing=south,half=top]"))
                        && name(p, x, y - 3, z).equals("air") && (p.at(x + 1, y - 1, z) != CityBlocks.AIR || p.at(x - 1, y - 1, z) != CityBlocks.AIR || p.at(x, y - 1, z + 1) != CityBlocks.AIR || p.at(x, y - 1, z - 1) != CityBlocks.AIR);
                default -> false;
            };
            if (!is) continue;
            View v = looksAt(p, new Spot(x, y, z));
            double d = v.eye.distanceTo(v.at), how = d < 1.7 ? 0 : Math.min(d, 11 - d) + Math.hypot(v.eye.x - v.at.x, v.eye.z - v.at.z) * 0.2;
            if (how > most) { most = how; best = v; }
        }
        return best;
    }

    /** From wherever somebody on foot sees that place best: some way off and nothing between. */
    private static View looksAt(LabyrinthPlan p, Spot thing) {
        Vec3 to = at(thing).add(0, 0.6, 0), eye = to.add(0, 1, 0.1);
        double best = 0;
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) for (int y = -2; y <= 3; y++) {
            Spot s = new Spot(thing.x() + x, thing.y() + y, thing.z() + z);
            if (!p.walked(s)) continue;
            Vec3 from = at(s).add(0, 1.62, 0);
            double d = from.distanceTo(to), how = d > 5.5 ? 11 - d : d;
            if (how <= best) continue;
            boolean clear = true;
            for (double q = 0; q < d - 0.9 && clear; q += 0.1) {
                Vec3 v = from.lerp(to, q / d);
                clear = p.at((int) v.x, (int) v.y, (int) v.z) == CityBlocks.AIR;
            }
            if (clear) { best = how; eye = from; }
        }
        return new View(eye, to);
    }

    /** The place on foot between so many blocks off from which that is seen best: the farthest in the open. */
    static View seenFrom(LabyrinthPlan p, Vec3 to, double near, double far) {
        View best = null;
        double most = 0;
        for (int x = 18; x < 270; x++) for (int z = 18; z < 270; z++) {
            double flat = Math.hypot(x - to.x, z - to.z);
            if (flat < near || flat > far) continue;
            for (int y = 34; y < 84; y++) {
                if (flat <= most || !p.walked(new Spot(x, y, z)) || !open(p, x, y, z)) continue;
                Vec3 eye = at(new Spot(x, y, z)).add(0, 1.62, 0);
                if (sees(p, eye, to, 5)) { most = flat; best = new View(eye, to); }
            }
        }
        return best == null ? new View(new Vec3(144, 90, 144), to) : best;
    }

    static boolean sees(LabyrinthPlan p, Vec3 eye, Vec3 to, double short_) {
        double d = eye.distanceTo(to);
        for (double q = 0; q < d - short_; q += 0.3) {
            Vec3 v = eye.lerp(to, q / d);
            if (p.at((int) v.x, (int) v.y, (int) v.z) != CityBlocks.AIR) return false;
        }
        return true;
    }

    private static boolean open(LabyrinthPlan p, int x, int y, int z) {
        for (int k = y; k < 110; k++) if (p.at(x, k, z) != CityBlocks.AIR) return false;
        return true;
    }

    /** Somewhere in a narrow way, or on a roof, looking to where one sees farthest. */
    private static View roam(LabyrinthPlan p, boolean roof, int n) {
        var rnd = new java.util.Random(4000L + n * 77 + (roof ? 1 : 0));
        for (int t = 0; t < 3000000; t++) {
            int x = 20 + rnd.nextInt(248), z = 20 + rnd.nextInt(248), y = 36 + rnd.nextInt(40);
            if (!p.walked(new Spot(x, y, z)) || !open(p, x, y, z)) continue;
            int walls = 0, drops = 0;
            for (int d = 0; d < 4; d++) {
                boolean wall = false, drop = false;
                for (int k = 1; k <= 3; k++) wall |= p.at(x + DX[d] * k, y + 1, z + DZ[d] * k) != CityBlocks.AIR;
                for (int k = 1; k <= 6; k++) drop |= p.at(x + DX[d] * k, y - 3, z + DZ[d] * k) == CityBlocks.AIR;
                if (wall) walls++;
                if (drop) drops++;
            }
            if (roof ? drops < 2 || walls > 1 : walls != 2 || drops > 0) continue;
            Vec3 eye = at(new Spot(x, y, z)).add(0, 1.62, 0);
            double best = 0, way = 0;
            for (int a = 0; a < 16; a++) {
                double w = a * Math.PI / 8, d = 0;
                while (d < 60 && p.at((int) (eye.x + Math.cos(w) * d), (int) eye.y, (int) (eye.z + Math.sin(w) * d)) == CityBlocks.AIR) d += 0.3;
                if (d > best) { best = d; way = w; }
            }
            if (best >= 12) return new View(eye, eye.add(Math.cos(way) * 10, roof ? -1.5 : 0.3, Math.sin(way) * 10));
        }
        return new View(new Vec3(144, 90, 144), new Vec3(144, 40, 150));
    }

    private static View room(LabyrinthPlan p, Spot s) {
        return looksAt(p, s);
    }

    private static void still(List<VisualCheck.Shot> out, int cell, String name, Pick pick) {
        out.add(new VisualCheck.Shot("labyrinth_" + cell + "_" + name, name.matches("over|corner|high") ? 600 : 330, l -> {
            ServerLevel lab = l.getServer().getLevel(LabyrinthDragonEntity.LABYRINTH);
            boolean storm = name.startsWith("storm");
            l.getServer().overworld().setWeatherParameters(storm ? 0 : 100000, storm ? 100000 : 0, storm, storm);
            Cell c = new Cell(cell, 0);
            LabyrinthPlan plan = Labyrinths.plan(lab, c);
            View v = pick.of(plan);
            Vec3 corner = Vec3.atLowerCornerOf(c.corner());
            place(l, lab, corner.add(v.eye), corner.add(v.at));
            clear(lab);
            if (name.contains("dragon")) wake(lab, plan, corner);
        }, Vec3.ZERO, 0, 0, false));
    }

    private static void wake(ServerLevel lab, LabyrinthPlan plan, Vec3 corner) {
        lab.setChunkForced((int) (corner.x + plan.bed.x()) >> 4, (int) (corner.z + plan.bed.z()) >> 4, true);
        dragon = ModEntities.LABYRINTH_DRAGON.get().create(lab);
        Vec3 bed = corner.add(at(plan.bed));
        dragon.moveTo(bed.x, bed.y, bed.z, 40, 0);
        dragon.setYBodyRot(40);
        dragon.setYHeadRot(40);
        dragon.guard(net.minecraft.core.BlockPos.containing(bed), 24);
        dragon.setPersistenceRequired();
        dragon.puppet = true;
        lab.addFreshEntity(dragon);
    }

    /** The camera's player is put there; the shot itself would put her back into the overworld, so this comes a tick later. */
    static void place(ServerLevel l, ServerLevel lab, Vec3 eye, Vec3 to) {
        Vec3 d = to.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { mc.options.renderDistance().set(18); mc.options.fov().set(70); });
        Runnable go = () -> {
            ServerPlayer p = VisualCheck.player(l.getServer());
            p.teleportTo(lab, eye.x, eye.y - p.getEyeHeight(), eye.z, yaw, pitch);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.setDeltaMovement(Vec3.ZERO);
        };
        VisualCheck.later(l, 2, go);
        VisualCheck.later(l, 60, go);
    }

    static void clear(ServerLevel lab) {
        List<net.minecraft.world.entity.Entity> gone = new ArrayList<>();
        for (var e : lab.getAllEntities()) if (e instanceof LabyrinthDragonEntity || e instanceof net.minecraft.world.entity.npc.Villager) gone.add(e);
        gone.forEach(net.minecraft.world.entity.Entity::discard);
        dragon = null;
        prey = null;
    }

    // ------------------------------------------------------------------------------------------------ on foot, and hunted

    private static net.minecraft.world.entity.npc.Villager prey;
    private static List<Vec3> run = List.of();
    private static LabyrinthPlan about;
    private static Vec3 home = Vec3.ZERO, eye, aim;

    /** A way on foot between two places of a city, in the city's own numbers, its corners rounded. */
    static List<Vec3> onFoot(LabyrinthPlan p, Spot from, Spot to) {
        java.util.Map<Spot, Spot> came = new java.util.HashMap<>();
        java.util.Map<Spot, Double> cost = new java.util.HashMap<>();
        record Next(Spot at, double cost) {}
        java.util.PriorityQueue<Next> next = new java.util.PriorityQueue<>(java.util.Comparator.comparingDouble(Next::cost));
        next.add(new Next(from, 0));
        cost.put(from, 0.0);
        came.put(from, from);
        while (!next.isEmpty()) {
            Next now = next.poll();
            Spot s = now.at;
            if (now.cost > cost.get(s)) continue;
            if (s.equals(to)) break;
            for (int d = 0; d < 4; d++) for (int k = 1; k >= -1; k--) {
                Spot n = new Spot(s.x() + DX[d], s.y() + k, s.z() + DZ[d]);
                if (!p.walked(n) || p.at(n.x(), n.y(), n.z()) != CityBlocks.AIR || k == 1 && p.at(s.x(), s.y() + 2, s.z()) != CityBlocks.AIR || k == -1 && p.at(n.x(), s.y() + 1, n.z()) != CityBlocks.AIR) continue;
                // people keep to the middle of a way
                double c = now.cost + 1;
                for (int e = 0; e < 4; e++) for (int far = 1; far <= 2; far++) if (p.at(n.x() + DX[e] * far, n.y() + 1, n.z() + DZ[e] * far) != CityBlocks.AIR) { c += far == 1 ? 1.2 : 0.4; break; }
                if (c >= cost.getOrDefault(n, 1e9)) continue;
                cost.put(n, c);
                came.put(n, s);
                next.add(new Next(n, c));
            }
        }
        List<Vec3> out = new ArrayList<>();
        if (!came.containsKey(to)) return out;
        for (Spot s = to; ; s = came.get(s)) {
            out.add(0, at(s));
            if (s.equals(from)) break;
        }
        List<Vec3> round = new ArrayList<>();
        for (int i = 0; i < out.size(); i++) {
            Vec3 sum = Vec3.ZERO;
            int n = 0;
            for (int k = Math.max(0, i - 2); k <= Math.min(out.size() - 1, i + 2); k++, n++) sum = sum.add(out.get(k));
            Vec3 mid = sum.scale(1.0 / n);
            boolean free = true;
            for (double x = -0.35; x <= 0.36; x += 0.7) for (double z = -0.35; z <= 0.36; z += 0.7) free &= p.at((int) (mid.x + x), (int) (mid.y + 1.6), (int) (mid.z + z)) == CityBlocks.AIR;
            round.add(free ? mid : out.get(i));
        }
        return round;
    }

    private static Vec3 along(List<Vec3> way, double s) {
        int i = Mth.clamp((int) s, 0, way.size() - 2);
        return way.get(i).lerp(way.get(i + 1), Mth.clamp(s - i, 0, 1));
    }

    private static void whole(ServerLevel lab, Cell c) {
        for (int x = 0; x < LabyrinthPlan.CHUNKS; x++) for (int z = 0; z < LabyrinthPlan.CHUNKS; z++) lab.setChunkForced((c.corner().getX() >> 4) + x, (c.corner().getZ() >> 4) + z, true);
    }

    /** From where people come in, through the streets at a person's height, by the great stairs to the dragon asleep in its court. */
    private static void walk(ServerLevel l, int cell) {
        ServerLevel lab = l.getServer().getLevel(LabyrinthDragonEntity.LABYRINTH);
        Cell c = new Cell(cell, 0);
        LabyrinthPlan p = about = Labyrinths.plan(lab, c);
        home = Vec3.atLowerCornerOf(c.corner());
        l.getServer().overworld().setWeatherParameters(100000, 0, false, false);
        clear(lab);
        whole(lab, c);
        List<Vec3> way = List.of();
        for (Spot s : p.arrivals) {
            List<Vec3> one = new ArrayList<>(onFoot(p, s, p.stairsFoot));
            one.addAll(onFoot(p, p.stairsFoot, p.stairsTop));
            one.addAll(onFoot(p, p.stairsTop, new Spot(p.bed.x() - 13, p.bed.y(), p.bed.z() - 13)));
            if (one.size() > way.size() && one.size() < 330) way = one;
        }
        if (way.isEmpty()) way = onFoot(p, p.stairsFoot, new Spot(p.bed.x() - 13, p.bed.y(), p.bed.z() - 13));
        run = way;
        place(l, lab, home.add(way.get(0)).add(0, 1.62, 0), home.add(way.get(4)).add(0, 1.62, 0));
        wake(lab, p, home);
        WitchsAtelier.LOGGER.info("[visualcheck] labyrinth walk of {} blocks", way.size());
    }

    /** Somebody runs through the city, and the dragon, left to its own wits, after them. */
    private static void hunt(ServerLevel l, int cell) {
        ServerLevel lab = l.getServer().getLevel(LabyrinthDragonEntity.LABYRINTH);
        Cell c = new Cell(cell, 0);
        LabyrinthPlan p = about = Labyrinths.plan(lab, c);
        home = Vec3.atLowerCornerOf(c.corner());
        l.getServer().overworld().setWeatherParameters(100000, 0, false, false);
        clear(lab);
        whole(lab, c);
        // from the court down a street, through the city and into a house far off
        Spot from = new Spot(p.bed.x() + 8, p.bed.y(), p.bed.z() + 8);
        run = List.of();
        for (Spot s : p.homes) {
            double far = at(s).distanceTo(at(p.bed));
            if (far < 80 || far > 130) continue;
            List<Vec3> way = onFoot(p, from, s);
            if (way.size() > 130 && way.size() < 210 && way.size() > run.size()) run = way;
        }
        eye = aim = null;
        prey = net.minecraft.world.entity.EntityType.VILLAGER.create(lab);
        prey.setNoAi(true);
        prey.setPersistenceRequired();
        prey.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
        prey.setHealth(1000);
        Vec3 at = home.add(run.get(0));
        prey.moveTo(at.x, at.y, at.z, 0, 0);
        lab.addFreshEntity(prey);
        wake(lab, p, home);
        Vec3 d = Vec3.atBottomCenterOf(c.pos(p.bed)).add(-12, 0, -12);
        dragon.moveTo(d.x, d.y, d.z, -45, 0);
        Labyrinths.settle(dragon, p, c);
        place(l, lab, at.add(6, 14, 6), at);
        WitchsAtelier.LOGGER.info("[visualcheck] labyrinth hunt over {} blocks", run.size());
    }

    private static void hunted(ServerLevel l, int t) {
        if (prey == null || dragon == null) return;
        if (t == 1) {
            dragon.puppet = false;
            dragon.hurt(dragon.damageSources().mobAttack(prey), 1);
        }
        Vec3 now = home.add(along(run, t * 0.23)), before = prey.position(), by = now.subtract(before);
        prey.setPos(now.x, now.y, now.z);
        if (by.horizontalDistanceSqr() > 1e-4) {
            float yaw = (float) Math.toDegrees(Math.atan2(-by.x, by.z));
            prey.setYRot(yaw);
            prey.yBodyRot = prey.yHeadRot = yaw;
        }
        if (t % 40 == 0) WitchsAtelier.LOGGER.info("[visualcheck] hunt {}: {} {} {} {} blocks off, it is at {}, prey has {}", t, com.fimkov.witchsatelier.entity.DragonProbe.plan(dragon), dragon.mood(), dragon.act(),
                Math.round(dragon.distanceTo(prey)), dragon.position().subtract(home), Math.round(prey.getHealth()));
    }

    private static void look(Minecraft mc, Vec3 from, Vec3 to, boolean first, float turn) {
        var p = mc.player;
        Vec3 d = to.subtract(from);
        p.getAbilities().flying = true;
        p.setDeltaMovement(Vec3.ZERO);
        p.xo = p.xOld = p.getX(); p.yo = p.yOld = p.getY(); p.zo = p.zOld = p.getZ();
        p.yRotO = p.getYRot(); p.xRotO = p.getXRot();
        p.setPos(from.x, from.y - p.getEyeHeight(), from.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        p.setYRot(p.yRotO + Mth.wrapDegrees(yaw - p.yRotO) * (first ? 1 : turn));
        p.setXRot(p.xRotO + (pitch - p.xRotO) * (first ? 1 : turn));
    }

    private static boolean open(Vec3 v) {
        for (double x = -0.4; x <= 0.5; x += 0.8) for (double y = -0.4; y <= 0.5; y += 0.8) for (double z = -0.4; z <= 0.5; z += 0.8)
            if (about.at(Mth.floor(v.x + x), Mth.floor(v.y + y), Mth.floor(v.z + z)) != CityBlocks.AIR) return false;
        return true;
    }

    private static void follow(Minecraft mc, int t) {
        if (prey == null || dragon == null || about == null) return;
        // over the prey's shoulder, the dragon behind it or before it; so high that no house is between
        Vec3 who = prey.position().add(0, 1.2, 0), beast = dragon.position().add(0, 4, 0), off = who.subtract(beast).multiply(1, 0, 1);
        off = off.length() < 2 ? new Vec3(0, 0, -1) : off.normalize();
        Vec3 want = null;
        double least = 1e9;
        // as low as it can be with both in sight, from the side it is already on
        for (int up = 4; up <= 30; up += 2) for (int turn = -4; turn <= 4; turn++) {
            Vec3 one = who.add(off.yRot(turn * 0.4f).scale(Math.max(5, 12 - up * 0.2))).add(0, up, 0);
            double how = up * 1.6 + Math.abs(turn) * 1.2 + (eye == null ? 0 : one.distanceTo(eye) * 0.9);
            if (how < least && open(one.subtract(home)) && sees(about, one.subtract(home), who.subtract(home), 0.5) && sees(about, one.subtract(home), beast.subtract(home), 4)) { least = how; want = one; }
        }
        // nothing shows both, the prey is under a roof: it stays where it is
        if (want == null) want = eye != null ? eye : who.add(off.scale(5)).add(0, 30, 0);
        Vec3 to = who.lerp(beast, 0.4);
        // a cut, where gliding on would take it through a house
        boolean first = eye == null || !open(eye.lerp(want, 0.07).subtract(home));
        eye = first ? want : eye.lerp(want, 0.07);
        aim = first ? to : aim.lerp(to, 0.1);
        look(mc, eye, aim, first, 1);
    }

    // ------------------------------------------------------------------------------------------------ the flight

    /** Along the roofs from the highest tower, down into a street and through it, out over the court and up to the spell's pillar. */
    private static void flight(ServerLevel l, int cell) {
        ServerLevel lab = l.getServer().getLevel(LabyrinthDragonEntity.LABYRINTH);
        Cell c = new Cell(cell, 0);
        LabyrinthPlan p = Labyrinths.plan(lab, c);
        Vec3 corner = Vec3.atLowerCornerOf(c.corner());
        List<Vec3> way = new ArrayList<>(), see = new ArrayList<>();
        way.add(corner.add(40, 112, 40));
        way.add(corner.add(80, 92, 74));
        // the street out of the court that is longest
        List<Spot> road = p.streets.get(1);
        for (List<Spot> r : p.streets.subList(1, Math.min(5, p.streets.size()))) if (at(r.get(0)).distanceTo(at(r.get(3))) > at(road.get(0)).distanceTo(at(road.get(3)))) road = r;
        List<Spot> run = new ArrayList<>(road);
        if (at(run.get(0)).distanceTo(at(p.bed)) < at(run.get(3)).distanceTo(at(p.bed))) java.util.Collections.reverse(run);
        way.add(corner.add(at(run.get(0))).add(0, 26, 0));
        for (int i = 0; i < run.size(); i++) {
            way.add(corner.add(at(run.get(i))).add(0, 4, 0));
            if (i + 1 < run.size()) {
                Vec3 half = corner.add(at(run.get(i)).lerp(at(run.get(i + 1)), 0.5));
                int y = 120;
                while (y > 40 && lab.getBlockState(net.minecraft.core.BlockPos.containing(half.x, y - 1, half.z)).isAir()) y--;
                if (run.get(i).x() != run.get(i + 1).x() || run.get(i).z() != run.get(i + 1).z()) way.add(new Vec3(half.x, Math.max(run.get(i).y(), run.get(i + 1).y()) + 4.5, half.z));
            }
        }
        way.add(corner.add(at(p.bed)).add(-13, 11, -13));
        Vec3 face = corner.add(p.face.x() + 0.5, p.face.y(), p.face.z() + 0.5);
        Vec3 out = new Vec3(DX[p.face.side()], 0, DZ[p.face.side()]);
        way.add(corner.add(at(p.bed)).lerp(face, 0.5).add(0, 44, 0));
        way.add(face.add(out.scale(34)).add(0, 12, 0));
        way.add(face.add(out.scale(15)));
        for (int i = 0; i + 1 < way.size(); i++) if (!clear(p, corner, way.get(i), way.get(i + 1))) {
            Vec3 round = round(p, corner, way.get(i), way.get(i + 1));
            if (round != null) way.add(++i, round);
        }
        for (int i = 0; i < way.size(); i++) see.add(i < way.size() - 3 ? way.get(i + 1).add(0, i < 2 ? -34 : 0, 0) : face);
        path = way;
        looks = see;
        place(l, lab, way.get(0), see.get(0));
        // the whole city is made before the film begins
        for (int x = 0; x < LabyrinthPlan.CHUNKS; x++) for (int z = 0; z < LabyrinthPlan.CHUNKS; z++) lab.setChunkForced((c.corner().getX() >> 4) + x, (c.corner().getZ() >> 4) + z, true);
        clear(lab);
        wake(lab, p, corner);
        WitchsAtelier.LOGGER.info("[visualcheck] labyrinth flight over {} points", way.size());
    }

    /** Whether the camera gets from one place to the other with some room about it. */
    private static boolean clear(LabyrinthPlan p, Vec3 corner, Vec3 a, Vec3 b) {
        double far = a.distanceTo(b);
        for (double s = 0; s <= far; s += 0.7) {
            Vec3 v = a.lerp(b, s / far).subtract(corner);
            for (int x = -2; x <= 2; x += 2) for (int y = -1; y <= 1; y++) for (int z = -2; z <= 2; z += 2)
                if (p.at((int) v.x + x, (int) v.y + y, (int) v.z + z) != CityBlocks.AIR) return false;
        }
        return true;
    }

    /** The place nearest to the middle from which both are to be reached, or null. */
    private static Vec3 round(LabyrinthPlan p, Vec3 corner, Vec3 a, Vec3 b) {
        var rnd = net.minecraft.util.RandomSource.create(3);
        Vec3 mid = a.lerp(b, 0.5), best = null;
        for (int t = 0; t < 4000; t++) {
            Vec3 v = mid.add((rnd.nextDouble() - 0.5) * 80, rnd.nextDouble() * 30 - 5, (rnd.nextDouble() - 0.5) * 80), in = v.subtract(corner);
            if (in.x < 20 || in.z < 20 || in.x > 268 || in.z > 268 || in.y > 122) continue;
            if ((best == null || v.distanceTo(mid) < best.distanceTo(mid)) && clear(p, corner, a, v) && clear(p, corner, v, b)) best = v;
        }
        return best;
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int t) {
        if (!now.name().startsWith("film_labyrinth") || t < 0 || mc.player == null) return;
        if (now.name().endsWith("hunt")) { follow(mc, t); return; }
        if (now.name().endsWith("walk")) {
            if (run.size() < 2) return;
            double s = t / 1000.0 * (run.size() - 2);
            Vec3 ahead = along(run, s + 5).add(along(run, s + 9)).scale(0.5);
            look(mc, home.add(along(run, s)).add(0, 1.62, 0), home.add(ahead).add(0, 1.7, 0), t < 3, 0.12f);
            return;
        }
        if (path.isEmpty()) return;
        double along = 0;
        double[] far = new double[path.size()];
        for (int i = 1; i < far.length; i++) far[i] = along += path.get(i).distanceTo(path.get(i - 1)) * (i < 3 ? 0.6 : 1) + 2;
        double u = t / 895.0, at = far[far.length - 1] * Mth.clamp(u * u * (3 - 2 * u) * 0.35 + u * 0.65, 0, 1);
        int i = 0;
        while (i < far.length - 2 && far[i + 1] < at) i++;
        double f = Mth.clamp((at - far[i]) / Math.max(0.01, far[i + 1] - far[i]), 0, 1);
        Vec3 eye = curve(path, i, f), to = curve(looks, i, f), d = to.subtract(eye);
        var p = mc.player;
        p.getAbilities().flying = true;
        p.setDeltaMovement(Vec3.ZERO);
        p.xo = p.xOld = p.getX(); p.yo = p.yOld = p.getY(); p.zo = p.zOld = p.getZ();
        p.yRotO = p.getYRot(); p.xRotO = p.getXRot();
        p.setPos(eye.x, eye.y - p.getEyeHeight(), eye.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        p.setYRot(p.yRotO + Mth.wrapDegrees(yaw - p.yRotO) * (t < 3 ? 1 : 0.14f));
        p.setXRot(p.xRotO + (Mth.clamp(pitch, -50, 60) - p.xRotO) * (t < 3 ? 1 : 0.14f));
    }

    private static Vec3 curve(List<Vec3> p, int i, double f) {
        Vec3 a = p.get(Math.max(0, i - 1)), b = p.get(i), c = p.get(Math.min(p.size() - 1, i + 1)), d = p.get(Math.min(p.size() - 1, i + 2));
        // rounded only a little, so that it stays within the street
        Vec3 ta = c.subtract(a).scale(0.22), tb = d.subtract(b).scale(0.22);
        double g = f * f, h = g * f;
        return b.scale(2 * h - 3 * g + 1).add(ta.scale(h - 2 * g + f)).add(c.scale(-2 * h + 3 * g)).add(tb.scale(h - g));
    }
}
