package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.client.model.MantleModels.Col;
import com.fimkov.witchsatelier.client.model.MantleModels.Group;
import com.fimkov.witchsatelier.client.model.MantleModels.Shape;
import com.fimkov.witchsatelier.entity.TownLook;
import com.fimkov.witchsatelier.item.attire.Sewn;
import com.fimkov.witchsatelier.item.attire.SewnItem;
import com.fimkov.witchsatelier.platform.ItemLook;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the tailor's table sews, as it is drawn: the hats and the cloaks of the people of Kalhn ({@link Townsfolk}), dyed as the wearer
 * chose and higher or longer by whole pixels, worn and as an item.
 */
public final class SewnLook {
    private SewnLook() {}

    private static final int MOST = 200;
    private static final LinkedHashMap<Sewn, ResourceLocation> DYED = new LinkedHashMap<>(64, 0.75f, true);
    private static final Map<String, HumanoidModel<?>> WORN = new HashMap<>();
    private static final Map<String, Shape> SHAPES = new HashMap<>();
    private static final Map<String, Still> STILL = new HashMap<>();

    static void forget() {
        DYED.values().forEach(Minecraft.getInstance().getTextureManager()::release);
        DYED.clear();
    }

    /** What of a look decides its shape. */
    private static String shapeOf(Sewn l) { return l.cut() + l.size() + l.tip(); }

    public static ResourceLocation texture(Sewn look) {
        Sewn l = look.withSize(0);
        ResourceLocation t = DYED.get(l);
        if (t != null) return t;
        if (DYED.size() >= MOST) {
            var it = DYED.entrySet().iterator();
            Minecraft.getInstance().getTextureManager().release(it.next().getValue());
            it.remove();
        }
        int[] c = new int[TownLook.COLOURS];
        int second = rgb(l, 1), third = rgb(l, 2);
        c[TownLook.CLOAK] = rgb(l, 0);
        c[TownLook.METAL] = 0xB4BABF;
        c[TownLook.CUFF] = 0xEBDECF;
        c[TownLook.LINE] = 0x553F46;
        if (l.cloak()) {
            c[TownLook.CAPE] = second;
            c[TownLook.TRIM] = third;
            // the bow of a cape is of its collar's colour, the stone on a robe is a stone
            c[TownLook.ACCENT] = l.cut().equals("robe") || l.cut().equals("ragged") ? 0x6E8FA0 : second;
            t = Townsfolk.sew(c, List.of("cloak_" + l.cut() + "_" + l.pattern()), new TownsfolkData.Part[0]);
        } else {
            c[TownLook.TRIM] = c[TownLook.ACCENT] = second;
            c[TownLook.TIP] = third;
            List<TownsfolkData.Part> tips = new ArrayList<>();
            for (TownsfolkData.Part p : Townsfolk.hatOf(l.cut()).parts()) if (p.name().startsWith("tip_")) tips.add(p);
            t = Townsfolk.sew(c, List.of("hat_" + l.cut() + "_" + l.pattern()), tips.toArray(new TownsfolkData.Part[0]));
        }
        DYED.put(l, t);
        return t;
    }

    private static int rgb(Sewn l, int part) { return l.dye(part).getTextureDiffuseColor() & 0xFFFFFF; }

    // ------------------------------------------------------------------------------------------------ the models

    private static HumanoidModel<?> make(Sewn l) {
        if (l.cloak()) return new HumanoidModel<>(MantleModels.build(shape(l)).bakeRoot());
        TownsfolkData.Hat h = Townsfolk.hatOf(l.cut());
        return new HumanoidModel<>(Townsfolk.hat(new TownsfolkData.Hat(h.name(), high(h.tiers(), l.size()), h.parts()), l.tip()));
    }

    static HumanoidModel<?> worn(Sewn l) { return WORN.computeIfAbsent(shapeOf(l), k -> make(l)); }

    /** The head with a hat on it that nothing moves. */
    public static ModelPart head(ItemStack hat) { return still(SewnItem.of(hat)).model.head; }

    /** So many storeys more, each a second one of one that is there, or so many fewer; the whole hat bends as it did. */
    private static TownsfolkData.Tier[] high(TownsfolkData.Tier[] of, int more) {
        int[] times = new int[of.length];
        java.util.Arrays.fill(times, 1);
        for (int i = 2, left = Math.abs(more); left > 0; left--) {
            times[i] += Integer.signum(more);
            i = i + 2 < of.length - 1 ? i + 2 : more > 0 ? 3 : 1;
        }
        List<TownsfolkData.Tier> out = new ArrayList<>();
        float rx = 0, rz = 0;
        for (int i = 0; i < of.length; i++) {
            TownsfolkData.Tier t = of[i];
            rx += t.rx();
            rz += t.rz();
            for (int k = 0; k < times[i]; k++) out.add(new TownsfolkData.Tier(t.w(), t.h(), rx / times[i], rz / times[i], t.u(), t.v()));
            if (times[i] > 0) rx = rz = 0;
        }
        return out.toArray(new TownsfolkData.Tier[0]);
    }

    /** A fold of a cloak is so many pixels long. */
    private static final int FOLD = 2;

    static Shape shape(Sewn l) {
        return SHAPES.computeIfAbsent(l.cut() + l.size(), k -> {
            Shape s = Townsfolk.cloakShape(l.cut());
            if (l.size() == 0) return s;
            Group[] g = s.groups().clone();
            for (int i = 0; i < g.length; i++) if (g[i].lengths().length > 1) g[i] = longer(g[i], l.size() * FOLD);
            return new Shape(s.tex(), s.tw(), s.th(), g, s.rigids(), s.hood());
        });
    }

