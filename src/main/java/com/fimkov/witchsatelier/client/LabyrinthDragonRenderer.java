package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.fx.DustParticle;
import com.fimkov.witchsatelier.registry.ModSounds;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundSource;
import com.fimkov.witchsatelier.client.fx.LabyrinthFall;
import com.fimkov.witchsatelier.client.model.DragonMesh;
import com.fimkov.witchsatelier.client.model.DragonMotion;
import com.fimkov.witchsatelier.client.model.DragonShape;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;

/**
 * Draws the {@link LabyrinthDragonEntity}. It is no living-entity renderer: the {@link DragonMotion} places every bone in the
 * world's own directions, falls by itself when it dies, and feels the ground under each foot; here it is told what the
 * ground is, lit bone by bone (it is longer than a lamp's light reaches), and its steps raise a little dust.
 */
public final class LabyrinthDragonRenderer extends EntityRenderer<LabyrinthDragonEntity> implements DragonMotion.Ground {
    private static final ResourceLocation SKIN = texture("dragon"), GLOW = texture("glow");
    private static final int DEPTH = 12;

    private final DragonMesh mesh = new DragonMesh();
    private final int[] light = new int[DragonShape.BONES];
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
    /** The lights already asked for this frame, by place: most bones share a block with another. */
    private final long[] seenAt = new long[128];
    private final int[] seen = new int[128];
    private Level level;
    /** The height it stands at: taken for the ground where that is not loaded. */
    private double feet;

