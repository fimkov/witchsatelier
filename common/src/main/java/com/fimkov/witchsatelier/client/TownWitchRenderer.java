package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.BrimhatRenderer.Spring;
import com.fimkov.witchsatelier.client.model.HatSway;
import com.fimkov.witchsatelier.client.model.MantleCloth;
import com.fimkov.witchsatelier.client.model.Townsfolk;
import com.fimkov.witchsatelier.entity.TownGame;
import com.fimkov.witchsatelier.entity.TownLook;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static com.fimkov.witchsatelier.entity.TownWitchEntity.*;

/**
 * The people of Kalhn. The skin, the hat and the cloak of each are put together by {@link Townsfolk}; the cloak swings as
 * the mantles do and the hat sways as the hats do. Everything they do with their hands, heads and knees is a pose the
 * springs are drawn toward, so that one thing flows into the next.
 */
public class TownWitchRenderer extends HumanoidMobRenderer<TownWitchEntity, TownWitchRenderer.Model> {
    private final Model wide, slim;

    public TownWitchRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(Townsfolk.body(false)), 0.45f);
        Townsfolk.forget();
        wide = model;
        slim = new Model(Townsfolk.body(true));
        addLayer(new Clothes(this));
    }

    @Override
    public ResourceLocation getTextureLocation(TownWitchEntity e) {
        Townsfolk.Dress d = Townsfolk.dress(e.look());
        return Motion.of(e).shut ? d.shut() : d.open();
    }

    /** When it was last looked whether somebody is behind walls, and since when they are out of sight. */
    private static final class Sight { int at = -100; boolean seen = true; }
    private static final Map<TownWitchEntity, Sight> SIGHT = new WeakHashMap<>();

    /** Most of a town's people are behind its walls: those further off are only drawn if some part of them can be seen. */
    @Override
    public boolean shouldRender(TownWitchEntity e, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z) {
        if (!super.shouldRender(e, f, x, y, z)) return false;
        if (e.distanceToSqr(x, y, z) < 16 * 16) return true;
        Sight s = SIGHT.computeIfAbsent(e, k -> new Sight());
        if (Math.abs(e.tickCount - s.at) >= 3) {
            s.at = e.tickCount;
            Vec3 eye = new Vec3(x, y, z), across = new Vec3(z - e.getZ(), 0, e.getX() - x).normalize().scale(0.7);
            s.seen = false;
            for (double h = 0.3; h < 2.6 && !s.seen; h += 0.75) for (int k = -1; k <= 1 && !s.seen; k++) s.seen = open(e.level(), eye, e.position().add(across.scale(k)).add(0, h, 0));
        }
        return s.seen;
    }

    /** Whether no whole block lies between the two; what can be looked through or past does not count. */
    private static boolean open(net.minecraft.world.level.Level l, Vec3 from, Vec3 to) {
        return net.minecraft.world.level.BlockGetter.traverseBlocks(from, to, l, (g, p) -> g.getBlockState(p).isSolidRender(g, p) ? Boolean.FALSE : null, g -> Boolean.TRUE);
    }

    @Override
    public void render(TownWitchEntity e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        model = Townsfolk.slim(e.look()) ? slim : wide;
        Townsfolk.wear(model.head, model.body, e.look());
        Motion m = Motion.of(e);
        m.step(e, partialTick);
        shadowRadius = 0.45f * e.look().scale();
        // what the quilt covers is not drawn, so that no toe or hem comes through it
        boolean up = !e.isSleeping();
        model.rightLeg.visible = model.leftLeg.visible = up;
        model.front.visible &= up;
        model.back.visible &= up;
        super.render(e, yaw, partialTick, pose, buffers, light);
        if (e.isSleeping()) quilt(e, m, pose, buffers, light);
        if (m.glyph != null && m.board) m.drawBoard(e, partialTick, pose, buffers, light);
        if (e.gameStart() >= 0 && e.gameIndex() == 0) games(e, partialTick, pose, buffers, light);
    }

    private static final ModelPart THINGS = Townsfolk.props();

    /** The ball and the rope belong to all who play; the first of them brings them. */
    private static void games(TownWitchEntity e, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float clock = e.level().getGameTime() - e.gameStart() + partial;
        Vec3 o = e.getPosition(partial);
        if (e.game() == TownGame.BALL) {
            Vec3 p = TownGrip.ball(e, partial, clock).subtract(o);
            pose.pushPose();
            pose.translate(p.x, p.y, p.z);
            float s = 0.95f * e.look().scale() + 0.2f;
            pose.scale(s, -s, -s);
            pose.mulPose(Axis.XP.rotationDegrees(clock * 9));
            pose.mulPose(Axis.ZP.rotationDegrees(clock * 4));
            Townsfolk.free(THINGS, "ball", pose, buffers.getBuffer(RenderType.entityCutoutNoCull(Townsfolk.dress(e.look()).props())), light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        if (e.game() == TownGame.ROPE) {
            List<Vec3> r = TownGrip.rope(e, clock);
            // a round strand would be out of place: two crossed bands, light and dark by turns like a twisted cord
            for (int side = 0; side < 2; side++) { VertexConsumer vc = buffers.getBuffer(RenderType.leash()); for (int i = 0; i < r.size(); i++) {
                Vec3 p = r.get(i).subtract(o);
                float w = 0.03f, y = side == 0 ? w : 0, z = side == 0 ? 0 : w, c = i % 2 == 0 ? 1 : 0.78f;
                vc.addVertex(pose.last().pose(), (float) p.x, (float) p.y - y, (float) p.z - z).setColor(0.72f * c, 0.56f * c, 0.36f * c, 1).setLight(light);
                vc.addVertex(pose.last().pose(), (float) p.x, (float) p.y + y, (float) p.z + z).setColor(0.72f * c, 0.56f * c, 0.36f * c, 1).setLight(light);
            } }
        }
    }

    /** A quilt in the colour of the bed over the one asleep, up to the shoulders, that rises and falls as they breathe. */
    private static void quilt(TownWitchEntity e, Motion m, PoseStack pose, MultiBufferSource buffers, int light) {
        var at = e.getSleepingPos().orElse(null);
        var head = e.getBedOrientation();
        if (at == null || head == null || !(e.level().getBlockState(at).getBlock() instanceof net.minecraft.world.level.block.BedBlock bed)) return;
        var wool = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(bed.getColor().getName() + "_wool")).defaultBlockState();
        float s = e.look().scale(), high = (Motion.side(e) == 0 ? 0.46f : 0.58f) * (0.4f + 0.6f * s) * (1 + 0.035f * Mth.sin((float) m.last * 0.05f + e.getId() * 1.7f)), from = 0.02f + 0.1f * (1 - s);
        pose.pushPose();
        pose.translate(0, -0.12, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-head.getOpposite().toYRot()));
        float legs = 1.52f * s;
        layer(wool, pose, buffers, light, 0.99f, high * (Motion.side(e) == 0 ? 0.4f : 0.56f), from, 1.47f);
        layer(wool, pose, buffers, light, 0.8f, high * 0.82f, from + 0.01f, legs + 0.05f);
        layer(wool, pose, buffers, light, 0.58f, high, from + 0.02f, legs - 0.03f);
        pose.popPose();
    }

    private static void layer(net.minecraft.world.level.block.state.BlockState of, PoseStack pose, MultiBufferSource buffers, int light, float wide, float high, float from, float to) {
        pose.pushPose();
        pose.translate(-wide / 2, 0, from);
        pose.scale(wide, high, to - from);
        net.minecraft.client.Minecraft.getInstance().getBlockRenderer().renderSingleBlock(of, pose, buffers, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    @Override
    protected void setupRotations(TownWitchEntity e, PoseStack pose, float bob, float yaw, float partialTick, float scale) {
        super.setupRotations(e, pose, bob, yaw, partialTick, scale);
        // on the front edge of the stool, close up to the table
        if (e.posture() == DESK) pose.translate(0, 0, -0.24f);
        Motion m = Motion.of(e);
        if (m.act == TWIRL) pose.mulPose(Axis.YP.rotationDegrees(360 * Motion.ease(e.tickCount + partialTick - m.since, 7, 31)));
        float side = Motion.side(e);
        if (e.isSleeping() && side != 0) {
            // on one side, a shoulder in the mattress
            pose.translate(0, 0, -0.14f * scale);
            pose.mulPose(Axis.YP.rotationDegrees(side * 74));
        }
    }

    // ------------------------------------------------------------------------------------------------ how they move

    /** Where every part of them is drawn to, stepped once a frame. */
    static final class Motion {
        private static final Map<TownWitchEntity, Motion> ALL = new WeakHashMap<>();
        static final int RX = 0, RY = 1, RZ = 2, LX = 3, LY = 4, LZ = 5, NOD = 6, TURN = 7, TILT = 8, LEAN = 9, TWIST = 10, DOWN = 11, LEG = 12, HOP = 13, SWAY = 14, HOLD = 15, KR = 16, KL = 17;
        /** Where a hand is drawn to: a place, how far it goes there, and whether that is at the body (0) or at the head (1); and how far each elbow is bent. */
        static final int RP = 18, LP = 23, K = 3, AT = 4, RB = 28, LB = 29, N = 30;
        private static final float[] HZ = {1.9f, 1.9f, 2.1f, 1.9f, 1.9f, 2.1f, 1.6f, 1.4f, 1.3f, 1.3f, 1.4f, 1.5f, 1.6f, 3.4f, 1.2f, 1.7f, 2.4f, 2.4f, 2.6f, 2.6f, 2.6f, 2.1f, 2, 2.6f, 2.6f, 2.6f, 2.1f, 2, 2, 2}, ZETA = {0.55f, 0.6f, 0.5f, 0.55f, 0.6f, 0.5f, 0.55f, 0.6f, 0.6f, 0.65f, 0.6f, 0.72f, 0.7f, 0.6f, 0.65f, 0.95f, 0.6f, 0.6f, 0.68f, 0.68f, 0.68f, 0.95f, 1, 0.68f, 0.68f, 0.68f, 0.95f, 1, 0.7f, 0.7f};

        static Motion of(TownWitchEntity e) { return ALL.computeIfAbsent(e, k -> new Motion()); }

        /** On the back, the left or the right side: each sleeps their own way. */
        static float side(TownWitchEntity e) { return Math.floorMod(e.seed(), 3) - 1; }

        final Spring[] s = new Spring[N];
        double last = Double.NaN;
        int count = -1, act;
        float since, blinkAt, dt;
        boolean shut, first = true;
        String prop = "";
        /** What the hands are at, since when, and the things on their own they have to do with. */
        int grip, swept;
        float gripAt, tipX, tipY, handK, eased;
        org.joml.Vector3f broomTip, broomTop;
        final List<TownGrip.Free> free = new java.util.ArrayList<>();
        TownWitchEntity ledBy;
        /** The glyph is on the board on the wall, and which way that faces. */
        boolean board;
        float boardYaw;
        List<float[]> glyph;
        float glyphAt, glyphDone = Float.NaN, glyphLength;
        double gx, gy, gz;
        int glyphColour, sparked;

        Motion() { for (int i = 0; i < N; i++) s[i] = new Spring(); }

        float v(int i) { return s[i].v; }

        /** How much room there is over the head, in pixels of the model, and how much of it the hat takes. */
        private float room = 99;
        private int looked = -1;
        private final Spring brim = new Spring();
        /** How far what hangs from the hand swings, along the way and across it. */
        final Spring pitch = new Spring(), roll = new Spring();
        /** The hat is off and stands on the grass, since when, and where. */
        boolean bare;
        float bareAt = -100;
        Vec3 spot = Vec3.ZERO;

        /** Under a lintel, a lamp or a low ceiling the hat folds back, and springs up again behind it. */
        private void look(TownWitchEntity e) {
            if (looked == e.tickCount) return;
            looked = e.tickCount;
            float[][] hat = Townsfolk.storeys(e.look());
            float s = e.look().scale() / 16, high = 3;
            for (float[] t : hat) high += t[0];
            double top = e.getY() + (24 + 8.2f * (e.child() ? 1.16f : 1) - 12 * (1 - Mth.cos(v(LEAN))) - v(DOWN) + v(HOP)) * s;
            Vec3 on = Vec3.directionFromRotation(0, e.yBodyRot), go = e.position().subtract(e.xo, e.yo, e.zo).multiply(1, 0, 1), at = e.position().add(on.scale(12 * Mth.sin(v(LEAN)) * s)), side = on.yRot(Mth.HALF_PI).scale(0.17);
            room = Math.min(over(e, at.add(side), top, high * s), over(e, at.subtract(side), top, high * s));
            if (go.lengthSqr() > 0.0004) {
                go = go.normalize();
                room = Math.min(room, Math.min(over(e, at.add(go.scale(0.4)), top, high * s), over(e, at.add(go.scale(0.75)), top, high * s)));
                room = Math.min(room, over(e, at.subtract(go.scale(0.45)), top, high * s));
            } else room = Math.min(room, over(e, at.subtract(on.scale(0.3)), top, high * s));
            room /= s;
        }

        private static float over(TownWitchEntity e, Vec3 at, double top, float high) {
            var p = new net.minecraft.core.BlockPos.MutableBlockPos();
            Vec3 from = new Vec3(at.x, e.getY() + 1.02, at.z), to = new Vec3(at.x, top + high, at.z);
            for (int y = Mth.floor(from.y); y <= Mth.floor(to.y); y++) {
                p.set(Mth.floor(at.x), y, Mth.floor(at.z));
                var b = e.level().getBlockState(p);
                if (b.isAir() || b.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) continue;
                var shape = b.getCollisionShape(e.level(), p);
                if (shape.isEmpty()) continue;
                var hit = shape.clip(from, to, p);
                if (hit == null) continue;
                // a wall ahead is no ceiling
                if (hit.isInside()) return high;
                return (float) Math.min(high, hit.getLocation().y - top);
            }
            return high;
        }

        /** Folds the hat into the room there is: every storey leans back on the one below, as little as will do. */
        void fold(net.minecraft.client.model.geom.ModelPart head, TownLook l) {
            float[][] hat = Townsfolk.storeys(l);
            float k = l.child() ? 1.16f : 1, may = brim.v / k, bend = 0;
            if (may >= tall(hat, 0)) return;
            float lo = 0, hi = 0.95f;
            for (int i = 0; i < 9; i++) { bend = (lo + hi) / 2; if (tall(hat, bend) > may) lo = bend; else hi = bend; }
            var part = head.getChild("hat_root");
            float least = tall(hat, hi);
            if (least > may) part.yScale *= Mth.clamp(may / least, 0.3f, 1);
            float turned = 0;
            for (int i = 0; i < hat.length; i++) {
                part = part.getChild("crown_" + i);
                float more = i == 0 ? 0 : Math.min(hi, Math.max(0, FLAT - turned));
                turned += more;
                part.xRot -= more;
            }
        }

        private static final float FLAT = 1.85f;

        private static float tall(float[][] hat, float bend) {
            float y = 0, top = 0, turned = 0, rest = 0;
            for (int i = 0; i < hat.length; i++) {
                if (i > 0) turned = Math.min(FLAT, turned + bend);
                rest -= hat[i][2];
                float a = turned + rest;
                top = Math.max(top, y + hat[i][1] / 2 * Math.abs(Mth.sin(a)));
                y += hat[i][0] * Mth.cos(a);
                top = Math.max(top, y + hat[i][1] / 2 * Math.abs(Mth.sin(a)));
            }
            return top;
        }

        /** Whoever is to jump the rope throws the hat on the grass first, or the rope would take it along. */
        private void doff(TownWitchEntity e, float now) {
            boolean off = e.game() == TownGame.ROPE && e.gameIndex() == 2 && !e.isSleeping() && (e.gameStart() >= 0 || e.position().distanceTo(e.gameAt()) < 0.5);
            if (off == bare) return;
            bare = off;
            bareAt = now;
            if (off) spot = e.gameAt().add(0.62, 0, -1.62);
        }

        static final float TOSS = 13;

        /** 0 on the head, 1 on the grass. */
        float off(float now) {
            float f = Mth.clamp((now - bareAt) / TOSS, 0, 1);
            return bare ? f : 1 - f;
        }

        void step(TownWitchEntity e, float partial) {
            float now = e.tickCount + partial;
            dt = Double.isNaN(last) ? 0 : (float) Mth.clamp(now - last, 0, 4) / 20f;
            last = now;
            if (e.actCount() != count) {
                if ((act == DRAW || act == BOARD) && glyph != null && Float.isNaN(glyphDone)) glyphDone = now;
                count = e.actCount();
                act = e.act();
                since = now;
                if (act == DRAW || act == BOARD) begin(e, now);
            }
            if (glyph != null && !Float.isNaN(glyphDone) && now - glyphDone > (board ? 700 : 90)) glyph = null;
            look(e);
            doff(e, now);
            float want = Math.min(room, 40);
            if (first) brim.v = want; else brim.step(want, want < brim.v ? 2.6f : 1.5f, want < brim.v ? 0.9f : 0.5f, dt);
            int wants = TownGrip.of(e);
            if (wants != TownGrip.NONE && wants != grip) { grip = wants; gripAt = now; }
            float t = now - since, own = e.getId() * 1.7f;
            TownLook l = e.look();
            boolean child = l.child(), walking = e.walkAnimation.speed(partial) > 0.12f;
            float amount = Math.min(1, e.walkAnimation.speed(partial)), at = e.walkAnimation.position(partial) * 0.6662f, swing = Mth.cos(at) * amount;
            float breathe = Mth.sin(now * 0.05f + own), slow = Mth.sin(now * 0.021f + own);
            float[] g = new float[N];
            hw = Townsfolk.slim(l) ? 1.5f : 2;
            for (int i : new int[]{RP, RP + 1, RP + 2, RP + AT, LP, LP + 1, LP + 2, LP + AT, RB, LB}) g[i] = Float.NaN;
            g[RX] = (child ? 0.7f : 0.5f) * swing + 0.03f * breathe; g[RZ] = 0.08f + 0.02f * breathe;
            g[LX] = -(child ? 0.7f : 0.5f) * swing - 0.03f * breathe; g[LZ] = -0.08f - 0.02f * breathe;
            g[TILT] = 0.03f * slow; g[LEAN] = l.old() ? 0.12f : walking ? 0.05f : 0; g[SWAY] = walking ? 0 : 0.35f * Mth.sin(now * 0.017f + own * 3);
            g[HOP] = child && walking ? 0.5f * Math.abs(Mth.sin(at)) * amount : 0;
            if (e.posture() == SIT) { g[DOWN] = 9.6f; g[LEG] = -1.42f; g[RX] = g[LX] = -0.55f; g[RZ] = 0.05f; g[LZ] = -0.05f; g[SWAY] = 0; }
            if (e.ferry() != null && e.ferry().ferryman() != e && !e.ferry().walks(e)) { g[LEG] = -1.42f; g[RX] = g[LX] = -0.55f; g[RZ] = 0.05f; g[LZ] = -0.05f; g[SWAY] = 0; }
            if (e.posture() == GROUND || e.posture() == DESK) { g[DOWN] = 9.6f; g[LEG] = -1.42f; g[RX] = g[LX] = -0.62f; g[RY] = -0.3f; g[LY] = 0.3f; g[LEAN] = 0.1f; g[SWAY] = 0; }
            if (e.posture() == KNEEL) { g[DOWN] = 6.6f; g[LEG] = 1.25f; g[LEAN] = 0.42f; g[LX] = -0.95f; g[LZ] = -0.1f; g[RX] = -0.8f; g[SWAY] = 0; }
            prop = carried(e, g, swing);
            System.arraycopy(g, 0, held, 0, 6);
            stride = at;
            rest(e, g, now, own, child, walking, swing, amount);
            pose(e, g, t, own, now, child, l.old());
            if (now - bareAt < 10) { float p = ease(now - bareAt, 0, 4); g[RX] = Mth.lerp(p, g[RX], -2.75f); g[RY] = -0.15f; g[RZ] = 0; g[RP + K] *= 1 - p; }
            g[HOLD] = wants == TownGrip.NONE ? 0 : 1;
            if (e.hand() instanceof TownWitchEntity up) {
                if (act == TUG) { float p = pulse(t, 0.55f); g[LEAN] -= 0.1f * p; g[NOD] = -0.3f; }
                of(up).ledBy = e;
            }
            if (ledBy != null && (ledBy.hand() != e || ledBy.isRemoved())) ledBy = null;
            if (ledBy != null && (prop.contains("book") || prop.contains("basket"))) prop = "";
            if (prop.equals("basket")) {
                // it hangs from the hand whatever the rest of them does; who sits has it on the lap
                boolean lap = g[LEG] < -1;
                g[LX] = lap ? -1.46f : -0.5f + 0.06f * swing; g[LY] = lap ? 0.24f : 0; g[LZ] = lap ? 0 : -0.2f - 0.02f * breathe;
                pitch.step(lap ? 0 : 0.13f * swing + 0.02f * slow, 1.15f, 0.28f, dt);
                roll.step(lap ? 0 : 0.07f * Mth.sin(at) * amount + 0.015f * breathe, 1.3f, 0.3f, dt);
            }
            if (wants == TownGrip.OAR) {
                // the whole body goes into the stroke
                float a = e.ferry().rowing(partial) / com.fimkov.witchsatelier.entity.FerryEntity.STROKE * Mth.TWO_PI;
                g[LEAN] = 0.17f - 0.15f * Mth.cos(a + 0.3f); g[SWAY] = -0.8f * Mth.sin(a); g[TWIST] = 0.12f * Mth.cos(a); g[DOWN] += 0.5f * (1 - Mth.sin(a)) * 0.5f;
            }
            if (e.gameStart() >= 0) game(e, g, e.level().getGameTime() - e.gameStart() + partial);
            if (Float.isNaN(g[RB])) g[RB] = elbow(g[RX]);
            if (Float.isNaN(g[LB])) g[LB] = prop.equals("basket") ? 0.1f : elbow(g[LX]);
            for (int i = 0; i < N; i++) {
                if (Float.isNaN(g[i])) { s[i].vel = 0; continue; }
                // a hand that was at ease starts from where it is wanted, not from where it was wanted last
                int hand = i >= RP && i < RB ? (i - RP) / 5 * 5 + RP : -1;
                if (hand >= 0 && i != hand + K && s[hand + K].v < 0.04f) { s[i].v = g[i]; s[i].vel = 0; continue; }
                if (first) s[i].v = g[i]; else s[i].step(g[i], HZ[i] * (child ? 1.12f : 1), ZETA[i], dt);
            }
            first = false;
            // the eyes shut now and then, and all the while they sleep, laugh or yawn
            if (now > blinkAt + 3) blinkAt = now + 30 + (float) Math.random() * 90;
            shut = e.isSleeping() || now >= blinkAt || act == LAUGH && t > 3 && t < 26 || act == YAWN && t > 9 && t < 33 || act == STRETCH && t > 12 && t < 36 || act == OWN && e.look().glasses() && t > 11 && t < 15 || act == DRINK && t % TownGrip.SIP > 38 && t % TownGrip.SIP < 56;
        }

        /** The body in a game goes by the clock of the game. */
        private void game(TownWitchEntity e, float[] g, float c) {
            switch (e.game()) {
                case TownGame.BALL -> {
                    int k = (int) Math.floor(c / TownGame.THROW);
                    float q = c - k * TownGame.THROW;
                    if (TownGame.holder(k, e.gameCount()) == e.gameIndex()) { float down = bump(q, 3, 14), up = bump(q, 13, 24); g[DOWN] += 1.5f * down; g[LEAN] += 0.16f * down - 0.12f * up; g[HOP] += 1.8f * up; }
                    else g[SWAY] = 0.8f * Mth.sin(c * 0.18f + e.gameIndex());
                }
                case TownGame.ROPE -> {
                    if (e.gameIndex() < 2) { g[SWAY] = 0.5f * Mth.sin(c / TownGame.TURN * Mth.TWO_PI); g[LEAN] = 0.06f; }
                    else if (e.gameIndex() == 2) { float j = TownGame.jump(c); g[RX] = g[LX] = -0.35f - 0.5f * j; g[RZ] = 0.5f + 0.5f * j; g[LZ] = -g[RZ]; g[NOD] = 0.12f; }
                    else g[HOP] = 0.7f * TownGame.jump(c);
                }
                case TownGame.RING -> { g[LEAN] = -0.09f + 0.2f * TownGame.lift(c); g[NOD] = -0.1f; g[HOP] = 1.1f * Math.abs(Mth.sin(c * 0.26f)); }
                case TownGame.TAG -> { if (e.walkAnimation.speed() > 0.5f) g[LEAN] = 0.2f; }
                default -> {}
            }
        }

        private static float pulse(float t, float speed) { float p = Mth.sin(t * speed * 0.6f); return p * p; }

        /** 0 before, 1 after, with soft ends. */
        private static float ease(float t, float from, float to) { t = Mth.clamp((t - from) / (to - from), 0, 1); return t * t * (3 - 2 * t); }

        /** Both hands on the sides of the box. */
        private void crate(float[] g) { to(g, true, -4 - hw * 0.8f, 8.2f, -6.4f, 1); to(g, false, 4 + hw * 0.8f, 8.2f, -6.4f, 1); }

        private String carried(TownWitchEntity e, float[] g, float swing) {
            switch (e.carried()) {
                case BASKET -> { g[LX] = -0.75f + 0.05f * swing; g[LZ] = -0.12f; return "basket"; }
                case BOOK -> { g[LX] = -0.5f; g[LZ] = 0.1f; g[LY] = 0.4f; return ""; }
                case CRATE -> { crate(g); g[LEAN] -= 0.1f; return "crate"; }
                case LOAF -> { g[RX] = -0.85f; g[RY] = -0.35f; return "loaf"; }
                case POLE -> { g[RX] = -1.1f + 0.06f * swing; g[RZ] = 0.1f; return "pole"; }
                case DOLL -> { g[RX] = -1.2f; g[RY] = -0.5f; return "doll"; }
                case JAR -> { g[RX] = -0.95f; g[RY] = -0.3f; return "jar"; }
                default -> { return ""; }
            }
        }

        private void pose(TownWitchEntity e, float[] g, float t, float own, float now, boolean child, boolean old) {
            float a = Mth.sin(t * 0.19f + own), b = Mth.sin(t * 0.13f + own * 2);
            boolean sit = e.posture() == SIT;
            switch (act) {
                case WAVE -> {
                    // a little dip to gather for it, then the hand goes from side to side, less each time
                    float p = env(t, 3, 10, 27, 36), w = Mth.sin((t - 8) * 0.62f) * p * (1 - 0.4f * ease(t, 12, 30));
                    g[DOWN] += 0.5f * bump(t, 0, 7);
                    if (child) { to(g, true, -7.2f + 2.4f * w, -4.6f + 0.5f * Math.abs(w), -3.4f, p); g[LZ] -= 0.5f * p; g[HOP] = 1.5f * Math.max(0, Mth.sin((t - 6) * 0.6f)) * p; g[KL] = 0.35f * bump(t, 8, 30); }
                    else { to(g, true, -8.2f + 2.3f * w, -1.4f + 0.4f * Math.abs(w), -4.6f, p); g[LX] += 0.1f * p; }
                    g[TILT] = 0.13f * p; g[NOD] = 0.14f * bump(t, 6, 18) - 0.05f * p; g[SWAY] = 0.9f * p; g[TWIST] = 0.1f * p;
                }
                case OWN -> {
                    if (e.look().glasses() && (count / 2 & 1) == 0) {
                        // a finger pushes them up the nose, and a blink at how clear it all is
                        float p = env(t, 3, 10, 15, 24);
                        face(g, true, -4.5f - hw * 0.5f, -2.8f, -4.9f, p); g[NOD] = 0.16f * p - 0.12f * bump(t, 18, 34); g[TILT] = 0.08f * bump(t, 20, 36);
                    } else if (child || variant(e, 2) == 0) {
                        // both hands to the brim: a tug to one side, a tug to the other, and it sits
                        float p = env(t, 3, 11, 31, 40), u = Mth.sin((t - 11) * 0.42f) * env(t, 10, 14, 24, 31);
                        face(g, true, -4.9f - hw * 0.8f, -6.0f + 0.9f * u, -2.6f, p); face(g, false, 4.9f + hw * 0.8f, -6.0f - 0.9f * u, -2.6f, p);
                        g[TILT] = 0.17f * u; g[NOD] = 0.14f * p - 0.1f * bump(t, 32, 44); g[DOWN] += 0.4f * p; g[SWAY] = 0.5f * u;
                    } else dust(g, t);
                }
                case TALK -> talk(e, g, t, child);
                case DRAW -> { g[LEAN] = e.posture() == DESK ? 0.3f : 0.14f; g[TILT] = 0.08f * b; }
                case BOARD -> { g[LX] = -0.35f; g[LY] = 0.5f; g[LEAN] = 0.03f; g[SWAY] = 0.7f * tipX; }
                case RAISE -> {
                    // me, me: the arm goes up, tires, is held up by the other, and stretches once more
                    float p = ease(t, 2, 9), tired = env(t, 24, 30, 38, 42);
                    g[RX] = Mth.lerp(p, g[RX], -2.9f + 0.75f * tired); g[RY] = 0; g[RZ] = p * (-0.3f + 0.16f * Mth.sin(t * 0.55f) * (1 - tired)); to(g, false, -2.4f, 1.4f, -4.6f, p * tired);
                    g[TILT] = 0.1f + 0.14f * tired; g[NOD] = -0.12f + 0.2f * tired; g[HOP] = 1.0f * (1 - tired) * Math.abs(Mth.sin(t * 0.3f)); g[SWAY] = 0.8f * (1 - tired);
                }
                case PEER -> { face(g, true, -4.6f, -6.9f, -5.4f, 1); g[LEAN] = 0.12f; g[TURN] = 0.6f * Mth.sin(t * 0.13f); g[TILT] = 0.08f; }
                case HUSH -> { face(g, true, -0.5f, 0.3f, -5.9f, 1); g[NOD] = 0.05f; g[TURN] = 0.35f * Mth.sin(t * 0.1f); g[HOP] = 0.35f * Math.max(0, Mth.sin(t * 0.4f)); }
                case TOUCH -> { float p = bump(t, 0, 14); g[RX] = -1.65f * p; g[RY] = -0.1f; g[LEAN] = 0.34f * p; g[LX] = 0.7f * p; }
                case STOOP -> { g[LEAN] = 0.42f; g[NOD] = 0.28f; g[RX] = -0.95f - 0.14f * Math.max(0, Mth.sin(t * 0.16f)); g[RY] = -0.12f + 0.14f * b; g[LX] = 0.45f; g[LY] = 0.5f; g[LZ] = 0.2f; g[TILT] = 0.08f * a; }
                case TEACH -> {
                    // a circle in the air, a line down, and a look at the class
                    float w = t * 0.14f; boolean round = t < 56;
                    to(g, true, -6.2f + (round ? 2.2f * Mth.sin(w * 1.4f) : 0), 0.2f + (round ? 2.2f * Mth.cos(w * 1.4f) : 2.6f * b), -7.2f, 1);
                    g[LX] = -0.95f; g[LY] = 0.25f; g[NOD] = round ? -0.14f : 0.1f; g[TWIST] = 0.1f * b; g[SWAY] = 0.5f * b; g[TILT] = 0.06f * a; prop = "book";
                }
                case READ -> {
                    float turn = bump(t % 56, 34, 50);
                    g[LX] = -1.05f; g[LY] = 0.32f; g[RX] = -0.9f - 0.12f * turn; g[RY] = -0.3f - 0.4f * turn; g[RZ] = 0.1f; g[NOD] = 0.4f; g[TURN] = 0.1f * Mth.sin(t * 0.11f); prop = "book";
                }
                case SWEEP -> {
                    // the body goes with the stroke
                    float w = (t % 38) / 38, u = -1 + 2 * (ease(w, 0.04f, 0.56f) - ease(w, 0.6f, 1));
                    g[LEAN] = 0.3f; g[TWIST] = -0.24f * u; g[SWAY] = -1.4f * u; g[DOWN] = 0.4f;
                }
                case SHOW -> {
                    // brings it out from below, turns it in the light
                    float up = ease(t, 0, 14);
                    g[RX] = -0.4f - 0.95f * up; g[RY] = -0.25f; g[RZ] = 0.05f + 0.16f * Mth.sin(t * 0.16f) * up; g[LX] = -1.1f * up; g[LY] = 0.35f; g[NOD] = 0.12f - 0.2f * bump(t, 26, 48); g[TILT] = 0.08f; g[LEAN] += 0.08f * up;
                    prop = Math.floorMod(count, 3) == 0 ? "loaf" : Math.floorMod(count, 3) == 1 ? "jar" : "book";
                    if (prop.equals("book")) { g[LX] = -1.2f * up; g[RX] = -0.5f - 0.5f * up; }
                }
                case PONDER -> {
                    // a finger on the chin, the head to this side and to that, and now and then it comes to them
                    boolean got = variant(e, 2) == 0 && e.posture() == STAND;
                    float p = env(t, 3, 12, got ? 30 : 42, got ? 35 : 54), tap = Math.max(0, Mth.sin(t * 0.7f)) * env(t, 12, 15, 24, 28), aha = got ? env(t, 33, 37, 45, 54) : 0;
                    to(g, false, -1.2f, 7.6f, -4.5f, p); face(g, true, -0.9f, 1.3f + 0.5f * tap, -5.6f, p);
                    g[NOD] = 0.16f * p - 0.2f * aha; g[TILT] = p * (0.15f - 0.28f * ease(t, 18, 28)); g[TURN] = 0.2f * p * Mth.sin(t * 0.12f); g[LEAN] += 0.07f * p - 0.06f * aha; g[SWAY] = p * (-0.9f + 1.8f * ease(t, 18, 28));
                    if (aha > 0) { to(g, true, -7.0f, -3.6f, -4.4f, aha); g[HOP] = 1.3f * bump(t, 34, 42); }
                }
                case DRINK -> {
                    // blows on it, drinks, and breathes out over it; the hands and the cup are TownGrip's
                    float u = t % TownGrip.SIP, blow = env(u, 8, 13, 22, 27), p = TownGrip.lips(u), after = bump(u, 62, 82);
                    g[NOD] = 0.16f + 0.16f * blow - 0.4f * p + 0.04f * after; g[TURN] = 0; g[LEAN] += 0.05f * blow - 0.06f * p; g[TILT] = 0.1f * after; g[DOWN] += 0.35f * after; prop = "";
                }
                case STRETCH -> {
                    // one arm, then the other, over to both sides on the toes, and all of it shaken out
                    float r = env(t, 2, 13, 32, 42), l = env(t, 9, 20, 36, 48), over = Mth.sin((t - 14) * 0.21f) * env(t, 14, 20, 34, 42), out = env(t, 42, 46, 52, 58);
                    g[RX] = Mth.lerp(r, g[RX], -2.9f); g[LX] = Mth.lerp(l, g[LX], -2.6f); g[RZ] = 0.1f - 0.4f * r; g[LZ] = -0.1f + 0.35f * l;
                    g[LEAN] -= 0.14f * Math.min(r, l); g[NOD] = -0.28f * r; g[HOP] = 0.9f * Math.min(r, l); g[SWAY] = 2.4f * over; g[TILT] = 0.16f * over; g[TWIST] = 0.16f * over;
                    g[RZ] += 0.22f * out * (1 + Mth.sin(t * 1.1f)); g[LZ] -= 0.22f * out * (1 + Mth.sin(t * 1.1f)); g[DOWN] += 0.7f * out;
                }
                case YAWN -> {
                    // the breath goes in, the hand pats the mouth, the head is shaken awake
                    float p = env(t, 3, 12, 28, 37), pat = 0.5f + 0.5f * Mth.cos((t - 12) * 0.75f), wake = env(t, 34, 37, 42, 47);
                    face(g, true, -0.4f, -0.5f, -5.9f - 1.1f * pat * p, p);
                    g[LZ] -= 0.75f * env(t, 6, 16, 24, 34); g[LX] -= 0.3f * env(t, 6, 16, 24, 34);
                    g[NOD] = -0.26f * p + 0.1f * wake; g[LEAN] -= 0.08f * p; g[HOP] = 0.5f * p; g[TURN] = 0.3f * wake * Mth.sin((t - 34) * 0.9f); g[TILT] = 0.07f * p;
                }
                case TIP -> { float p = ease(t, 8, 16) - ease(t, 26, 34); float at = env(t, 1, 9, 34, 42); g[RX] = Mth.lerp(at, g[RX], -2.7f); g[RY] = -0.15f * at; g[RZ] *= 1 - at; g[LEAN] += 0.22f * p; g[NOD] = 0.26f * p; g[LX] = -0.35f * p; g[LY] = 0.6f * p; g[KL] = 0.25f * p; }
                case LIGHT -> { float p = ease(t, 0, 16) - ease(t, 46, 58); g[RX] = -1.1f - 1.35f * p; g[RZ] = 0.05f; g[LX] = -0.9f - 1.0f * p; g[LY] = 0.45f; g[NOD] = -0.62f * p; g[LEAN] -= 0.08f * p; prop = "pole"; }
                case CHEER -> {
                    // down to gather, up off the ground, and a knee with it
                    float u = t % 24, down = bump(u, 0, 7), up = bump(u, 6, 19);
                    boolean other = t % 48 >= 24;
                    g[DOWN] += 1.3f * down; g[HOP] = sit ? 0 : 3.6f * up; g[LEAN] += 0.14f * down - 0.08f * up;
                    g[RX] = -0.5f + 0.7f * down - (other ? 0.9f : 2.0f) * up; g[LX] = -0.5f + 0.7f * down - (other ? 2.0f : 0.9f) * up; g[RZ] = 0.15f + 0.3f * down; g[LZ] = -g[RZ];
                    if (!sit) { g[KR] = (other ? 0.55f : -0.75f) * up; g[KL] = (other ? -0.75f : 0.55f) * up; }
                    g[NOD] = 0.12f * down - 0.2f * up; g[TILT] = (other ? -0.1f : 0.1f) * up;
                }
                case LAUGH -> {
                    // back with the first of it, then doubled up with the hands on the belly, and an eye to wipe
                    float back = bump(t, 0, 12), p = ease(t, 6, 14), q = Mth.sin(t * 0.95f) * (1 - 0.6f * ease(t, 18, 34)), wipe = env(t, 24, 29, 34, 41);
                    to(g, false, hw + 0.3f, 7.8f, -4.5f, p); to(g, true, -hw - 0.3f, 7.8f, -4.5f, p); face(g, true, -3.4f, -2.6f, -5.7f, wipe);
                    g[LEAN] += 0.3f * p * (1 - 0.6f * wipe) - 0.2f * back; g[NOD] = -0.24f * back + 0.1f * p + 0.05f * q; g[HOP] = 0.55f * Math.max(0, q); g[TILT] = 0.12f * wipe; g[SWAY] = 0.5f * Mth.sin(t * 0.2f);
                }
                case POINT -> {
                    // there! and a look round whether the others see it too
                    float p = env(t, 4, 11, 32, 41), poke = bump(t, 11, 17) + bump(t, 17, 23), back = env(t, 21, 25, 31, 36);
                    g[RX] = Mth.lerp(p, g[RX] + 0.35f * bump(t, 0, 7), -1.42f - 0.14f * poke); g[RB] = Mth.lerp(p, 0.4f, 0.04f); g[RY] = 0.08f * p; g[RZ] *= 1 - p;
                    g[LEAN] += 0.1f * p + 0.05f * poke - 0.08f * back; g[TWIST] = 0.22f * p; g[TURN] = -0.65f * back; g[NOD] = 0.1f * bump(t, 25, 31); g[KL] = 0.22f * p;
                    if (child) g[HOP] = 0.9f * poke;
                }
                case SKY -> {
                    // a hand against the light until it is found; then the eyes go after it and the hand sinks
                    float p = env(t, 4, 12, 24, 34), far = env(t, 4, 14, 42, 54);
                    face(g, true, -4.4f, -6.9f, -5.4f, p); g[LX] += 0.12f * far;
                    g[NOD] = -0.4f * far; g[LEAN] -= 0.1f * far; g[TURN] = far * (0.5f - 1.0f * ease(t, 14, 44)); g[SWAY] = far * (0.8f - 1.6f * ease(t, 14, 44)); g[HOP] = 0.5f * p; g[TILT] = 0.06f * far;
                }
                case GIVE -> { float p = ease(t, 2, 14) - ease(t, 26, 38); g[RX] = -0.7f - 0.72f * p; g[RY] = -0.12f; g[LEAN] += 0.14f * p; g[NOD] = 0.12f * p; if (e.carried() == NOTHING) prop = "jar"; }
                case SHRUG -> { float p = env(t, 4, 11, 24, 33); g[DOWN] += 0.5f * bump(t, 0, 7); to(g, true, -9.6f, 4.6f, -4.6f, p); to(g, false, 9.6f, 4.6f, -4.6f, p); g[HOP] = 0.9f * p; g[TILT] = 0.24f * p; g[NOD] = 0.06f * p; g[TURN] = 0.24f * Mth.sin((t - 8) * 0.5f) * p; }
                case STARTLE -> { float p = ease(t, 0, 4); g[HOP] = 2.6f * bump(t, 0, 8); to(g, true, -6.4f, -0.2f, -5.2f, p); to(g, false, 6.4f, -0.2f, -5.2f, p); g[LEAN] = -0.2f * p; g[NOD] = -0.12f * p; }
                case RUN -> {
                    // one hand to the hat; the other pumps, or gathers up the cloak
                    g[HOP] = (child ? 1.3f : 0.9f) * Math.abs(Mth.sin(at(e)));
                    g[LEAN] = child ? 0.22f : 0.27f; face(g, true, -4.9f - hw * 0.8f, -6.2f, -2.2f, 1); g[NOD] = -0.1f; g[TURN] = 0.5f * bump(now % 70, 40, 56);
                    if (child) { g[LX] = -0.3f - 1.0f * Mth.cos(at(e)); g[LY] = 0.2f; } else { g[LX] = -0.35f + 0.25f * Mth.sin(now * 0.4f); g[LY] = 0.4f; }
                }
                case COWER -> { g[LEAN] = 0.62f; g[NOD] = 0.42f; face(g, true, -4.6f - hw * 0.5f, -5.6f, -1.8f, 1); face(g, false, 4.6f + hw * 0.5f, -5.6f, -1.8f, 1); g[DOWN] += 0.35f * Mth.sin(now * 0.22f + own); }
                case PEEP -> { float r = (e.getId() & 1) == 0 ? 1 : -1, p = ease(t, 0, 12); g[LEAN] = 0.16f; g[TILT] = 0.24f * r * p; g[SWAY] = 2.6f * r * p; g[RX] = g[LX] = -1.3f; g[RY] = -0.2f; g[LY] = 0.2f; g[NOD] = 0.04f * a; }
                case WARY -> { g[LEAN] = -0.13f; g[RX] = -1.3f - 0.05f * a; g[LX] = -1.3f + 0.05f * a; g[RY] = 0.12f; g[LY] = -0.12f; g[RZ] = 0.16f; g[LZ] = -0.16f; g[NOD] = 0.08f; }
                // one hand forbids, the other keeps back whoever is behind
                case HALT -> { float p = ease(t, 0, 6); g[RX] = -1.52f * p + 0.04f * a; g[RB] = 0.05f; g[RY] = 0.05f; g[RZ] = 0; g[LX] = 0.12f; g[LZ] = -1.05f * p + 0.05f * b; g[LEAN] = 0.1f; g[TWIST] = 0.22f * p; g[TURN] = 0; g[SWAY] = 0.4f * b; }
                case CAST -> {
                    // a few strokes close the ring in the open quire, and the page is held out at the attacker
                    float p = ease(t, 8, 11), out = p - ease(t, 20, 26), w = 1 - p;
                    g[LX] = -1.05f - 0.55f * p; g[LY] = 0.32f * w; g[LZ] = 0; g[RX] = -1.05f * w + 0.6f * out + 0.24f * w * Mth.sin(t * 1.25f); g[RY] = (-0.5f + 0.22f * Mth.cos(t * 1.25f)) * w; g[RZ] = 0.1f + 0.3f * out;
                    g[NOD] = 0.36f * w; g[LEAN] = 0.05f + 0.22f * out; g[TWIST] = 0.4f * out; prop = "book";
                }
                case LASH -> {
                    // the ring is closed, the arm winds up behind the shoulder and lashes across, and swings on
                    float p = ease(t, 7, 10), over = ease(t, 10, 14), out = ease(t, 19, 26), w = 1 - p, back = p * (1 - over), on = over * (1 - out);
                    g[LX] = -1.05f - 0.2f * p; g[LY] = 0.32f * w; g[LZ] = -0.35f * p * (1 - out);
                    g[RX] = -1.05f * w - 1.75f * back - 1.3f * on - 0.9f * out + 0.24f * w * Mth.sin(t * 1.25f); g[RY] = (-0.5f + 0.22f * Mth.cos(t * 1.25f)) * w - 0.95f * on; g[RZ] = 0.1f * w + 0.95f * back;
                    g[NOD] = 0.36f * w; g[LEAN] = 0.05f - 0.08f * back + 0.26f * on; g[TWIST] = 0.5f * back - 0.55f * on; prop = "book";
                }
                case SIGNAL -> { float p = ease(t, 2, 14); g[RX] = -2.95f * p; g[RZ] = -0.12f * p; g[NOD] = -0.4f * p; g[LEAN] = -0.08f * p; g[LX] = -0.9f; g[LY] = 0.3f; g[HOP] = 1.2f * bump(t, 14, 26); prop = "book"; }
                case REFUSE -> { stance(g, FOLDED, 1); g[LEAN] = -0.06f; g[NOD] = 0.06f; g[TURN] = 0.38f * Mth.sin(t * 0.36f) * (1 - ease(t, 34, 48)); }
                case RELIEF -> { float p = ease(t, 6, 16) - ease(t, 40, 52), up = bump(t, 0, 18); g[HOP] = 0.7f * up; face(g, true, -5.0f + 1.8f * ease(t, 18, 34), -7.9f, -5.2f, p); g[LEAN] += 0.1f * p; g[NOD] = 0.2f * p; }
                case CLAP -> { float c = Mth.cos(t * 0.72f); float w = hw + 3.2f * ease(c, -0.5f, 1); to(g, true, -w, 4.6f, -6.6f, 1); to(g, false, w, 4.6f, -6.6f, 1); g[HOP] = (child ? 1.2f : 0.3f) * Math.max(0, -c); g[NOD] = -0.06f + 0.05f * c; g[SWAY] = 0.9f * Mth.sin(t * 0.18f); g[TILT] = 0.1f * Mth.sin(t * 0.18f); }
                case ASK -> { float p = ease(t, 34, 44) - ease(t, 78, 90); g[LEAN] = 0.1f; g[TILT] = 0.1f * (1 - p); g[TURN] = 0.3f * p * Mth.sin((t - 34) * 0.3f); g[NOD] = 0.04f; g[RX] = -1.6f; g[RY] = -0.3f; }
                case BECKON -> {
                    // over here: the whole arm scoops, and the body with it
                    float p = env(t, 2, 9, 30, 38), q = 0.5f - 0.5f * Mth.cos((t - 6) * 0.52f);
                    to(g, true, -6.2f + 1.4f * q, 4.6f - 4.2f * q - 1.2f * Mth.sin(q * Mth.PI), -8.0f + 3.6f * q, p); g[LX] += 0.15f * p;
                    g[LEAN] += p * (0.13f - 0.16f * q); g[NOD] = p * (0.04f - 0.16f * q); g[TILT] = 0.1f * p; g[TWIST] = p * (0.14f - 0.2f * q);
                }
                case LISTEN -> {
                    int v = variant(e, 4);
                    float p = env(t, 0, 9, 42, 52), yes = bump(t, 10, 18) + bump(t, 18, 26) + 0.8f * bump(t, 36, 44);
                    if (v == 1 && e.carried() == NOTHING) { to(g, false, -1.2f, 7.6f, -4.5f, p); face(g, true, -1.4f, 1.3f, -5.6f, p); }
                    else stance(g, v == 0 ? CLASPED : v == 2 ? FOLDED : BEHIND, p);
                    g[NOD] = 0.17f * yes; g[TILT] = (v == 1 ? 0.18f : v == 3 ? -0.12f : 0.07f) * p; g[LEAN] += (v == 3 ? 0.13f : 0.04f) * p; g[SWAY] = (v == 2 ? -1.3f : 0.9f) * p * Mth.cos(t * 0.07f); g[TURN] = v == 2 ? 0.2f * bump(t, 26, 36) : 0;
                }
                case BOW -> {
                    // a hand on the heart, the other one out and back, a foot behind: then down and up again
                    float p = env(t, 2, 10, 30, 40), low = env(t, 8, 16, 22, 32);
                    to(g, true, 0.2f, 4.4f, -4.5f, p); g[LX] = Mth.lerp(p, g[LX], 0.45f); g[LZ] -= 0.75f * p;
                    g[LEAN] += 0.52f * low; g[NOD] = 0.3f * low - 0.1f * bump(t, 30, 42); g[KL] = 0.42f * p; g[DOWN] += 0.8f * low;
                }
                case KICK -> {
                    // there is a pebble. A look, a swing, and away it goes; the eyes follow
                    float back = bump(t, 9, 19), on = bump(t, 16, 29), p = env(t, 0, 8, 46, 56);
                    stance(g, BEHIND, p); g[KR] = 0.6f * back - 0.95f * on; g[LEAN] += 0.1f * back - 0.12f * on; g[SWAY] = 1.1f * env(t, 6, 12, 24, 32); g[HOP] = 0.5f * on;
                    g[NOD] = 0.42f * (1 - ease(t, 18, 32)) * p - 0.08f * bump(t, 30, 48); g[TILT] = 0.12f * bump(t, 30, 50);
                    if (t >= 19 && kicked != count) { kicked = count; pebble(e); }
                }
                case ROCK -> {
                    // from the heels to the toes and back, and a tune under the breath
                    float p = env(t, 0, 10, 62, 72), u = Mth.sin((t - 6) * 0.26f) * p;
                    stance(g, BEHIND, p); g[HOP] = 1.1f * Math.max(0, u); g[LEAN] += 0.11f * u; g[NOD] = -0.1f * p - 0.06f * u; g[TILT] = 0.15f * p * Mth.sin(t * 0.13f); g[TURN] = 0.3f * p * Mth.sin(t * 0.09f); g[KR] = g[KL] = 0.1f * u;
                }
                case DUST -> dust(g, t);
                case RUB -> {
                    // the palms go over each other, and a warm breath into them
                    float p = env(t, 2, 9, 50, 58), blow = env(t, 24, 30, 38, 44), u = 1.5f * Mth.sin(t * 0.85f) * (1 - blow);
                    to(g, true, -hw, 5.6f - 4.2f * blow, -6.4f + 0.75f * u, p); to(g, false, hw, 5.6f - 4.2f * blow, -6.4f - 0.75f * u, p);
                    g[LEAN] += 0.1f * p; g[NOD] = 0.14f * p + 0.1f * blow; g[DOWN] += 0.4f * p; g[TILT] = 0.05f * p * Mth.sin(t * 0.2f);
                }
                case TWIRL -> {
                    // round once on the toes with the arms out, and a wobble at the end of it
                    float p = env(t, 4, 11, 30, 38), dizzy = env(t, 32, 35, 42, 52);
                    g[DOWN] += 1.2f * bump(t, 0, 8); g[RX] = -0.2f * p; g[LX] = -0.2f * p; g[RZ] = 0.1f + 1.15f * p; g[LZ] = -g[RZ]; g[HOP] = 1.5f * p; g[KL] = 0.5f * p; g[NOD] = -0.14f * p;
                    g[SWAY] = 1.9f * dizzy * Mth.sin((t - 32) * 0.5f); g[TILT] = 0.16f * dizzy * Mth.sin((t - 32) * 0.5f);
                }
                case WHISPER -> {
                    float p = env(t, 2, 11, 40, 50);
                    face(g, true, -3.0f - hw * 0.5f, -0.6f, -6.0f, p); g[LX] -= 0.3f * p; g[LEAN] += 0.2f * p; g[TILT] = -0.16f * p; g[HOP] = 0.8f * p; g[NOD] = 0.05f * p * Mth.sin(t * 0.6f); g[TURN] = 0.5f * bump(t, 0, 9);
                }
                case CALL -> {
                    // a deep breath, both hands to the mouth, and out with it: to the one side and to the other
                    float p = env(t, 3, 11, 42, 50), in = bump(t, 4, 15) + bump(t, 24, 33), out = env(t, 13, 16, 20, 26) + env(t, 32, 35, 39, 45);
                    face(g, true, -2.4f - hw * 0.8f, -0.4f, -6.0f, p); face(g, false, 2.4f + hw * 0.8f, -0.4f, -6.0f, p);
                    g[LEAN] += 0.16f * out - 0.14f * in; g[NOD] = -0.1f * in; g[HOP] = 0.8f * in; g[TWIST] = p * (0.25f - 0.5f * ease(t, 22, 31)); g[TURN] = p * (0.28f - 0.56f * ease(t, 22, 31));
                }
                case TAP -> {
                    // where can they be? The foot says it
                    float p = env(t, 0, 9, 52, 62);
                    stance(g, FOLDED, p); g[KR] = -0.2f * p * Math.max(0, Mth.sin(t * 0.7f)) - 0.08f * p; g[SWAY] = 1.3f * p; g[TURN] = 0.55f * (bump(t, 12, 30) - bump(t, 32, 50)); g[TILT] = 0.08f * p; g[NOD] = 0.04f * p; g[LEAN] -= 0.04f * p;
                }
                case SHOE -> {
                    // a foot forward, down to the lace, a tug with both hands, and up again
                    float p = env(t, 0, 12, 48, 60), u = Mth.sin(t * 0.6f) * env(t, 12, 16, 34, 40), tug = bump(t, 38, 48);
                    g[LEAN] += 1.1f * p; g[NOD] = 0.5f * p; g[KL] = -0.5f * p; g[KR] = 0.1f * p; g[SWAY] *= 1 - p; g[TILT] = 0.08f * u;
                    to(g, true, 1.9f - hw - 0.4f - 1.4f * tug, 9.6f - 0.8f * tug + 0.4f * u, -10.4f + 1.2f * tug, p); to(g, false, 1.9f + hw + 0.4f + 1.4f * tug, 9.6f - 0.8f * tug - 0.4f * u, -10.4f + 1.2f * tug, p);
                }
                // the hands find each other in TownGrip
                case SHAKE -> { float p = env(t, 3, 11, 30, 40), u = Mth.sin(t * 0.75f) * env(t, 11, 14, 26, 32); to(g, true, -2.6f, 5.6f, -7.4f, p); g[LEAN] += 0.13f * p + 0.03f * u; g[NOD] = 0.14f * bump(t, 8, 20) + 0.04f * u; g[TWIST] = 0.16f * p; g[KL] = 0.2f * p; g[TILT] = 0.07f * p; }
                case PATTY -> { float u = Mth.sin(e.level().getGameTime() % 24000 * BEAT + (now - e.tickCount) * BEAT); to(g, true, -4, 5.2f, -5.8f, 1); to(g, false, 4, 5.2f, -5.8f, 1); g[HOP] = 0.7f * Math.abs(u); g[LEAN] += 0.07f * u; g[SWAY] = 0.8f * Mth.sin(t * 0.13f); g[TILT] = 0.08f * Mth.sin(t * 0.13f); }
                default -> {}
            }
            // what they carry stays in its hand
            if (act == TALK || act == OWN || act >= LISTEN) {
                int c = e.carried();
                if (c == LOAF || c == JAR || c == DOLL || c == POLE) { for (int i = RX; i <= RZ; i++) g[i] = held[i]; g[RP + K] = 0; }
                if (c == BOOK) { for (int i = LX; i <= LZ; i++) g[i] = held[i]; g[LP + K] = 0; }
                if (c == CRATE) { g[RP] = g[LP] = Float.NaN; crate(g); }
            }
        }

        static final float BEAT = 0.31f;
        /** Half the breadth of a hand: two of them lie together that far from the middle. */
        private float hw = 2;

        /** An arm that comes forward bends at the elbow, one that goes up over the head is straight again. */
        private static float elbow(float x) { return 0.16f + Mth.clamp((-x - 0.35f) * 0.75f, 0, 0.85f) * (1 - 0.8f * ease(-x, 1.6f, 2.3f)); }

        private final float[] held = new float[6];
        private int kicked = -1;
        private float stride;

        private float at(TownWitchEntity e) { return stride; }

        /** Which way of doing it: another one almost every time. */
        private int variant(TownWitchEntity e, int of) { return Math.floorMod(e.seed() + count / 2, of); }

        /** In from {@code a} to {@code b}, and out again from {@code c} to {@code d}. */
        private static float env(float t, float a, float b, float c, float d) { return ease(t, a, b) - ease(t, c, d); }

        /** Draws a hand to a place on or before the body, in pixels from the neck; the body may lean, the hand goes with it. */
        private static void to(float[] g, boolean right, float x, float y, float z, float k) { draw(g, right, x, y, z, k, 0); }

        /** The same for a place at the face, in pixels of the head from the neck: the chin is at 0, the brow at -6, the skin at -4. */
        private static void face(float[] g, boolean right, float x, float y, float z, float k) { draw(g, right, x, y, z, k, 1); }

        private static void draw(float[] g, boolean right, float x, float y, float z, float k, float at) {
            if (k <= 0) return;
            int o = right ? RP : LP;
            float w = Float.isNaN(g[o]) ? 1 : Math.min(1, k);
            if (w == 1) g[o] = g[o + 1] = g[o + 2] = g[o + AT] = 0;
            g[o] = Mth.lerp(w, g[o], x);
            g[o + 1] = Mth.lerp(w, g[o + 1], y);
            g[o + 2] = Mth.lerp(w, g[o + 2], z);
            g[o + AT] = Mth.lerp(w, g[o + AT], at);
            g[o + K] = 1 - (1 - g[o + K]) * (1 - Math.min(1, k));
        }

        /** Takes the hand where its spring has it. */
        void hands(Model b, boolean slim) {
            for (int side = 0; side < 2; side++) {
                int o = side == 0 ? RP : LP;
                float k = Mth.clamp(v(o + K), 0, 1), at = Mth.clamp(v(o + AT), 0, 1);
                if (k < 0.01f) continue;
                org.joml.Vector3f p = new org.joml.Vector3f(v(o), v(o + 1), v(o + 2)), q = new org.joml.Vector3f(p).mul(b.head.xScale);
                new org.joml.Quaternionf().rotationZYX(b.body.zRot, b.body.yRot, b.body.xRot).transform(p).add(b.body.x, b.body.y, b.body.z);
                new org.joml.Quaternionf().rotationZYX(b.head.zRot, b.head.yRot, b.head.xRot).transform(q).add(b.head.x, b.head.y, b.head.z);
                TownGrip.reach(side == 0 ? b.rightArm : b.leftArm, side == 0, slim, p.lerp(q, at), k);
            }
        }

        private static final int LOOSE = 0, CLASPED = 1, BEHIND = 2, FOLDED = 3, COLLAR = 4, BACK = 5;

        /** How the arms rest while there is nothing for them to do. */
        private void stance(float[] g, int how, float k) {
            switch (how) {
                case CLASPED -> { to(g, true, -hw - 0.1f, 8.6f, -4.6f, k); to(g, false, hw + 0.1f, 8.6f, -4.6f, k); }
                case BEHIND -> { to(g, true, -hw - 0.3f, 8.8f, 4.3f, k); to(g, false, hw + 0.3f, 8.8f, 4.3f, k); }
                // the one forearm lies on the other
                case FOLDED -> { to(g, true, 0.2f, 7.2f, -4.4f, k); to(g, false, -0.2f, 5.0f, -5.2f, k); }
                case COLLAR -> to(g, true, -1.6f, 3.6f, -4.6f, k);
                case BACK -> to(g, false, 1.6f, 8.8f, 4.3f, k);
                default -> {}
            }
        }

        /** Brushes down the one shoulder, looks it over, and shakes the cloak out. */
        private static void dust(float[] g, float t) {
            float p = env(t, 2, 9, 27, 33), u = t > 8 && t < 29 ? (t - 8) % 7 / 7 : 0, flick = Mth.sin(u * Mth.PI), shake = env(t, 30, 35, 42, 48);
            to(g, true, 1.4f + 1.6f * u, 2.6f + 2.6f * u, -4.7f - 1.2f * flick, p); g[LZ] -= 0.28f * p; g[LX] -= 0.15f * p;
            g[TURN] = -0.55f * p; g[NOD] = 0.26f * p + 0.1f * shake; g[TILT] = -0.1f * p; g[TWIST] = -0.1f * p;
            g[RZ] += shake * (0.4f + 0.2f * Mth.sin(t * 1.0f)); g[LZ] -= shake * (0.4f + 0.2f * Mth.sin(t * 1.0f)); g[HOP] = 0.5f * shake;
        }

        /** Nobody speaks with the arms hanging, nor always with the same hand. */
        private void talk(TownWitchEntity e, float[] g, float t, boolean child) {
            float p = env(t, 0, 8, 34, 45), x = child ? 1.2f : 1;
            switch (variant(e, 6)) {
                // on the one hand, on the other, and there you have it
                case 0 -> {
                    float r = bump(t, 3, 19), l = bump(t, 14, 30), both = bump(t, 26, 43);
                    to(g, true, -6.4f - 2.2f * both, 6.2f - 1.6f * r - 1.2f * both, -5.4f - 1.4f * r, p * Math.max(0.55f, Math.max(r, both))); to(g, false, 6.4f + 2.2f * both, 6.2f - 1.6f * l - 1.2f * both, -5.4f - 1.4f * l, p * Math.max(0.55f, Math.max(l, both)));
                    g[SWAY] = 1.3f * (l - r); g[TILT] = 0.1f * (r - l); g[TWIST] = 0.12f * (r - l); g[NOD] = 0.1f * (r + l) - 0.06f * both; g[HOP] = 0.5f * both;
                }
                // counts it off on the fingers
                case 1 -> {
                    float u = Math.max(0, Mth.cos((t - 14) * 0.63f)) * env(t, 8, 11, 32, 36);
                    to(g, false, 2.0f, 6.4f, -6.0f, p); to(g, true, -1.4f - 0.5f * hw, 5.2f - 2.0f * (1 - u), -6.6f, p); g[NOD] = 0.16f * p + 0.09f * u; g[TILT] = 0.08f * p; g[LEAN] += 0.05f * p;
                }
                // from the heart
                case 2 -> { float u = bump(t, 12, 20); to(g, true, 0.0f, 4.4f + 0.3f * u, -4.5f - 0.9f * u, p); to(g, false, 8.0f, 5.4f, -6.0f, bump(t, 14, 42)); g[TILT] = 0.14f * p; g[LEAN] += 0.1f * p; g[NOD] = 0.12f * u - 0.06f * p; }
                // this big! No: that big
                case 3 -> { float w = hw + 0.8f + 2.2f * ease(t, 9, 15) + 5.0f * ease(t, 22, 28); to(g, true, -w, 4.8f, -6.4f, p); to(g, false, w, 4.8f, -6.4f, p); g[HOP] = 0.9f * bump(t, 21, 31); g[NOD] = 0.1f * bump(t, 8, 18) - 0.12f * ease(t, 22, 28) * p; g[LEAN] += 0.1f * p - 0.16f * bump(t, 21, 36); }
                // over there, somebody or other
                case 4 -> { float u = env(t, 6, 13, 26, 34); to(g, true, -9.4f, 1.8f, -5.8f, u); g[TURN] = 0.55f * env(t, 4, 11, 20, 27); g[TWIST] = 0.2f * u; g[NOD] = 0.12f * bump(t, 26, 38); g[TILT] = -0.08f * u; stance(g, BACK, 0.6f * p); }
                // word for word, with the edge of the hand
                default -> { float u = Math.abs(Mth.sin((t - 6) * 0.36f)) * p; to(g, true, -2.6f, 6.0f - 3.6f * u, -6.6f, p); to(g, false, 2.8f, 7.6f, -5.6f, p); g[NOD] = 0.16f * (1 - u) * p; g[LEAN] += 0.1f * p * (1 - 0.6f * u); g[SWAY] = 0.5f * p; }
            }
        }

        /** What the foot sends off. */
        private static void pebble(TownWitchEntity e) {
            Vec3 on = Vec3.directionFromRotation(0, e.yBodyRot), at = e.position().add(on.scale(0.45));
            for (int i = 0; i < 3; i++) e.level().addParticle(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.GRAVEL.defaultBlockState()), at.x, at.y + 0.08, at.z, on.x * 3.2, 1.1, on.z * 3.2);
        }

        /** How they stand about and stroll when nothing else is on: now this way, now that, and everybody in their own. */
        private void rest(TownWitchEntity e, float[] g, float now, float own, boolean child, boolean walking, float swing, float amount) {
            if (act != IDLE || e.posture() != STAND || e.carried() != NOTHING || e.hand() != null || ledBy != null || e.game() != 0 || e.ferry() != null) return;
            int slot = Mth.floor((now + own * 40) / 130), h = Math.floorMod((e.seed() * 31 + slot) * 0x9E3779B1 >>> 7, 12);
            if (walking) {
                if (child) {
                    // skips along
                    if (h < 5) { g[HOP] = 2.0f * Math.abs(Mth.sin(stride)) * amount; g[RX] *= 1.5f; g[LX] *= 1.5f; g[RZ] += 0.14f; g[LZ] -= 0.14f; g[TILT] = 0.08f * Mth.sin(stride); }
                } else { stance(g, e.look().old() ? BACK : h < 3 ? BEHIND : h == 3 ? CLASPED : h == 4 ? COLLAR : LOOSE, 1); g[TWIST] = 0.05f * swing; g[SWAY] = 0.5f * Mth.sin(stride) * amount; g[HOP] = 0.35f * Math.abs(Mth.sin(stride)) * amount; }
                return;
            }
            stance(g, child ? h < 4 ? BEHIND : h < 6 ? CLASPED : LOOSE : h < 3 ? CLASPED : h < 6 ? BEHIND : h < 8 ? FOLDED : h < 9 ? COLLAR : LOOSE, 1);
            // the weight on the one leg, the other at ease
            float side = (slot & 1) == 0 ? 1 : -1;
            g[SWAY] = side * (0.9f + 0.2f * Mth.sin(now * 0.03f + own)); g[TILT] += 0.05f * side; g[side > 0 ? KR : KL] = -0.13f;
        }

        /** Up and down again between two moments. */
        private static float bump(float t, float from, float to) { return t < from || t > to ? 0 : Mth.sin((t - from) / (to - from) * Mth.PI); }

        // ---------------------------------------------------------------------------------------- the glyph on the paving

        private static final String[] TRIES = {"lantern", "birds_of_light", "pillar_of_flame", "sylph_heel"};
        private static final int[] LIGHTS = {0xFFE9A8, 0x9FE8FF, 0xFFC38A, 0xBFF5C8, 0xE6C8FF};

        /** What the child draws: a page of the library, laid on the ground before the knees. */
        private void begin(TownWitchEntity e, float now) {
            var all = GlyphLibrary.ALL;
            var r = all.get(Math.floorMod(e.seed() * 31 + count * 7, all.size()));
            glyph = GlyphLibrary.strokesOf(GlyphLibrary.draw(r, RandomSource.create(e.seed() + count), false, InkType.CONJURING)).stream().map(st -> {
                float[] f = new float[st.size() * 2];
                for (int i = 0; i < st.size(); i++) { Pt p = st.get(i); f[2 * i] = (float) p.x(); f[2 * i + 1] = (float) p.y(); }
                return f;
            }).toList();
            glyphLength = 0;
            for (float[] f : glyph) glyphLength += length(f);
            glyphAt = now;
            glyphDone = Float.NaN;
            sparked = 0;
            glyphColour = LIGHTS[Math.floorMod(e.seed() + count, LIGHTS.length)];
            board = act == BOARD;
            tipX = tipY = 0;
            if (!board) return;
            // the wall behind them, square to the room; the glyph is on the side of the hand that draws
            glyphColour = 0xFFF1C8;
            boardYaw = Math.round((e.yBodyRot + 180) / 90) * 90;
            Vec3 on = e.position().add(0, 1.85, 0);
            boolean found = false;
            for (int i = 0; i < 4; i++) {
                float a = (boardYaw + 90 * i) * Mth.DEG_TO_RAD;
                Vec3 from = new Vec3(e.getX() - Mth.cos(a) * 0.56, e.getY() + 1.85, e.getZ() - Mth.sin(a) * 0.56);
                var hit = e.level().clip(new net.minecraft.world.level.ClipContext(from, from.add(-Mth.sin(a) * 2, 0, Mth.cos(a) * 2), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, e));
                if (!(e.level().getBlockState(hit.getBlockPos()).getBlock() instanceof com.fimkov.witchsatelier.block.SlateBoardBlock)) continue;
                boardYaw += 90 * i;
                on = hit.getLocation().add(Mth.sin(a) * 0.012, 0, -Mth.cos(a) * 0.012);
                found = true;
                break;
            }
            gx = on.x; gy = on.y; gz = on.z;
            // no board, no chalk: nothing is drawn in the air
            if (!found) glyph = null;
        }

        static final float CHALK = 0.36f;

        /** A place of the glyph on the board. */
        Vec3 onBoard(float x, float y) {
            float a = boardYaw * Mth.DEG_TO_RAD;
            return new Vec3(gx - Mth.cos(a) * x * CHALK, gy + y * CHALK, gz - Mth.sin(a) * x * CHALK);
        }

        private static float length(float[] f) {
            float n = 0;
            for (int i = 2; i + 1 < f.length; i += 2) n += Mth.sqrt((f[i] - f[i - 2]) * (f[i] - f[i - 2]) + (f[i + 1] - f[i - 1]) * (f[i + 1] - f[i - 1]));
            return n;
        }

        /** Where the pen is when so much of the glyph is drawn, each way from -1 to 1. */
        float[] tip(float part) {
            if (glyph == null) return new float[]{0, 0};
            float left = part * glyphLength;
            for (float[] f : glyph) for (int i = 2; i + 1 < f.length; i += 2) {
                left -= Mth.sqrt((f[i] - f[i - 2]) * (f[i] - f[i - 2]) + (f[i + 1] - f[i - 1]) * (f[i + 1] - f[i - 1]));
                if (left <= 0) return new float[]{f[i], f[i + 1]};
            }
            return new float[]{0, 0};
        }

        /** On the wall: it stays there a good while after the teacher has turned away. */
        void drawBoard(TownWitchEntity e, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            pose.pushPose();
            pose.translate(gx - Mth.lerp(partial, e.xo, e.getX()), gy - Mth.lerp(partial, e.yo, e.getY()), gz - Mth.lerp(partial, e.zo, e.getZ()));
            pose.mulPose(Axis.YP.rotationDegrees(-boardYaw));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            strokes(e.tickCount + partial, pose.last().pose(), buffers.getBuffer(RenderType.debugQuads()), CHALK, 0.022f, -1, light, 0xEFE9DA, 700);
            pose.popPose();
        }

        /** On the page, in pixels of the model; from it rises what the spell brings. */
        void drawPage(TownWitchEntity e, float partial, PoseStack pose, MultiBufferSource buffers, int light, org.joml.Vector3f c, org.joml.Quaternionf q) {
            float now = e.tickCount + partial;
            pose.pushPose();
            pose.translate(c.x / 16, c.y / 16, c.z / 16);
            pose.mulPose(q);
            pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
            VertexConsumer vc = buffers.getBuffer(RenderType.debugQuads());
            strokes(now, pose.last().pose(), vc, TownGrip.PAGE, 0.3f, -0.06f, light, 0x2A2136, 90);
            float up = now - glyphAt - TownGrip.DRAWN - 16, gone = Float.isNaN(glyphDone) ? 1 : Mth.clamp(1 - (now - glyphDone) / 26f, 0, 1);
            if (up > 0 && gone > 0) {
                // a little light comes up out of the page and hangs there, turning
                float in = 1 - (float) Math.exp(-up / 7) * Mth.cos(up * 0.24f), high = 5.6f * in + 0.5f * Mth.sin(now * 0.12f) + 9 * (1 - gone), s = (0.4f + 0.6f * in) * gone;
                pose.translate(0, -high, -2.2f);
                pose.mulPose(Axis.YP.rotationDegrees(now * 5));
                pose.mulPose(Axis.XP.rotationDegrees(35 + now * 3));
                cube(vc, pose.last().pose(), 0.75f * s, 0xFF000000 | mix(glyphColour, 0xFFFFFF, 0.75f));
                cube(vc, pose.last().pose(), 1.25f * s, (int) (130 * gone) << 24 | glyphColour);
                cube(vc, pose.last().pose(), 2.1f * s, (int) (46 * gone) << 24 | glyphColour);
                if (e.tickCount != sparked && e.getRandom().nextInt(3) == 0) TownGrip.mote(e, TownGrip.world(e, partial, new org.joml.Vector3f((float) e.getRandom().nextGaussian() * 1.6f, -high * 0.6f, (float) e.getRandom().nextGaussian() * 1.6f).add(c)), glyphColour, 0.02);
                sparked = e.tickCount;
            }
            pose.popPose();
        }

        private static void cube(VertexConsumer vc, Matrix4f m, float r, int argb) {
            for (int f = 0; f < 6; f++) {
                int a = f / 2, b = (a + 1) % 3, c = (a + 2) % 3;
                for (int i = 0; i < 4; i++) {
                    float[] p = new float[3];
                    p[a] = (f & 1) == 0 ? -r : r;
                    p[b] = i == 0 || i == 3 ? -r : r;
                    p[c] = i < 2 ? -r : r;
                    vc.addVertex(m, p[0], p[1], p[2]).setColor(argb);
                }
            }
        }

        /** The lines as far as they are drawn. When the last one closes it takes: a flash, then a steady light. */
        private void strokes(float now, Matrix4f m, VertexConsumer vc, float size, float wide, float off, int light, int ink, float stays) {
            float t = now - glyphAt - 14, drawn = Mth.clamp(t / TownGrip.DRAWN, 0, 1) * glyphLength, done = t - TownGrip.DRAWN;
            float lit = Mth.clamp(done / 8f, 0, 1), fade = Float.isNaN(glyphDone) ? 1 : Mth.clamp((stays - (now - glyphDone)) / 40f, 0, 1), flash = lit * (float) Math.exp(-Math.max(0, done - 8) / 9f);
            if (stays > 300) lit *= Mth.clamp(1.6f - done / 90f, 0, 1);
            if (fade <= 0) return;
            float b = Math.max(light >> 4 & 15, (light >> 20 & 15) * 0.9f) / 15f, up = off < -0.5f ? 0 : off;
            ink = Mth.color((ink >> 16 & 255) / 255f * b, (ink >> 8 & 255) / 255f * b, (ink & 255) / 255f * b) & 0xFFFFFF;
            for (float[] f : glyph) {
                for (int i = 2; i + 1 < f.length && drawn > 0; i += 2) {
                    float x0 = -f[i - 2] * size, z0 = -f[i - 1] * size, x1 = -f[i] * size, z1 = -f[i + 1] * size, n = Mth.sqrt((x1 - x0) * (x1 - x0) + (z1 - z0) * (z1 - z0)) / size;
                    if (n > drawn) { x1 = x0 + (x1 - x0) * drawn / n; z1 = z0 + (z1 - z0) * drawn / n; }
                    drawn -= n;
                    if (lit > 0) quad(vc, m, x0, z0, x1, z1, wide * (2.2f + 2 * flash), up, (int) (fade * lit * (26 + 90 * flash)) << 24 | glyphColour);
                    quad(vc, m, x0, z0, x1, z1, wide, up * 1.6f, (int) (fade * 240) << 24 | (lit > 0 ? mix(ink, stays > 300 ? 0xFFFFFF : mix(glyphColour, 0x5A3A20, 0.55f), lit) : ink));
                }
            }
        }

        private static int mix(int a, int b, float t) {
            int out = 0;
            for (int s = 0; s <= 16; s += 8) out |= Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
            return out;
        }

        private static void quad(VertexConsumer vc, Matrix4f m, float x0, float z0, float x1, float z1, float w, float y, int argb) {
            float dx = x1 - x0, dz = z1 - z0, len = Mth.sqrt(dx * dx + dz * dz);
            if (len < 1e-4f) return;
            float hw = w / 2, nx = -dz / len * hw, nz = dx / len * hw, ex = dx / len * hw * 0.6f, ez = dz / len * hw * 0.6f;
            vc.addVertex(m, x0 - ex - nx, y, z0 - ez - nz).setColor(argb);
            vc.addVertex(m, x0 - ex + nx, y, z0 - ez + nz).setColor(argb);
            vc.addVertex(m, x1 + ex + nx, y, z1 + ez + nz).setColor(argb);
            vc.addVertex(m, x1 + ex - nx, y, z1 + ez - nz).setColor(argb);
        }
    }

    // ------------------------------------------------------------------------------------------------ the body

    private static final float TIPS = 2.2f;

    public static class Model extends HumanoidModel<TownWitchEntity> {
        private final ModelPart front, back;
        /** The arms from the elbow down. */
        final ModelPart rightFore, leftFore;
        private final ModelPart[] hang;

        Model(ModelPart root) {
            super(root);
            rightFore = rightArm.getChild("fore");
            leftFore = leftArm.getChild("fore");
            front = body.getChild("skirtF");
            back = body.getChild("skirtB");
            hang = new ModelPart[]{head.getChild("fall"), head.getChild("tail"), head.getChild("braidBack"), head.getChild("braidR"), head.getChild("braidL")};
        }

        @Override
        public void setupAnim(TownWitchEntity e, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
            // on the ferry they stand
            if (e.ferry() != null && (e.ferry().ferryman() == e || e.ferry().walks(e))) riding = false;
            super.setupAnim(e, limbSwing, limbSwingAmount, age, yaw, pitch);
            Motion m = Motion.of(e);
            // children have larger heads for their size
            head.xScale = head.yScale = head.zScale = e.child() ? 1.16f : 1;
            if (e.isSleeping()) { sleep(e, age); return; }
            body.xScale = body.zScale = 1;
            float lean = m.v(Motion.LEAN), twist = m.v(Motion.TWIST), down = m.v(Motion.DOWN) - m.v(Motion.HOP), leg = m.v(Motion.LEG), sway = m.v(Motion.SWAY);
            float still = Mth.clamp(Math.abs(leg), 0, 1);
            rightLeg.xRot = rightLeg.xRot * 0.75f * (1 - still) + leg + m.v(Motion.KR) * (1 - still);
            leftLeg.xRot = leftLeg.xRot * 0.75f * (1 - still) + leg + m.v(Motion.KL) * (1 - still);
            // cross-legged on the ground, the feet together under the lap
            rightLeg.yRot = still * (e.posture() == GROUND ? -0.62f : leg < 0 ? 0.16f : -0.1f);
            leftLeg.yRot = -rightLeg.yRot * (e.posture() == GROUND ? 0.86f : 1);
            rightLeg.zRot = 0.03f + sway * 0.03f;
            leftLeg.zRot = -0.03f + sway * 0.03f;
            body.xRot = lean;
            body.yRot = twist;
            // a stoop: the hips stay over the feet, the shoulders and the head come forward
            float dz = -12 * Mth.sin(lean), dy = 12 * (1 - Mth.cos(lean)) + down, dx = -sway * 0.45f;
            body.x = dx; body.z = dz; body.y = dy;
            head.x = dx; head.z = dz; head.y = dy;
            float cos = 5 * Mth.cos(twist), sin = 5 * Mth.sin(twist);
            rightArm.x = dx - cos; rightArm.z = dz + sin; leftArm.x = dx + cos; leftArm.z = dz - sin;
            rightArm.y = 2 + dy; leftArm.y = 2 + dy;
            rightLeg.y = leftLeg.y = 12 + down;
            rightLeg.z = leftLeg.z = 0;
            rightLeg.x = -1.9f + dx * 0.6f; leftLeg.x = 1.9f + dx * 0.6f;
            // what an arm bends at the elbow, it comes forward the less at the shoulder
            float rb = m.v(Motion.RB), lb = m.v(Motion.LB);
            rightFore.xRot = -rb; leftFore.xRot = -lb;
            rightArm.xRot = m.v(Motion.RX) + 0.85f * (rb - 0.16f); rightArm.yRot = m.v(Motion.RY) + twist; rightArm.zRot = m.v(Motion.RZ);
            leftArm.xRot = m.v(Motion.LX) + 0.85f * (lb - 0.16f); leftArm.yRot = m.v(Motion.LY) + twist; leftArm.zRot = m.v(Motion.LZ);
            head.xRot += m.v(Motion.NOD);
            head.yRot += m.v(Motion.TURN);
            head.zRot = m.v(Motion.TILT);
            m.hands(this, Townsfolk.slim(e.look()));
            float fore = Math.min(rightLeg.xRot, leftLeg.xRot), aft = Math.max(rightLeg.xRot, leftLeg.xRot);
            front.xRot = (leg < -0.3f ? fore * 0.94f : Math.min(0, fore) * 0.8f) - lean;
            back.xRot = Math.max(0, aft) * 0.8f - lean;
            if (e.gameStart() >= 0 && e.game() == TownGame.ROPE && e.gameIndex() == 2) {
                // by the clock and not by a spring, or the rope would catch the feet
                float j = 4.6f * TownGame.jump(e.level().getGameTime() - e.gameStart() + age - e.tickCount);
                for (ModelPart p : new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg}) p.y -= j;
                rightLeg.xRot -= 0.1f * j; leftLeg.xRot += 0.06f * j;
            }
            if (m.act == TIP) {
                // the hand is at the cuff and goes up with the hat
                float t = age - m.since, up = Motion.ease(t, 10, 17) - Motion.ease(t, 26, 34);
                org.joml.Vector3f cuff = new org.joml.Quaternionf().rotationZYX(head.zRot, head.yRot, head.xRot).transform(new org.joml.Vector3f(-5.0f, -6.4f * head.yScale, -2.2f));
                // the shoulder goes up with it, the arm alone would not be long enough
                rightArm.y -= TIPS * up;
                TownGrip.reach(rightArm, true, true, cuff.add(head.x, head.y - TIPS * up, head.z), Motion.ease(t, 3, 10) - Motion.ease(t, 34, 42));
            }
            TownGrip.apply(e, this, m, age - e.tickCount);
            float air = 0.05f * Mth.sin(age * 0.09f);
            for (int i = 0; i < hang.length; i++) {
                hang[i].xRot = Mth.clamp(-head.xRot, -0.5f, 0.4f) + air + 0.1f * m.v(Motion.HOP) + (i == 1 ? 0.18f : 0);
                hang[i].zRot = -head.zRot * 0.6f - 0.06f * sway;
            }
        }

        /** Abed: the chest rises and falls; on the back with a hand on it, or curled on one side. */
        private void sleep(TownWitchEntity e, float age) {
            float side = Motion.side(e), breath = Mth.sin(age * 0.055f + e.getId());
            for (ModelPart p : new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg}) { p.xRot = p.yRot = p.zRot = 0; p.z = 0; }
            head.x = body.x = 0; head.y = body.y = 0;
            rightArm.x = -5; leftArm.x = 5; rightArm.y = leftArm.y = 2;
            rightFore.xRot = side == 0 ? -0.3f : -0.55f; leftFore.xRot = side == 0 ? -0.1f : -0.45f;
            rightLeg.x = -1.9f; leftLeg.x = 1.9f; rightLeg.y = leftLeg.y = 12;
            body.zScale = 1 + 0.05f * breath;
            body.xScale = 1 + 0.015f * breath;
            head.xRot = 0.1f + 0.02f * breath;
            if (side == 0) {
                rightArm.xRot = -0.45f - 0.03f * breath; rightArm.yRot = -0.62f; leftArm.zRot = -0.2f; leftArm.xRot = -0.05f;
                head.yRot = 0.4f; leftLeg.zRot = -0.12f; rightLeg.zRot = 0.05f;
            } else {
                rightArm.xRot = -0.35f; leftArm.xRot = -0.3f; rightArm.yRot = -0.2f; leftArm.yRot = 0.2f;
                rightLeg.xRot = -0.55f; leftLeg.xRot = -0.35f; head.xRot = 0.24f;
            }
            front.xRot = Math.min(rightLeg.xRot, leftLeg.xRot) * 0.8f;
            back.xRot = 0;
            for (ModelPart p : hang) { p.xRot = 0; p.zRot = 0; }
        }
    }

    // ------------------------------------------------------------------------------------------------ hat, cloak and things

    private static final class Clothes extends RenderLayer<TownWitchEntity, Model> {
        private final Map<String, HumanoidModel<TownWitchEntity>> cloaks = new HashMap<>(), hats = new HashMap<>();
        private final ModelPart propRoot = Townsfolk.props();
        private final HumanoidModel<TownWitchEntity> props = new HumanoidModel<>(propRoot);

        Clothes(RenderLayerParent<TownWitchEntity, Model> parent) { super(parent); }

        private void bend(HumanoidModel<?> m) {
            m.rightArm.getChild("fore").xRot = getParentModel().rightFore.xRot;
            m.leftArm.getChild("fore").xRot = getParentModel().leftFore.xRot;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, TownWitchEntity e, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            TownLook l = e.look();
            Townsfolk.Dress d = Townsfolk.dress(l);
            int over = LivingEntityRenderer.getOverlayCoords(e, 0);
            HumanoidModel<TownWitchEntity> hat = hats.computeIfAbsent(l.hat() + l.hatTip(), k -> new HumanoidModel<>(Townsfolk.hat(l)));
            getParentModel().copyPropertiesTo(hat);
            hat.setAllVisible(false);
            hat.head.visible = true;
            if (e.isSleeping()) {
                // the hat stands at the foot of the bed until morning
                pose.pushPose();
                float side = Motion.side(e);
                pose.mulPose(Axis.YP.rotationDegrees(side * 74));
                if (side != 0) pose.translate(0, 0, 0.14f);
                pose.translate(0.1f, 1.5f, -0.3f);
                pose.mulPose(Axis.XP.rotationDegrees(90));
                pose.mulPose(Axis.YP.rotationDegrees(24));
                pose.scale(0.92f, 0.92f, 0.92f);
                hat.head.setPos(0, 6.1f, 0);
                hat.head.setRotation(0, 0, 0);
                HatSway.apply(hat, e, partialTick, ageInTicks, 0, 0.05f);
                hat.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(d.hat())), light, over);
                pose.popPose();
                return;
            }
            HumanoidModel<TownWitchEntity> cloak = cloaks.computeIfAbsent(l.cloak(), k -> new HumanoidModel<>(Townsfolk.cloak(l)));
            getParentModel().copyPropertiesTo(cloak);
            cloak.setAllVisible(true);
            bend(cloak);
            MantleCloth.apply(cloak, Townsfolk.cloakShape(l), e, limbSwing, limbSwingAmount, partialTick, ageInTicks, true);
            cloak.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(d.cloak())), light, over);
            // the hat is lifted in a greeting
            Motion m = Motion.of(e);
            float off = m.off(ageInTicks);
            HatSway.apply(hat, e, partialTick, ageInTicks, 0, off > 0 ? 0.05f : 0.3f);
            if (off > 0) {
                // over it goes, turns once in the air, comes down on its brim and gives
                org.joml.Vector3f to = TownGrip.local(e, partialTick, m.spot);
                float k = hat.head.yScale, t = ageInTicks - m.bareAt - Motion.TOSS, give = m.bare && t > 0 ? 0.3f * (float) Math.exp(-t / 5) * Mth.cos(t * 0.75f) : 0;
                hat.head.x = Mth.lerp(off, hat.head.x, to.x);
                hat.head.z = Mth.lerp(off, hat.head.z, to.z);
                hat.head.y = Mth.lerp(off * off, hat.head.y, to.y + 6.1f * k) - 26 * off * (1 - off);
                hat.head.xRot = hat.head.xRot * (1 - off) - Mth.TWO_PI * Motion.ease(off, 0, 1);
                hat.head.yRot = Mth.lerp(off, hat.head.yRot, 0.7f);
                hat.head.zRot *= 1 - off;
                hat.head.getChild("hat_root").yScale *= 1 - give;
                hat.head.getChild("hat_root").xScale *= 1 + give * 0.5f;
                hat.head.getChild("hat_root").zScale *= 1 + give * 0.5f;
            } else m.fold(hat.head, l);
            if (m.act == TIP) {
                float t = ageInTicks - m.since, up = Motion.ease(t, 10, 17) - Motion.ease(t, 26, 34);
                hat.head.y -= TIPS * up;
                hat.head.zRot += 0.1f * up;
            }
            hat.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(d.hat())), light, over);
            var things = buffers.getBuffer(RenderType.entityCutoutNoCull(d.props()));
            TownGrip.Free quire = null;
            for (TownGrip.Free f : m.free) {
                pose.pushPose();
                pose.translate(f.at().x / 16, f.at().y / 16, f.at().z / 16);
                pose.mulPose(f.turn());
                pose.scale(f.size(), f.size(), f.size());
                Townsfolk.free(propRoot, f.part(), pose, things, light, over);
                pose.popPose();
                if (f.part().equals("quire")) quire = f;
            }
            if (quire != null && m.glyph != null && !m.board && quire.size() > 0.9f) m.drawPage(e, partialTick, pose, buffers, light, quire.at(), quire.turn());
            if (m.prop.isEmpty()) return;
            getParentModel().copyPropertiesTo(props);
            props.setAllVisible(true);
            bend(props);
            propRoot.getChild("free").visible = false;
            props.head.visible = props.hat.visible = false;
            Townsfolk.hold(propRoot, m.prop);
            if (m.prop.equals("basket")) Townsfolk.plumb(propRoot, "basket", m.pitch.v, props.body.yRot, m.roll.v);
            props.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(d.props())), light, over);
        }
    }
}
