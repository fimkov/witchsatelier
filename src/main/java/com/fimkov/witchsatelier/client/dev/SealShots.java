package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan.Spot;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthSeal;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The labyrinth's great spell on its pillar: whole, with people before it on the stair, and from the city. */
final class SealShots {
    private SealShots() {}

    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};
    private static final List<ServerPlayer> PEOPLE = new ArrayList<>();

    /** A view from so far right, up and out of the drawing's middle, to such a place. */
    private record View(double u, double v, double out, double toU, double toV, double toOut) {}

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        for (int cell = 0; cell < 3; cell++) {
            still(out, cell, "drawing", new View(0, 0, 10.5, 0, 0, 0));
            still(out, cell, "stair", new View(-0.5, -4, 11.5, 1.2, -5.6, 0));
            still(out, cell, "edge", new View(-1.5, -5.6, 5, 3.5, -1.2, 0));
            still(out, cell, "pillar", new View(30, -14, 52, 0, -20, 0));
            still(out, cell, "climb", new View(-16, -34, 14, 0, -22, -4));
            still(out, cell, "afar", null);
        }
        return out;
    }

    private static void still(List<VisualCheck.Shot> out, int cell, String name, View v) {
        out.add(new VisualCheck.Shot("seal_" + cell + "_" + name, v == null ? 600 : 400, l -> {
            ServerLevel lab = l.getServer().getLevel(LabyrinthDragonEntity.LABYRINTH);
            l.getServer().overworld().setWeatherParameters(100000, 0, false, false);
            Cell c = new Cell(20 + cell, 0);
            LabyrinthPlan p = Labyrinths.plan(lab, c);
            Vec3 corner = Vec3.atLowerCornerOf(c.corner()), middle = new Vec3(p.face.x() + 0.5, p.face.y() + 0.5, p.face.z() + 0.5);
            GlyphService.eraseStrokes(lab, GlyphService.inkWhere(lab, new AABB(corner, corner.add(LabyrinthPlan.SIZE, 200, LabyrinthPlan.SIZE))::contains));
            int lines = LabyrinthLives.paint(lab, c, p.face).size();
            Vec3 eye, at;
            if (v == null) {
                eye = afar(p, middle);
                at = middle.add(0, -18, 0);
            } else {
                eye = on(p, middle, v.u, v.v, v.out);
                at = on(p, middle, v.toU, v.toV, v.toOut);
            }
            LabyrinthShots.place(l, lab, corner.add(eye), corner.add(at));
            LabyrinthShots.clear(lab);
            for (ServerPlayer old : PEOPLE) if (!old.isRemoved()) l.getServer().getPlayerList().remove(old);
            PEOPLE.clear();
            if (name.equals("stair") || name.equals("pillar")) people(l, lab, p, corner, middle);
            WitchsAtelier.LOGGER.info("[visualcheck] the spell in {} lines at {}, seen from {}", lines, middle, eye);
        }, Vec3.ZERO, 0, 0, false));
    }

    /** A place somebody can stand on, as far off as the whole drawing can be seen from, and not too much from the side. */
    private static Vec3 afar(LabyrinthPlan p, Vec3 middle) {
        Vec3 best = on(p, middle, 0, -40, 60);
        double most = 0;
        for (int x = 18; x < 270; x++) for (int z = 18; z < 270; z++) {
            double dx = x + 0.5 - middle.x, dz = z + 0.5 - middle.z, flat = Math.hypot(dx, dz), before = (dx * DX[p.face.side()] + dz * DZ[p.face.side()]) / flat;
            if (before < 0.75 || flat < 45 || flat > 95 || flat * before <= most) continue;
            for (int y = 34; y < 84; y++) {
                if (!p.walked(new Spot(x, y, z))) continue;
                Vec3 eye = new Vec3(x + 0.5, y + 1.62, z + 0.5);
                boolean all = true;
                for (double[] q : new double[][]{{0, 0}, {-5, -4}, {5, -4}, {-5, 5}, {5, 5}, {0, -12}, {0, -30}}) all &= LabyrinthShots.sees(p, eye, on(p, middle, q[0], q[1], 5.5), 0.5);
                if (all) { most = flat * before; best = eye; }
            }
        }
        return best;
    }

    private static Vec3 on(LabyrinthPlan p, Vec3 middle, double u, double v, double out) {
        int side = p.face.side();
        return middle.add(DX[side] * out + LabyrinthSeal.rightX(side) * u, v, DZ[side] * out + LabyrinthSeal.rightZ(side) * u);
    }

    /** Four of them, to the left of the drawing's middle as in the anime, the tallest highest up. */
    private static void people(ServerLevel l, ServerLevel lab, LabyrinthPlan p, Vec3 corner, Vec3 middle) {
        String[] names = {"Tetia", "Coco", "Agott", "Richeh"};
        double[] by = {-3.1, -1.4, 0.5, 2.2};
        for (int i = 0; i < names.length; i++) {
            Vec3 want = on(p, middle, by[i], 0, 1.6 + i % 2 * 0.7);
            Spot s = p.climb.stream().filter(c -> c.y() > p.face.y() - 12).min(java.util.Comparator.comparingDouble(c -> Math.hypot(c.x() + 0.5 - want.x, c.z() + 0.5 - want.z))).get();
            ServerPlayer one = EndShots.join(l.getServer(), names[i]);
            one.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.APPRENTICE_HAT.get()));
            one.setInvulnerable(true);
            Vec3 at = corner.add(want.x, s.y(), want.z);
            one.teleportTo(lab, at.x, at.y, at.z, WayShots.yaw(on(p, middle, 0, 0, 12).add(corner).subtract(at)) + 25 * (i - 1), 0);
            one.setNoGravity(false);
            PEOPLE.add(one);
        }
    }
}
