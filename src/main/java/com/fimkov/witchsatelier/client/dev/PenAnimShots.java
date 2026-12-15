package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.DrawStances;
import com.fimkov.witchsatelier.client.PenMotion;
import com.fimkov.witchsatelier.client.PenPoses;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Films of drawing with a pen ("penanim_" shots). On blocks: a ring with signs drawn on the floor, a wall and a ceiling
 * overhead, seen in first person and from outside, from the side and the front; the look is aimed point by point along
 * the glyph as a hand would, the use key held while a stroke goes down. On a held page: each stance of
 * {@link DrawStances}, from getting down through drawing to getting up, from the side and three-quarters on; and one
 * where the player walks off mid-drawing.
 */
final class PenAnimShots {
    private PenAnimShots() {}

    private static final BlockPos B = VisualCheck.BASE;

    private enum Surface { FLOOR, WALL, AIR }

    private enum View { FP, SIDE, FRONT, QUARTER }

    private record Film(String name, Surface surface, View view, DrawStances.Stance stance, boolean walkOff) {}

    private static final List<Film> FILMS = new ArrayList<>();

    /** Where the player stands for each surface (its feet), facing north. */
    private static Vec3 feet(Surface s) {
        return switch (s) {
            case WALL -> new Vec3(0.5, 221, 0.85);
            default -> new Vec3(0.5, 221, 0.5);
        };
    }

