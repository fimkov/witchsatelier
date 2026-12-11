package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Every item of the mod, one by one, for a review of how it looks: held in the main hand and in the off hand (first
 * person), held in both hands seen from the front (third person), and, for items that place a block, standing on the
 * floor. Shots are named {@code item_<id>_main|off|3p|placed}.
 */
final class ItemShots {
    private ItemShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("item_");
    }

    static List<Item> items() {
        return BuiltInRegistries.ITEM.stream()
                .filter(i -> BuiltInRegistries.ITEM.getKey(i).getNamespace().equals(WitchsAtelier.MODID)).toList();
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        Vec3 eye = new Vec3(0.5, 222.62, 0.5);
        for (Item item : items()) {
            String id = BuiltInRegistries.ITEM.getKey(item).getPath();
            out.add(new VisualCheck.Shot("item_" + id + "_main", 30, l -> hold(l, item, true, false), eye, 180, 10, true));
            out.add(new VisualCheck.Shot("item_" + id + "_off", 30, l -> hold(l, item, false, true), eye, 180, 10, true));
            out.add(new VisualCheck.Shot("item_" + id + "_3p", 34, l -> hold(l, item, true, true), eye, 180, 8, false));
            if (item instanceof BlockItem)
                out.add(new VisualCheck.Shot("item_" + id + "_placed", 34, l -> place(l, item), new Vec3(0.5, 222.62, 3.0), 180, 24, false));
        }
        WitchsAtelier.LOGGER.info("[visualcheck] item shots: {} items, {} shots", items().size(), out.size());
        return out;
    }

    private static void stage(ServerLevel l) {
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
    }

    private static void hold(ServerLevel l, Item item, boolean main, boolean off) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        p.setItemSlot(EquipmentSlot.MAINHAND, main ? new ItemStack(item) : ItemStack.EMPTY);
        p.setItemSlot(EquipmentSlot.OFFHAND, off ? new ItemStack(item) : ItemStack.EMPTY);
    }

    /** Places the item's block a little in front of the player, through the item, so it faces the way a player would set it. */
    private static void place(ServerLevel l, Item item) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null || !(item instanceof BlockItem bi)) return;
        p.getInventory().clearContent();
        p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        ItemStack stack = new ItemStack(item);
        p.setItemSlot(EquipmentSlot.MAINHAND, stack);
        p.moveTo(0.5, BASE.getY() + 1, 3.0, 180, 24);
        BlockPos floor = BASE.offset(0, 0, 0);
        if (BuiltInRegistries.ITEM.getKey(item).getPath().endsWith("sapling"))
            l.setBlock(floor, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        var hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
        var result = bi.place(new BlockPlaceContext(new UseOnContext(p, InteractionHand.MAIN_HAND, hit)));
        WitchsAtelier.LOGGER.info("[visualcheck] item {} placed: {}", BuiltInRegistries.ITEM.getKey(item), result);
        p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (mc.screen != null) mc.setScreen(null);
        if (now.name().endsWith("_3p") && timer <= 30) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
    }
}
