package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.model.MantleModels.Shape;
import com.fimkov.witchsatelier.entity.TownLook;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The people of Kalhn as they are drawn. Their skins are put together in the game: the templates in
 * textures/entity/townsfolk say of each pixel what it is made of (red) and how light it is (green), and a person's own
 * colours ({@link TownLook#colours}) go in. The models are shared between all who wear the same thing.
 */
public final class Townsfolk {
    private Townsfolk() {}

    /** The textures of one person. */
    public record Dress(ResourceLocation open, ResourceLocation shut, ResourceLocation hat, ResourceLocation cloak, ResourceLocation props) {}

    private static final int MOST = 160;
    private static final Map<String, NativeImage> TEMPLATES = new HashMap<>();
    private static final LinkedHashMap<TownLook, Dress> DRESSES = new LinkedHashMap<>(64, 0.75f, true);
    private static int made;

    /** After the resources are read again: everything is put together anew. */
    public static void forget() {
        TEMPLATES.values().forEach(NativeImage::close);
        TEMPLATES.clear();
        SewnLook.forget();
        DRESSES.values().forEach(Townsfolk::release);
        DRESSES.clear();
    }

    private static void release(Dress d) {
        var m = Minecraft.getInstance().getTextureManager();
        for (ResourceLocation t : new ResourceLocation[]{d.open, d.shut, d.hat, d.cloak, d.props}) m.release(t);
    }

    public static Dress dress(TownLook l) {
        Dress d = DRESSES.get(l);
        if (d != null) return d;
        if (DRESSES.size() >= MOST) {
            var it = DRESSES.entrySet().iterator();
            release(it.next().getValue());
            it.remove();
        }
        String slim = slim(l) ? "_slim" : "";
        List<String> body = new ArrayList<>(List.of("body" + slim, "face_" + l.face()));
        if (l.mark() != null) body.add("mark_" + l.mark());
        List<String> over = new ArrayList<>(List.of("outfit_" + l.outfit() + slim, "hair_" + l.hair()));
        if (l.beard() != null) over.add("beard_" + l.beard());
        if (l.glasses()) over.add("mark_glasses");
        List<String> shut = new ArrayList<>(body);
        shut.add("mark_shut");
        body.addAll(over);
        shut.addAll(over);
        int[] c = l.colours();
        d = new Dress(sew(c, body), sew(c, shut), sew(c, List.of("hat_" + l.hat() + "_" + l.hatPattern())), sew(c, List.of("cloak_" + l.cloak() + "_" + l.cloakPattern())), sew(c, List.of("props")));
        DRESSES.put(l, d);
        return d;
    }

    private static ResourceLocation sew(int[] colours, List<String> of) { return sew(colours, of, new TownsfolkData.Part[0]); }

    /** The templates in these colours, one over another; what {@code tips} cover is all of it in the colour of the tip. */
    static ResourceLocation sew(int[] colours, List<String> of, TownsfolkData.Part[] tips) {
        NativeImage im = new NativeImage(128, 64, true);
        for (String s : of) {
            NativeImage t = TEMPLATES.computeIfAbsent(s, Townsfolk::template);
            if (t == null) continue;
            for (int x = 0; x < 128; x++) for (int y = 0; y < 64; y++) {
                int p = t.getPixelRGBA(x, y);
                if (p >>> 24 == 0) continue;
                int m = p & 255;
                for (TownsfolkData.Part q : tips) if (x >= q.u() && x < q.u() + 2 * (q.w() + q.d()) && y >= q.v() && y < q.v() + q.h() + q.d()) m = TownLook.TIP;
                if (m > 0 && m < TownLook.COLOURS) im.setPixelRGBA(x, y, dye(colours[m], p >> 8 & 255));
            }
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "dynamic/townsfolk_" + made++);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(im));
        return id;
    }

    private static NativeImage template(String name) {
        ResourceLocation at = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/townsfolk/" + name + ".png");
        try (var in = Minecraft.getInstance().getResourceManager().open(at)) {
            return NativeImage.read(in);
        } catch (java.io.IOException e) {
            WitchsAtelier.LOGGER.warn("No template {}", at);
            return null;
        }
    }

    /** A colour at a tone, 128 being its own: the shadows lean to the violet, the lights to the yellow. In the order of the image. */
    private static int dye(int rgb, int tone) {
        float k = tone / 128f;
        int out = 0xFF000000;
        for (int i = 0; i < 3; i++) {
            float v = rgb >> 16 - 8 * i & 255;
            v = k < 1 ? v * (1 - (1 - k) * (i == 0 ? 1.02f : i == 1 ? 1.08f : 0.82f)) : v + (255 - v) * (k - 1) * (i == 0 ? 0.62f : i == 1 ? 0.55f : 0.36f);
            out |= Math.max(0, Math.min(255, Math.round(v))) << 8 * i;
        }
        return out;
    }

    public static boolean slim(TownLook l) { return l.woman() || l.child(); }

    // ------------------------------------------------------------------------------------------------ the models

    /** A body with both layers of the skin and everything that may stand off it; {@link #wear} shows what one has. */
    public static ModelPart body(boolean slim) {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
        PartDefinition root = mesh.getRoot();
        CubeDeformation in = CubeDeformation.NONE, out = new CubeDeformation(0.25f);
        int a = slim ? 3 : 4;
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8, in).texOffs(32, 0).addBox(-4, -8, -4, 8, 8, 8, new CubeDeformation(0.45f)), PartPose.ZERO);
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 16).addBox(-4, 0, -2, 8, 12, 4, in).texOffs(16, 32).addBox(-4, 0, -2, 8, 12, 4, out), PartPose.ZERO);
        PartDefinition right = root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(40, 16).addBox(slim ? -2 : -3, -2, -2, a, 12, 4, in).texOffs(40, 32).addBox(slim ? -2 : -3, -2, -2, a, 12, 4, out), PartPose.offset(-5, 2, 0));
        PartDefinition left = root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(32, 48).addBox(-1, -2, -2, a, 12, 4, in).texOffs(48, 48).addBox(-1, -2, -2, a, 12, 4, out), PartPose.offset(5, 2, 0));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 16).addBox(-2, 0, -2, 4, 12, 4, in).texOffs(0, 32).addBox(-2, 0, -2, 4, 12, 4, out), PartPose.offset(-1.9f, 12, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(16, 48).addBox(-2, 0, -2, 4, 12, 4, in).texOffs(0, 48).addBox(-2, 0, -2, 4, 12, 4, out), PartPose.offset(1.9f, 12, 0));
        for (TownsfolkData.Part p : TownsfolkData.EXTRAS) put(p.parent().equals("head") ? head : body, p, p.name());
        return LayerDefinition.create(mesh, 128, 64).bakeRoot();
    }

    /** What goes with each cut of hair and of clothes. */
    private static final Map<String, String> WITH = Map.ofEntries(Map.entry("tied", "tail"), Map.entry("long", "fall"), Map.entry("bun", "bun"), Map.entry("braids", "braidR braidL"), Map.entry("plait", "braidBack"), Map.entry("buns", "bunR bunL"),
            Map.entry("craftsman", "skirtF skirtB"), Map.entry("laced", "skirtF skirtB"), Map.entry("blouse", "skirtF skirtB"), Map.entry("gown", "skirtF skirtB"), Map.entry("pinafore", "skirtF skirtB"), Map.entry("pupilgirl", "skirtF skirtB"),
            Map.entry("smock", "skirtF skirtB"), Map.entry("playdress", "skirtF skirtB"), Map.entry("tunic", "pouch"), Map.entry("doublet", "pouch"), Map.entry("traveller", "pouch"));

    public static void wear(ModelPart head, ModelPart body, TownLook l) {
        String on = " " + WITH.getOrDefault(l.hair(), "") + " " + WITH.getOrDefault(l.outfit(), "") + " ";
        for (TownsfolkData.Part p : TownsfolkData.EXTRAS) (p.parent().equals("head") ? head : body).getChild(p.name()).visible = on.contains(" " + p.name() + " ");
    }

    /** The things one may hold, all of them on empty limbs; {@link #hold} shows one. */
    public static ModelPart props() {
        MeshDefinition mesh = bare();
        mesh.getRoot().addOrReplaceChild("free", CubeListBuilder.create(), PartPose.ZERO);
        int i = 0;
        for (TownsfolkData.Part p : TownsfolkData.PROPS) put(mesh.getRoot().getChild(p.parent()), p, p.name() + "_" + i++);
        return LayerDefinition.create(mesh, 128, 64).bakeRoot();
    }

    public static void hold(ModelPart root, String what) {
        int i = 0;
        for (TownsfolkData.Part p : TownsfolkData.PROPS) root.getChild(p.parent()).getChild(p.name() + "_" + i++).visible = !p.parent().equals("free") && (" " + what + " ").contains(" " + p.name() + " ");
    }

    /** Lets a thing hang from its hand: straight down however the arm is held, but for its own swing. */
    public static void plumb(ModelPart root, String what, float pitch, float yaw, float roll) {
        int i = 0;
        for (TownsfolkData.Part p : TownsfolkData.PROPS) {
            String name = p.name() + "_" + i++;
            if (!p.name().equals(what)) continue;
            ModelPart arm = root.getChild(p.parent());
            var turn = new org.joml.Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).conjugate().mul(new org.joml.Quaternionf().rotationZYX(roll, yaw, pitch));
            var to = turn.getEulerAnglesZYX(new org.joml.Vector3f());
            arm.getChild(name).setRotation(to.x, to.y, to.z);
        }
    }

    /** One of the things that are not fastened to a hand, drawn where the pose is, in pixels of the model. */
    public static void free(ModelPart root, String what, com.mojang.blaze3d.vertex.PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer to, int light, int overlay) {
        int i = 0;
        for (TownsfolkData.Part p : TownsfolkData.PROPS) {
            String name = p.name() + "_" + i++;
            if (!p.parent().equals("free") || !p.name().equals(what)) continue;
            ModelPart part = root.getChild("free").getChild(name);
            part.visible = true;
            part.render(pose, to, light, overlay);
        }
    }

    private static final Map<String, Shape> CLOAKS = new HashMap<>();

    public static Shape cloakShape(TownLook l) { return cloakShape(l.cloak()); }

    static Shape cloakShape(String cut) {
        if (CLOAKS.isEmpty()) for (TownsfolkData.Cloak c : TownsfolkData.CLOAKS) CLOAKS.put(c.name(), c.shape());
        return CLOAKS.get(cut);
    }

    public static ModelPart cloak(TownLook l) { return MantleModels.build(cloakShape(l)).bakeRoot(); }

    private static MeshDefinition bare() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
        for (String s : new String[]{"head", "hat", "body"}) mesh.getRoot().addOrReplaceChild(s, CubeListBuilder.create(), PartPose.ZERO);
        mesh.getRoot().addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offset(-5, 2, 0));
        mesh.getRoot().addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offset(5, 2, 0));
        mesh.getRoot().addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-1.9f, 12, 0));
        mesh.getRoot().addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(1.9f, 12, 0));
        return mesh;
    }

    /** The hat, a chain of storeys as {@link HatSway} moves them, its cuff round the forehead. */
    public static ModelPart hat(TownLook l) { return hat(hatOf(l.hat()), l.hatTip()); }

    static TownsfolkData.Hat hatOf(String cut) {
        for (TownsfolkData.Hat h : TownsfolkData.HATS) if (h.name().equals(cut)) return h;
        return TownsfolkData.HATS[0];
    }

    static ModelPart hat(TownsfolkData.Hat hat, String top) {
        MeshDefinition mesh = bare();
        PartDefinition on = mesh.getRoot().getChild("head").addOrReplaceChild("hat_root", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -7.4f, 0.2f, -0.06f, 0, 0)), tip = on;
        TownsfolkData.Tier[] tiers = hat.tiers();
        for (int i = 0; i < tiers.length; i++) {
            TownsfolkData.Tier t = tiers[i];
            tip = tip.addOrReplaceChild("crown_" + i, CubeListBuilder.create().texOffs(t.u(), t.v()).addBox(-t.w() / 2, -t.h(), -t.w() / 2, t.w(), t.h(), t.w()),
                    PartPose.offsetAndRotation(0, i == 0 ? -0.8f : -tiers[i - 1].h() + 0.05f, 0, t.rx(), 0, t.rz()));
        }
        int i = 0;
        for (TownsfolkData.Part p : hat.parts()) {
            boolean end = p.name().startsWith("tip_");
            if (!end || p.name().equals("tip_" + top)) put(end ? tip : on, p, p.name() + i++);
        }
        return LayerDefinition.create(mesh, 128, 64).bakeRoot();
    }

    /** Of every storey of someone's hat its height, its width and how it leans on the one below, from the head up. */
    public static float[][] storeys(TownLook l) {
        TownsfolkData.Hat hat = hatOf(l.hat());
        float[][] out = new float[hat.tiers().length][];
        for (int i = 0; i < out.length; i++) { TownsfolkData.Tier t = hat.tiers()[i]; out[i] = new float[]{t.h(), t.w(), t.rx()}; }
        return out;
    }

    private static void put(PartDefinition to, TownsfolkData.Part p, String name) {
        to.addOrReplaceChild(name, CubeListBuilder.create().texOffs(p.u(), p.v()).addBox(p.x(), p.y(), p.z(), p.w(), p.h(), p.d()),
                PartPose.offsetAndRotation(p.px(), p.py(), p.pz(), p.rx(), p.ry(), p.rz()));
    }
}
