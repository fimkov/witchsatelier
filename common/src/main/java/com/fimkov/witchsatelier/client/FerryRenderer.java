package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.model.Townsfolk;
import com.fimkov.witchsatelier.entity.FerryEntity;
import com.fimkov.witchsatelier.entity.TownLook;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

import java.util.ArrayList;
import java.util.List;

/** The ferry of Kalhn, put together from the blocks of the world: a dark hull, a light deck, benches, and a lantern on either bow. */
public class FerryRenderer extends EntityRenderer<FerryEntity> {
    private record Piece(double x, double y, double z, BlockState state) {}

    private static final List<Piece> HULL = new ArrayList<>();

    private static void put(double x, double y, double z, BlockState s) { HULL.add(new Piece(x, y, z, s)); }

    private static void put(double x, double y, double z, Block b) { put(x, y, z, b.defaultBlockState()); }

    private static BlockState stair(Block b, Direction to, Half half) { return b.defaultBlockState().setValue(StairBlock.FACING, to).setValue(StairBlock.HALF, half); }

    static {
        Block dark = Blocks.DARK_OAK_PLANKS, light = Blocks.SPRUCE_PLANKS;
        for (int z = -7; z <= 7; z++) {
            int far = Math.abs(z), half = far == 7 ? 1 : far >= 5 ? 2 : 3;
            Direction out = z < 0 ? Direction.NORTH : Direction.SOUTH;
            for (int x = -half; x <= half; x++) {
                boolean edge = Math.abs(x) == half;
                Direction in = x < 0 ? Direction.EAST : Direction.WEST;
                // under water the hull draws in toward the keel
                if (far < 7) put(x, 0, z, edge ? stair(Blocks.DARK_OAK_STAIRS, in, Half.TOP) : far == 6 ? stair(Blocks.DARK_OAK_STAIRS, out.getOpposite(), Half.TOP) : dark.defaultBlockState());
                if (far == 7) {
                    put(x, 1, z, stair(Blocks.DARK_OAK_STAIRS, out.getOpposite(), Half.TOP));
                    put(x, 2, z, edge ? Blocks.DARK_OAK_SLAB.defaultBlockState() : dark.defaultBlockState());
                    if (x == 0) { put(x, 3, z, Blocks.DARK_OAK_FENCE); put(x, 4, z, Blocks.LANTERN); }
                } else if (edge && x == -3 && far <= 1) put(x, 1, z, Blocks.SPRUCE_SLAB);
                else if (edge) {
                    put(x, 1, z, light);
                    if (far == 6) put(x, 2, z, Blocks.DARK_OAK_SLAB);
                } else put(x, 1, z, Blocks.SPRUCE_SLAB);
            }
        }
        for (int z : new int[]{-3, -2, 2, 3}) put(2, 1.5, z, stair(Blocks.SPRUCE_STAIRS, Direction.EAST, Half.BOTTOM));
        for (int z : new int[]{-3, 3}) put(-2, 1.5, z, stair(Blocks.SPRUCE_STAIRS, Direction.WEST, Half.BOTTOM));
        put(2, 1.5, 0, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
    }

    private final ModelPart things = Townsfolk.props();

    public FerryRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0;
    }

    @Override
    public void render(FerryEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float now = e.tickCount + partial;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-e.facing().toYRot()));
        // it lies in the water and not on it
        pose.translate(0, 0.02 + 0.018 * Mth.sin(now * 0.061f), 0);
        pose.mulPose(Axis.ZP.rotationDegrees(0.32f * Mth.sin(now * 0.047f)));
        pose.mulPose(Axis.XP.rotationDegrees(0.14f * Mth.sin(now * 0.039f + 1)));
        for (Piece p : HULL) block(p.x, p.y, p.z, p.state, pose, buffers, light);
        BlockState gate = Blocks.DARK_OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.EAST).setValue(FenceGateBlock.OPEN, !e.underway());
        for (int z = -1; z <= 1; z++) block(-3, 1.5, z, gate, pose, buffers, light);
        // the oar of the end that is not in use lies on the rail, and so do both at a pier
        boolean rows = e.rowing(partial) >= 0;
        for (int d = -1; d <= 1; d += 2) {
            if (rows && e.heading() == d) continue;
            pose.pushPose();
            pose.translate(-2.75 * d, FerryEntity.DECK + 0.56, -6.35 * d);
            pose.mulPose(Axis.XP.rotationDegrees(-90 * d));
            pose.mulPose(Axis.YP.rotationDegrees(90));
            float k = 0.9f;
            pose.scale(k, k, k);
            Townsfolk.free(things, "oar", pose, buffers.getBuffer(RenderType.entityCutoutNoCull(Townsfolk.dress(TownLook.of(2, TownLook.GROWN, 0)).props())), light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();
        super.render(e, yaw, partial, pose, buffers, light);
    }

    private static void block(double x, double y, double z, BlockState s, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(x - 0.5, y, z - 0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(s, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(FerryEntity e) { return InventoryMenu.BLOCK_ATLAS; }
}
