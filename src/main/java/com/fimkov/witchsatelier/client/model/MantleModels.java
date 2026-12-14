package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.item.attire.WitchAttireItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

import java.util.HashMap;
import java.util.Map;

/**
 * The cloth mantles (Wingcloak, Brimhat Mantle, Mirror Mantle). Each is a few rings of cloth columns hung round the
 * shoulders, every column a chain of flat panels that {@link MantleCloth} swings on springs, plus rigid parts (hood,
 * scarf, clasp, collar). Three looks of each; {@link WitchAttireItem#mantleLook} picks which one is worn.
 * The shapes and their textures come from one generator (MantleData).
 */
public final class MantleModels {
    private MantleModels() {}

    /** One column: where its top hangs, which way its outer face looks, how far it flares, and its panels' widths. */
    public record Col(float x, float z, float theta, float flare, float fx, float fan, int kind, float[] widths, int[] uv) {
        public static final int BACK = 0, SIDE = 1, FRONT = 2;
    }

    /** A ring of columns on one hinge line; resp scales how much it streams, wing groups spread out in a glide. */
    public record Group(float hingeY, float[] lengths, float thick, float resp, boolean collide, boolean wing, Col[] cols) {}

    /** A stiff box on the body (0), the head (1) or the hood's pivot (2). */
    public record Rigid(String name, int parent, float x, float y, float z, float w, float h, float d, int u, int v) {}

    public record Shape(String tex, int tw, int th, Group[] groups, Rigid[] rigids, float[] hood) {
        boolean hasCowl() {
            for (Rigid r : rigids) if (r.parent == 1) return true;
            return false;
        }
    }

    static Shape shape(WitchAttireItem.Style style, int look) {
        int k = Math.max(1, Math.min(3, look));
        return switch (style) {
            case WINGCLOAK -> k == 1 ? MantleData.WINGCLOAK_1 : k == 2 ? MantleData.WINGCLOAK_2 : MantleData.WINGCLOAK_3;
            case BRIMHAT_MANTLE -> k == 1 ? MantleData.BRIMHAT_MANTLE_1 : k == 2 ? MantleData.BRIMHAT_MANTLE_2 : MantleData.BRIMHAT_MANTLE_3;
            default -> k == 1 ? MantleData.MIRROR_MANTLE_1 : k == 2 ? MantleData.MIRROR_MANTLE_2 : MantleData.MIRROR_MANTLE_3;
        };
    }

    private static final Shape[] ALL = {MantleData.WINGCLOAK_1, MantleData.WINGCLOAK_2, MantleData.WINGCLOAK_3,
            MantleData.BRIMHAT_MANTLE_1, MantleData.BRIMHAT_MANTLE_2, MantleData.BRIMHAT_MANTLE_3,
            MantleData.MIRROR_MANTLE_1, MantleData.MIRROR_MANTLE_2, MantleData.MIRROR_MANTLE_3};

    static ModelLayerLocation layer(Shape s) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "mantle_" + s.tex), "main");
    }

    static String panel(int g, int c, int r) {
        return "m" + g + "_" + c + "_" + r;
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        for (Shape s : ALL) e.registerLayerDefinition(layer(s), () -> build(s));
    }

    static LayerDefinition build(Shape s) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offset(-5, 2, 0));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offset(5, 2, 0));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-1.9f, 12, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(1.9f, 12, 0));
        for (int g = 0; g < s.groups.length; g++) {
            Group gr = s.groups[g];
            for (int c = 0; c < gr.cols.length; c++) {
                Col col = gr.cols[c];
                for (int r = 0; r < col.widths.length; r++) {
                    float w = col.widths[r], l = gr.lengths[r], t = gr.thick;
                    body.addOrReplaceChild(panel(g, c, r), CubeListBuilder.create().texOffs(col.uv[r * 2], col.uv[r * 2 + 1])
                            .addBox(-w / 2, 0, -t / 2, w, l, t), PartPose.offset(col.x, gr.hingeY, col.z));
                }
            }
        }
        PartDefinition hood = s.hood == null ? null
                : body.addOrReplaceChild("hood", CubeListBuilder.create(), PartPose.offset(s.hood[0], s.hood[1], s.hood[2]));
        for (Rigid r : s.rigids) {
            PartDefinition parent = r.parent == 1 ? head : r.parent == 2 ? hood : body;
            parent.addOrReplaceChild(r.name, CubeListBuilder.create().texOffs(r.u, r.v).addBox(r.x, r.y, r.z, r.w, r.h, r.d), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, s.tw, s.th);
    }

    /** The client side of a mantle item: the cloth model of the look worn now, moved by {@link MantleCloth}. */
    public static IClientItemExtensions extension() {
        return new IClientItemExtensions() {
            private final Map<Shape, HumanoidModel<?>> models = new HashMap<>();

            private Shape of(ItemStack stack) {
                return shape(((WitchAttireItem) stack.getItem()).style, WitchAttireItem.mantleLook);
            }

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                return models.computeIfAbsent(of(stack), s -> new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(layer(s))));
            }

            @Override
            public void setupModelAnimations(LivingEntity entity, ItemStack stack, EquipmentSlot slot, Model m, float limbSwing,
                                             float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                if (m instanceof HumanoidModel<?> hm) MantleCloth.apply(hm, of(stack), entity, limbSwing, limbSwingAmount, partialTick, ageInTicks);
            }
        };
    }
}
