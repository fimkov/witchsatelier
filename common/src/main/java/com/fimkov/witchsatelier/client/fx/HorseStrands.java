package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.ElementHorseModel;
import com.fimkov.witchsatelier.client.ElementHorseModel.Bone;
import com.fimkov.witchsatelier.client.PackDraws;
import com.fimkov.witchsatelier.entity.ElementHorse;
import com.fimkov.witchsatelier.entity.ElementHorse.Mark;
import com.fimkov.witchsatelier.entity.FireHorseEntity;
import com.fimkov.witchsatelier.entity.HorseKind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * What of the element horses is drawn with the pen: the living flames of the Fire Horse's mane, tail and fetlocks, the
 * streaks the Wind Horse's are made of and those that wind round its body, the lines of light of the Light Horse; and
 * what two of them leave behind, glowing hoofprints and a fading trail ({@link #marks}).
 * <p>
 * Every strand grows out of a place on one of the horse's bones and bends from the way it grows there to the way the
 * air takes it, which follows the model's own springs: back at a run, up in a fall, out in a turn.
 */
public final class HorseStrands {
    private HorseStrands() {}

    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png"),
            PRINT = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/fire_horse/hoofprint.png");

    private static final int FLAME_INK = 0xFFD2500F, FLAME = 0xFFFF9226, FLAME_CORE_INK = 0xFFFFC857, FLAME_CORE = 0xFFFFF4D0;
    private static final int LIGHT_INK = 0xFFE0A236, LIGHT = 0xFFFFFCEB;

    /**
     * One strand: the bone it grows on, its root there and the way it grows (pixels), its length and half width
     * (pixels), how far it curls over at its end, and a number of its own that sets it apart from its neighbours.
     */
    private record Strand(Bone bone, float x, float y, float z, float dx, float dy, float dz, float length, float width, float curl, float own) {}

    private static final Map<HorseKind, List<Strand>> STRANDS = new EnumMap<>(HorseKind.class);

    static {
        for (HorseKind k : HorseKind.values()) STRANDS.put(k, strands(k));
    }

    private static List<Strand> strands(HorseKind kind) {
        List<Strand> out = new ArrayList<>();
        boolean fire = kind == HorseKind.FIRE, wind = kind == HorseKind.WIND;
        if (!fire && !wind && kind != HorseKind.LIGHT) return out;
        // the mane: rows of roots down the crest of the neck, from between the ears to the withers
        int rows = fire ? 12 : 8, across = fire ? 2 : 3;
        for (int i = 0; i < rows; i++) for (int j = 0; j < across; j++) {
            float f = (i + 0.5f * (j % 2)) / rows, side = j - (across - 1) / 2f, own = own(i * 7 + j);
            float length = fire ? 9 + 5 * own : wind ? 10 + 7 * own : 9 + 3 * own;
            out.add(new Strand(Bone.HEAD, side * 0.8f, -10.8f + 15 * f, 5.2f, side * 0.5f, fire ? -0.7f : wind ? 0.1f : -0.25f, 1,
                    length * (0.8f + 0.4f * Mth.sin(f * Mth.PI)), fire ? 0.85f : wind ? 0.42f : 0.4f, fire ? 0.9f * (own - 0.5f) : wind ? 0.6f - 1.8f * own : 0.7f, own));
        }
        // the forelock
        for (int j = 0; j < 2; j++) out.add(new Strand(Bone.HEAD, j - 0.5f, -11, 3.5f, (j - 0.5f) * 0.6f, -1, fire ? 0.2f : -0.3f,
                fire ? 6 : 5.5f, fire ? 0.7f : 0.36f, fire ? -0.5f : 1.1f, own(90 + j)));
        // the tail
        int hairs = fire ? 13 : wind ? 11 : 12;
        for (int i = 0; i < hairs; i++) {
            float own = own(40 + i), a = i * 2.4f, r = fire ? 1.3f : 0.9f;
            out.add(new Strand(Bone.TAIL, Mth.cos(a) * r, fire ? 2.5f : 0.8f, 2 + Mth.sin(a) * r, Mth.cos(a) * (fire ? 0.5f : 0.3f), 1, 0.35f + (fire ? 0.5f * Mth.sin(a) : 0),
                    fire ? 12 + 9 * own : wind ? 17 + 6 * own : 14 + 4 * own, fire ? 0.95f : wind ? 0.5f : 0.42f, fire ? 1.6f * own : wind ? 1.2f + 1.4f * own : 1.1f, own));
        }
        // the fetlocks
        for (int leg = 0; leg < 4; leg++) {
            float cx = leg % 2 == 0 ? 1 : -1, cz = leg < 2 ? 0.1f : 1;
            int n = fire ? 6 : 3;
            for (int i = 0; i < n; i++) {
                float a = (i + 0.3f) * Mth.TWO_PI / n, c = Mth.cos(a), s = Mth.sin(a);
                out.add(new Strand(Bone.values()[Bone.FORE_RIGHT.ordinal() + leg], cx + c * 1.9f, fire ? 9.3f : 7.6f, cz + s * 1.9f, c * 0.5f, fire ? -1 : 0.2f, s * 0.5f + 0.4f,
                        fire ? 4.5f + 2.5f * own(leg * 9 + i) : 4, fire ? 0.6f : 0.34f, fire ? -0.3f : -1.6f, own(leg * 9 + i)));
            }
        }
        return out;
    }

    private static float own(int i) {
        return InkMath.noise(77, i, 3) * 0.5f + 0.5f;
    }

    // ------------------------------------------------------------------ on the horse

    private static final int STEPS = 10;
    private static final float[] C = new float[(STEPS + 1) * 3];
    private static final Vector3f ROOT = new Vector3f(), GROW = new Vector3f(), FLOW = new Vector3f();

    /** Draws the strands of a horse just posed by {@code model}; {@code ps} is in the model's space, {@code time} in ticks. */
    public static void draw(ElementHorse e, ElementHorseModel model, PoseStack ps, MultiBufferSource buffers, float time, float pt) {
        HorseKind kind = e.kind;
        List<Strand> strands = STRANDS.get(kind);
        float came = e.came(pt), gone = e.gone(pt), there = Mth.clamp(came * 1.5f - 0.4f, 0, 1) * (1 - gone);
        if (strands.isEmpty() || there < 0.03f && kind != HorseKind.LIGHT) return;
        float flames = e instanceof FireHorseEntity f ? 0.35f + 0.65f * f.flames() : 1;
        // fire stands tall as it catches, wind draws out long as it goes
        float stretch = switch (kind) {
            case FIRE -> there * flames * (1 + 0.9f * Mth.sin(Mth.PI * came) + 0.6f * gone);
            case WIND -> (0.3f + 0.7f * there) * (1 + 1.5f * gone);
            default -> there;
        };
        int alpha = (int) (255 * Mth.clamp(there * 2, 0, 1) * (kind == HorseKind.WIND ? 0.85f : 1));
        Matrix4f m = ps.last().pose();
        Vector3f eye = m.invert(new Matrix4f()).transformPosition(new Vector3f());
        Matrix4f[] bones = new Matrix4f[Bone.values().length];
        for (Bone b : Bone.values()) {
            PoseStack at = new PoseStack();
            model.toBone(b, at);
            bones[b.ordinal()] = at.last().pose();
        }
        float seed = e.getId() * 1.7f;
        // (a shader pack makes its own glow round what is bright, and a white veil of this one)
        for (int pass = kind == HorseKind.WIND || PackDraws.on() ? 1 : 0; pass < 2; pass++) {
            // the soft light first: asking an immediate buffer source for a second buffer ends the first
            VertexConsumer vc = buffers.getBuffer(pass == 0 ? WitchRenderTypes.GLOW_LIT : RenderType.entityTranslucentEmissive(WHITE));
            for (Strand s : strands) {
                path(s, kind, model, bones[s.bone.ordinal()], time + seed, stretch);
                switch (kind) {
                    case FIRE -> flame(vc, m, eye, s, time + seed, pass == 0, alpha, flames);
                    case WIND -> {
                        ribbon(0, 1, s.width, InkMath.SPEAR);
                        InkStroke.emit(vc, m, InkStroke.MAX_POINTS, eye.x, eye.y, eye.z, 0.011f, InkMath.alpha(StrokeParticle.AIR_INK, alpha), InkMath.alpha(StrokeParticle.AIR_FILL, alpha), 0.5f, 0.5f, LightTexture.FULL_BRIGHT);
                    }
                    default -> {
                        ribbon(0, 1, s.width, InkMath.SPEAR);
                        if (pass == 0) InkStroke.emitGlow(vc, m, InkStroke.MAX_POINTS, eye.x, eye.y, eye.z, 0.05f, InkMath.alpha(0xFFD36B, alpha / 7), 0, 0, LightTexture.FULL_BRIGHT);
                        else InkStroke.emit(vc, m, InkStroke.MAX_POINTS, eye.x, eye.y, eye.z, 0.009f, InkMath.alpha(LIGHT_INK, alpha), InkMath.alpha(LIGHT, alpha), 0.5f, 0.5f, LightTexture.FULL_BRIGHT);
                    }
                }
            }
            if (kind == HorseKind.LIGHT && pass == 1) drawing(vc, m, eye, bones, time + seed, came, gone);
            if (kind == HorseKind.WIND) windings(vc, m, eye, bones, time + seed, stretch, alpha);
        }
    }

    /** Lays the centre line of a strand into {@link #C}, in the model's space. */
    private static void path(Strand s, HorseKind kind, ElementHorseModel model, Matrix4f bone, float time, float stretch) {
        float run = model.run(), rise = model.rise(), sway = model.sway();
        bone.transformPosition(ROOT.set(s.x / 16, s.y / 16, s.z / 16));
        bone.transformDirection(GROW.set(s.dx, s.dy, s.dz)).normalize();
        boolean tail = s.bone == Bone.TAIL, head = s.bone == Bone.HEAD;
        // where the air takes it: y is down here and the horse looks along -z
        switch (kind) {
            case FIRE -> FLOW.set(0, (tail ? -0.15f : -1) + run * (tail ? -0.1f : 0.55f), 0.35f + run * 1.1f);
            case WIND -> FLOW.set(0, (tail ? 0.35f : 0.12f) * (1 - run), 1);
            default -> FLOW.set(0, (head ? 0.75f : 1) * (1 - 0.85f * run), 0.3f + run);
        }
        FLOW.add((tail ? 1.3f : 0.7f) * Mth.sin(sway) + s.dx * 0.25f, rise * 0.8f, 0).normalize();
        float length = s.length / 16 * stretch * (1 + 0.15f * run), ds = length / STEPS;
        float speed = kind == HorseKind.FIRE ? 0.28f : kind == HorseKind.WIND ? 0.2f : 0.07f;
        float swing = kind == HorseKind.FIRE ? 0.45f : kind == HorseKind.WIND ? 0.5f : 0.2f;
        float beat = time * speed * (1 + 0.15f * s.own) + s.own * 40;
        float x = ROOT.x, y = ROOT.y, z = ROOT.z;
        for (int i = 0; i <= STEPS; i++) {
            C[i * 3] = x;
            C[i * 3 + 1] = y;
            C[i * 3 + 2] = z;
            float u = (i + 0.5f) / STEPS, to = Math.min(1, u * 1.6f);
            to = to * to * (3 - 2 * to);
            float dx = Mth.lerp(to, GROW.x, FLOW.x), dy = Mth.lerp(to, GROW.y, FLOW.y), dz = Mth.lerp(to, GROW.z, FLOW.z);
            float n = Mth.invSqrt(dx * dx + dy * dy + dz * dz + 1e-6f) * ds;
            // a wave runs out along it, seen from the side and, smaller, from behind, and it curls over at its end
            float a = swing * u * Mth.sin(beat - u * 4.2f) + s.curl * u * u * u * (1 - 0.45f * run), c = Mth.cos(a), q = Mth.sin(a);
            x += dx * n + swing * 0.5f * u * Mth.sin(beat * 0.8f - u * 3.5f + 2 + s.own * 9) * ds;
            y += (dy * c - dz * q) * n;
            z += (dy * q + dz * c) * n;
        }
    }

    /** Lays the part of {@link #C} from {@code from} to {@code to} (0 its root, 1 its end) as a stroke {@code width} pixels wide either side. */
    private static void ribbon(float from, float to, float width, int taper) {
        int n = InkStroke.MAX_POINTS - 1;
        for (int k = 0; k <= n; k++) {
            float u = (float) k / n, at = Mth.lerp(u, from, to) * STEPS;
            int i = Math.min(STEPS - 1, (int) at);
            float q = at - i;
            for (int a = 0; a < 3; a++) InkStroke.P[k * 3 + a] = Mth.lerp(q, C[i * 3 + a], C[i * 3 + 3 + a]);
            InkStroke.W[k] = width / 16 * InkMath.taper(taper, u);
        }
    }

    /**
     * A tongue of flame: two, in truth, half a life apart, each licking up out of the root to its full length and
     * letting go of it, so that the fire is never still and never gone. Each has a pale heart.
     */
    private static void flame(VertexConsumer vc, Matrix4f m, Vector3f eye, Strand s, float time, boolean glow, int alpha, float flames) {
        float life = 26 + 10 * s.own;
        for (int k = 0; k < 2; k++) {
            float p = Mth.frac(time / life + s.own * 7 + k * 0.5f);
            float head = InkMath.head(p, 0.55f), tail = InkMath.tail(p, 0.45f);
            if (head - tail < 0.05f) continue;
            float width = s.width * (0.6f + 0.4f * flames) * Math.min(1, 0.3f + 1.6f * (head - tail));
            ribbon(tail, head, width, tail > 0.04f ? InkMath.SPEAR : InkMath.BASE);
            if (glow) {
                InkStroke.emitGlow(vc, m, InkStroke.MAX_POINTS, eye.x, eye.y, eye.z, 0.14f, InkMath.alpha(0xFF7A1F, alpha / 8), 0, 0, LightTexture.FULL_BRIGHT);
                continue;
            }
            InkStroke.emit(vc, m, InkStroke.MAX_POINTS, eye.x, eye.y, eye.z, 0.016f, InkMath.alpha(FLAME_INK, alpha), InkMath.alpha(FLAME, alpha), 0.5f, 0.5f, LightTexture.FULL_BRIGHT);
            ribbon(tail, tail + (head - tail) * 0.66f, width * 0.5f, tail > 0.04f ? InkMath.SPEAR : InkMath.BASE);
            nearer(eye, 0.012f);
            InkStroke.emit(vc, m, InkStroke.MAX_POINTS, eye.x, eye.y, eye.z, 0.012f, InkMath.alpha(FLAME_CORE_INK, alpha), InkMath.alpha(FLAME_CORE, alpha), 0.5f, 0.5f, LightTexture.FULL_BRIGHT);
        }
    }

    /** Moves the stroke just laid a hair toward the eye, over the one before it. */
    private static void nearer(Vector3f eye, float by) {
        for (int k = 0; k < InkStroke.MAX_POINTS; k++) {
            float x = eye.x - InkStroke.P[k * 3], y = eye.y - InkStroke.P[k * 3 + 1], z = eye.z - InkStroke.P[k * 3 + 2];
            float q = by * Mth.invSqrt(x * x + y * y + z * z + 1e-6f);
            InkStroke.P[k * 3] += x * q;
            InkStroke.P[k * 3 + 1] += y * q;
            InkStroke.P[k * 3 + 2] += z * q;
        }
    }

    /** The gusts that hold a Wind Horse together: long strokes running back round its body, and short ones round each leg. */
    private static void windings(VertexConsumer vc, Matrix4f m, Vector3f eye, Matrix4f[] bones, float time, float stretch, int alpha) {
        for (int i = 0; i < 9; i++) {
            boolean leg = i >= 5;
            Matrix4f bone = bones[leg ? Bone.FORE_RIGHT.ordinal() + i - 5 : Bone.BODY.ordinal()];
            float own = own(200 + i), life = leg ? 34 : 50 + 20 * own, p = Mth.frac(time / life + own * 5 + i * 0.21f);
            float head = InkMath.head(p, 0.75f), tail = InkMath.tail(p, 0.35f);
            if (head - tail < 0.05f) continue;
            float cx = !leg ? 0 : (i - 5) % 2 == 0 ? 1 : -1, cz = i < 7 ? 0.1f : 1;
            int n = InkStroke.MAX_POINTS - 1;
            for (int k = 0; k <= n; k++) {
                float u = Mth.lerp((float) k / n, tail, head), a = own * 20 + u * (leg ? 5.5f : 5.2f), c = Mth.cos(a), s = Mth.sin(a);
                // a little squared, to keep clear of the corners
                float r = (leg ? 2.9f : 6.8f) / (float) Math.pow(Math.max(Math.abs(c), Math.abs(s)), 0.2);
                if (leg) ROOT.set(cx + c * r, 9 - u * 8, cz + s * r);
                else ROOT.set(c * r, -3 + s * r, -17 + u * 24);
                bone.transformPosition(ROOT.div(16));
                InkStroke.P[k * 3] = ROOT.x;
                InkStroke.P[k * 3 + 1] = ROOT.y;
                InkStroke.P[k * 3 + 2] = ROOT.z;
                InkStroke.W[k] = (leg ? 0.3f : 0.5f) / 16 * Math.min(1, stretch) * InkMath.taper(InkMath.SPEAR, (float) k / n);
            }
            InkStroke.emit(vc, m, n + 1, eye.x, eye.y, eye.z, 0.011f, InkMath.alpha(StrokeParticle.AIR_INK, alpha), InkMath.alpha(StrokeParticle.AIR_FILL, alpha), 0.5f, 0.5f, LightTexture.FULL_BRIGHT);
        }
    }

    /** A line of the Light Horse's drawing: {@code u} 0 to 1 along it, in its bone's pixels, on the horse's left ({@code side} 1) or right. */
    private interface Line {
        void at(float u, float side, Vector3f to);
    }

    /** What the pen drew it in, from the nose back, so that it comes and goes in this order. Each line is on both sides. */
    private record Drawn(Bone left, Bone right, int lengths, Line line) {}

    private static final List<Drawn> DRAWING = List.of(
            new Drawn(Bone.HEAD, Bone.HEAD, 1, (u, side, to) -> to.set(2.2f * side, -7 + 7.5f * u, -1 + 2.8f * u + 1.3f * Mth.sin(u * 5))),
            new Drawn(Bone.HEAD, Bone.HEAD, 1, (u, side, to) -> to.set(2.2f * side, -5.5f + 6.5f * u, 1.6f + 2.4f * u + 1.1f * Mth.sin(u * 4.4f + 0.6f))),
            new Drawn(Bone.BODY, Bone.BODY, 3, (u, side, to) -> curl(u, side, -11.2f, 1, to)),
            new Drawn(Bone.FORE_LEFT, Bone.FORE_RIGHT, 1, (u, side, to) -> to.set(3.15f * side, 1 + 8 * u, 0.1f + 1.2f * Mth.sin(u * 5.6f) * (1 - 0.5f * u))),
            new Drawn(Bone.BODY, Bone.BODY, 1, (u, side, to) -> to.set(5.15f * side, -5.8f + 1.5f * Mth.sin(u * 6.3f), -8.5f + 8 * u)),
            new Drawn(Bone.BODY, Bone.BODY, 1, (u, side, to) -> to.set(5.15f * side, 0.4f - 1.3f * Mth.sin(u * Mth.PI), -11 + 12.5f * u)),
            new Drawn(Bone.BODY, Bone.BODY, 3, (u, side, to) -> curl(u, side, 0.2f, -1, to)),
            new Drawn(Bone.HIND_LEFT, Bone.HIND_RIGHT, 1, (u, side, to) -> to.set(3.15f * side, 1 + 8 * u, 1 - 1.2f * Mth.sin(u * 5.6f) * (1 - 0.5f * u))));

    /** A curl wound in on the shoulder or the haunch. */
    private static void curl(float u, float side, float z, int way, Vector3f to) {
        float a = way * (2.2f + u * 9.4f), r = 4.5f - 3.7f * u;
        to.set(5.15f * side, -3 + Mth.sin(a) * r, z + Mth.cos(a) * r);
    }

    private static void drawing(VertexConsumer vc, Matrix4f m, Vector3f eye, Matrix4f[] bones, float time, float came, float gone) {
        int n = InkStroke.MAX_POINTS - 1;
        for (int i = 0; i < DRAWING.size(); i++) {
            Drawn d = DRAWING.get(i);
            float order = 0.55f * i / DRAWING.size(), drawn = Math.min(Mth.clamp((came - order) / 0.45f, 0, 1), Mth.clamp((1 - gone - order) / 0.45f, 0, 1));
            if (drawn < 0.02f) continue;
            for (int side = -1; side <= 1; side += 2) for (int part = 0; part < d.lengths; part++) {
                for (int k = 0; k <= n; k++) {
                    float u = (part + (float) k / n) / d.lengths, at = u * drawn;
                    d.line.at(at, side, ROOT);
                    bones[(side > 0 ? d.left : d.right).ordinal()].transformPosition(ROOT.div(16));
                    InkStroke.P[k * 3] = ROOT.x;
                    InkStroke.P[k * 3 + 1] = ROOT.y;
                    InkStroke.P[k * 3 + 2] = ROOT.z;
                    // a swell of light runs down the whole drawing, line after line
                    float swell = Mth.frac(time / 70) * 1.4f - 0.2f - (i + at) / DRAWING.size();
                    InkStroke.W[k] = 0.34f / 16 * InkMath.taper(InkMath.SPEAR, u) * (1 + 0.9f * Math.max(0, 1 - Math.abs(swell) * 7));
                }
                InkStroke.emit(vc, m, n + 1, eye.x, eye.y, eye.z, 0.009f, LIGHT_INK, LIGHT, 0.5f, 0.5f, LightTexture.FULL_BRIGHT);
            }
        }
    }

    // ------------------------------------------------------------------ behind it

    /** What a horse has left where it went; {@code ps} is at the horse's place in the world, unturned. */
    public static void marks(ElementHorse e, Vec3 camera, float pt, PoseStack ps, MultiBufferSource buffers) {
        Vec3 at = e.getPosition(pt);
        if (e.kind == HorseKind.FIRE) prints(e, at, pt, ps.last().pose(), buffers.getBuffer(RenderType.entityTranslucentEmissive(PRINT)));
        else trail(e, at, camera, pt, ps.last().pose(), buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE)));
    }

    /** Hoofprints burnt into the ground: bright, then red, then gone. */
    private static void prints(ElementHorse e, Vec3 at, float pt, Matrix4f m, VertexConsumer vc) {
        for (Mark k : e.marks) {
            float t = (e.tickCount + pt - k.tick()) / e.markTicks();
            if (t >= 1) continue;
            int color = t < 0.3f ? FastColor.ARGB32.lerp(t / 0.3f, 0xFFF0B4, 0xFF8A1F) : FastColor.ARGB32.lerp((t - 0.3f) / 0.7f, 0xFF8A1F, 0x8E2408);
            int argb = InkMath.alpha(color, (int) (255 * Math.min(1, (1 - t) * 1.6f)));
            float x = (float) (k.at().x - at.x), y = (float) (k.at().y - at.y) + 0.015f + 0.002f * (k.tick() & 3), z = (float) (k.at().z - at.z);
            float a = k.yaw() * Mth.DEG_TO_RAD, fx = -Mth.sin(a) * 0.2f, fz = Mth.cos(a) * 0.2f;
            corner(vc, m, x + fx + fz, y, z + fz - fx, 1, 0, argb);
            corner(vc, m, x + fx - fz, y, z + fz + fx, 0, 0, argb);
            corner(vc, m, x - fx - fz, y, z - fz + fx, 0, 1, argb);
            corner(vc, m, x - fx + fz, y, z - fz - fx, 1, 1, argb);
        }
    }

    private static void corner(VertexConsumer vc, Matrix4f m, float x, float y, float z, float u, float v, int argb) {
        vc.addVertex(m, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }

    /** Lines of light left hanging in the air where its flanks, its back and its hooves went, each thinning to nothing from its far end. */
    private static void trail(ElementHorse e, Vec3 at, Vec3 camera, float pt, Matrix4f m, VertexConsumer vc) {
        Mark[] marks = e.marks.toArray(Mark[]::new);
        float cx = (float) (camera.x - at.x), cy = (float) (camera.y - at.y), cz = (float) (camera.z - at.z);
        for (int line = 0; line < 5; line++) {
            float side = (line - 2) * 0.19f, up = line == 2 ? 1.25f : line % 2 == 1 ? 0.95f : 0.35f;
            int n = 0;
            for (int i = 0; i <= marks.length; i++) {
                // the newest point is where the horse is now, just behind it
                Vec3 p = i < marks.length ? marks[i].at() : at;
                float yaw = (i < marks.length ? marks[i].yaw() : e.yBodyRot) * Mth.DEG_TO_RAD;
                float t = i < marks.length ? Math.min(1, (e.tickCount + pt - marks[i].tick()) / e.markTicks()) : 0;
                float fx = -Mth.sin(yaw), fz = Mth.cos(yaw), wave = 0.05f * Mth.sin((i < marks.length ? marks[i].tick() : e.tickCount + pt) * 0.35f + line * 2);
                InkStroke.P[n * 3] = (float) (p.x - at.x) - fx * 0.9f + fz * (side + wave);
                InkStroke.P[n * 3 + 1] = (float) (p.y - at.y) + up + wave + 0.25f * t * t;
                InkStroke.P[n * 3 + 2] = (float) (p.z - at.z) - fz * 0.9f - fx * (side + wave);
                InkStroke.W[n] = 0.028f * (1 - t) * Math.min(1, t * 8);
                n++;
                if (n < InkStroke.MAX_POINTS && i < marks.length) continue;
                InkStroke.emit(vc, m, n, cx, cy, cz, 0.008f, InkMath.alpha(LIGHT_INK, 230), InkMath.alpha(LIGHT, 230), 0.5f, 0.5f, LightTexture.FULL_BRIGHT);
                // the next length starts where this one ends
                System.arraycopy(InkStroke.P, (n - 1) * 3, InkStroke.P, 0, 3);
                InkStroke.W[0] = InkStroke.W[n - 1];
                n = 1;
            }
        }
    }
}
