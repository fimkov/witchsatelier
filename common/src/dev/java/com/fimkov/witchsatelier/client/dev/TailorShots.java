package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.client.TailorMock;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The drawing of the tailor's table: {@code tailor_...}. */
final class TailorShots {
    private TailorShots() {}

    static void add(List<VisualCheck.Shot> out) {
        shot(out, "kalhn_tailor_hat", new TailorMock[1], () -> new TailorMock(false, "bent", "stars", "star", "craft", "band", 28, 11, 9, 4, 4));
        shot(out, "kalhn_tailor_cloak", new TailorMock[1], () -> new TailorMock(true, "bent", "stars", "star", "robe", "stars", 205, 14, 12, 0, 0));
        out.add(new VisualCheck.Shot("kalhn_tab_0", 60, l -> tab(0), new Vec3(0.5, 222, 0.5), 0, 0, false));
        out.add(new VisualCheck.Shot("kalhn_tab_1", 60, l -> tab(1), new Vec3(0.5, 222, 0.5), 0, 0, false));
        out.add(new VisualCheck.Shot("kalhn_tailor_sit", 90, TailorShots::sits, new Vec3(0.5, 222, 0.5), 0, 0, false));
    }

    /** The mod's page in the creative menu, scrolled so far. */
    private static void tab(float scroll) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            var screen = new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false);
            mc.gameMode.setLocalMode(net.minecraft.world.level.GameType.CREATIVE);
            mc.setScreen(screen);
            try {
                var to = net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
                to.setAccessible(true);
                to.invoke(screen, com.fimkov.witchsatelier.registry.ModItems.TAB.get());
                screen.getMenu().scrollTo(scroll);
            } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        });
    }

    /** One sits on a stool at a table of the town, seen from the side; and all the furniture in the hand's row. */
    private static void sits(net.minecraft.server.level.ServerLevel l) {
        var at = VisualCheck.BASE.offset(3, 1, 3);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) { l.setBlockAndUpdate(at.offset(x, -1, z), net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState()); for (int y = 0; y < 4; y++) l.setBlockAndUpdate(at.offset(x, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()); }
        l.setBlockAndUpdate(at, com.fimkov.witchsatelier.registry.ModBlocks.STOOL.get().defaultBlockState());
        l.setBlockAndUpdate(at.east(), com.fimkov.witchsatelier.registry.ModBlocks.HOUSE_TABLE.get().defaultBlockState());
        l.setDayTime(5000);
        var p = VisualCheck.player(l.getServer());
        p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        p.getInventory().clearContent();
        int n = 0;
        for (var i : List.of(com.fimkov.witchsatelier.registry.ModItems.HOUSE_TABLE, com.fimkov.witchsatelier.registry.ModItems.ATELIER_TABLE, com.fimkov.witchsatelier.registry.ModItems.STOOL, com.fimkov.witchsatelier.registry.ModItems.SLATE_BOARD, com.fimkov.witchsatelier.registry.ModItems.TOY_BOX, com.fimkov.witchsatelier.registry.ModItems.STALL)) p.getInventory().setItem(n++, new net.minecraft.world.item.ItemStack(i.get()));
        p.getInventory().setItem(n++, com.fimkov.witchsatelier.block.HatBlock.of(1));
        p.getInventory().setItem(n++, com.fimkov.witchsatelier.block.HatBlock.of(2));
        p.getInventory().setItem(n, com.fimkov.witchsatelier.block.HerbBundleBlock.of(2));
        p.teleportTo(l, at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, -60, 5);
        VisualCheck.later(l, 20, () -> com.fimkov.witchsatelier.entity.SeatEntity.sit(l, at, p));
        Minecraft.getInstance().execute(() -> { Minecraft.getInstance().setScreen(null); Minecraft.getInstance().options.hideGui = false; Minecraft.getInstance().options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); });
    }

    private static void shot(List<VisualCheck.Shot> out, String name, TailorMock[] of, java.util.function.Supplier<TailorMock> made) {
        out.add(new VisualCheck.Shot(name, 60, l -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(of[0] = made.get())), new Vec3(0.5, 222, 0.5), 0, 0, false));
    }
}
