package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.block.StallBlock;
import com.fimkov.witchsatelier.entity.TownTrades;
import com.fimkov.witchsatelier.item.attire.WitchAttireItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The goods on a counter of Kalhn: laid out in rows, heaped in tubs, bottles standing, hats on their stands, each with its price. */
public final class StallRenderer implements BlockEntityRenderer<StallBlock.Entity> {
    /** The slope of the board, and where it starts. */
    private static final float SLOPE = 22.5f, FRONT = 1.6f / 16, TOP = 11.65f / 16;
    private static final Map<Integer, List<TownTrades.Ware>> WARES = new HashMap<>();
    private static long day = -1;
    private final Font font;
    private final Map<ItemStack, ArmorStand> stands = new HashMap<>();
    private Object standsOf;
    private long standsDay;

    public StallRenderer(BlockEntityRendererProvider.Context ctx) { font = ctx.getFont(); }

    @Override
    public void render(StallBlock.Entity be, float partial, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        BlockState s = be.getBlockState();
        int kind = s.getValue(StallBlock.KIND), part = s.getValue(StallBlock.PART);
        if (be.getLevel() == null) return;
        long now = be.getLevel().getDayTime() / 24000;
        if (day != now) { WARES.clear(); day = now; }
        List<TownTrades.Ware> wares = WARES.computeIfAbsent(kind, k -> TownTrades.wares(k, now));
        if (wares.isEmpty()) return;
        if (standsOf != be.getLevel() || standsDay != now) { stands.clear(); standsOf = be.getLevel(); standsDay = now; }
        double off = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(be.getBlockPos().getCenter());
        // a single basket that stands somewhere in a room is no counter
        boolean priced = joined(be, s, s.getValue(StallBlock.FACING).getClockWise()) || joined(be, s, s.getValue(StallBlock.FACING).getCounterClockWise());
        ps.pushPose();
        ps.translate(0.5, 0, 0.5);
        // so that the front is toward -z, and x runs to the customer's right
        ps.mulPose(Axis.YP.rotationDegrees(180 - s.getValue(StallBlock.FACING).toYRot()));
        ps.translate(-0.5, 0, -0.5);
        for (int k = 0; k < 2; k++) {
            int i = part * 2 + k;
            TownTrades.Ware w = wares.get(i);
            // seen by the customer from left to right: from +x down
            float x = k == 0 ? 0.75f : 0.25f;
            if (be.left(i) > 0) goods(w.what(), Math.min(be.left(i), 6), x, i, ps, buf, light);
            if (priced && off < 24 * 24) tag(w.price(), x, ps, buf, light);
        }
        ps.popPose();
    }

    private static boolean joined(StallBlock.Entity be, BlockState s, net.minecraft.core.Direction to) {
        BlockState n = be.getLevel().getBlockState(be.getBlockPos().relative(to));
        return n.is(s.getBlock()) && n.getValue(StallBlock.FACING) == s.getValue(StallBlock.FACING);
    }

    private static boolean bottle(ItemStack s) {
        String n = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        return n.endsWith("_ink") || n.endsWith("bottle") || n.equals("ink_vial") || n.equals("inkwell");
    }

    private static boolean heap(ItemStack s) {
        return s.is(Items.BREAD) || s.is(Items.COOKIE) || s.is(Items.APPLE) || s.is(Items.SWEET_BERRIES) || s.is(Items.GLOW_BERRIES) || s.is(Items.RED_MUSHROOM) || s.is(com.fimkov.witchsatelier.registry.ModItems.WOODCRUOR.get());
    }

    /** To a place on the board: across, and up the slope from its front edge (both in blocks). */
    private static void onBoard(PoseStack ps, float x, float v) {
        ps.translate(x, TOP + Mth.sin(SLOPE * Mth.DEG_TO_RAD) * v, FRONT + Mth.cos(SLOPE * Mth.DEG_TO_RAD) * v);
    }

