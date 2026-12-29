package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.PoseOverride;
import com.fimkov.witchsatelier.client.model.MantleCloth;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * She of {@link DropScene}: her own model, that nothing holds. Her body goes the slow way the scene gives it; her head, arms and legs
 * hang off it on soft springs, are left behind when it turns, and are drawn to where water or weight takes them; her hair and her
 * cloth go after, later still.
 */
final class DropBody {
    private static final ResourceLocation PLAIN = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    /** Where she is and how she lies at that second. */
    interface Course {
        void at(float s, Vector3f place, Quaternionf turn);
    }

    /** One limb as a way it points, in the model's own measure (down is +y, before her is -z). */
    private static final class Limb {
        final Vector3f rest, way = new Vector3f(), speed = new Vector3f();
        final float stiff, drawn, seed;

        Limb(float x, float y, float z, float stiff, float drawn, float seed) {
            rest = new Vector3f(x, y, z).normalize();
            way.set(rest);
            this.stiff = stiff;
            this.drawn = drawn;
            this.seed = seed;
        }

        /** On by that much: {@code pull} is where things go by themselves, {@code spin} how her body turns under it. */
        void step(float s, float dt, Vector3f pull, Vector3f spin) {
            Vector3f under = new Vector3f(spin).cross(way), a = new Vector3f(rest).sub(way).mul(stiff);
            a.add(new Vector3f(pull).sub(way).mul(drawn));
            // it stays where it was while she turns away under it
            a.sub(new Vector3f(under).mul(9)).sub(new Vector3f(speed).mul(1.9f));
            // slow eddies, never the same twice
            a.add(eddy(s, 0), eddy(s, 1), eddy(s, 2));
            speed.add(a.mul(dt));
            way.add(new Vector3f(speed).mul(dt)).normalize();
            speed.sub(new Vector3f(way).mul(way.dot(speed)));
        }

        private float eddy(float s, int i) {
            float q = seed * 3.7f + i * 2.1f;
            return 0.95f * Mth.sin(s * 1.15f + q) + 0.65f * Mth.sin(s * 0.63f + q * 1.9f);
        }
    }

    private final Course course;
    private final boolean water;
    private final Limb[] limbs;
    /** From when on it is, and how far it has been followed. */
    private float at = Float.NaN;

    /** As she sees herself: without her head, and nothing on her that would hang before her eyes. {@code reach} is how much she tries to lift a hand. */
    private final boolean eyes;
    private java.util.function.DoubleUnaryOperator reach = s -> 0;

    static DropBody seen(Course course, java.util.function.DoubleUnaryOperator reach) {
        DropBody b = new DropBody(false, true, course);
        b.reach = reach;
        return b;
    }

    DropBody(boolean water, Course course) {
        this(water, false, course);
    }

    private DropBody(boolean water, boolean eyes, Course course) {
        this.eyes = eyes;
        this.water = water;
        this.course = course;
        // both arms, both legs, and the head as the way its crown points
        limbs = eyes ? new Limb[]{new Limb(-0.24f, 0.90f, -0.36f, 2.4f, 0.35f, 1), new Limb(0.28f, 0.92f, -0.24f, 2.4f, 0.40f, 2), new Limb(-0.18f, 0.97f, -0.10f, 2.6f, 0.6f, 3), new Limb(0.20f, 0.98f, 0.08f, 2.4f, 0.8f, 4), new Limb(0, -1, 0, 6, 0, 5)}
                : water ? new Limb[]{new Limb(-0.80f, 0.10f, -0.45f, 3.0f, 2.2f, 1), new Limb(0.85f, -0.25f, -0.30f, 2.6f, 2.0f, 2), new Limb(-0.16f, 0.95f, -0.22f, 4.2f, 1.9f, 3), new Limb(0.14f, 0.98f, -0.02f, 4.0f, 1.1f, 4), new Limb(0.10f, -1, 0.42f, 6.5f, -0.5f, 5)}
                : new Limb[]{new Limb(-0.55f, 0.35f, 0.45f, 1.9f, 4.2f, 1), new Limb(0.62f, -0.20f, 0.45f, 1.9f, 3.8f, 2), new Limb(-0.10f, 0.97f, 0.05f, 5.0f, 1.5f, 3), new Limb(0.10f, 0.97f, 0.0f, 5.0f, 2.3f, 4), new Limb(0.10f, -1, 0.42f, 6.0f, 1.3f, 5)};
    }

