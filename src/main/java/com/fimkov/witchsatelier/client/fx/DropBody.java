package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.PoseOverride;
import com.fimkov.witchsatelier.client.model.MantleCloth;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * She of {@link DropScene}: her own model in all she wears, that nothing holds. Her body goes the slow way the scene gives it; her
 * head, arms and legs hang off it on soft springs, are left behind when it turns, and are drawn down by their weight.
 */
final class DropBody {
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
    private final Limb[] limbs;
    /** From when on it is, and how far it has been followed. */
    private float at = Float.NaN;

    DropBody(Course course) {
        this.course = course;
        // both arms, both legs, and the head as the way its crown points
        limbs = new Limb[]{new Limb(-0.84f, 0.50f, 0.10f, 3.2f, 0.9f, 1), new Limb(0.72f, 0.68f, 0.10f, 3.2f, 0.9f, 2), new Limb(-0.16f, 0.98f, 0.0f, 5.5f, 0.6f, 3), new Limb(0.10f, 0.98f, -0.06f, 5.5f, 0.9f, 4), new Limb(0.14f, -1, 0.02f, 6.0f, 0.4f, 5)};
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
            Vector3f pull = own(new Vector3f(0, -1, 0).rotate(new Quaternionf(a).invert()));
            for (Limb l : limbs) l.step(at, DT, pull, spin);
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
        m.head.setRotation((float) Math.asin(-Mth.clamp(h.z, -0.75f, 0.75f)), found ? ASIDE : 1.15f, (float) Math.atan2(h.x, -h.y));
        m.hat.copyFrom(m.head);
        m.body.setRotation(0, 0, 0);
    }

    /** The middle of her face as she was drawn last, in the measure of the {@link PoseStack} that came in. */
    final Vector3f face = new Vector3f();

    /** How far her face is turned to her own side. */
    private static final float ASIDE = 0.18f;

    void draw(LocalPlayer p, float s, float partial, PoseStack ps, MultiBufferSource.BufferSource buffers, int light) {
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
        ItemStack main = inv.items.get(inv.selected), off = inv.offhand.get(0);
        inv.items.set(inv.selected, ItemStack.EMPTY);
        inv.offhand.set(0, ItemStack.EMPTY);
        PoseOverride.Hook before = PoseOverride.hook;
        PoseOverride.hook = (e, m) -> { if (e == p) pose(m); };
        MantleCloth.adrift = new float[]{0.50f, 0.40f, s};
        ps.pushPose();
        ps.translate(place.x, place.y, place.z);
        ps.mulPose(turn);
        ps.translate(0, -0.95, 0);
        RenderType skin = RenderType.entityTranslucent(p.getSkin().texture());
        try {
            Minecraft.getInstance().getEntityRenderDispatcher().render(p, 0, 0, 0, 0, partial, ps, type -> buffers.getBuffer(shut != null && type == skin ? RenderType.entityTranslucent(shut) : type), light);
            buffers.endBatch();
            Vector3f h = limbs[4].way;
            // as the game's own renderer goes down to the head of the model
            new Matrix4f(ps.last().pose()).rotateY(Mth.PI).scale(-0.9375f, -0.9375f, 0.9375f).translate(0, -1.501f, 0)
                    .rotateZYX((float) Math.atan2(h.x, -h.y), found ? ASIDE : 1.15f, (float) Math.asin(-Mth.clamp(h.z, -0.75f, 0.75f))).transformPosition(face.set(0, -3 / 16f, -4.3f / 16));
        } finally {
            PoseOverride.hook = before;
            MantleCloth.adrift = null;
            ps.popPose();
            inv.items.set(inv.selected, main);
            inv.offhand.set(0, off);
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

    // ------------------------------------------------------------------------------------------------ her lids

    private static ResourceLocation shut;
    /** Whether her eyes were found and are shut; if not, her face is turned away. */
    private static boolean found;

    static void forget() {
        if (shut != null) Minecraft.getInstance().getTextureManager().release(shut);
        shut = null;
    }

    /** Her own skin with the lids down, if one can tell where they are. */
    static void shutEyes(LocalPlayer p) {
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