    /** Longer above the hem: the row over it is hung in two or three pieces, or all rows but the hem are cut shorter. No pixel is stretched. */
    private static Group longer(Group g, float more) {
        int n = g.lengths().length, last = n - 2;
        float sum = 0;
        for (int r = 0; r <= last; r++) sum += g.lengths()[r];
        // which row each is cut from, where in it and how long
        List<float[]> rows = new ArrayList<>();
        for (int r = 0; r <= last; r++) {
            float len = g.lengths()[r];
            int pieces = more > 0 && r == last ? (int) Math.ceil((len + more) / len) : 1;
            float each = more < 0 ? len * (sum + more) / sum : r == last ? (len + more) / pieces : len;
            for (int p = 0; p < pieces; p++) rows.add(new float[]{r, p == 0 ? 0 : (float) Math.floor(len - each), each});
        }
        rows.add(new float[]{n - 1, 0, g.lengths()[n - 1]});
        float[] lengths = new float[rows.size()];
        for (int i = 0; i < lengths.length; i++) lengths[i] = rows.get(i)[2];
        Col[] cols = new Col[g.cols().length];
        for (int c = 0; c < cols.length; c++) {
            Col o = g.cols()[c];
            float[] widths = new float[lengths.length];
            int[] uv = new int[2 * lengths.length];
            for (int i = 0; i < lengths.length; i++) {
                int r = (int) rows.get(i)[0];
                widths[i] = o.widths()[r];
                uv[2 * i] = o.uv()[2 * r];
                uv[2 * i + 1] = o.uv()[2 * r + 1] + (int) rows.get(i)[1];
            }
            cols[c] = new Col(o.x(), o.z(), o.theta(), o.flare(), o.fx(), o.fan(), o.kind(), widths, uv);
        }
        return new Group(g.hingeY(), lengths, g.thick(), g.resp(), g.collide(), g.wing(), cols);
    }

    // ------------------------------------------------------------------------------------------------ as an item

    /** A piece that nobody wears, and the room it takes as it is shown: left, top, right and bottom, in pixels of the model. */
    private record Still(HumanoidModel<?> model, ModelPart part, float[] box) {}

    private static Still still(Sewn l) {
        return STILL.computeIfAbsent(shapeOf(l), k -> {
            HumanoidModel<?> m = make(l);
            if (l.cloak()) MantleCloth.hang(m, shape(l));
            ModelPart part = l.cloak() ? m.body : m.head;
            float[] box = {99, 99, -99, -99};
            PoseStack ps = new PoseStack();
            turn(ps, l.cloak());
            part.visit(ps, (pose, path, n, cube) -> {
                for (int i = 0; i < 8; i++) {
                    Vector3f v = pose.pose().transformPosition(new Vector3f((i & 1) == 0 ? cube.minX : cube.maxX, (i & 2) == 0 ? cube.minY : cube.maxY, (i & 4) == 0 ? cube.minZ : cube.maxZ).div(16)).mul(16);
                    box[0] = Math.min(box[0], v.x); box[1] = Math.min(box[1], v.y); box[2] = Math.max(box[2], v.x); box[3] = Math.max(box[3], v.y);
                }
            });
            return new Still(m, part, box);
        });
    }

    /** How high the tip of a hat is over the ground on the head of a player, in blocks. */
    public static float top(Sewn hat) { return 0.9375f * (1.5f - still(hat).box[1] / 16); }

    /** A hat is shown a little from the side, a cloak from behind. */
    private static void turn(PoseStack ps, boolean cloak) {
        ps.mulPose(Axis.XP.rotationDegrees(-10));
        ps.mulPose(Axis.YP.rotationDegrees(cloak ? 205 : 28));
    }

    /** Draws a piece about the middle of where the pose is, y down, {@code room} blocks wide and high at most and {@code most} times its size. */
    public static void draw(Sewn l, PoseStack ps, MultiBufferSource buf, float room, float most, int light, int overlay, boolean foil) {
        Still s = still(l);
        float[] b = s.box;
        float k = Math.min(most, room * 16 / Math.max(b[2] - b[0], b[3] - b[1]));
        ps.pushPose();
        ps.scale(k, k, k);
        ps.translate(-(b[0] + b[2]) / 32, -(b[1] + b[3]) / 32, 0);
        turn(ps, l.cloak());
        s.part.render(ps, ItemRenderer.getFoilBufferDirect(buf, RenderType.entityCutoutNoCull(texture(l)), true, foil), light, overlay);
        ps.popPose();
    }

    public static ItemLook look() {
        return new ItemLook() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new BlockEntityWithoutLevelRenderer(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels()) {
                    @Override
                    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
                        ps.pushPose();
                        ps.translate(0.5, 0.5, 0.5);
                        ps.scale(1, -1, -1);
                        draw(SewnItem.of(stack), ps, buf, 1, 9, light, overlay, stack.hasFoil());
                        ps.popPose();
                    }
                };
                return renderer;
            }

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) { return worn(SewnItem.of(stack)); }

            @Override
            public void setupModelAnimations(LivingEntity entity, ItemStack stack, EquipmentSlot slot, Model m, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                if (!(m instanceof HumanoidModel<?> hm)) return;
                Sewn l = SewnItem.of(stack);
                if (l.cloak()) MantleCloth.apply(hm, shape(l), entity, limbSwing, limbSwingAmount, partialTick, ageInTicks, true);
                else HatSway.apply(hm, entity, partialTick, ageInTicks, 0, 0.3f);
            }
        };
    }
}