    private static final float DT = 1 / 120f;

    /** Follows her up to that second; whoever comes in the middle finds her as if it had always gone on. */
    private void follow(float s) {
        if (Float.isNaN(at) || s < at - 0.01f || s > at + 1.5f) {
            at = s - 5;
            for (Limb l : limbs) {
                l.way.set(l.rest);
                l.speed.zero();
            }
        }
        Vector3f none = new Vector3f();
        Quaternionf a = new Quaternionf(), b = new Quaternionf();
        for (; at < s; at += DT) {
            course.at(at - 0.05f, none, a);
            course.at(at + 0.05f, none, b);
            Quaternionf by = new Quaternionf(a).invert().mul(b);
            if (by.w < 0) by.mul(-1);
            Vector3f spin = own(new Vector3f(by.x, by.y, by.z).mul(2 / 0.1f));
            Vector3f pull = own(new Vector3f(0, water ? 1 : -1, 0).rotate(new Quaternionf(a).invert()));
            float lift = (float) reach.applyAsDouble(at);
            for (Limb l : limbs) {
                l.step(at, DT, pull, spin);
                if (lift > 0 && l == limbs[0]) l.speed.add(new Vector3f(-0.10f, 0.42f, -0.90f).sub(l.way).mul(lift * 9 * DT));
            }
            // no arm goes through her, nor a leg far back
            out(limbs[0], -1);
            out(limbs[1], 1);
            for (int i = 2; i < 4; i++) limbs[i].way.z = Math.min(limbs[i].way.z, 0.42f);
        }
    }

    private static void out(Limb l, int side) {
        if (l.way.x * side > 0.16f) return;
        l.way.x = 0.16f * side;
        l.way.normalize();
        if (l.speed.x * side < 0) l.speed.x = 0;
    }

    /** From the measure of her body as it stands in the scene to that of the model, which has it upside down. */
    private static Vector3f own(Vector3f v) {
        return v.set(v.x, -v.y, -v.z);
    }

    private static void point(ModelPart p, Vector3f way, float twist) {
        float z = Mth.clamp(way.z, -0.97f, 0.97f);
        p.setRotation((float) Math.asin(z), twist, (float) Math.atan2(-way.x, way.y));
    }

    private void pose(HumanoidModel<?> m) {
        point(m.rightArm, limbs[0].way, 0);
        point(m.leftArm, limbs[1].way, 0);
        point(m.rightLeg, limbs[2].way, 0);
        point(m.leftLeg, limbs[3].way, 0);
        Vector3f h = limbs[4].way;
        m.head.setRotation((float) Math.asin(-Mth.clamp(h.z, -0.75f, 0.75f)), found || water ? aside : 1.15f * Math.signum(aside), (float) Math.atan2(h.x, -h.y));
        m.hat.copyFrom(m.head);
        if (eyes) {
            // as ever in the game she sees her hands and no more
            m.setAllVisible(false);
            m.rightArm.visible = m.leftArm.visible = true;
            if (m instanceof net.minecraft.client.model.PlayerModel<?> q) q.rightSleeve.visible = q.leftSleeve.visible = true;
        }
        m.body.setRotation(0, 0, 0);
    }

    /** How far her face is turned to her own side. */
    float aside = 0.18f;
    /** Where the middle of her neck was drawn last, in the measure of the model. */
    private final Matrix4f headAt = new Matrix4f();

