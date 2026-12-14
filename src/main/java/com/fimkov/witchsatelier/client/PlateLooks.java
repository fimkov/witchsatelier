package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * How a Glyph Plate is built: a board with the lower half of its sheet in the terrain mesh, and the upper half drawn
 * by {@link GlyphPlateRenderer} so it can lift. Each look is one pair of models made for a plate on a floor with its
 * drawing's top to the north ({@code block/glyph_plate_v<n>} and {@code block/glyph_plate_flap_v<n>}); both are turned
 * onto the plate's face by the same frame the ink is drawn in, so board, paper and ink always agree.
 */
public final class PlateLooks {
    private PlateLooks() {}

    /** Which look plates are drawn in (1..3). The terrain must be rebuilt after a change. */
    public static int look = 1;
    static final int LOOKS = 3;

    private static final ModelResourceLocation[] BOARD = new ModelResourceLocation[LOOKS];
    private static final ModelResourceLocation[] FLAP = new ModelResourceLocation[LOOKS];

    static {
        for (int i = 0; i < LOOKS; i++) {
            BOARD[i] = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "block/glyph_plate_v" + (i + 1)));
            FLAP[i] = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "block/glyph_plate_flap_v" + (i + 1)));
        }
    }

    static int index() {
        return Math.max(1, Math.min(LOOKS, look)) - 1;
    }

    static void registerAdditional(ModelEvent.RegisterAdditional e) {
        for (int i = 0; i < LOOKS; i++) {
            e.register(BOARD[i]);
            e.register(FLAP[i]);
        }
    }

    /** Puts the turned boards in place of the plate's block models. */
    static void wrap(ModelEvent.ModifyBakingResult e) {
        BakedModel[] boards = new BakedModel[LOOKS];
        for (int i = 0; i < LOOKS; i++) boards[i] = e.getModels().get(BOARD[i]);
        for (BakedModel b : boards) if (b == null) return;
        for (BlockState st : ModBlocks.GLYPH_PLATE.get().getStateDefinition().getPossibleStates()) {
            e.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(st), (k, m) -> new Placed(m, boards, st));
        }
    }

    /**
     * From a model made for a floor plate, top to the north, to the block: x along the drawing's right, y out of the
     * face, z down the drawing.
     */
    static Matrix4f matrix(BlockState state) {
        GlyphPlateBlock.Frame f = GlyphPlateBlock.frame(state);
        Vec3 n = f.normal(), r = f.right(), u = f.up();
        Vec3 o = new Vec3(0.5, 0.5, 0.5).subtract(n.scale(0.5));
        Vec3 t = o.subtract(r.scale(0.5)).add(u.scale(0.5));
        return new Matrix4f(
                (float) r.x, (float) r.y, (float) r.z, 0,
                (float) n.x, (float) n.y, (float) n.z, 0,
                (float) -u.x, (float) -u.y, (float) -u.z, 0,
                (float) t.x, (float) t.y, (float) t.z, 1);
    }

    /** Draws the sheet's upper half, turned up by {@code angle} about its hinge along the far edge. */
    static void renderFlap(BlockState state, double angle, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel m = mc.getModelManager().getModel(FLAP[index()]);
        ps.pushPose();
        ps.mulPose(matrix(state));
        if (angle != 0) {
            ps.translate(0, 0.75 / 16, 2 / 16.0);
            ps.mulPose(Axis.XP.rotation((float) -angle));
            ps.translate(0, -0.75 / 16, -2 / 16.0);
        }
        RenderType type = Sheets.solidBlockSheet();
        mc.getBlockRenderer().getModelRenderer().renderModel(ps.last(), buffers.getBuffer(type), state, m, 1, 1, 1, light, overlay,
                ModelData.EMPTY, type);
        ps.popPose();
    }

    /** A plate's terrain model: the chosen look's board, turned onto the plate's face. */
    private static final class Placed extends BakedModelWrapper<BakedModel> {
        private final BakedModel[] boards;
        private final BlockState state;
        @SuppressWarnings("unchecked")
        private final List<BakedQuad>[] quads = new List[LOOKS];

        Placed(BakedModel original, BakedModel[] boards, BlockState state) {
            super(original);
            this.boards = boards;
            this.state = state;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState st, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
            if (side != null) return List.of();
            int i = index();
            List<BakedQuad> q = quads[i];
            if (q == null) quads[i] = q = turned(boards[i], matrix(state), rand);
            return q;
        }
    }

    private static List<BakedQuad> turned(BakedModel model, Matrix4f m, RandomSource rand) {
        List<BakedQuad> in = new ArrayList<>(model.getQuads(null, null, rand, ModelData.EMPTY, null));
        for (Direction d : Direction.values()) in.addAll(model.getQuads(null, d, rand, ModelData.EMPTY, null));
        List<BakedQuad> out = new ArrayList<>(in.size());
        Vector4f p = new Vector4f();
        Vector3f nv = new Vector3f();
        for (BakedQuad q : in) {
            int[] v = q.getVertices().clone();
            int stride = v.length / 4;
            for (int i = 0; i < 4; i++) {
                int o = i * stride;
                p.set(Float.intBitsToFloat(v[o]), Float.intBitsToFloat(v[o + 1]), Float.intBitsToFloat(v[o + 2]), 1);
                m.transform(p);
                v[o] = Float.floatToRawIntBits(p.x);
                v[o + 1] = Float.floatToRawIntBits(p.y);
                v[o + 2] = Float.floatToRawIntBits(p.z);
                int packed = v[o + 7];
                if ((packed & 0xFFFFFF) != 0) {
                    nv.set((byte) packed / 127f, (byte) (packed >> 8) / 127f, (byte) (packed >> 16) / 127f);
                    m.transformDirection(nv);
                    v[o + 7] = ((byte) Math.round(nv.x * 127) & 0xFF) | (((byte) Math.round(nv.y * 127) & 0xFF) << 8)
                            | (((byte) Math.round(nv.z * 127) & 0xFF) << 16) | (packed & 0xFF000000);
                }
            }
            Direction dir = Direction.rotate(m, q.getDirection());
            out.add(new BakedQuad(v, q.getTintIndex(), dir, q.getSprite(), q.isShade(), q.hasAmbientOcclusion()));
        }
        return out;
    }
}
