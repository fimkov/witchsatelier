package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.BadAppleShow;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.gametest.SoleSketches;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.attire.SoleWear;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Dev checks with a log trail: a Bad Apple show wiped away with a rag, a Pyreball Seal smelting ore and stone as well as
 * cooking meat, and the glyph on flying soles wearing (and fading) while the shoes themselves take no damage.
 */
final class CheckShots {
    private CheckShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("check_") || s.name().equals("canvas_worn_boots");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(new VisualCheck.Shot("check_apple_wipe", 30, CheckShots::appleStage, new Vec3(0.5, 224.2, 3.0), 180, 52, false, 200, CheckShots::appleDuring));
        out.add(new VisualCheck.Shot("check_pyreball_smelt", 30, CheckShots::pyreStage, new Vec3(0.5, 223.4, 4.2), 180, 22, false, 260, CheckShots::pyreDuring));
        out.add(new VisualCheck.Shot("check_sole_fly", 30, CheckShots::soleStage, new Vec3(0.5, 226.6, 4.5), 180, 20, false, 200, CheckShots::soleDuring));
        out.add(new VisualCheck.Shot("canvas_worn_boots", 40, l -> wornInHand(l, 180), new Vec3(0.5, 222.62, 0.5), 180, 0, true));
        out.add(new VisualCheck.Shot("check_sole_tooltip", 40, l -> wornInHand(l, 180), new Vec3(0.5, 222.62, 0.5), 180, 0, true));
        // looking through a joined window at a gold block just outside its pair, then breaking it, then striking a pig there
        out.add(new VisualCheck.Shot("check_wwpick", 40, l -> reachStage(l, false), new Vec3(-3.5, 223, 0.5), 90, 0, true));
        out.add(new VisualCheck.Shot("check_wwbreak", 40, l -> reachStage(l, false), new Vec3(-3.5, 223, 0.5), 90, 0, true));
        out.add(new VisualCheck.Shot("check_wwpig", 40, l -> reachStage(l, true), new Vec3(-3.5, 223, 0.5), 90, 21, true));
        // the same through a window onto a far place sent as a snapshot: picked, broken and built on with payloads of our own
        out.add(new VisualCheck.Shot("check_wwfarpick", 80, CheckShots::farStage, new Vec3(-3.5, 223, 0.5), 90, 0, true));
        out.add(new VisualCheck.Shot("check_wwfarbreak", 80, CheckShots::farStage, new Vec3(-3.5, 223, 0.5), 90, 0, true));
        out.add(new VisualCheck.Shot("check_wwfarplace", 80, CheckShots::farStage, new Vec3(-3.5, 223, 0.5), 90, 0, true));
        return out;
    }

    // ---- Bad Apple, wiped with a rag ---------------------------------------------------------------------------

    private static SurfacePlane appleFloor;
    private static Pt appleMiddle;

    private static void appleStage(ServerLevel l) {
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.platform(l, BASE, 10);
        appleFloor = SurfacePlane.of(BASE, Direction.UP);
        appleMiddle = appleFloor.toUV(new Vec3(0.5, BASE.getY() + 1, 0.5));
        var g = new GlyphSketch(appleMiddle, 1.4).ring(0, 362).sigil(Sigil.APPLE, 1.0);
        GlyphService.inscribe(l, appleFloor, g.strokes, VisualCheck.player(l.getServer()));
    }

    private static void appleDuring(ServerLevel l, int t) {
        if (t != 100) return;
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (p == null || appleFloor == null) return;
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.RAG.get()));
        // a rag's swipe well inside the show's ring, away from its middle
        double u = appleMiddle.x() + 0.6, v = appleMiddle.y() + 0.3;
        WitchsAtelier.LOGGER.info("[check] apple: wiping with a rag at ({}, {}), {} from the middle", String.format("%.2f", u),
                String.format("%.2f", v), String.format("%.2f", Math.hypot(0.6, 0.3)));
        GlyphService.handleErase(p, appleFloor, u, v, 0.35);
    }

    // ---- Pyreball smelting -----------------------------------------------------------------------------------

    private static final List<ItemEntity> PYRE = new ArrayList<>();

    private static void pyreStage(ServerLevel l) {
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.platform(l, BASE, 10);
        PYRE.clear();
        SurfacePlane floor = SurfacePlane.of(BASE, Direction.UP);
        Pt c = floor.toUV(new Vec3(0.5, BASE.getY() + 1, 0.5));
        var page = GlyphLibrary.draw(GlyphLibrary.byName("pyreball"), RandomSource.create(11), false, InkType.CONJURING);
        double k = 1.4 / GlyphLibrary.OUTER_RADIUS;
        List<double[]> strokes = new ArrayList<>();
        for (var s : page.strokes()) {
            float[] f = s.pts();
            double[] d = new double[f.length];
            for (int i = 0; i + 1 < f.length; i += 2) {
                d[i] = c.x() + f[i] * k;
                d[i + 1] = c.y() + f[i + 1] * k;
            }
            strokes.add(d);
        }
        GlyphService.inscribe(l, floor, strokes, InkType.LASTING, null);
    }

    private static void pyreDuring(ServerLevel l, int t) {
        if (t == 20) {
            var spells = GlyphService.activeSpells(l).stream().map(s -> s.program.summary()).collect(Collectors.joining("; "));
            WitchsAtelier.LOGGER.info("[check] pyreball: spells lit: {}", spells.isEmpty() ? "none" : spells);
        }
        if (t == 30) {
            Item[] drop = {Items.RAW_IRON, Items.COBBLESTONE, Items.BEEF};
            for (int i = 0; i < drop.length; i++) {
                var it = new ItemEntity(l, BASE.getX() + 0.5 + (i - 1) * 0.3, BASE.getY() + 1 + 1.8, BASE.getZ() + 0.5, new ItemStack(drop[i], 2));
                it.setPickUpDelay(32767);
                it.setDeltaMovement(0, 0, 0);
                l.addFreshEntity(it);
                PYRE.add(it);
            }
        }
        if (t >= 30 && t % 20 == 10 || t == 258) {
            String items = PYRE.stream().map(e -> BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).getPath() + "x" + e.getItem().getCount()
                    + (e.isAlive() ? "" : "(gone)")).collect(Collectors.joining(", "));
            WitchsAtelier.LOGGER.info("[check] pyreball t={}: {}", t, items);
        }
    }

    // ---- sole wear -------------------------------------------------------------------------------------------

    private static ItemStack sole(int wear) {
        ItemStack boots = new ItemStack(net.minecraft.world.item.Items.LEATHER_BOOTS);
        var strokes = SoleSketches.neat().stream().map(f -> new GlyphPages.PageStroke(f, InkType.CONJURING)).toList();
        boots.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(1).withPage(0, new GlyphPages.Page(strokes)));
        for (int i = 0; i < wear; i++) SoleWear.wear(boots);
        return boots;
    }

    private static void wornInHand(ServerLevel l, int wear) {
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (p == null) return;
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        com.fimkov.witchsatelier.item.InkPenItem.setLoaded(pen, InkType.CONJURING, com.fimkov.witchsatelier.item.InkPenItem.NIB_CAPACITY);
        p.setItemSlot(EquipmentSlot.MAINHAND, pen);
        p.setItemSlot(EquipmentSlot.OFFHAND, sole(wear));
    }

    private static int soleDamage;

    private static void soleStage(ServerLevel l) {
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.platform(l, BASE, 10);
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (p == null) return;
        ItemStack boots = sole(0);
        boots.setDamageValue(7);
        soleDamage = boots.getDamageValue();
        p.setItemSlot(EquipmentSlot.FEET, boots);
    }

    private static Field ageField;

    /** The spell's age, moved on to a tick before the next whole minute: the test hook that speeds soaring time. */
    private static void skipToMinute(ActiveSpell s) {
        try {
            if (ageField == null) {
                ageField = ActiveSpell.class.getDeclaredField("age");
                ageField.setAccessible(true);
            }
            int age = ageField.getInt(s);
            ageField.setInt(s, (age / 1200 + 1) * 1200 - 1);
        } catch (ReflectiveOperationException e) {
            WitchsAtelier.LOGGER.warn("[check] sole: cannot move the spell's age on: {}", e.toString());
        }
    }

    private static void soleDuring(ServerLevel l, int t) {
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (p == null) return;
        if (t == 2) {
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            PageService.handleBootsJoin(p);
        }
        ActiveSpell s = GlyphService.wornSpell(l, p.getUUID());
        // from t=20, every fourth tick is one whole minute aloft
        if (s != null && t >= 20 && t < 180 && t % 4 == 0) skipToMinute(s);
        ItemStack boots = p.getItemBySlot(EquipmentSlot.FEET);
        if (t % 20 == 0 || t == 198) {
            WitchsAtelier.LOGGER.info("[check] sole t={}: flying={} spellAge={} wear={} fade={}% damage={} (was {}) glyph={} y={}", t, s != null,
                    s == null ? -1 : s.age(), SoleWear.of(boots), Math.round(100 * SoleWear.fade(boots)), boots.getDamageValue(), soleDamage,
                    PageService.hasBootsGlyphOn(boots), String.format("%.2f", p.getY()));
        }
        if (t == 198) {
            if (s != null) GlyphService.stop(l, s);
            p.setGameMode(GameType.CREATIVE);
        }
    }

    // ---- client side -----------------------------------------------------------------------------------------

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int filmTick, int timer) {
        if (now.name().equals("check_apple_wipe") && filmTick >= 0 && filmTick % 10 == 0) {
            WitchsAtelier.LOGGER.info("[check] apple client t={}: shows={} soundsPlaying={}", filmTick, BadAppleShow.debugShows(),
                    BadAppleShow.debugSoundsPlaying());
        }
        if (now.name().startsWith("check_wwfar")) farTick(mc, now, timer);
        else if (now.name().startsWith("check_ww")) reachTick(mc, now, timer);
        if (mc.screen instanceof TooltipScreen && !now.name().equals("check_sole_tooltip")) mc.setScreen(null);
        if (now.name().equals("check_sole_tooltip") && timer == 20 && mc.player != null) {
            ItemStack boots = mc.player.getOffhandItem();
            List<Component> lines = boots.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.Default.NORMAL);
            WitchsAtelier.LOGGER.info("[check] sole tooltip: {}", lines.stream().map(Component::getString).collect(Collectors.joining(" | ")));
            mc.setScreen(new TooltipScreen(boots));
        }
    }

    // ---- reaching through a Windowway ----------------------------------------------------------------------------

    /**
     * Two joined wall windows twelve blocks apart, both looking east; out beyond the second a column of gold, or a pig.
     * From 1.5 in front of the first the gold is 3.5 away through the window, and twelve in the world.
     */
    private static void reachStage(ServerLevel l, boolean pig) {
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.platform(l, BASE, 16);
        for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) {
            l.setBlock(BASE.offset(-6, y, z), net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState(), 3);
            l.setBlock(BASE.offset(6, y, z), net.minecraft.world.level.block.Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
        }
        if (pig) {
            var p = net.minecraft.world.entity.EntityType.PIG.create(l);
            if (p != null) {
                p.moveTo(BASE.getX() + 9.5, BASE.getY() + 1, BASE.getZ() + 0.5, 90, 0);
                p.setNoAi(true);
                l.addFreshEntity(p);
            }
        } else {
            for (int y = 1; y <= 3; y++) l.setBlock(BASE.offset(9, y, 0), net.minecraft.world.level.block.Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        }
        BlockPos a = BASE.offset(-6, 2, 0), b = BASE.offset(6, 2, 0);
        SurfacePlane pa = SurfacePlane.of(a, Direction.EAST), pb = SurfacePlane.of(b, Direction.EAST);
        Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0.5, 0)), cb = pb.toUV(Vec3.atCenterOf(b).add(0.5, 0.5, 0));
        GlyphService.inscribe(l, pa, new GlyphSketch(ca, 2.0).ring(0, 362).centerSign(com.fimkov.witchsatelier.glyph.model.SignType.WINDOW, 1.1).strokes, null);
        GlyphService.inscribe(l, pb, new GlyphSketch(cb, 2.0).ring(0, 362).centerSign(com.fimkov.witchsatelier.glyph.model.SignType.WINDOW, 1.1).strokes, null);
    }

    private static final BlockPos FAR = BASE.offset(320, 0, 0);

    /**
     * A wall window here and its pair 326 blocks off, beyond what this client is sent (and held loaded): the far side
     * comes as a snapshot. Out beyond the far window, a column of gold 3.5 away through the window.
     */
    private static void farStage(ServerLevel l) {
        int cx = FAR.getX() >> 4, cz = FAR.getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) l.setChunkForced(cx + dx, cz + dz, true);
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.wipeFar(l, FAR);
        VisualCheck.clear(l, FAR, 8);
        VisualCheck.platform(l, BASE, 16);
        VisualCheck.platform(l, FAR, 6);
        for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) {
            l.setBlock(BASE.offset(-6, y, z), net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState(), 3);
            l.setBlock(FAR.offset(0, y, z), net.minecraft.world.level.block.Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
        }
        for (int y = 1; y <= 3; y++) l.setBlock(FAR.offset(3, y, 0), net.minecraft.world.level.block.Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        BlockPos a = BASE.offset(-6, 2, 0), b = FAR.offset(0, 2, 0);
        SurfacePlane pa = SurfacePlane.of(a, Direction.EAST), pb = SurfacePlane.of(b, Direction.EAST);
        Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0.5, 0)), cb = pb.toUV(Vec3.atCenterOf(b).add(0.5, 0.5, 0));
        GlyphService.inscribe(l, pa, new GlyphSketch(ca, 2.0).ring(0, 362).centerSign(com.fimkov.witchsatelier.glyph.model.SignType.WINDOW, 1.1).strokes, null);
        GlyphService.inscribe(l, pb, new GlyphSketch(cb, 2.0).ring(0, 362).centerSign(com.fimkov.witchsatelier.glyph.model.SignType.WINDOW, 1.1).strokes, null);
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (p != null) p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.COBBLESTONE, 8));
    }

    private static void farTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        var server = mc.getSingleplayerServer();
        if (timer == 30) {
            WitchsAtelier.LOGGER.info("[check] {}: the crosshair picks {}; among the snapshot: {}; the gold here on the client: {}", now.name(),
                    described(mc.hitResult), com.fimkov.witchsatelier.client.portal.FarHandsClient.debugTarget(), mc.level.getBlockState(FAR.offset(3, 3, 0)));
            if (now.name().equals("check_wwfarbreak")) WitchsAtelier.LOGGER.info("[check] {}: attack taken by the far hands: {}", now.name(),
                    com.fimkov.witchsatelier.client.portal.FarHandsClient.attack(mc));
            if (now.name().equals("check_wwfarplace")) WitchsAtelier.LOGGER.info("[check] {}: use taken by the far hands: {}", now.name(),
                    com.fimkov.witchsatelier.client.portal.FarHandsClient.use(mc));
        }
        if (timer == 6 && server != null) {
            WitchsAtelier.LOGGER.info("[check] {}: afterwards the crosshair picks among the snapshot: {}", now.name(),
                    com.fimkov.witchsatelier.client.portal.FarHandsClient.debugTarget());
            server.execute(() -> {
                ServerLevel l = server.overworld();
                ServerPlayer p = VisualCheck.player(server);
                WitchsAtelier.LOGGER.info("[check] {}: server: gold top {}, in front of it {}; she holds {}; far views {}", now.name(),
                        l.getBlockState(FAR.offset(3, 3, 0)), l.getBlockState(FAR.offset(2, 3, 0)), p == null ? "-" : p.getMainHandItem(),
                        p == null ? "-" : com.fimkov.witchsatelier.windowway.FarView.stats(p.getUUID()));
                if (p != null) {
                    ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
                    com.fimkov.witchsatelier.item.InkPenItem.setLoaded(pen, InkType.CONJURING, com.fimkov.witchsatelier.item.InkPenItem.NIB_CAPACITY);
                    p.setItemSlot(EquipmentSlot.MAINHAND, pen);
                }
            });
        }
    }

    private static String described(net.minecraft.world.phys.HitResult hit) {
        if (hit instanceof net.minecraft.world.phys.BlockHitResult b)
            return b.getType() + " " + b.getBlockPos().toShortString() + " " + b.getDirection() + " at " + b.getLocation();
        if (hit instanceof net.minecraft.world.phys.EntityHitResult e) return "ENTITY " + e.getEntity() + " at " + e.getLocation();
        return String.valueOf(hit);
    }

    private static void reachTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        var hit = mc.hitResult;
        var server = mc.getSingleplayerServer();
        if (timer == 25) {
            WitchsAtelier.LOGGER.info("[check] {}: the crosshair picks {} (crosshair entity {})", now.name(), described(hit), mc.crosshairPickEntity);
            if (now.name().equals("check_wwbreak") && hit instanceof net.minecraft.world.phys.BlockHitResult b
                    && b.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
                mc.gameMode.startDestroyBlock(b.getBlockPos(), b.getDirection());
            }
            if (now.name().equals("check_wwpig") && hit instanceof net.minecraft.world.phys.EntityHitResult e) {
                mc.gameMode.attack(mc.player, e.getEntity());
            }
        }
        if (timer == 8 && server != null) {
            BlockPos gold = BASE.offset(9, 3, 0);
            String client = mc.level.getBlockState(gold).toString();
            server.execute(() -> {
                ServerLevel l = server.overworld();
                String pigs = l.getEntities(net.minecraft.world.entity.EntityType.PIG, new AABB(BASE).inflate(20), x -> true).stream()
                        .map(x -> String.format("pig health %.2f/%.2f", x.getHealth(), x.getMaxHealth())).collect(Collectors.joining(", "));
                WitchsAtelier.LOGGER.info("[check] {}: gold top client {} server {}; {}", now.name(), client, l.getBlockState(gold), pigs);
            });
        }
    }

    /** Shows one stack's tooltip in the middle of the screen. */
    private static final class TooltipScreen extends Screen {
        private final ItemStack stack;

        TooltipScreen(ItemStack stack) {
            super(Component.literal("tooltip"));
            this.stack = stack;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            super.render(g, mouseX, mouseY, partial);
            g.renderItem(stack, width / 2 - 70, height / 2 - 8);
            g.renderTooltip(font, stack, width / 2 - 50, height / 2);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