    void draw(LocalPlayer p, float s, float partial, PoseStack ps, MultiBufferSource.BufferSource buffers) {
        follow(s);
        Vector3f place = new Vector3f();
        Quaternionf turn = new Quaternionf();
        course.at(s, place, turn);
        float body = p.yBodyRot, bodyO = p.yBodyRotO, head = p.yHeadRot, headO = p.yHeadRotO, x = p.getXRot(), xO = p.xRotO, y = p.getYRot(), yO = p.yRotO;
        p.yBodyRot = p.yBodyRotO = p.yHeadRot = p.yHeadRotO = p.yRotO = 0;
        p.setYRot(0);
        p.setXRot(0);
        p.xRotO = 0;
        var inv = p.getInventory();
        ItemStack main = inv.items.get(inv.selected), off = inv.offhand.get(0), worn = inv.armor.get(EquipmentSlot.HEAD.getIndex());
        inv.items.set(inv.selected, ItemStack.EMPTY);
        inv.offhand.set(0, ItemStack.EMPTY);
        // her hat goes its own way
        inv.armor.set(EquipmentSlot.HEAD.getIndex(), ItemStack.EMPTY);
        ItemStack chest = inv.armor.get(EquipmentSlot.CHEST.getIndex());
        ItemStack legs = inv.armor.get(EquipmentSlot.LEGS.getIndex()), feet = inv.armor.get(EquipmentSlot.FEET.getIndex());
        if (eyes) for (EquipmentSlot e : new EquipmentSlot[]{EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) inv.armor.set(e.getIndex(), ItemStack.EMPTY);
        PoseOverride.Hook before = PoseOverride.hook;
        PoseOverride.hook = (e, m) -> { if (e == p) pose(m); };
        MantleCloth.adrift = water ? new float[]{0.62f, 0.10f, s} : new float[]{0.16f, 0.85f, s};
        ps.pushPose();
        ps.translate(place.x, place.y, place.z);
        ps.mulPose(turn);
        ps.translate(0, -0.95, 0);
        RenderType skin = RenderType.entityTranslucent(p.getSkin().texture());
        try {
            Minecraft.getInstance().getEntityRenderDispatcher().render(p, 0, 0, 0, 0, partial, ps, type -> buffers.getBuffer(shut != null && type == skin ? RenderType.entityTranslucent(shut) : type), LightTexture.FULL_BRIGHT);
            HeadTurn h = new HeadTurn(limbs[4].way, found || water ? aside : 1.15f * Math.signum(aside));
            // as the game's own renderer goes down to the head of the model
            headAt.set(ps.last().pose()).mul(NECK).rotateZ(h.z).rotateY(h.y).rotateX(h.x);
            if (!eyes) hair(buffers.getBuffer(RenderType.entityCutoutNoCull(PLAIN)), s, turn);
            buffers.endBatch();
        } finally {
            PoseOverride.hook = before;
            MantleCloth.adrift = null;
            ps.popPose();
            inv.items.set(inv.selected, main);
            inv.offhand.set(0, off);
            inv.armor.set(EquipmentSlot.HEAD.getIndex(), worn);
            inv.armor.set(EquipmentSlot.CHEST.getIndex(), chest);
            inv.armor.set(EquipmentSlot.LEGS.getIndex(), legs);
            inv.armor.set(EquipmentSlot.FEET.getIndex(), feet);
            p.yBodyRot = body;
            p.yBodyRotO = bodyO;
            p.yHeadRot = head;
            p.yHeadRotO = headO;
            p.setYRot(y);
            p.yRotO = yO;
            p.setXRot(x);
            p.xRotO = xO;
        }
    }

    private record HeadTurn(float x, float y, float z) {
        HeadTurn(Vector3f way, float aside) {
            this((float) Math.asin(-Mth.clamp(way.z, -0.75f, 0.75f)), aside, (float) Math.atan2(way.x, -way.y));
        }
    }

    /** From her feet to her neck, as {@code LivingEntityRenderer} has it. */
    private static final Matrix4f NECK = new Matrix4f().rotateY(Mth.PI).scale(-0.9375f, -0.9375f, 0.9375f).translate(0, -1.501f, 0);

    // ------------------------------------------------------------------------------------------------ her hat

    /**
     * Her hat, worn by nobody. {@code gone} is how long it has been off her head: it lifts away the way of {@code drift}, turning over
     * slowly about itself. Without {@code head} it hangs where the drift is.
     */
    void hat(LocalPlayer p, RemotePlayer wearer, float partial, PoseStack ps, MultiBufferSource.BufferSource buffers, float gone, Vector3f drift, boolean head) {
        ItemStack worn = p.getItemBySlot(EquipmentSlot.HEAD);
        if (worn.isEmpty() || wearer == null) return;
        wearer.getInventory().armor.set(EquipmentSlot.HEAD.getIndex(), worn);
        Vec3 at = p.position();
        wearer.setPos(at);
        wearer.xo = wearer.xOld = at.x;
        wearer.yo = wearer.yOld = at.y;
        wearer.zo = wearer.zOld = at.z;
        PoseOverride.Hook before = PoseOverride.hook;
        PoseOverride.hook = (e, m) -> {
            if (e != wearer) return;
            m.setAllVisible(false);
            for (ModelPart q : new ModelPart[]{m.head, m.hat}) q.setRotation(0, 0, 0);
        };
        // slowly off, then on at one pace
        float way = gone <= 0 ? 0 : gone * gone / (gone + 1.6f);
        Quaternionf turn = new Quaternionf();
        Vector3f middle = new Vector3f(drift);
        if (head) {
            Matrix4f feet = new Matrix4f(headAt).mul(new Matrix4f(NECK).invert());
            feet.getNormalizedRotation(turn);
            middle.mul(way).add(feet.transformPosition(new Vector3f(0, 1.85f, 0)));
        }
        turn.premul(new Quaternionf().rotateAxis(0.34f * way, new Vector3f(0.35f, 0.45f, 0.85f).normalize()));
        ps.pushPose();
        ps.translate(middle.x, middle.y, middle.z);
        ps.mulPose(turn);
        ps.translate(0, -1.85, 0);
        try {
            Minecraft.getInstance().getEntityRenderDispatcher().render(wearer, 0, 0, 0, 0, partial, ps, buffers, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
        } finally {
            PoseOverride.hook = before;
            ps.popPose();
        }
    }

    // ------------------------------------------------------------------------------------------------ her hair

    /** Her hair as the game would have it: strips of one dot's breadth side by side, that go together like one cloth, each end a little later. */
    private void hair(VertexConsumer vc, float s, Quaternionf turn) {
        if (HAIR.isEmpty()) return;
        Vector3f pull = new Vector3f(0, water ? 1 : -1, 0), middle = headAt.transformPosition(new Vector3f(0, -4 / 16f, 0));
        for (int i = 0; i < 26; i++) {
            float k = DropAir.hash(i * 2.9f + 8), side = i < 16 ? (i % 8 - 3.5f) / 3.5f : i < 21 ? -1.2f : 1.2f;
            // two rows down the back of her head, and a few at either side of it
            Vector3f root = i < 16 ? new Vector3f(-3.5f + i % 8, i < 8 ? -0.6f : -6.4f, 3.6f) : new Vector3f(3.6f * Math.signum(side), -1.0f - 0.2f * k, 3.2f - (i - 16) % 5);
            headAt.transformPosition(root.div(16));
            Vector3f out = new Vector3f(root).sub(middle).normalize(), at = new Vector3f(root), was = new Vector3f(out);
            int n = 3 + (int) (2.99f * k), rgb = HAIR.get(i % HAIR.size());
            for (int j = 0; j < n; j++) {
                float u = (j + 1) / 5f, late = s - 0.24f * j - 0.10f * side;
                Vector3f way = new Vector3f(out).mul(water ? 1.0f - 0.25f * u : 0.6f * (1 - u)).add(new Vector3f(pull).mul(water ? 0.50f * u : 0.5f + 0.8f * u));
                way.add(0.30f * u * Mth.sin(late * 1.0f + 0.5f * side), 0.20f * u * Mth.sin(late * 0.8f + 0.6f * side + 1.7f), 0.30f * u * Mth.cos(late * 0.9f + 0.5f * side));
                way.normalize().lerp(was, 0.3f).normalize();
                block(vc, at, way, headAt, (j == n - 1 ? 0.72f : 1.02f) / 16, 1.9f / 16, scaled(rgb, 1 - 0.09f * ((i * 5 + j) % 3)));
                at.add(new Vector3f(way).mul(1.75f / 16));
                was.set(way);
            }
        }
    }

    /** One long small block from there that way. */
    private static void block(VertexConsumer vc, Vector3f from, Vector3f way, Matrix4f head, float w, float l, int rgb) {
        Vector3f side = head.transformDirection(new Vector3f(1, 0, 0)).normalize();
        side.sub(new Vector3f(way).mul(side.dot(way)));
        if (side.lengthSquared() < 1e-4f) side.set(0, 1, 0).cross(way);
        side.normalize().mul(w / 2);
        Vector3f deep = new Vector3f(way).cross(side).normalize().mul(w / 2), to = new Vector3f(from).add(new Vector3f(way).mul(l));
        Vector3f[] c = new Vector3f[8];
        for (int i = 0; i < 8; i++) c[i] = new Vector3f(i < 4 ? from : to).add(new Vector3f(side).mul((i & 3) == 1 || (i & 3) == 2 ? 1 : -1)).add(new Vector3f(deep).mul((i & 3) > 1 ? 1 : -1));
        PoseStack.Pose flat = new PoseStack().last();
        Vector3f[] n = {new Vector3f(deep).negate(), side, deep, new Vector3f(side).negate(), new Vector3f(way).negate(), way};
        int[][] f = {{0, 1, 5, 4}, {1, 2, 6, 5}, {2, 3, 7, 6}, {3, 0, 4, 7}, {3, 2, 1, 0}, {4, 5, 6, 7}};
        for (int i = 0; i < 6; i++) {
            Vector3f q = new Vector3f(n[i]).normalize();
            for (int v : f[i]) vc.addVertex(flat, c[v].x, c[v].y, c[v].z).setColor(0xFF000000 | rgb).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(q.x, q.y, q.z);
        }
    }

    // ------------------------------------------------------------------------------------------------ her lids

    private static ResourceLocation shut;
    /** Whether her eyes were found and are shut; if not, her face is turned away. */
    private static boolean found;
    private static final List<Integer> HAIR = new ArrayList<>();

    static void forget() {
        if (shut != null) Minecraft.getInstance().getTextureManager().release(shut);
        shut = null;
    }

    /** Her own skin with the lids down, and what colours her hair has; without any hair there is none to drift. */
    static void shutEyes(LocalPlayer p) {
        HAIR.clear();
        shut = null;
        found = false;
        try {
            Minecraft mc = Minecraft.getInstance();
            mc.getTextureManager().getTexture(p.getSkin().texture()).bind();
            int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH), h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            if (w < 64 || h < 32 || w > 1024) return;
            NativeImage face = new NativeImage(w, h, false);
            RenderSystem.bindTexture(mc.getTextureManager().getTexture(p.getSkin().texture()).getId());
            face.downloadTexture(0, false);
            int k = w / 64;
            // the skin's own colour: the middle one of the lower half of the face
            List<Integer> low = new ArrayList<>();
            for (int x = 1; x < 7; x++) for (int y = 4; y < 7; y++) low.add(face.getPixelRGBA((8 + x) * k, (8 + y) * k));
            low.sort(java.util.Comparator.comparingInt(DropBody::bright));
            int own = low.get(low.size() * 3 / 5);
            // the eyes: two places on either side in the third to sixth row that are not of that colour, the lowest such row
            int row = -1;
            for (int y = 3; y <= 5; y++) if (apart(face, 9, y, own, k) + apart(face, 10, y, own, k) > 90 && apart(face, 13, y, own, k) + apart(face, 14, y, own, k) > 90) row = y;
            if (row > 0) {
                found = true;
                // plain lids on the skin's own dots: nothing is drawn on them
                int lid = scaled(own, 0.90f);
                for (int x : new int[]{9, 10, 13, 14}) {
                    dot(face, x, 8 + row, lid, k);
                    if (row > 3 && apart(face, x, row - 1, own, k) > 60 && bright(face.getPixelRGBA(x * k, (7 + row) * k)) > bright(own) * 0.55f) dot(face, x, 7 + row, lid, k);
                }
            }
            for (int x = 8; x < 16; x += 2) for (int y = 0; y < 8; y += 2) {
                int over = face.getPixelRGBA((x + 32) * k, y * k), c = (over >>> 24) > 128 ? over : face.getPixelRGBA(x * k, y * k);
                HAIR.add((c & 255) << 16 | c & 0xFF00 | c >> 16 & 255);
            }
            int mean = face.getPixelRGBA(11 * k, 3 * k);
            if (far(mean, own) < 36) HAIR.clear();
            shut = mc.getTextureManager().register("witchsatelier_shut_eyes", new DynamicTexture(face));
        } catch (RuntimeException e) {
            com.fimkov.witchsatelier.WitchsAtelier.LOGGER.warn("her eyes stay open", e);
        }
    }

    private static int bright(int c) {
        return (c & 255) + (c >> 8 & 255) + (c >> 16 & 255);
    }

    private static int far(int a, int b) {
        return Math.abs((a & 255) - (b & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255)) + Math.abs((a >> 16 & 255) - (b >> 16 & 255));
    }

    private static int apart(NativeImage i, int x, int row, int own, int k) {
        return far(i.getPixelRGBA(x * k, (8 + row) * k), own);
    }

    private static int scaled(int c, float f) {
        return 0xFF000000 | (int) ((c >> 16 & 255) * f) << 16 | (int) ((c >> 8 & 255) * f) << 8 | (int) ((c & 255) * f);
    }

    private static void dot(NativeImage i, int x, int y, int c, int k) {
        for (int a = 0; a < k; a++) for (int b = 0; b < k; b++) i.setPixelRGBA(x * k + a, y * k + b, c);
    }
}
