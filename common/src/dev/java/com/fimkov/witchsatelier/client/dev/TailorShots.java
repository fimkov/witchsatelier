package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.block.TailorTableBlock;
import com.fimkov.witchsatelier.block.Tailoring;
import com.fimkov.witchsatelier.client.TailorScreen;
import com.fimkov.witchsatelier.client.model.HatSway;
import com.fimkov.witchsatelier.item.attire.Sewn;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The tailor's table and what is sewn at it: {@code tailor_...}. */
final class TailorShots {
    private TailorShots() {}

    private static final BlockPos TABLE = VisualCheck.BASE.above();
    private static final double FLOOR = VisualCheck.BASE.getY() + 1;
    /** The two of the drawing. */
    private static final Sewn HAT = new Sewn("bent", "stars", "star", DyeColor.BLUE, DyeColor.YELLOW, DyeColor.YELLOW, 0), ROBE = new Sewn("robe", "stars", "none", DyeColor.RED, DyeColor.BROWN, DyeColor.WHITE, 0),
            CRAFT = new Sewn("craft", "band", "none", DyeColor.BLUE, DyeColor.CYAN, DyeColor.YELLOW, 0);
    private static final DyeColor[][] DYES = {{DyeColor.BLUE, DyeColor.YELLOW, DyeColor.WHITE}, {DyeColor.GREEN, DyeColor.BROWN, DyeColor.ORANGE}, {DyeColor.PURPLE, DyeColor.PINK, DyeColor.WHITE}, {DyeColor.RED, DyeColor.BLACK, DyeColor.YELLOW},
            {DyeColor.CYAN, DyeColor.GRAY, DyeColor.WHITE}, {DyeColor.BROWN, DyeColor.ORANGE, DyeColor.LIME}, {DyeColor.BLACK, DyeColor.LIGHT_GRAY, DyeColor.RED}};
    private static final List<Entity> FOLK = new ArrayList<>();

    static void add(List<VisualCheck.Shot> out) {
        for (String n : new String[]{"hat", "cloak", "alter"}) shot(out, "tailor_screen_" + n, new Vec3(0.5, FLOOR + 1.6, 2.6), 30);
        film(out, "film_tailor_sewing", new Vec3(0.5, FLOOR + 1.6, 2.6), 0, 330);
        shot(out, "tailor_table", new Vec3(1.9, FLOOR + 1.75, -1.1), 46, 34);
        shot(out, "tailor_table_back", new Vec3(-0.9, FLOOR + 1.75, 2.1), 226, 34);
        for (String n : new String[]{"hats", "hats_back", "hats_side", "hats_low", "hats_high", "cloaks", "cloaks_back", "cloaks_side", "cloaks_low", "cloaks_high", "poses", "poses_back", "others"}) shot(out, "tailor_" + n, new Vec3(0.5, FLOOR + 1.5, 9), 2);
        shot(out, "tailor_items", new Vec3(0.5, FLOOR + 1.6, 4.2), 14);
        shot(out, "tailor_inventory", new Vec3(0.5, FLOOR + 1.6, 4.2), 0);
        shot(out, "tailor_first_person", new Vec3(0.5, FLOOR + 1.6, 4.2), 50);
        film(out, "film_tailor_walk", new Vec3(0.5, FLOOR + 1.4, 8), 4, 250);
        out.add(new VisualCheck.Shot("kalhn_tab_0", 60, l -> tab(0), new Vec3(0.5, 222, 0.5), 0, 0, false));
        out.add(new VisualCheck.Shot("kalhn_tab_1", 60, l -> tab(1), new Vec3(0.5, 222, 0.5), 0, 0, false));
        out.add(new VisualCheck.Shot("kalhn_tailor_sit", 90, TailorShots::sits, new Vec3(0.5, 222, 0.5), 0, 0, false));
    }

    private static void shot(List<VisualCheck.Shot> out, String name, Vec3 eye, float pitch) { shot(out, name, eye, 180, pitch); }

    private static void shot(List<VisualCheck.Shot> out, String name, Vec3 eye, float yaw, float pitch) {
        out.add(new VisualCheck.Shot(name, 70, l -> stage(l, name), eye, yaw, pitch, name.endsWith("first_person")));
    }

    private static void film(List<VisualCheck.Shot> out, String name, Vec3 eye, float pitch, int ticks) {
        out.add(new VisualCheck.Shot(name, 50, l -> stage(l, name), eye, 180, pitch, false, ticks, (l, t) -> {}));
    }

