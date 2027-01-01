package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;

/**
 * The crosshair's pick carried on through an opened window: from the matching point of the far window, turned as the
 * view through the disc is, with what is left of her reach once the way to the disc is taken off. What it finds is a
 * block or a creature of the far side itself, which this client then breaks, uses or strikes with the game's own
 * packets; the server lets those through (see {@code ReachThrough}). A far side drawn from a snapshot (another
 * dimension, or a place this client is not sent) is picked into among the snapshot's blocks; what is found there is no
 * block of this client's level, so the game is shown a miss at the disc while {@link FarHandsClient} breaks and uses it
 * with payloads of its own. A snapshot has no creatures in it: none are picked there. Fog stops the pick at the disc.
 */
final class FarPick {
    private FarPick() {}

    /** The pair of windows the crosshair last picked through, while it picks through them; null otherwise. */
    private static PortalFrame near, far;

    /** Whether the crosshair's target lies through a window this frame. */
    static boolean active() {
        return near != null;
    }

    /** The pair of windows the crosshair picks through now, in at the near one and out of the far; null otherwise. */
    static com.fimkov.witchsatelier.windowway.ReachThrough.Turn turn() {
        return near == null ? null : new com.fimkov.witchsatelier.windowway.ReachThrough.Turn(near, far);
    }

    static void clear() {
        near = far = null;
        FarHandsClient.target = null;
    }

    /**
     * What the look of {@code camera} finds among the blocks of the snapshot {@code snap} of the far side of
     * {@code from}, entered at {@code at} on its disc along {@code look}: a block within {@code blockLeft} of the far
     * disc, or null. It becomes the target of {@link FarHandsClient}.
     */
    static BlockHitResult pickSnapshot(SnapshotLevel snap, Entity camera, PortalFrame from, PortalFrame to, Vec3 at, Vec3 look, double blockLeft) {
        if (blockLeft <= 0) return null;
        BlockHitResult block = null;
        // aboard a ship, its own blocks where they are kept, and those of the world it passes by
        for (PortalFrame by : to.aboard() ? new PortalFrame[]{to.kept(), to} : new PortalFrame[]{to}) {
            Vec3 dir = PortalFrame.mapDir(from, by, look).normalize();
            Vec3 start = PortalFrame.mapPoint(from, by, at).add(by.n().scale(1e-4));
            BlockHitResult hit = snap.clip(new ClipContext(start, start.add(dir.scale(blockLeft)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, camera));
            if (hit.getType() != HitResult.Type.BLOCK || hit.getLocation().distanceTo(start) > blockLeft) continue;
            block = hit;
            blockLeft = hit.getLocation().distanceTo(start);
        }
        if (block == null) return null;
        FarHandsClient.target = new FarHandsClient.Target(from, to, snap, block);
        return block;
    }

    /**
     * What the look of {@code camera} finds on the far side of {@code from}, entered at {@code at} on its disc along
     * {@code look}: a block within {@code blockLeft} of the far disc, a creature within {@code entityLeft}, or null.
     */
    static HitResult pick(Level level, Entity camera, PortalFrame from, PortalFrame to, Vec3 at, Vec3 look, double blockLeft, double entityLeft) {
        double reach = Math.max(blockLeft, entityLeft);
        if (reach <= 0) return null;
        Vec3 dir = PortalFrame.mapDir(from, to, look).normalize();
        // just off the far plane, clear of the far window's own opened blocks
        Vec3 start = PortalFrame.mapPoint(from, to, at).add(to.n().scale(1e-4));
        Vec3 end = start.add(dir.scale(reach));
        BlockHitResult block = level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, camera));
        // (a ship's block is hit where it is kept, far away: what counts is where it is seen)
        double blockSq = block.getType() == HitResult.Type.MISS ? reach * reach
                : com.fimkov.witchsatelier.compat.Ships.hitPoint(level, block, start, end).distanceToSqr(start);
        Vec3 entityEnd = start.add(dir.scale(Math.sqrt(blockSq)));
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(camera, start, entityEnd, new AABB(start, entityEnd).inflate(1),
                e -> !e.isSpectator() && e.isPickable(), blockSq);
        HitResult hit = null;
        if (entity != null && entity.getLocation().distanceToSqr(start) < blockSq) {
            if (entity.getLocation().distanceTo(start) <= entityLeft) hit = entity;
        } else if (block.getType() != HitResult.Type.MISS && Math.sqrt(blockSq) <= blockLeft) {
            hit = block;
        }
        if (hit != null) {
            near = from;
            far = to;
        }
        return hit;
    }

    /**
     * The outline and cracks of a far block picked through a window whose far side is drawn into the world (with a
     * shader pack, or Sodium): the game draws them where the block really is, not where it shows behind the disc. A
     * picture of the far side is a second pass of the level renderer, which draws them itself.
     */
    static void draw(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (near == null || mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        int stage = mc.gameMode == null || !mc.gameMode.isDestroying() ? -1 : mc.gameMode.getDestroyStage();
        outline(e, near, far, mc.level, hit.getBlockPos(), stage);
    }

    /**
     * The outline and cracks of a far block picked among a snapshot's blocks ({@link FarHandsClient}): a snapshot is
     * always drawn into the world, whichever way the level's own far sides are drawn.
     */
    static void drawSnapshot(RenderLevelStageEvent e) {
        FarHandsClient.Target t = FarHandsClient.target;
        if (t == null) return;
        outline(e, t.near(), t.far(), t.snap(), t.hit().getBlockPos(), FarHandsClient.stage(t));
    }

    private static void outline(RenderLevelStageEvent e, PortalFrame near, PortalFrame far, BlockAndTintGetter level, BlockPos pos, int stage) {
        Minecraft mc = Minecraft.getInstance();
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return;
        // a ship's block, where it is kept
        far = far.by(Vec3.atCenterOf(pos));
        Entity camera = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        // the far side's frame of things, set behind the near disc as the view through it shows them
        ps.translate(near.center().x - cam.x, near.center().y - cam.y, near.center().z - cam.z);
        ps.mulPose(PortalFrame.rotation(far, near));
        ps.translate(pos.getX() - far.center().x, pos.getY() - far.center().y, pos.getZ() - far.center().z);

        if (stage >= 0 && stage < ModelBakery.DESTROY_TYPES.size()) {
            MultiBufferSource.BufferSource crumbling = mc.renderBuffers().crumblingBufferSource();
            VertexConsumer cracks = new SheetedDecalTextureGenerator(crumbling.getBuffer(ModelBakery.DESTROY_TYPES.get(stage)), ps.last(), 1.0F);
            mc.getBlockRenderer().renderBreakingTexture(state, pos, level, ps, cracks);
            crumbling.endBatch();
        }

        if (mc.options.hideGui) {
            ps.popPose();
            return;
        }
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        VoxelShape shape = state.getShape(level, pos, CollisionContext.of(camera));
        PoseStack.Pose pose = ps.last();
        Matrix4f m = pose.pose();
        shape.forAllEdges((x0, y0, z0, x1, y1, z1) -> {
            float dx = (float) (x1 - x0), dy = (float) (y1 - y0), dz = (float) (z1 - z0);
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1e-6f) return;
            dx /= len; dy /= len; dz /= len;
            lines.addVertex(m, (float) x0, (float) y0, (float) z0).setColor(0, 0, 0, 0.4f).setNormal(pose, dx, dy, dz);
            lines.addVertex(m, (float) x1, (float) y1, (float) z1).setColor(0, 0, 0, 0.4f).setNormal(pose, dx, dy, dz);
        });
        buffers.endBatch(RenderType.lines());
        ps.popPose();
    }
}
