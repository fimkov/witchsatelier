package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.model.MantleModels.Shape;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

/** The models of the people of Kalhn, built from {@link TownsfolkData}: a body, a hat and a cloak for each. */
public final class Townsfolk {
    private Townsfolk() {}

    private static final TownsfolkData.Person[] ALL = TownsfolkData.ALL;

    public static int count() { return ALL.length; }

    public static float scale(int look) { return ALL[look].scale(); }

    public static Shape cloakShape(int look) { return ALL[look].cloak(); }

    /** A texture of theirs: "" the body, "_hat", "_cloak". */
    public static ResourceLocation texture(int look, String of) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/townsfolk/" + ALL[look].id() + of + ".png");
    }

    public static ModelPart body(int look) {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        for (TownsfolkData.Part p : ALL[look].parts()) put(root.getChild(p.parent()), p);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    public static ModelPart cloak(int look) { return MantleModels.build(ALL[look].cloak()).bakeRoot(); }

    /** The hat, a chain of storeys as {@link HatSway} moves them, its cuff round the forehead. */
    public static ModelPart hat(int look) {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
        PartDefinition root = mesh.getRoot();
        for (String s : new String[]{"hat", "body", "right_arm", "left_arm", "right_leg", "left_leg"}) root.addOrReplaceChild(s, CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition on = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO)
                .addOrReplaceChild("hat_root", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -7.4f, 0.2f, -0.06f, 0, 0)), tip = on;
        TownsfolkData.Tier[] tiers = ALL[look].hat();
        for (int i = 0; i < tiers.length; i++) {
            TownsfolkData.Tier t = tiers[i];
            tip = tip.addOrReplaceChild("crown_" + i, CubeListBuilder.create().texOffs(t.u(), t.v()).addBox(-t.w() / 2, -t.h(), -t.w() / 2, t.w(), t.h(), t.w()),
                    PartPose.offsetAndRotation(0, i == 0 ? -0.8f : -tiers[i - 1].h() + 0.05f, 0, t.rx(), 0, t.rz()));
        }
        for (TownsfolkData.Part p : ALL[look].hatParts()) put(p.parent().equals("tip") ? tip : on, p);
        return LayerDefinition.create(mesh, 128, 64).bakeRoot();
    }

    private static void put(PartDefinition to, TownsfolkData.Part p) {
        to.addOrReplaceChild(p.name(), CubeListBuilder.create().texOffs(p.u(), p.v()).addBox(p.x(), p.y(), p.z(), p.w(), p.h(), p.d()),
                PartPose.offsetAndRotation(p.px(), p.py(), p.pz(), p.rx(), p.ry(), p.rz()));
    }
}