    static boolean owns(VisualCheck.Shot s) { return s.name().contains("tailor_") && !s.name().startsWith("kalhn_"); }

    private static Sewn piece(String cut, int i, int size) {
        boolean cloak = Sewn.CLOAKS.contains(cut);
        List<String> patterns = cloak ? Sewn.CLOAK_PATTERNS : Sewn.HAT_PATTERNS;
        DyeColor[] d = DYES[i % DYES.length];
        return new Sewn(cut, patterns.get(i % patterns.size()), cloak ? "none" : Sewn.TIPS.get(i % Sewn.TIPS.size()), d[0], d[1], d[2], size);
    }

    private static void stage(ServerLevel l, String name) {
        VisualCheck.clear(l, VisualCheck.BASE, 12);
        VisualCheck.platform(l, VisualCheck.BASE, 12);
        l.setDayTime(5000);
        l.getEntities(EntityType.ARMOR_STAND, e -> true).forEach(Entity::discard);
        l.getEntities(EntityType.ITEM_FRAME, e -> true).forEach(Entity::discard);
        l.getEntities(EntityType.ITEM, e -> true).forEach(Entity::discard);
        var p = VisualCheck.player(l.getServer());
        p.getInventory().clearContent();
        boolean screen = name.contains("screen") || name.contains("sewing");
        p.setInvisible(!screen && !name.endsWith("first_person") && !name.endsWith("inventory"));
        if (screen || name.contains("tailor_table")) l.setBlockAndUpdate(TABLE, ModBlocks.TAILOR_TABLE.get().defaultBlockState().setValue(TailorTableBlock.FACING, screen ? Direction.SOUTH : Direction.NORTH));
        if (screen) {
            p.getInventory().setItem(3, new ItemStack(Items.WHITE_WOOL, 40));
            p.getInventory().setItem(4, new ItemStack(Items.STRING, 40));
            if (name.endsWith("alter")) p.getInventory().setItem(p.getInventory().selected, Tailoring.piece(piece("slouch", 2, 0)));
        }
        if (name.endsWith("inventory") || name.endsWith("first_person")) {
            for (int i = 0; i < 7; i++) {
                p.getInventory().setItem(i, Tailoring.piece(piece(Sewn.HATS.get(i), i, 0)));
                p.getInventory().setItem(9 + i, Tailoring.piece(piece(Sewn.CLOAKS.get(i), i, 0)));
                p.getInventory().setItem(18 + i, Tailoring.piece(piece(Sewn.HATS.get(i), i + 3, Sewn.most(Sewn.HATS.get(i)))));
            }
            p.getInventory().setItem(7, new ItemStack(ModItems.TAILOR_TABLE.get()));
            p.setItemSlot(EquipmentSlot.HEAD, Tailoring.piece(HAT));
            p.setItemSlot(EquipmentSlot.CHEST, Tailoring.piece(CRAFT));
        }
        if (name.endsWith("items")) {
            for (int x = -3; x <= 3; x++) for (int y = 1; y <= 4; y++) l.setBlockAndUpdate(VisualCheck.BASE.offset(x, y, -2), net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState());
            for (int i = 0; i < 7; i++) for (int k = 0; k < 2; k++) {
                var f = new ItemFrame(l, VisualCheck.BASE.offset(i - 3, 2 + k, -1), Direction.SOUTH);
                f.setItem(Tailoring.piece(piece((k == 1 ? Sewn.HATS : Sewn.CLOAKS).get(i), i, 0)), false);
                l.addFreshEntity(f);
                if (i % 2 == 0) { var e = new ItemEntity(l, i - 2.5, FLOOR, 1 + k, Tailoring.piece(piece((k == 1 ? Sewn.HATS : Sewn.CLOAKS).get(i), i, 0)), 0, 0, 0); e.setNeverPickUp(); l.addFreshEntity(e); }
            }
        }
        if (name.endsWith("others")) {
            LivingEntity[] of = {new ArmorStand(l, 0, 0, 0), new ArmorStand(l, 0, 0, 0), EntityType.ZOMBIE.create(l), EntityType.SKELETON.create(l), EntityType.PIGLIN.create(l)};
            for (int i = 0; i < of.length; i++) {
                float yaw = i == 1 ? 180 : 0;
                of[i].moveTo(-2.7 + i * 1.6, FLOOR, 1.5, yaw, 0);
                of[i].setYBodyRot(yaw);
                of[i].setYHeadRot(yaw);
                if (of[i] instanceof net.minecraft.world.entity.Mob m) { m.setNoAi(true); m.setPersistenceRequired(); m.setSilent(true); }
                of[i].setItemSlot(EquipmentSlot.HEAD, Tailoring.piece(piece(Sewn.HATS.get(i), i, 0)));
                of[i].setItemSlot(EquipmentSlot.CHEST, Tailoring.piece(piece(Sewn.CLOAKS.get(i), i, 0)));
                l.addFreshEntity(of[i]);
            }
        }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { mc.setScreen(null); away(mc); });
    }

    private static void away(Minecraft mc) {
        for (Entity e : FOLK) mc.level.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
        FOLK.clear();
        HatSway.testWind = null;
        TailorScreen.debugHand = null;
    }

    private static <T extends Entity> T put(Minecraft mc, T e, double x, double z, float yaw) {
        e.setId(Integer.MAX_VALUE - 300 - FOLK.size());
        e.moveTo(x, FLOOR, z, yaw, 0);
        e.xo = x; e.yo = FLOOR; e.zo = z;
        if (e instanceof LivingEntity p) { p.setYHeadRot(yaw); p.yHeadRotO = p.yBodyRot = p.yBodyRotO = yaw; }
        e.setOnGround(true);
        mc.level.addEntity(e);
        FOLK.add(e);
        return e;
    }

    /** Somebody else, of the slim or of the wide arms. */
    private static RemotePlayer someone(Minecraft mc, int i, double x, double z, float yaw, Sewn hat, Sewn cloak) {
        var p = new RemotePlayer(mc.level, new GameProfile(UUID.nameUUIDFromBytes(("tailored" + i).getBytes()), "Somebody"));
        p.setItemSlot(EquipmentSlot.HEAD, hat == null ? ItemStack.EMPTY : Tailoring.piece(hat));
        p.setItemSlot(EquipmentSlot.CHEST, cloak == null ? ItemStack.EMPTY : Tailoring.piece(cloak));
        return put(mc, p, x, z, yaw);
    }

    private static void folk(Minecraft mc, String name) {
        boolean hats = name.contains("_hats"), low = name.endsWith("_low"), high = name.endsWith("_high");
        float yaw = name.endsWith("_back") ? 180 : name.endsWith("_side") ? 90 : 0;
        if (hats || name.contains("_cloaks")) for (int i = 0; i < 7; i++) {
            String cut = (hats ? Sewn.HATS : Sewn.CLOAKS).get(i);
            Sewn l = piece(cut, i, low ? Sewn.least(cut) : high ? Sewn.most(cut) : 0);
            someone(mc, i, -3.9 + i * 1.45, 0.5, yaw, hats ? l : null, hats ? null : l);
        }
        if (name.contains("_poses")) for (int i = 0; i < 6; i++) {
            var p = someone(mc, i, -4.2 + i * 1.9, 0.5, yaw, piece(Sewn.HATS.get(i), i, 0), i % 2 == 0 ? piece("craft", i, 0) : piece(new String[]{"robe", "mantle", "ragged"}[i / 2], i, 0));
            if (i < 2) { p.setPose(Pose.CROUCHING); p.setShiftKeyDown(true); }
            if (i == 2) { p.setPose(Pose.SWIMMING); p.setSwimming(true); }
            if (i == 3) { p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS)); p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS)); p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD)); }
            if (i == 4) p.startRiding(put(mc, EntityType.HORSE.create(mc.level), p.getX(), 0.5, yaw + 40), true);
            if (i == 5) p.startRiding(put(mc, EntityType.BOAT.create(mc.level), p.getX(), 0.5, yaw + 40), true);
        }
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int film, int timer) {
        if (!owns(now)) return;
        String n = now.name();
        if (film < 0) {
            if (timer == 60) {
                mc.options.fov().set(n.contains("table") || n.contains("first_person") ? 60 : n.contains("items") ? 65 : 38);
                folk(mc, n);
                if (n.contains("screen") || n.contains("sewing")) {
                    var s = new TailorScreen(TABLE);
                    mc.setScreen(s);
                    if (n.endsWith("screen_hat")) show(s, HAT, CRAFT, 0);
                    if (n.endsWith("screen_cloak")) show(s, HAT, ROBE, 1);
                }
                if (n.endsWith("inventory")) mc.gameMode.setLocalMode(net.minecraft.world.level.GameType.SURVIVAL);
                if (n.endsWith("inventory")) mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                if (n.endsWith("walk")) {
                    HatSway.testWind = new Vec3(0.4, 0, 0.1);
                    walkers.clear();
                    for (int i = 0; i < 3; i++) walkers.add(someone(mc, i, -2.6, 1.6 - i * 1.5, -90, new Sewn[]{HAT, piece("tall", 1, 1), piece("slouch", 2, 0)}[i], new Sewn[]{CRAFT, ROBE, piece("mantle", 4, 0)}[i]));
                }
            }
            return;
        }
        if (n.endsWith("sewing")) sewing(mc, film);
        if (n.endsWith("walk")) walk(film);
        if (film >= now.film() - 1) { away(mc); mc.setScreen(null); }
    }

    private static void show(TailorScreen s, Sewn hat, Sewn cloak, int tab) {
        try {
            var f = TailorScreen.class.getDeclaredField("look");
            f.setAccessible(true);
            Sewn[] l = (Sewn[]) f.get(s);
            l[0] = hat;
            l[1] = cloak;
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        if (tab == 1) s.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_TAB, 0, 0);
    }

    private static final List<RemotePlayer> walkers = new ArrayList<>();

    /** They walk along, stop, sneak on, stand up again, turn and come back. */
    private static void walk(int t) {
        for (RemotePlayer p : walkers) {
            boolean back = t >= 140, sneak = t >= 80 && t < 130 || t >= 190 && t < 225;
            double v = t >= 20 && t < 60 ? 0.085 : t >= 85 && t < 125 ? 0.045 : t >= 155 && t < 185 ? -0.12 : t >= 195 && t < 220 ? -0.045 : 0;
            float yaw = back ? Math.min(90, -90 + (t - 140) * 15) : -90;
            p.setPose(sneak ? Pose.CROUCHING : Pose.STANDING);
            p.setShiftKeyDown(sneak);
            p.lerpTo(p.getX() + v, FLOOR, p.getZ(), yaw, 0, 1);
            p.lerpHeadTo(yaw, 1);
            p.setOnGround(true);
        }
    }

    private static final int[][] HAND = new int[2][2];

    /** A hat is chosen, dyed, made taller, turned and sewn, and a cloak after it. */
    private static void sewing(Minecraft mc, int t) {
        if (!(mc.screen instanceof TailorScreen s)) return;
        int r = s.width - 14 - 4 * 28 + 2;
        int[][] to = {{10, 70, 130}, {28, 70, 130, 1}, {45, r + 69, 54}, {55, r + 69, 54, 1}, {72, r + 41, 99, 1}, {90, r + 34, 156, 1}, {106, s.width / 2, 120}, {150, 70, 181}, {158, 70, 181, 1},
                {205, s.width / 2 + 32, 13, 1}, {222, 70, 58, 1}, {238, r + 13, 54}, {246, r + 41, 54, 1}, {262, r + 62, 125, 1}, {275, 70, 181}, {282, 70, 181, 1}, {9999, 60, 150}};
        if (t == 1) HAND[1] = new int[]{s.width / 2 + 40, 150};
        int k = 0;
        while (to[k][0] < t) k++;
        int from = k == 0 ? 0 : to[k - 1][0];
        float a = Math.min(1, (t - from) / (float) Math.min(14, to[k][0] - from));
        a = a * a * (3 - 2 * a);
        if (t == from + 1) HAND[0] = HAND[1].clone();
        HAND[1] = new int[]{Math.round(HAND[0][0] + (to[k][1] - HAND[0][0]) * a), Math.round(HAND[0][1] + (to[k][2] - HAND[0][1]) * a)};
        TailorScreen.debugHand = HAND[1];
        if (t == to[k][0] && to[k].length > 3) { s.mouseClicked(to[k][1], to[k][2], 0); s.mouseReleased(to[k][1], to[k][2], 0); }
        if (t == 110 || t == 116) s.mouseScrolled(0, 0, 0, 1);
        if (t == 122) s.mouseClicked(s.width / 2.0, 120, 1);
        if (t > 122 && t < 140) s.mouseDragged(0, 0, 1, 9, 0);
        if (t == 140) s.mouseReleased(0, 0, 1);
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
}
