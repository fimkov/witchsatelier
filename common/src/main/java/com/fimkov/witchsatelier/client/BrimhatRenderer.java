package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.client.renderer.texture.OverlayTexture;
import com.fimkov.witchsatelier.item.attire.WitchAttireItem;
import com.fimkov.witchsatelier.client.model.BrimhatCloaks;
import com.fimkov.witchsatelier.client.model.HatSway;
import com.fimkov.witchsatelier.client.model.MantleCloth;
import com.fimkov.witchsatelier.client.model.WitchModels;
import com.fimkov.witchsatelier.entity.BrimhatEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * A Brimhat: a masked witch in a cloak of cloth that swings on springs ({@link MantleCloth}, with the wind) under the
 * Brimhat's Hat itself (the item's model, swaying as {@link HatSway} moves it). Its whole body moves on springs too
 * ({@link Motion}): it leans into a walk and further into a run, banks into turns, and casts with a wind-up (the pen drawn
 * back, the body turned away), a ring drawn in the air in one sweep, a thrust and a follow-through. A blow snaps it back;
 * stepping out of the air elsewhere it lands crouched with its cloak thrown open and rises; dying it staggers, sinks to
 * its knees and topples.
 * <p>
 * Three looks, picked per Brimhat at spawn ({@link BrimhatEntity#look}), like different people in one group: the canon Brimhats' mask types (none of them Iguin's one-eyed mask):
 * 1 the Skull-mask (beast skull, fleece ruff, earth-brown knee cloak under a fleece capelet), 2 the Snout-mask (long-snouted
 * animal mask with ears, black scarf, long ragged black cloak), 3 the Veiled brim (a gauze veil hung from the brim all
 * round, deep indigo layered cloak with a high collar).
 */
public class BrimhatRenderer extends HumanoidMobRenderer<BrimhatEntity, BrimhatRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "brimhat"), "main");
    /** Each look's hat: the Brimhat's Hat in its own trim (bone, ash, gold). */
    private static final ResourceLocation[] HAT_TEX = {
            ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, WitchAttireItem.brimHatTexture(0)),
            ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, WitchAttireItem.brimHatTexture(1)),
            ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, WitchAttireItem.brimHatTexture(2))};

    static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/" + name + ".png");
    }

    private static int lookIndex(BrimhatEntity e) {
        return e.look();
    }

    private static final ResourceLocation[] SKINS = {tex("brimhat_1"), tex("brimhat_2"), tex("brimhat_3")};
    private static final ResourceLocation[] CLOAKS = {tex("brimhat_cloak_1"), tex("brimhat_cloak_2"), tex("brimhat_cloak_3")};
    private static final RenderType[] EYES = {RenderType.eyes(tex("brimhat_eyes_1")), RenderType.eyes(tex("brimhat_eyes_2")),
            RenderType.eyes(tex("brimhat_eyes_3"))};

    /** The body with every look's mask on the face; the model shows the look's own. */
    public static LayerDefinition layer() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition head = root.getChild("head");
        // the masks sit before the face, their tops tucked under the brim; the veil hangs from the brim all round
        head.addOrReplaceChild("skull", CubeListBuilder.create().texOffs(0, 32).addBox(-4.5f, -6.5f, -5.5f, 9, 7, 1)
                .texOffs(20, 32).addBox(-2f, -3f, -9.5f, 4, 3, 4), PartPose.ZERO);
        // the snout runs out past the brim's fringe at mouth height; the ears sweep out and back under the brim, their
        // pale insides to the front, the tips past the brim's edge
        head.addOrReplaceChild("snout", CubeListBuilder.create().texOffs(0, 40).addBox(-4f, -6.5f, -5f, 8, 7, 1)
                .texOffs(36, 32).addBox(-1.5f, -2.5f, -12f, 3, 3, 7), PartPose.ZERO);
        head.addOrReplaceChild("ear_l", CubeListBuilder.create().texOffs(40, 42).addBox(0, -1f, -0.5f, 7, 2, 1),
                PartPose.offsetAndRotation(3.6f, -1.8f, -3.2f, 0, -0.55f, -0.38f));
        head.addOrReplaceChild("ear_r", CubeListBuilder.create().texOffs(40, 42).mirror().addBox(-7f, -1f, -0.5f, 7, 2, 1),
                PartPose.offsetAndRotation(-3.6f, -1.8f, -3.2f, 0, 0.55f, 0.38f));
        // the veil: the front sheet carries the eyes' glow, the sides and back are plain gauze
        for (int i = 0; i < 4; i++)
            head.addOrReplaceChild("veil_" + i, CubeListBuilder.create().texOffs(0, i == 0 ? 48 : 56).addBox(-7f, -5.6f, -7.2f, 14, 8, 0),
                    PartPose.rotation(0, i * Mth.HALF_PI, 0));
        PartDefinition body = root.getChild("body");
        body.addOrReplaceChild("pouch", CubeListBuilder.create().texOffs(40, 58).addBox(1.2f, 9.2f, -3f, 3, 3, 2), PartPose.ZERO);
        body.addOrReplaceChild("vial", CubeListBuilder.create().texOffs(52, 58).addBox(-3.6f, 8.8f, -2.7f, 1, 2, 1), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    public BrimhatRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(ctx.bakeLayer(LAYER)), 0.5f);
        addLayer(new CloakLayer(this));
        addLayer(new HatLayer(this));
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, BrimhatEntity e, float limbSwing, float limbSwingAmount,
                               float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                getParentModel().renderToBuffer(pose, buffers.getBuffer(EYES[lookIndex(e)]), 15728640, OverlayTexture.NO_OVERLAY);
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(BrimhatEntity e) {
        return SKINS[lookIndex(e)];
    }

    @Override
    public void render(BrimhatEntity e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        Motion.of(e).step(e, partialTick);
        super.render(e, yaw, partialTick, pose, buffers, light);
    }

    @Override
    protected void setupRotations(BrimhatEntity e, PoseStack pose, float bob, float yBodyRot, float partialTick, float scale) {
        Motion m = Motion.of(e);
        if (e.deathTime > 0) {
            pose.mulPose(Axis.YP.rotationDegrees(180f - yBodyRot));
            // a stagger back, the knees go, then a slow topple onto its side that speeds up as it goes
            float d = (e.deathTime + partialTick - 1) / 19f;
            float back = 0.22f * Mth.sin(Mth.PI * Mth.clamp(d / 0.35f, 0, 1));
            float sink = smooth(seg(d, 0.18f, 0.5f));
            float tip = seg(d, 0.42f, 1f);
            tip = tip * tip;
            pose.translate(0, -0.3f * sink, 0);
            pose.mulPose(Axis.XP.rotation(back - 0.25f * sink));
            pose.mulPose(Axis.ZP.rotation(1.45f * tip));
            return;
        }
        super.setupRotations(e, pose, bob, yBodyRot, partialTick, scale);
        // the lean is about the feet: forward is toward -z here; a crouch lowers it onto bent legs
        pose.translate(0, -0.28f * Math.max(0, m.crouch.v) * scale, 0);
        pose.mulPose(Axis.XP.rotation(-Mth.clamp(m.lean.v, -0.35f, 0.42f)));
        pose.mulPose(Axis.ZP.rotation(m.bank.v));
    }

    /** In the air: nothing under the feet. Asked of the world, as a mob that never moves is never told it stands. */
    static boolean airborne(BrimhatEntity e) {
        if (e.onGround() || e.isPassenger() || e.isInWater()) return false;
        return e.level().noCollision(e, e.getBoundingBox().move(0, -0.08, 0));
    }

    static float seg(float x, float a, float b) {
        return Mth.clamp((x - a) / (b - a), 0, 1);
    }

    static float smooth(float x) {
        return x * x * (3 - 2 * x);
    }

    // ------------------------------------------------------------------------------------------------- motion

    /** A damped spring: v moves toward its goal at a frequency in hertz with a damping ratio (below 1 it overshoots). */
    static final class Spring {
        float v, vel;

        void step(float goal, float hz, float zeta, float dt) {
            float w = Mth.TWO_PI * hz;
            int n = Math.max(1, (int) Math.ceil(dt / 0.008f));
            float h = dt / n;
            for (int i = 0; i < n; i++) {
                vel += (w * w * (goal - v) - 2 * zeta * w * vel) * h;
                v += vel * h;
            }
        }
    }

    /** What a Brimhat's body is doing, stepped once a frame before it is drawn and read by its model. */
    static final class Motion {
        private static final Map<BrimhatEntity, Motion> ALL = new WeakHashMap<>();

        static Motion of(BrimhatEntity e) {
            return ALL.computeIfAbsent(e, k -> new Motion());
        }

        final Spring lean = new Spring(), bank = new Spring(), twist = new Spring(), crouch = new Spring(), nod = new Spring();
        final Spring rx = new Spring(), ry = new Spring(), rz = new Spring(), lx = new Spring(), ly = new Spring(), lz = new Spring();
        double lastT = Double.NaN, px, py, pz;
        float lastYaw, speed, turn, castStart = -100, appearAt = -100;
        int lastCast, lastHurt;
        boolean wasAir;
        /** Seconds into the cast, 0 to 1 over its 18 ticks, or below 0 when not casting. */
        float cast = -1;
        float t;

        void step(BrimhatEntity e, float partial) {
            float now = e.tickCount + partial;
            t = now;
            double x = Mth.lerp(partial, e.xo, e.getX()), y = Mth.lerp(partial, e.yo, e.getY()), z = Mth.lerp(partial, e.zo, e.getZ());
            float yaw = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
            if (Double.isNaN(lastT) || now - lastT > 10 || now < lastT) {
                lastT = now; px = x; py = y; pz = z; lastYaw = yaw;
                return;
            }
            float dtT = (float) (now - lastT);
            if (dtT <= 1e-4f) return;
            float dt = Math.min(dtT, 4) / 20f;
            double dx = x - px, dz = z - pz, dy = y - py;
            // faster than anything walks or is knocked (a teleport is drawn over a few ticks): it stepped out of the air
            // somewhere else; while it slides there its speed is not taken
            double fast = Math.sqrt(dx * dx + dz * dz + dy * dy) / dtT * 20;
            if (fast > 18 && now - appearAt > 8) {
                appearAt = now;
                crouch.v = 1.1f; crouch.vel = 0;
                lean.v = 0.35f;
                MantleCloth.kick(e, 9f);
            }
            if (now - appearAt < 4) dx = dz = 0;
            float k = 1 - (float) Math.exp(-dt / 0.12f);
            speed += ((float) Math.sqrt(dx * dx + dz * dz) / dtT * 20 - speed) * k;
            turn += (Mth.wrapDegrees(yaw - lastYaw) / dtT * 20 - turn) * k;
            lastT = now; px = x; py = y; pz = z; lastYaw = yaw;

            // the cast: the server counts 18 ticks down; a rise starts a new one here
            int c = e.casting();
            if (c > lastCast + 2) castStart = now - (18 - c);
            lastCast = c;
            float p = (now - castStart) / 18f;
            cast = p >= 0 && p < 1.25f ? p : -1;

            // a blow: the body snaps back, the head with it, the arms fly out, and the springs bring them home
            if (e.hurtTime > lastHurt && e.deathTime == 0) {
                lean.vel -= 3.2f;
                nod.vel -= 7f;
                rz.vel += 6f;
                lz.vel -= 6f;
                twist.vel += (e.getRandom().nextBoolean() ? 1 : -1) * 3f;
            }
            lastHurt = e.hurtTime;

            boolean air = airborne(e);
            if (wasAir && !air && dy <= 0) crouch.vel += 3.5f;    // a landing gives at the knees
            wasAir = air;

            int lk = lookIndex(e);
            float[] leanAt = {0.04f, 0.0f, 0.13f}, walkLean = {0.12f, 0.08f, 0.2f}, runLean = {0.22f, 0.16f, 0.3f};
            float move = Mth.clamp(speed / 2.2f, 0, 1), run = Mth.clamp((speed - 2.8f) / 1.6f, 0, 1);
            float leanGoal = leanAt[lk] + walkLean[lk] * move + (runLean[lk] - walkLean[lk]) * run;
            float twistGoal = 0, nodGoal = 0;
            if (cast >= 0) {
                float wind = smooth(seg(cast, 0, 0.22f)), rel = smooth(seg(cast, 0.66f, 0.78f)), done = smooth(seg(cast, 0.85f, 1.15f));
                leanGoal += -0.14f * wind * (1 - rel) + 0.2f * rel * (1 - done);
                twistGoal = 0.5f * wind * (1 - rel) - 0.3f * rel * (1 - done);
                nodGoal = 0.25f * rel * (1 - done) - 0.1f * wind * (1 - rel);
            }
            float since = now - appearAt;
            if (since >= 0 && since < 16) leanGoal += 0.2f * (1 - since / 16f);
            float bankGoal = Mth.clamp(turn * 0.0035f, -0.22f, 0.22f);
            lean.step(leanGoal, 2.0f, 0.5f, dt);
            bank.step(bankGoal, 1.5f, 0.55f, dt);
            twist.step(twistGoal, 2.6f, 0.5f, dt);
            nod.step(nodGoal, 2.8f, 0.45f, dt);
            crouch.step(air ? 0.2f : 0, 2.2f, 0.45f, dt);

            // the arms' goals; they follow on springs, so every swing lags a little and overshoots as it stops
            float sw = Mth.cos(e.walkAnimation.position(partial) * 0.6662f) * Math.min(1, e.walkAnimation.speed(partial));
            float breathe = Mth.sin(now * 0.045f);
            float rGx = -0.42f + 0.35f * sw * (1 - run) + 0.75f * run + 0.03f * breathe, rGy = -0.12f, rGz = 0.1f + 0.22f * run;
            float lGx = 0.05f - 0.45f * sw * (1 - run) + 0.8f * run - 0.03f * breathe, lGy = 0.05f, lGz = -0.12f - 0.22f * run;
            float armHz = 3.2f, armZeta = 0.42f;
            if (cast >= 0) {
                float wind = smooth(seg(cast, 0, 0.22f));
                float draw = seg(cast, 0.22f, 0.66f);
                float rel = smooth(seg(cast, 0.66f, 0.78f));
                float done = smooth(seg(cast, 0.86f, 1.2f));
                // wind-up: the pen goes up and back over the shoulder, the free palm comes up to brace
                float ax = -2.5f, ay = 0.35f, az = 0.35f;
                if (draw > 0) {
                    // one ring in the air, eased in and out
                    float phi = Mth.TWO_PI * smooth(draw);
                    ax = Mth.lerp(smooth(seg(draw, 0, 0.15f)), ax, -1.55f + 0.42f * Mth.sin(phi));
                    ay = Mth.lerp(smooth(seg(draw, 0, 0.15f)), ay, -0.15f + 0.45f * Mth.cos(phi));
                    az = Mth.lerp(smooth(seg(draw, 0, 0.15f)), az, 0.05f);
                }
                ax = Mth.lerp(rel, ax, -1.8f);
                ay = Mth.lerp(rel, ay, 0.05f);
                az = Mth.lerp(rel, az, -0.05f);
                float on = wind * (1 - done);
                rGx = Mth.lerp(on, rGx, ax); rGy = Mth.lerp(on, rGy, ay); rGz = Mth.lerp(on, rGz, az);
                float palm = wind * (1 - rel);
                lGx = Mth.lerp(palm * (1 - done), lGx, -1.15f); lGy = Mth.lerp(palm, lGy, 0.55f); lGz = Mth.lerp(palm, lGz, 0.05f);
                float swingBack = rel * (1 - done);
                lGx = Mth.lerp(swingBack, lGx, 0.35f); lGz = Mth.lerp(swingBack, lGz, -0.35f);
                if (draw > 0 && rel < 1) { armHz = 6.5f; armZeta = 0.6f; }
            }
            if (since >= 0 && since < 18) {
                // stepped out of the air: arms thrown wide with the cloak, then drawn in
                float o = 1 - smooth(seg(since, 6, 18));
                rGx = Mth.lerp(o, rGx, -0.5f); rGz = Mth.lerp(o, rGz, 1.15f);
                lGx = Mth.lerp(o, lGx, -0.5f); lGz = Mth.lerp(o, lGz, -1.15f);
            }
            if (e.deathTime > 0) {
                float d = e.deathTime / 20f;
                rGx = Mth.lerp(d, rGx, 0.2f); rGz = Mth.lerp(d, rGz, 0.35f);
                lGx = Mth.lerp(d, lGx, 0.1f); lGz = Mth.lerp(d, lGz, -0.3f);
                armHz = 2.2f;
            }
            rx.step(rGx, armHz, armZeta, dt); ry.step(rGy, armHz, armZeta, dt); rz.step(rGz, armHz, armZeta, dt);
            lx.step(lGx, 3.0f, 0.42f, dt); ly.step(lGy, 3.0f, 0.42f, dt); lz.step(lGz, 3.0f, 0.42f, dt);
        }
    }

    // ------------------------------------------------------------------------------------------------- model

    public static class Model extends HumanoidModel<BrimhatEntity> {
        private final ModelPart[] masks;

        public Model(ModelPart root) {
            super(root);
            masks = new ModelPart[]{head.getChild("skull"), head.getChild("snout"), head.getChild("ear_l"), head.getChild("ear_r"),
                    head.getChild("veil_0"), head.getChild("veil_1"), head.getChild("veil_2"), head.getChild("veil_3")};
        }

        @Override
        public void setupAnim(BrimhatEntity e, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
            super.setupAnim(e, limbSwing, limbSwingAmount, age, yaw, pitch);
            int lk = lookIndex(e);
            masks[0].visible = lk == 0;
            masks[1].visible = masks[2].visible = masks[3].visible = lk == 1;
            for (int i = 4; i < 8; i++) masks[i].visible = lk == 2;
            hat.visible = false;

            Motion m = Motion.of(e);
            float stride = Math.min(1, limbSwingAmount);
            // a lighter, longer step than a zombie's, the legs set under the lean
            rightLeg.xRot *= 0.85f;
            leftLeg.xRot *= 0.85f;
            rightLeg.xRot -= m.lean.v * 0.8f;
            leftLeg.xRot -= m.lean.v * 0.8f;
            float c = Math.max(0, m.crouch.v);
            if (e.deathTime > 0) c = Math.max(c, smooth(seg(e.deathTime / 20f, 0.15f, 0.5f)) * 1.1f);
            rightLeg.xRot -= 0.95f * c;
            leftLeg.xRot -= 0.6f * c;
            rightLeg.zRot += 0.12f * c;
            leftLeg.zRot -= 0.12f * c;
            if (airborne(e) && e.deathTime == 0) {
                rightLeg.xRot = -0.55f;
                leftLeg.xRot = 0.1f;
            }

            body.xRot = 0.1f * c;
            body.yRot = m.twist.v;
            // the shoulders go round with the body, as in a swing
            rightArm.z = Mth.sin(body.yRot) * 5;
            rightArm.x = -Mth.cos(body.yRot) * 5;
            leftArm.z = -Mth.sin(body.yRot) * 5;
            leftArm.x = Mth.cos(body.yRot) * 5;
            rightArm.xRot = m.rx.v;
            rightArm.yRot = m.ry.v + body.yRot;
            rightArm.zRot = m.rz.v;
            leftArm.xRot = m.lx.v;
            leftArm.yRot = m.ly.v + body.yRot;
            leftArm.zRot = m.lz.v;
            if (attackTime > 0) {
                // a struck blow with the pen hand, from the vanilla swing
                float a = Mth.sin(Mth.sqrt(attackTime) * Mth.PI);
                rightArm.xRot -= a * 1.2f;
            }

            head.xRot += m.nod.v - m.lean.v * 0.6f;
            if (e.deathTime > 0) head.xRot += 0.6f * smooth(seg(e.deathTime / 20f, 0.2f, 0.6f));
            head.y = Mth.sin(age * 0.045f) * 0.2f;
            hat.copyFrom(head);
        }
    }

    // ------------------------------------------------------------------------------------------------- layers

    /** The cloak, posed with the body and swung by {@link MantleCloth}. */
    private static final class CloakLayer extends RenderLayer<BrimhatEntity, Model> {
        private final HumanoidModel<BrimhatEntity>[] models;

        @SuppressWarnings("unchecked")
        CloakLayer(RenderLayerParent<BrimhatEntity, Model> parent) {
            super(parent);
            models = new HumanoidModel[3];
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, BrimhatEntity e, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            int i = lookIndex(e);
            if (models[i] == null) models[i] = new HumanoidModel<>(BrimhatCloaks.root(i + 1));
            HumanoidModel<BrimhatEntity> m = models[i];
            getParentModel().copyPropertiesTo(m);
            m.setAllVisible(true);
            MantleCloth.apply(m, BrimhatCloaks.shape(i + 1), e, limbSwing, limbSwingAmount, partialTick, ageInTicks, true);
            m.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(CLOAKS[i])), light, LivingEntityRenderer.getOverlayCoords(e, 0));
        }
    }

    /** The Brimhat's Hat, the item's own model and texture, swaying on the head as a player's does. */
    private static final class HatLayer extends RenderLayer<BrimhatEntity, Model> {
        private HumanoidModel<BrimhatEntity> hat;

        HatLayer(RenderLayerParent<BrimhatEntity, Model> parent) {
            super(parent);
        }

        @Override
        @SuppressWarnings("unchecked")
        public void render(PoseStack pose, MultiBufferSource buffers, int light, BrimhatEntity e, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (hat == null) hat = (HumanoidModel<BrimhatEntity>) WitchModels.bake(WitchModels.BRIMHAT_HAT);
            getParentModel().copyPropertiesTo(hat);
            hat.setAllVisible(false);
            hat.head.visible = true;
            HatSway.apply(hat, e, partialTick, ageInTicks);
            hat.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(HAT_TEX[lookIndex(e)])), light, LivingEntityRenderer.getOverlayCoords(e, 0));
        }
    }
}