    public LabyrinthDragonRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 2.4f;
        shadowStrength = 0.8f;
        LabyrinthDragonEntity.mover = e -> move(e, 0);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/dragon/" + name + ".png");
    }

    @Override
    public ResourceLocation getTextureLocation(LabyrinthDragonEntity e) {
        return SKIN;
    }

    @Override
    public void render(LabyrinthDragonEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        double x = Mth.lerp(partial, e.xOld, e.getX()), y = Mth.lerp(partial, e.yOld, e.getY()), z = Mth.lerp(partial, e.zOld, e.getZ());
        DragonMotion m = move(e, partial);
        if (!e.isInvisible()) {
            float[] fog = clear(e, buffers);
            light(m, x, y, z, packedLight);
            // no red: a blow is seen in how it flinches and in the scales it loses
            int overlay = OverlayTexture.NO_OVERLAY;
            mesh.draw(m, pose.last().pose(), buffers.getBuffer(RenderType.entityCutout(SKIN)), light, overlay, -1);
            mesh.eyes(m, pose.last().pose(), buffers.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT, overlay);
            if (fog != null) {
                flush(buffers);
                RenderSystem.setShaderFogStart(fog[0]);
                RenderSystem.setShaderFogEnd(fog[1]);
            }
        }
        super.render(e, yaw, partial, pose, buffers, packedLight);
    }

    /** Takes its body on to this moment. Every tick does, drawn or not: its steps are heard behind one's back too. */
    private DragonMotion move(LabyrinthDragonEntity e, float partial) {
        level = e.level();
        // carried off on its cloud it lies as it lay in the city, whatever is below it by now
        Vec3 lay = LabyrinthFall.lay(e);
        double x = lay == null ? Mth.lerp(partial, e.xOld, e.getX()) : lay.x, z = lay == null ? Mth.lerp(partial, e.zOld, e.getZ()) : lay.z;
        feet = lay == null ? Mth.lerp(partial, e.yOld, e.getY()) : lay.y;
        DragonMotion m = e.motion instanceof DragonMotion had ? had : new DragonMotion(e.getId());
        if (e.motion == m && e.hurtTime > 0 && e.hurtTime == e.hurtDuration && e.flinched != e.tickCount) {
            e.flinched = e.tickCount;
            m.struck(Mth.sin((e.getHurtDir() + 90) * Mth.DEG_TO_RAD) >= 0 ? 1 : -1, 0.8f);
        }
        e.motion = m;
        m.update(e.tickCount + (double) partial, x, feet, z, Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot), e.onGround() || lay != null, e.act(),
                Math.max(0, e.tickCount - e.actSince + partial), e.left(), e.mood(), e.gaze(), this);
        for (int i = 0; i < m.thudCount; i++) {
            dust(m.thuds[i]);
            float power = m.thuds[i].power();
            // feet that come down together are one blow, not a rattle
            if (e.isSilent() || power < 0.5f || e.tickCount - e.trod < (power > e.trodden * 1.4f ? 2 : 6)) continue;
            e.trod = e.tickCount;
            e.trodden = power;
            tread(m.thuds[i]);
        }
        m.thudCount = 0;
        if (m.washes > 0) wash(e);
        m.washes = 0;
        return m;
    }

    /** A beat of its wings: heard, and near the ground the dust runs out from under it. */
    private void wash(LabyrinthDragonEntity e) {
        double x = e.getX(), y = e.getY(), z = e.getZ();
        RandomSource r = level.random;
        if (!e.isSilent()) level.playLocalSound(x, y + 5, z, ModSounds.DRAGON_WINGS.get(), SoundSource.HOSTILE, 1, 0.92f + 0.12f * r.nextFloat(), false);
        for (int i = 0; i < 26; i++) {
            float a = (i + r.nextFloat()) / 26 * Mth.TWO_PI, out = 2.5f + 3.5f * r.nextFloat();
            double dx = Mth.sin(a), dz = Mth.cos(a), px = x + dx * out, pz = z + dz * out;
            float ground = top(px, pz, y + 1);
            double near = 1 - (y - ground) / 11;
            if (near <= 0) continue;
            BlockState s = level.getBlockState(at.set(px, ground - 0.2, pz));
            if (s.isAir() || s.getRenderShape() == RenderShape.INVISIBLE) continue;
            double push = (0.16 + 0.2 * r.nextFloat()) * near;
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, s), true, px, ground + 0.1, pz, dx * push, 0.05 * near, dz * push);
            DustParticle.puff((ClientLevel) level, s, px, ground + 0.5, pz, dx * push * 1.9, 0.02, dz * push * 1.9, 1.5f + 1.3f * r.nextFloat(), (float) (0.6 * near), 46);
        }
    }

    /** A foot comes down: the paw, and the ground under its weight. */
    private void tread(DragonMotion.Thud t) {
        float hard = Math.min(1, 0.25f + 0.4f * t.power()), pitch = (1.06f - 0.06f * Math.min(3, t.power())) * (0.94f + 0.12f * level.random.nextFloat());
        level.playLocalSound(t.x(), t.y(), t.z(), ModSounds.DRAGON_STEP.get(), SoundSource.HOSTILE, hard, pitch, false);
        level.playLocalSound(t.x(), t.y(), t.z(), ModSounds.DRAGON_STEP_DEEP.get(), SoundSource.HOSTILE, hard, pitch * (0.95f + 0.1f * level.random.nextFloat()), false);
    }

    /** Far off in its labyrinth the fog dims it by half at most. Gives back the fog as it was, or null if it is left alone. */
    private float[] clear(LabyrinthDragonEntity e, MultiBufferSource buffers) {
        if (!e.farSeen() || !(buffers instanceof MultiBufferSource.BufferSource)) return null;
        float off = (float) entityRenderDispatcher.camera.getPosition().distanceTo(e.position()) + 14, start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd();
        if (off * 2 <= start + end) return null;
        flush(buffers);
        float from = Math.min(start, off - 1);
        RenderSystem.setShaderFogStart(from);
        RenderSystem.setShaderFogEnd(off * 2 - from);
        return new float[]{start, end};
    }

    private static void flush(MultiBufferSource buffers) {
        if (!(buffers instanceof MultiBufferSource.BufferSource b)) return;
        b.endBatch(RenderType.entityCutout(SKIN));
        b.endBatch(RenderType.eyes(GLOW));
    }

    /** The tail, neck and wings reach far out of the box it is told by. */
    @Override
    public boolean shouldRender(LabyrinthDragonEntity e, net.minecraft.client.renderer.culling.Frustum view, double x, double y, double z) {
        return !com.fimkov.witchsatelier.client.fx.DropScene.directing() && e.shouldRender(x, y, z) && view.isVisible(e.getBoundingBox().inflate(15, 9, 15));
    }

    // ------------------------------------------------------------------------------------------------ the world about it

    @Override
    public float top(double x, double z, double from) {
        int bx = Mth.floor(x), bz = Mth.floor(z), y = Mth.floor(from);
        if (!loaded(bx, bz)) return (float) feet;
        for (int i = 0; i < DEPTH; i++, y--) {
            BlockState s = level.getBlockState(at.set(bx, y, bz));
            if (s.isAir()) continue;
            VoxelShape shape = s.getCollisionShape(level, at);
            if (shape.isEmpty()) continue;
            double top = y + shape.max(Direction.Axis.Y, z - bz, x - bx);
            // a wall's top above it is nothing to stand on
            if (top > y - 1 && top <= from + 1e-4) return (float) top;
        }
        return -10000;
    }

    @Override
    public boolean block(int x, int y, int z, float[] box) {
        BlockState s = level.getBlockState(at.set(x, y, z));
        if (s.isAir()) return false;
        VoxelShape shape = s.getCollisionShape(level, at);
        if (shape.isEmpty()) return false;
        for (int i = 0; i < 3; i++) {
            Direction.Axis a = Direction.Axis.VALUES[i];
            box[i] = (float) shape.min(a);
            box[i + 3] = (float) shape.max(a);
        }
        return true;
    }

    /** Light where each bone is. It comes and goes softly, so a bone that passes from block to block does not blink. */
    private void light(DragonMotion m, double x, double y, double z, int around) {
        Arrays.fill(seenAt, Long.MIN_VALUE);
        float[] b = m.bones, lit = m.lit;
        float soft = lit[0] < 0 ? 1 : m.softly(6);
        for (int i = 0; i < light.length; i++) {
            int o = i * 12 + 9;
            int found = lightAt(Mth.floor(x + b[o]), Mth.floor(y + b[o + 1] + 0.3), Mth.floor(z + b[o + 2]), around);
            lit[i * 2] += (LightTexture.block(found) - lit[i * 2]) * soft;
            lit[i * 2 + 1] += (LightTexture.sky(found) - lit[i * 2 + 1]) * soft;
            light[i] = Math.round(lit[i * 2] * 16) | Math.round(lit[i * 2 + 1] * 16) << 16;
        }
    }

    /** Whether the client has that ground; a client's own hasChunk always says yes. */
    private boolean loaded(int x, int z) {
        return level.getChunk(x >> 4, z >> 4, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) != null;
    }

    private int lightAt(int x, int y, int z, int around) {
        if (!loaded(x, z)) return LightTexture.pack(5, level.dimensionType().hasSkyLight() ? 9 : 0);
        long key = BlockPos.asLong(x, y, z);
        int slot = (int) ((key ^ key >>> 26 ^ key >>> 38) & seen.length - 1);
        if (seenAt[slot] == key) return seen[slot];
        seenAt[slot] = key;
        // a claw or a wing's tip inside a wall is lit by what is before the wall
        for (int up = 0; up < 2; up++) {
            BlockState s = level.getBlockState(at.set(x, y + up, z));
            if (!s.isSolidRender(level, at)) return seen[slot] = LevelRenderer.getLightColor(level, s, at);
        }
        return seen[slot] = around;
    }

    /** What the ground gives off under a foot that comes down: a few crumbs for a step, a burst for a landing. */
    private void dust(DragonMotion.Thud t) {
        BlockState s = level.getBlockState(at.set(t.x(), t.y() - 0.2, t.z()));
        if (s.isAir() || s.getRenderShape() == RenderShape.INVISIBLE) return;
        RandomSource r = level.random;
        boolean hard = t.power() >= 2.4f;
        var crumbs = new BlockParticleOption(ParticleTypes.BLOCK, s);
        var cloud = new BlockParticleOption(ParticleTypes.DUST_PILLAR, s);
        int n = Math.min(40, Math.round(7 * t.power()));
        for (int i = 0; i < n; i++) {
            float a = r.nextFloat() * Mth.TWO_PI, out = 0.35f + 0.5f * r.nextFloat(), push = 0.05f + 0.06f * t.power() * r.nextFloat();
            double dx = Mth.sin(a), dz = Mth.cos(a);
            level.addParticle(hard && i % 3 == 0 ? cloud : crumbs, t.x() + dx * out, t.y() + 0.08, t.z() + dz * out, dx * push, 0.04 + 0.05 * r.nextFloat() * t.power(), dz * push);
        }
    }
}
