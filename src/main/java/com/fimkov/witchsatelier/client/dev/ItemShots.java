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
            if (item instanceof net.minecraft.world.item.Equipable) {
                out.add(new VisualCheck.Shot("item_" + id + "_worn", 34, l -> wear(l, item), eye, 180, 8, false));
                out.add(new VisualCheck.Shot("item_" + id + "_wornback", 34, l -> wear(l, item), eye, 180, 8, false));
            }
            if (item instanceof BlockItem)
                out.add(new VisualCheck.Shot("item_" + id + "_placed", 34, l -> place(l, item), new Vec3(0.5, 222.62, 3.0), 180, 24, false));
        }
        for (int look = 0; look < 3; look++) {
            int k = look;
            out.add(new VisualCheck.Shot("item_hats_look" + look, 40, l -> hatStands(l, k), new Vec3(0.5, 222.9, 7.2), 180, -4, true));
        }
        out.add(new VisualCheck.Shot("item_hats_sway", 20, l -> swayStage(l), new Vec3(0.5, 223.5, 5.2), 180, 2, true, 150, ItemShots::sway));
        out.add(new VisualCheck.Shot("item_hats_player_apprentice", 20, l -> wearerStage(l), new Vec3(0.1, 224.1, 5.3), 180, 14, true, 175, (l, t) -> wearer(l, t, com.fimkov.witchsatelier.registry.ModItems.APPRENTICE_HAT.get())));
        out.add(new VisualCheck.Shot("item_hats_player_witch", 20, l -> wearerStage(l), new Vec3(0.1, 224.1, 5.3), 180, 14, true, 175, (l, t) -> wearer(l, t, com.fimkov.witchsatelier.registry.ModItems.WITCH_HAT.get())));
        out.add(new VisualCheck.Shot("item_hats_player_brimhat", 20, l -> wearerStage(l), new Vec3(0.1, 224.1, 5.3), 180, 14, true, 175, (l, t) -> wearer(l, t, com.fimkov.witchsatelier.registry.ModItems.BRIMHAT_HAT.get())));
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

    /** Puts the item on where it is worn, hands empty. */
    private static void wear(ServerLevel l, Item item) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
        ItemStack stack = new ItemStack(item);
        p.setItemSlot(p.getEquipmentSlotForItem(stack), stack);
    }

    /** Both hats on armour stands, each seen from the front, the side and the back, in the given bend. */
    private static void hatStands(ServerLevel l, int look) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        if (p != null) {
            p.getInventory().clearContent();
            for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
            p.setInvisible(true);
        }
        l.getEntities(net.minecraft.world.entity.EntityType.ARMOR_STAND, e -> true).forEach(e -> e.discard());
        Item[] hats = {com.fimkov.witchsatelier.registry.ModItems.APPRENTICE_HAT.get(), com.fimkov.witchsatelier.registry.ModItems.WITCH_HAT.get(),
                com.fimkov.witchsatelier.registry.ModItems.BRIMHAT_HAT.get()};
        float[] yaws = {0, 90};
        for (int h = 0; h < 3; h++)
            for (int i = 0; i < 2; i++) {
                var stand = new net.minecraft.world.entity.decoration.ArmorStand(l, 0.5 - 3.3 + (h * 2 + i) * 1.32, BASE.getY() + 1, 0.4);
                stand.moveTo(stand.getX(), stand.getY(), stand.getZ(), yaws[i], 0);
                stand.setYHeadRot(yaws[i]);
                stand.setYBodyRot(yaws[i]);
                stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(hats[h]));
                l.addFreshEntity(stand);
            }
    }

    private static final java.util.List<net.minecraft.world.entity.decoration.ArmorStand> WALKERS = new java.util.ArrayList<>();

    private static void swayStage(ServerLevel l) {
        hatStands(l, 0);
        l.getEntities(net.minecraft.world.entity.EntityType.ARMOR_STAND, e -> true).forEach(e -> e.discard());
        WALKERS.clear();
        Item[] hats = {com.fimkov.witchsatelier.registry.ModItems.APPRENTICE_HAT.get(), com.fimkov.witchsatelier.registry.ModItems.WITCH_HAT.get()};
        for (int h = 0; h < 2; h++) {
            var stand = new net.minecraft.world.entity.decoration.ArmorStand(l, -2.2, BASE.getY() + 1, 0.5 - h * 1.6);
            stand.setNoGravity(true);
            stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(hats[h]));
            stand.moveTo(-2.2, BASE.getY() + 1, 0.5 - h * 1.6, -90, 0);
            l.addFreshEntity(stand);
            WALKERS.add(stand);
        }
    }

    /** Walks the hats right, stops dead, turns, walks back with two hops, and stops again. */
    private static void sway(ServerLevel l, int t) {
        if (t == 1) { var mc = net.minecraft.client.Minecraft.getInstance(); mc.execute(() -> mc.options.fov().set(40)); }
        for (int i = 0; i < WALKERS.size(); i++) {
            var s = WALKERS.get(i);
            int u = t - i * 6;
            double x, y = BASE.getY() + 1;
            float yaw;
            if (u < 20) { x = -2.2; yaw = -90; }
            else if (u < 45) { x = -2.2 + (u - 20) * 0.2; yaw = -90; }
            else if (u < 70) { x = 2.8; yaw = u < 62 ? -90 : -90 + (u - 62) * 22.5f; }
            else if (u < 100) {
                x = 2.8 - (u - 70) * 0.17; yaw = 90;
                int hop = (u - 74) % 13;
                if (u >= 74 && hop < 10) y += 1.2 * hop * (10 - hop) / 25.0;
            } else { x = 2.8 - 30 * 0.17; yaw = 90; }
            s.moveTo(x, y, s.getZ(), yaw, 0);
            s.setYHeadRot(yaw);
            s.setYBodyRot(yaw);
        }
    }

    private static net.minecraft.client.player.RemotePlayer wearer;
    private static double wx, wy, wvy;

    private static void wearerStage(ServerLevel l) {
        stage(l);
        l.getEntities(net.minecraft.world.entity.EntityType.ARMOR_STAND, e -> true).forEach(e -> e.discard());
        var p = VisualCheck.player(l.getServer());
        if (p != null) {
            p.getInventory().clearContent();
            for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
        }
    }

    /**
     * Someone in a hat, as another player sees her from the side: she stands in a breeze, walks, stops dead, hops twice
     * on the spot, turns to face the camera, walks back hopping, and stands again.
     */
    private static void wearer(ServerLevel l, int t, Item hat) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level == null) return;
            double ground = BASE.getY() + 1;
            if (t == 1) {
                mc.options.hideGui = true;
                mc.options.fov().set(55);
                com.fimkov.witchsatelier.client.model.HatSway.testWind = new Vec3(0.55, 0, 0.1);
                if (wearer != null) mc.level.removeEntity(wearer.getId(), net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                wearer = new net.minecraft.client.player.RemotePlayer(mc.level,
                        new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("hatwearer".getBytes()), "Wearer"));
                wearer.setId(Integer.MAX_VALUE - 91);
                wx = -1.6; wy = ground; wvy = 0;
                wearer.moveTo(wx, wy, 0.5, -90, 0);
                wearer.xo = wx; wearer.yo = wy; wearer.zo = 0.5;
                wearer.setYHeadRot(-90); wearer.yHeadRotO = -90; wearer.yBodyRot = -90; wearer.yBodyRotO = -90;
                wearer.setItemSlot(EquipmentSlot.HEAD, new ItemStack(hat));
                mc.level.addEntity(wearer);
            }
            if (wearer == null || t < 2) return;
            double vx = t >= 20 && t < 34 ? 0.22 : t >= 88 && t < 104 ? -0.2 : 0;
            boolean onGround = wy <= ground + 1e-4;
            if (onGround && (t == 50 || t == 64 || t == 92 || t == 108)) wvy = 0.42;
            wx += vx;
            wy += wvy;
            if (wy <= ground) { wy = ground; wvy = 0; } else wvy = (wvy - 0.08) * 0.98;
            float yaw = t < 80 ? -90 : t < 88 ? -90 + (t - 80) * 22.5f : 90;
            wearer.lerpTo(wx, wy, 0.5, yaw, 0, 1);
            wearer.lerpHeadTo(yaw, 1);
            wearer.setOnGround(wy <= ground + 1e-4);
            if (t >= 172) {
                mc.options.hideGui = false;
                mc.options.fov().set(70);
                com.fimkov.witchsatelier.client.model.HatSway.testWind = null;
                mc.level.removeEntity(wearer.getId(), net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                wearer = null;
            }
        });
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
        if (timer <= 30) mc.options.fov().set(now.name().startsWith("item_hats") ? 40 : 70);
        if ((now.name().endsWith("_3p") || now.name().endsWith("_worn")) && timer <= 30) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if (now.name().endsWith("_wornback") && timer <= 30) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }
}