    private void goods(ItemStack s, int left, float x, int seed, PoseStack ps, MultiBufferSource buf, int light) {
        var items = Minecraft.getInstance().getItemRenderer();
        var level = Minecraft.getInstance().level;
        if (s.getItem() instanceof WitchAttireItem) { stand(s, x, ps, buf, light); return; }
        if (heap(s)) {
            // a wooden tub, tipped with the board, full to over the brim
            ps.pushPose();
            onBoard(ps, x, 0.44f);
            ps.mulPose(Axis.XP.rotationDegrees(-SLOPE * 0.7f));
            ps.pushPose();
            ps.scale(0.44f, 0.25f, 0.6f);
            ps.translate(-0.5, -0.1, -0.5);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(Blocks.COMPOSTER.defaultBlockState(), ps, buf, light, OverlayTexture.NO_OVERLAY);
            ps.popPose();
            int n = left >= 4 ? 11 : 3 + left * 2;
            for (int i = 0; i < n; i++) {
                ps.pushPose();
                float a = i * 2.4f + seed, d = i == n - 1 ? 0 : 0.055f + 0.05f * (i % 3);
                ps.translate(Mth.cos(a) * d * 0.8f, 0.17f + 0.012f * i, Mth.sin(a) * d * 1.45f);
                ps.mulPose(Axis.YP.rotationDegrees(i * 67 + seed * 31));
                ps.mulPose(Axis.XP.rotationDegrees(62 + 20 * Mth.sin(i * 1.7f)));
                ps.scale(0.27f, 0.27f, 0.27f);
                items.renderStatic(s, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, ps, buf, level, seed);
                ps.popPose();
            }
            ps.popPose();
            return;
        }
        // a glyph plate shows its face as its picture does
        boolean plate = s.is(com.fimkov.witchsatelier.registry.ModItems.GLYPH_PLATE.get());
        boolean up = bottle(s), solid = !plate && s.getItem() instanceof BlockItem && items.getModel(s, level, null, 0).isGui3d();
        int n = Math.min(left, up ? 6 : solid ? s.getCount() > 1 ? 4 : 1 : 4);
        for (int i = 0; i < n; i++) {
            ps.pushPose();
            if (n == 1) onBoard(ps, x, 0.42f);
            else onBoard(ps, x + (i % 2 == 0 ? 0.105f : -0.105f), up ? 0.16f + 0.27f * (i / 2) : 0.24f + 0.4f * (i / 2));
            float turn = Mth.sin(i * 5.3f + seed * 2.1f);
            if (up) {
                // standing, their feet let into the cloth
                ps.translate(0, 0.115, 0);
                ps.mulPose(Axis.YP.rotationDegrees(180 + turn * 14));
                float k = solid ? 0.62f : 0.3f;
                ps.scale(k, k, k);
            } else if (solid) {
                float k = n == 1 ? 0.8f : 0.38f;
                // cloth lies there in folded pieces
                boolean cloth = s.is(net.minecraft.tags.ItemTags.WOOL);
                ps.mulPose(Axis.XP.rotationDegrees(-SLOPE));
                ps.translate(0, k * (cloth ? 0.09f : 0.25f), 0);
                ps.mulPose(Axis.YP.rotationDegrees(180 + turn * 10));
                ps.scale(k, cloth ? k * 0.35f : k, k);
            } else {
                ps.mulPose(Axis.XP.rotationDegrees(-SLOPE));
                ps.translate(0, 0.012 + 0.002 * i, 0);
                // flat on its back, its top to the seller
                ps.mulPose(Axis.XP.rotationDegrees(90));
                ps.mulPose(Axis.ZP.rotationDegrees(180 + turn * 9));
                ps.mulPose(Axis.YP.rotationDegrees(180));
                float k = n == 1 ? 0.55f : 0.34f;
                ps.scale(k, k, k);
            }
            items.renderStatic(s, plate ? ItemDisplayContext.GUI : ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, ps, buf, level, seed);
            ps.popPose();
        }
    }

    /** A hat or a cloak as it is worn, on a turned post. */
    private void stand(ItemStack s, float x, PoseStack ps, MultiBufferSource buf, int light) {
        ArmorStand a = stands.computeIfAbsent(s, q -> {
            ArmorStand n = new ArmorStand(Minecraft.getInstance().level, 0, 0, 0);
            n.setInvisible(true);
            n.setItemSlot(q.getItem() instanceof net.minecraft.world.item.Equipable e ? e.getEquipmentSlot() : EquipmentSlot.HEAD, q.copy());
            return n;
        });
        boolean head = !a.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
        ps.pushPose();
        onBoard(ps, x, 0.42f);
        ps.pushPose();
        ps.scale(0.32f, head ? 0.2f : 0.55f, 0.32f);
        ps.translate(-0.5, -0.1, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(Blocks.DARK_OAK_FENCE.defaultBlockState(), ps, buf, light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
        float k = head ? 0.5f : 0.36f;
        // a pointed cap sits on the crown, a mask comes down to the chin
        boolean cap = s.is(com.fimkov.witchsatelier.item.attire.WitchAttire.POINTED_HATS);
        ps.translate(0, head ? 0.12 - (cap ? 1.8 : 1.42) * k : 0.02 - 0.3 * k, 0);
        ps.scale(k, k, k);
        Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(a).render(a, 180, 0, ps, buf, light);
        ps.popPose();
    }

    /** A wooden tag on the front edge: the price and an emerald. */
    private void tag(int price, float x, PoseStack ps, MultiBufferSource buf, int light) {
        ps.pushPose();
        ps.translate(x, 0.655, -0.012);
        ps.mulPose(Axis.XP.rotationDegrees(6));
        ps.pushPose();
        ps.scale(0.34f, 0.2f, 0.3f);
        ps.mulPose(Axis.XP.rotationDegrees(-90));
        ps.translate(-0.5, 0, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(Blocks.BIRCH_PRESSURE_PLATE.defaultBlockState(), ps, buf, light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
        ps.pushPose();
        ps.translate(-0.065, 0, -0.022);
        ps.mulPose(Axis.YP.rotationDegrees(180));
        ps.scale(0.12f, 0.12f, 0.05f);
        Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(Items.EMERALD), ItemDisplayContext.GUI, light, OverlayTexture.NO_OVERLAY, ps, buf, Minecraft.getInstance().level, 0);
        ps.popPose();
        String t = Integer.toString(price);
        float z = t.length() > 1 ? 0.0105f : 0.0135f;
        ps.translate(t.length() > 1 ? 0.075 : 0.06, 3.9 * z, -0.024);
        ps.scale(-z, -z, z);
        font.drawInBatch(t, -font.width(t) / 2f, 0, 0xFF3A2614, false, ps.last().pose(), buf, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        ps.popPose();
    }

    @Override
    public int getViewDistance() { return 40; }
}