    static {
        for (Surface s : Surface.values())
            for (View v : new View[]{View.FP, View.SIDE, View.FRONT})
                FILMS.add(new Film("penanim_" + s.name().toLowerCase() + "_" + v.name().toLowerCase(), s, v, null, false));
        for (DrawStances.Stance st : DrawStances.Stance.values()) {
            if (st == DrawStances.Stance.HANDS) continue;
            for (View v : new View[]{View.SIDE, View.QUARTER})
                FILMS.add(new Film("penanim_stance_" + st.name().toLowerCase() + "_" + v.name().toLowerCase(), null, v, st, false));
        }
        FILMS.add(new Film("penanim_stance_walkoff_quarter", null, View.QUARTER, DrawStances.Stance.CROSS_LEGGED, true));
    }

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("penanim_");
    }

    private static Film filmOf(VisualCheck.Shot s) {
        for (Film f : FILMS) if (f.name().equals(s.name())) return f;
        return null;
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("penanim_")) return out;
        for (Film f : FILMS) {
            boolean stance = f.surface() == null;
            Vec3 ft = stance ? new Vec3(0.5, 221, 0.5) : feet(f.surface());
            int len = stance ? 230 : Math.round((LEAD + total(f.surface()) + TAIL) * 20) + 4;
            out.add(new VisualCheck.Shot(f.name(), 40, l -> stage(l, f), ft.add(0, 1.62, 0), 180, 30, f.view() == View.FP && !stance, len, null));
        }
        WitchsAtelier.LOGGER.info("[visualcheck] pen films: {}", out.size());
        return out;
    }

    private static void stage(ServerLevel l, Film f) {
        VisualCheck.clear(l, B, 8);
        VisualCheck.platform(l, B, 8);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
        p.setItemSlot(EquipmentSlot.MAINHAND, pen);
        l.setDayTime(6000);
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.WITCH_HAT.get()));
        // the mantle on the stances seen three-quarters on (it must follow them); off from the side, where it would hide
        // the legs, and for the pen arm's films, where it would hide the arm
        p.setItemSlot(EquipmentSlot.CHEST, f.surface() == null && f.view() == View.QUARTER ? new ItemStack(ModItems.MIRROR_MANTLE.get()) : ItemStack.EMPTY);
        if (f.surface() != null) {
            p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.PALM_QUIRE.get()));
            if (f.surface() == Surface.WALL)
                for (int x = -3; x <= 3; x++) for (int y = 1; y <= 4; y++) l.setBlock(B.offset(x, y, -1), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            if (f.surface() == Surface.AIR)
                for (int x = -3; x <= 3; x++) for (int z = -3; z <= 2; z++) l.setBlock(B.offset(x, 4, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
            return;
        }
        p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.PAPER));
        p.getAbilities().flying = false;
        p.onUpdateAbilities();
        DrawStances.Stance st = f.stance();
        if (st == DrawStances.Stance.WALL) for (int x = -1; x <= 0; x++) for (int y = 1; y <= 3; y++) l.setBlock(B.offset(x, y, -1), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        if (st == DrawStances.Stance.LEAN_BACK) for (int x = -2; x <= 2; x++) for (int y = 1; y <= 3; y++) l.setBlock(B.offset(x, y, 1), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        if (st == DrawStances.Stance.TABLE) l.setBlock(B.offset(0, 1, -1), Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
        if (st == DrawStances.Stance.SIT_EDGE)
            for (int x = -8; x <= 8; x++) for (int z = -8; z <= -1; z++) for (int y = -4; y <= 0; y++) l.setBlock(B.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
    }

    // ---- the glyph on a surface -----------------------------------------------------------------------------------

    /** The surface's frame: its centre, its across and up ways (as a reader standing there sees them), and the ring's radius. */
    private static Vec3[] frame(Surface s) {
        return switch (s) {
            case FLOOR -> new Vec3[]{new Vec3(0.5, 221.0, -0.45), new Vec3(1, 0, 0), new Vec3(0, 0, -1), new Vec3(0.55, 0, 0)};
            case WALL -> new Vec3[]{new Vec3(0.5, 222.3, 0.0), new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0.48, 0, 0)};
            case AIR -> new Vec3[]{new Vec3(0.5, 224.0, -0.2), new Vec3(1, 0, 0), new Vec3(0, 0, -1), new Vec3(0.45, 0, 0)};
        };
    }

    /** The glyph in the ring's own units (radius 1): the ring left open, two signs inside, the ring closed. */
    private static List<float[]> strokes() {
        List<float[]> out = new ArrayList<>();
        out.add(arc(100, 400, 1, 40));
        // a triangle sign
        float r = 0.42f;
        out.add(new float[]{0, r, r * 0.87f, -r * 0.5f, -r * 0.87f, -r * 0.5f, 0, r});
        // a mark through it, and a small hook
        out.add(new float[]{-0.62f, 0.55f, -0.62f, -0.55f});
        float[] hook = arc(200, 340, 0.2f, 8);
        for (int i = 0; i < hook.length; i += 2) hook[i] += 0.6f;
        out.add(hook);
        // the ring is left open: closed, the glyph would be cast at the end of the film
        return out;
    }

    private static float[] arc(float from, float to, float r, int n) {
        float[] a = new float[n * 2];
        for (int i = 0; i < n; i++) {
            double t = Math.toRadians(from + (to - from) * i / (n - 1.0));
            a[i * 2] = (float) (Math.cos(t) * r);
            a[i * 2 + 1] = (float) (Math.sin(t) * r);
        }
        return a;
    }

    private record Sample(float t, float u, float v, boolean down) {}

    private static final float LEAD = 1.2f, TAIL = 1.8f;

    /** The pen's way on a clock (seconds): lifted travel eased in and out, a beat at the touch, a steady pace on the surface. */
    private static List<Sample> timeline(Surface s) {
        float radius = (float) frame(s)[3].x;
        List<Sample> out = new ArrayList<>();
        float t = 0, u = 0.9f, v = -1.2f;
        final float pace = 1.1f / radius, dt = 0.05f;
        out.add(new Sample(0, u, v, false));
        for (float[] st : strokes()) {
            int n = st.length / 2;
            float d = (float) Math.hypot(st[0] - u, st[1] - v), dur = Math.max(0.3f, d / 3.2f);
            for (float x = dt; x < dur; x += dt) {
                float e = x / dur;
                e = e * e * (3 - 2 * e);
                out.add(new Sample(t + x, u + (st[0] - u) * e, v + (st[1] - v) * e, false));
            }
            t += dur;
            out.add(new Sample(t, st[0], st[1], false));
            t += 0.12f;
            out.add(new Sample(t, st[0], st[1], true));
            for (int i = 1; i < n; i++) {
                float seg = (float) Math.hypot(st[i * 2] - st[i * 2 - 2], st[i * 2 + 1] - st[i * 2 - 1]);
                t += seg / pace;
                out.add(new Sample(t, st[i * 2], st[i * 2 + 1], true));
            }
            u = st[n * 2 - 2];
            v = st[n * 2 - 1];
            t += 0.08f;
            out.add(new Sample(t, u, v, false));
        }
        return out;
    }

    private static float total(Surface s) {
        List<Sample> l = timeline(s);
        return l.get(l.size() - 1).t();
    }

    private static Sample at(List<Sample> line, float t) {
        if (t <= line.get(0).t()) return line.get(0);
        for (int i = 1; i < line.size(); i++) {
            Sample b = line.get(i);
            if (b.t() >= t) {
                Sample a = line.get(i - 1);
                float k = b.t() - a.t() < 1e-4f ? 1 : (t - a.t()) / (b.t() - a.t());
                return new Sample(t, a.u() + (b.u() - a.u()) * k, a.v() + (b.v() - a.v()) * k, a.down() && b.down());
            }
        }
        return line.get(line.size() - 1);
    }

    // ---- the client side ------------------------------------------------------------------------------------------

    private static Film current;
    private static List<Sample> line;

    static void finish(Minecraft mc) {
        PenMotion.debugCamAt = null;
        DrawStances.force = null;
        mc.options.keyUse.setDown(false);
        if (current != null) mc.options.fov().set(90);
        current = null;
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int filmTick) {
        Film f = filmOf(now);
        if (f == null || mc.player == null) return;
        mc.getToasts().clear();
        if (current != f) {
            current = f;
            line = f.surface() == null ? null : timeline(f.surface());
        }
        mc.options.fov().set(70);
        // on the ground, as anyone drawing would be (flying also widens the view)
        if (mc.player.getAbilities().flying) {
            mc.player.getAbilities().flying = false;
            mc.player.onUpdateAbilities();
        }
        Vec3 ft = f.surface() == null ? new Vec3(0.5, 221, 0.5) : feet(f.surface());
        Vec3 eye = ft.add(0, 1.62, 0);
        camera(mc, f, eye);
        if (f.surface() == null) {
            stanceTick(mc, f, filmTick);
            return;
        }
        float t = filmTick < 0 ? 0 : filmTick / 20f - LEAD;
        Sample s = at(line, Math.max(0, t));
        boolean done = t > line.get(line.size() - 1).t();
        Vec3[] fr = frame(f.surface());
        double r = fr[3].x;
        Vec3 w = fr[0].add(fr[1].scale(s.u() * r)).add(fr[2].scale(s.v() * r));
        if (t < 0 || done) {
            // before and after: looking near the start, at rest
            w = fr[0].add(fr[1].scale(0.9 * r)).add(fr[2].scale(-1.2 * r));
        }
        aimAt(mc, eye, w);
        mc.options.keyUse.setDown(filmTick >= 0 && t >= 0 && !done && s.down());
    }

    private static void aimAt(Minecraft mc, Vec3 eye, Vec3 w) {
        Vec3 d = w.subtract(eye);
        var p = mc.player;
        // kept continuous: a jump across ±180 would swing the view right round between two ticks
        float yaw = p.getYRot() + net.minecraft.util.Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-d.x, d.z)) - p.getYRot());
        float pitch = (float) Math.toDegrees(-Math.atan2(d.y, Math.hypot(d.x, d.z)));
        p.yRotO = p.getYRot();
        p.xRotO = p.getXRot();
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.yHeadRot = yaw;
        p.yHeadRotO = p.yRotO;
        p.yBodyRot = 180;
        p.yBodyRotO = 180;
    }

    private static void camera(Minecraft mc, Film f, Vec3 eye) {
        if (f.view() == View.FP && f.surface() != null) {
            PenMotion.debugCamAt = null;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            return;
        }
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        Vec3 at;
        Vec3 look = eye.add(0, -0.5, -0.35);
        if (f.surface() == null) {
            // the player faces north (-z); the side is east of it, three-quarters is ahead and to the east
            DrawStances.Stance st = f.stance();
            boolean low = st == DrawStances.Stance.BELLY || st == DrawStances.Stance.CROUCH || st == DrawStances.Stance.CROSS_LEGGED
                    || st == DrawStances.Stance.KNEEL || st == DrawStances.Stance.SIT_EDGE;
            look = eye.add(0, low ? -1.05 : -0.75, st == DrawStances.Stance.BELLY ? -0.35 : -0.15);
            if (f.view() == View.SIDE) at = eye.add(3.0, low ? -0.8 : -0.5, look.z - eye.z);
            else at = eye.add(2.2, low ? -0.55 : -0.35, -2.2);
            if (st == DrawStances.Stance.SIT_EDGE) {
                look = eye.add(0, -1.2, -0.45);
                at = f.view() == View.SIDE ? eye.add(3.0, -1.4, -0.45) : eye.add(2.2, -1.2, -2.3);
            }
            // the wall is ahead: the page pressed to it is seen past the shoulder from just off the wall, on the pen side
            if (st == DrawStances.Stance.WALL) {
                look = eye.add(0.15, -0.35, -0.42);
                at = f.view() == View.QUARTER ? eye.add(1.5, 0.35, -0.2) : eye.add(2.2, -0.3, -0.33);
            }
            if (f.walkOff()) at = eye.add(2.6, -0.5, -2.6);
        } else if (f.view() == View.SIDE) {
            at = eye.add(2.2, -0.3, -0.35);
            if (f.surface() == Surface.AIR) at = eye.add(2.2, -0.5, -0.35);
        } else {
            at = switch (f.surface()) {
                case WALL -> eye.add(-1.9, 0.0, -0.6);
                case AIR -> eye.add(0.5, -0.6, -2.2);
                default -> eye.add(0.5, 0.0, -2.7);
            };
        }
        Vec3 d = look.subtract(at);
        PenMotion.debugCamAt = at;
        PenMotion.debugCamYaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        PenMotion.debugCamPitch = (float) Math.toDegrees(-Math.atan2(d.y, Math.hypot(d.x, d.z)));
    }

    /** A page held: drawing opens at 1 s, strokes go down and lift in turn, and it closes at 8 s for the getting up. */
    private static void stanceTick(Minecraft mc, Film f, int filmTick) {
        var p = mc.player;
        p.setYRot(180);
        p.yRotO = 180;
        p.setXRot(35);
        p.xRotO = 35;
        p.yHeadRot = 180;
        p.yHeadRotO = 180;
        p.yBodyRot = 180;
        p.yBodyRotO = 180;
        DrawStances.force = f.stance();
        // standing on the ground, as anyone drawing there would
        if (p.getAbilities().flying) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
        if (filmTick < 0) {
            p.setPos(0.5, 221, 0.5);
            PenPoses.debugLocal(InteractionHand.OFF_HAND, null);
            return;
        }
        float t = filmTick / 20f;
        if (f.walkOff() && t > 5) {
            // walks off to the east mid-drawing, the screen still open: up quickly, and the pose let go
            double x = 0.5 + Math.min(1.6, (t - 5) * 1.2);
            p.setPos(x, 221, 0.5);
            p.setDeltaMovement((t - 5) * 1.2 < 1.6 ? 0.06 : 0, 0, 0);
        }
        if (t < 1 || t >= 7.5) {
            PenPoses.debugLocal(InteractionHand.OFF_HAND, null);
        } else {
            float k = (t - 2) % 1.8f;
            PenPoses.debugLocal(InteractionHand.OFF_HAND, t > 2 && k < 1.2f);
        }
        if (filmTick % 20 == 0) WitchsAtelier.LOGGER.info("[visualcheck] {} t={} stance {}", f.name(), t, DrawStances.debug(p));
    }
}
