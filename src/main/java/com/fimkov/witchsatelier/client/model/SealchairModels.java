package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

/**
 * The sealchair's looks, written by tools/sealchair_gen.py together with their textures: a cottage chair in honey oak
 * with a rose cushion and cloven hooves, a walnut spindle-back on black goat hooves, and a stout painted hearth chair
 * on pony hooves. Each has a body (the seat), a back hinged at the seat's rear edge, and four legs of a thigh, a shin
 * and a hoof, so the walk can bend them at the knee.
 */
public final class SealchairModels {
    private SealchairModels() {}

    public static final String[] NAMES = {"cottage", "spindle", "hearth"};
    public static final ModelLayerLocation[] LAYERS = new ModelLayerLocation[NAMES.length];
    public static final ResourceLocation[] TEXTURES = {tex("sealchair"), tex("sealchair_spindle"), tex("sealchair_hearth")};

    static {
        for (int i = 0; i < NAMES.length; i++)
            LAYERS[i] = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "sealchair"), NAMES[i]);
    }

    public static LayerDefinition layer(int look) {
        return switch (look) {
            case 1 -> spindle();
            case 2 -> hearth();
            default -> cottage();
        };
    }


    public static LayerDefinition cottage() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-6f, -2f, -6f, 12, 2, 12).texOffs(0, 14).addBox(-5f, -3f, -5.5f, 10, 1, 9).texOffs(38, 14).addBox(-5.5f, 0f, -5.5f, 11, 1, 1).texOffs(38, 14).addBox(-5.5f, 0f, 4.5f, 11, 1, 1).texOffs(0, 24).addBox(4.5f, 0f, -4.5f, 1, 1, 9).texOffs(0, 24).addBox(-5.5f, 0f, -4.5f, 1, 1, 9),
                PartPose.offsetAndRotation(0f, 13f, 0f, 0f, 0f, 0f));
        PartDefinition back = body.addOrReplaceChild("back", CubeListBuilder.create().texOffs(20, 24).addBox(4f, -15f, -1f, 2, 15, 2).texOffs(20, 24).addBox(-6f, -15f, -1f, 2, 15, 2).texOffs(28, 24).addBox(-4f, -14f, -0.5f, 8, 3, 1).texOffs(46, 24).addBox(-2f, -15f, -0.5f, 4, 1, 1).texOffs(0, 41).addBox(-4f, -6f, -0.5f, 8, 1, 1).texOffs(18, 41).addBox(-1.5f, -11f, -0.5f, 3, 5, 1).texOffs(26, 41).addBox(4.5f, -16f, -0.5f, 1, 1, 1).texOffs(26, 41).addBox(-5.5f, -16f, -0.5f, 1, 1, 1),
                PartPose.offsetAndRotation(0f, -2f, 5f, -0.1f, 0f, 0f));
        PartDefinition leg_fl = body.addOrReplaceChild("leg_fl", CubeListBuilder.create().texOffs(30, 41).addBox(-1f, 0f, -1f, 2, 5, 2),
                PartPose.offsetAndRotation(4.5f, 0f, -4.5f, 0f, 0f, 0f));
        PartDefinition shin_fl = leg_fl.addOrReplaceChild("shin_fl", CubeListBuilder.create().texOffs(38, 41).addBox(-1f, 0f, -1f, 2, 4, 2).texOffs(46, 41).addBox(-1.5f, 4f, -1.5f, 3, 2, 3),
                PartPose.offsetAndRotation(0f, 5f, 0f, 0f, 0f, 0f));
        PartDefinition leg_fr = body.addOrReplaceChild("leg_fr", CubeListBuilder.create().texOffs(30, 41).addBox(-1f, 0f, -1f, 2, 5, 2),
                PartPose.offsetAndRotation(-4.5f, 0f, -4.5f, 0f, 0f, 0f));
        PartDefinition shin_fr = leg_fr.addOrReplaceChild("shin_fr", CubeListBuilder.create().texOffs(38, 41).addBox(-1f, 0f, -1f, 2, 4, 2).texOffs(46, 41).addBox(-1.5f, 4f, -1.5f, 3, 2, 3),
                PartPose.offsetAndRotation(0f, 5f, 0f, 0f, 0f, 0f));
        PartDefinition leg_bl = body.addOrReplaceChild("leg_bl", CubeListBuilder.create().texOffs(30, 41).addBox(-1f, 0f, -1f, 2, 5, 2),
                PartPose.offsetAndRotation(4.5f, 0f, 4.5f, 0f, 0f, 0f));
        PartDefinition shin_bl = leg_bl.addOrReplaceChild("shin_bl", CubeListBuilder.create().texOffs(38, 41).addBox(-1f, 0f, -1f, 2, 4, 2).texOffs(46, 41).addBox(-1.5f, 4f, -1.5f, 3, 2, 3),
                PartPose.offsetAndRotation(0f, 5f, 0f, 0f, 0f, 0f));
        PartDefinition leg_br = body.addOrReplaceChild("leg_br", CubeListBuilder.create().texOffs(30, 41).addBox(-1f, 0f, -1f, 2, 5, 2),
                PartPose.offsetAndRotation(-4.5f, 0f, 4.5f, 0f, 0f, 0f));
        PartDefinition shin_br = leg_br.addOrReplaceChild("shin_br", CubeListBuilder.create().texOffs(38, 41).addBox(-1f, 0f, -1f, 2, 4, 2).texOffs(46, 41).addBox(-1.5f, 4f, -1.5f, 3, 2, 3),
                PartPose.offsetAndRotation(0f, 5f, 0f, 0f, 0f, 0f));
        return LayerDefinition.create(mesh, 64, 64);
    }

    public static LayerDefinition spindle() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-6f, -2f, -6f, 12, 2, 12).texOffs(0, 14).addBox(-5f, -2f, -7f, 10, 2, 1),
                PartPose.offsetAndRotation(0f, 13f, 0f, 0f, 0f, 0f));
        PartDefinition back = body.addOrReplaceChild("back", CubeListBuilder.create().texOffs(22, 14).addBox(-6f, -15f, -0.5f, 12, 2, 1).texOffs(48, 14).addBox(6f, -16f, -0.5f, 1, 2, 1).texOffs(48, 14).addBox(-7f, -16f, -0.5f, 1, 2, 1).texOffs(52, 14).addBox(-5f, -13f, 0f, 1, 13, 1).texOffs(52, 14).addBox(-2.75f, -13f, 0f, 1, 13, 1).texOffs(52, 14).addBox(-0.5f, -13f, 0f, 1, 13, 1).texOffs(52, 14).addBox(1.75f, -13f, 0f, 1, 13, 1).texOffs(52, 14).addBox(4f, -13f, 0f, 1, 13, 1),
                PartPose.offsetAndRotation(0f, -2f, 4.5f, -0.14f, 0f, 0f));
        PartDefinition leg_fl = body.addOrReplaceChild("leg_fl", CubeListBuilder.create().texOffs(56, 14).addBox(-1f, 0f, -1f, 2, 6, 2),
                PartPose.offsetAndRotation(4.5f, 0f, -4.5f, -0.07f, 0f, -0.09f));
        PartDefinition shin_fl = leg_fl.addOrReplaceChild("shin_fl", CubeListBuilder.create().texOffs(0, 28).addBox(-1f, 0f, -1f, 2, 3, 2).texOffs(8, 28).addBox(-1.5f, 3f, -1.5f, 3, 2, 3),
                PartPose.offsetAndRotation(0f, 6f, 0f, 0f, 0f, 0f));
        PartDefinition leg_fr = body.addOrReplaceChild("leg_fr", CubeListBuilder.create().texOffs(56, 14).addBox(-1f, 0f, -1f, 2, 6, 2),
                PartPose.offsetAndRotation(-4.5f, 0f, -4.5f, -0.07f, 0f, 0.09f));
        PartDefinition shin_fr = leg_fr.addOrReplaceChild("shin_fr", CubeListBuilder.create().texOffs(0, 28).addBox(-1f, 0f, -1f, 2, 3, 2).texOffs(8, 28).addBox(-1.5f, 3f, -1.5f, 3, 2, 3),
                PartPose.offsetAndRotation(0f, 6f, 0f, 0f, 0f, 0f));
        PartDefinition leg_bl = body.addOrReplaceChild("leg_bl", CubeListBuilder.create().texOffs(56, 14).addBox(-1f, 0f, -1f, 2, 6, 2),
                PartPose.offsetAndRotation(4.5f, 0f, 4.5f, 0.07f, 0f, -0.09f));
        PartDefinition shin_bl = leg_bl.addOrReplaceChild("shin_bl", CubeListBuilder.create().texOffs(0, 28).addBox(-1f, 0f, -1f, 2, 3, 2).texOffs(8, 28).addBox(-1.5f, 3f, -1.5f, 3, 2, 3),
                PartPose.offsetAndRotation(0f, 6f, 0f, 0f, 0f, 0f));
        PartDefinition leg_br = body.addOrReplaceChild("leg_br", CubeListBuilder.create().texOffs(56, 14).addBox(-1f, 0f, -1f, 2, 6, 2),
                PartPose.offsetAndRotation(-4.5f, 0f, 4.5f, 0.07f, 0f, 0.09f));
        PartDefinition shin_br = leg_br.addOrReplaceChild("shin_br", CubeListBuilder.create().texOffs(0, 28).addBox(-1f, 0f, -1f, 2, 3, 2).texOffs(8, 28).addBox(-1.5f, 3f, -1.5f, 3, 2, 3),
                PartPose.offsetAndRotation(0f, 6f, 0f, 0f, 0f, 0f));
        return LayerDefinition.create(mesh, 64, 64);
    }

    public static LayerDefinition hearth() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-6.5f, -3f, -6.5f, 13, 3, 13),
                PartPose.offsetAndRotation(0f, 14f, 0f, 0f, 0f, 0f));
        PartDefinition back = body.addOrReplaceChild("back", CubeListBuilder.create().texOffs(0, 16).addBox(-6f, -9f, -1f, 12, 9, 2).texOffs(28, 16).addBox(-6.5f, -10f, -1.5f, 13, 1, 3),
                PartPose.offsetAndRotation(0f, -3f, 5f, -0.08f, 0f, 0f));
        PartDefinition leg_fl = body.addOrReplaceChild("leg_fl", CubeListBuilder.create().texOffs(0, 27).addBox(-1.5f, 0f, -1.5f, 3, 4, 3),
                PartPose.offsetAndRotation(4.5f, 0f, -4.5f, 0f, 0f, 0f));
        PartDefinition shin_fl = leg_fl.addOrReplaceChild("shin_fl", CubeListBuilder.create().texOffs(12, 27).addBox(-1.5f, 0f, -1.5f, 3, 3, 3).texOffs(24, 27).addBox(-2f, 3f, -2f, 4, 3, 4),
                PartPose.offsetAndRotation(0f, 4f, 0f, 0f, 0f, 0f));
        PartDefinition leg_fr = body.addOrReplaceChild("leg_fr", CubeListBuilder.create().texOffs(0, 27).addBox(-1.5f, 0f, -1.5f, 3, 4, 3),
                PartPose.offsetAndRotation(-4.5f, 0f, -4.5f, 0f, 0f, 0f));
        PartDefinition shin_fr = leg_fr.addOrReplaceChild("shin_fr", CubeListBuilder.create().texOffs(12, 27).addBox(-1.5f, 0f, -1.5f, 3, 3, 3).texOffs(24, 27).addBox(-2f, 3f, -2f, 4, 3, 4),
                PartPose.offsetAndRotation(0f, 4f, 0f, 0f, 0f, 0f));
        PartDefinition leg_bl = body.addOrReplaceChild("leg_bl", CubeListBuilder.create().texOffs(0, 27).addBox(-1.5f, 0f, -1.5f, 3, 4, 3),
                PartPose.offsetAndRotation(4.5f, 0f, 4.5f, 0f, 0f, 0f));
        PartDefinition shin_bl = leg_bl.addOrReplaceChild("shin_bl", CubeListBuilder.create().texOffs(12, 27).addBox(-1.5f, 0f, -1.5f, 3, 3, 3).texOffs(24, 27).addBox(-2f, 3f, -2f, 4, 3, 4),
                PartPose.offsetAndRotation(0f, 4f, 0f, 0f, 0f, 0f));
        PartDefinition leg_br = body.addOrReplaceChild("leg_br", CubeListBuilder.create().texOffs(0, 27).addBox(-1.5f, 0f, -1.5f, 3, 4, 3),
                PartPose.offsetAndRotation(-4.5f, 0f, 4.5f, 0f, 0f, 0f));
        PartDefinition shin_br = leg_br.addOrReplaceChild("shin_br", CubeListBuilder.create().texOffs(12, 27).addBox(-1.5f, 0f, -1.5f, 3, 3, 3).texOffs(24, 27).addBox(-2f, 3f, -2f, 4, 3, 4),
                PartPose.offsetAndRotation(0f, 4f, 0f, 0f, 0f, 0f));
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/" + name + ".png");
    }
}
