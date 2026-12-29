package com.fimkov.witchsatelier.check;

import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.client.dev.SmokeClient;
import com.fimkov.witchsatelier.client.dev.VisualCheck;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import com.fimkov.witchsatelier.registry.ModItems;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.List;
import java.util.function.BiConsumer;

/** Plays the mod in a flat world of its own and takes pictures; never part of what is shipped. */
public final class FabricCheck implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("check");
    private static final Minecraft MC = Minecraft.getInstance();

    /** Returns true when it is over. */
    private interface Step { boolean tick(int t); }

    private final ArrayDeque<Step> steps = new ArrayDeque<>();
    private int t, ready;
    private boolean asked;

    @Override
    public void onInitializeClient() {
        if (System.getProperty("witchsatelier.visualcheck") != null) {
            VisualCheck.init();
            return;
        }
        if (System.getProperty("witchsatelier.smoke") != null) {
            SmokeClient.init();
            return;
        }
        script();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
    }

    private void tick() {
        MC.options.pauseOnLostFocus = false;
        if (!asked) {
            if (!(MC.screen instanceof TitleScreen) || MC.getOverlay() != null) return;
            asked = true;
            GameRules rules = new GameRules();
            rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            MC.createWorldOpenFlows().createFreshLevel("check" + System.currentTimeMillis(), new LevelSettings("check", GameType.CREATIVE, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), MC.screen);
            return;
        }
        if (MC.player == null || MC.getSingleplayerServer() == null || ready++ < 80) return;
        if (steps.isEmpty()) {
            LOG.info("[check] done");
            MC.stop();
            return;
        }
        try {
            if (steps.peek().tick(t++)) { steps.poll(); t = 0; }
        } catch (Throwable e) {
            LOG.error("[check] step failed", e);
            steps.poll();
            t = 0;
        }
    }

    private void server(BiConsumer<ServerLevel, ServerPlayer> what) {
        steps.add(n -> {
            var s = MC.getSingleplayerServer();
            s.execute(() -> {
                try {
                    what.accept(s.overworld(), s.getPlayerList().getPlayers().getFirst());
                } catch (Throwable e) {
                    LOG.error("[check] server step failed", e);
                }
            });
            return true;
        });
    }

    private void client(Runnable what) { steps.add(n -> { what.run(); return true; }); }

    private void pause(int ticks) { steps.add(n -> n >= ticks); }

    private void shot(String name) {
        client(() -> Screenshot.grab(MC.gameDirectory, "fabric_" + name + ".png", MC.getMainRenderTarget(), m -> LOG.info("[check] {}", m.getString())));
        pause(3);
    }

    private void stand(double x, double z, float yaw, float pitch) {
        server((l, p) -> p.teleportTo(l, x, -60, z, yaw, pitch));
        pause(12);
    }

    private static SurfacePlane floor() { return SurfacePlane.of(new BlockPos(0, -61, 0), Direction.UP); }

    private static GlyphSketch sketch(double x, double z, double r) { return new GlyphSketch(floor().toUV(new Vec3(x, -60, z)), r); }

    /** Draws as a player does: looks along the strokes with the use key held. */
    private void draw(List<double[]> strokes, String midway) {
        for (int k = 0; k < strokes.size(); k++) {
            double[] s = strokes.get(k);
            boolean photo = k == strokes.size() / 2;
            steps.add(n -> {
                int points = s.length / 2, at = Math.min(points - 1, Math.max(0, n - 4) * 3);
                look(floor().toWorld(s[at * 2], s[at * 2 + 1], 0), n > 0);
                MC.options.keyUse.setDown(n >= 4 && (at < points - 1));
                if (photo && n == 4 + points / 6) Screenshot.grab(MC.gameDirectory, "fabric_" + midway + ".png", MC.getMainRenderTarget(), m -> LOG.info("[check] {}", m.getString()));
                return n > 4 + points / 3 + 3;
            });
        }
        pause(40);
    }

    private static void look(Vec3 to, boolean on) {
        var p = MC.player;
        Vec3 d = to.subtract(p.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        yaw = p.getYRot() + net.minecraft.util.Mth.wrapDegrees(yaw - p.getYRot());
        p.yRotO = on ? p.getYRot() : yaw;
        p.xRotO = on ? p.getXRot() : pitch;
        p.setYRot(yaw);
        p.setXRot(pitch);
    }

    /** With {@code -Dcheck=witch} only the last part. */
    private static volatile LabyrinthLives.Ready city;

    private void script() {
        server((l, p) -> {
            l.setDayTime(6000);
            l.setWeatherParameters(120000, 0, false, false);
            for (BlockPos at : BlockPos.betweenClosed(-40, -61, -40, 60, -61, 60)) l.setBlock(at, Blocks.SMOOTH_STONE.defaultBlockState(), 2);
            ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
            InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
            p.setItemSlot(EquipmentSlot.MAINHAND, pen);
        });
        client(() -> MC.gui.getChat().clearMessages(true));
        stand(0.5, 0.5, 0, 50);
        pause(40);
        shot("pen_in_hand");
        client(() -> { MC.setScreen(new CreativeModeInventoryScreen(MC.player, MC.player.connection.enabledFeatures(), false)); });
        pause(5);
        client(() -> com.fimkov.witchsatelier.check.Tabs.open(MC.screen, ModItems.TAB.get()));
        pause(10);
        shot("creative_tab");
        client(() -> org.lwjgl.glfw.GLFW.glfwSetCursorPos(MC.getWindow().getWindow(), 5, 5));
        pause(5);
        shot("creative_tab_all");
        client(() -> { if (MC.screen instanceof CreativeModeInventoryScreen) MC.player.closeContainer(); else MC.setScreen(null); });
        // drawn by hand: fire in a ring
        var drawn = sketch(0.5, 2.6, 0.9).sigil(Sigil.FIRE, 0.6).signs(SignType.COLUMN, 4, Orientation.OUTWARD, 0.3, 45).ring(0, 362);
        draw(drawn.strokes, "drawing");
        shot("drawn_fire");
        server((l, p) -> LOG.info("[check] spells after the drawing: {}", GlyphService.activeSpells(l)));
        pause(5);
        server((l, p) -> {
            GlyphService.inscribe(l, floor(), sketch(-6, 9, 1.4).ring(0, 362).sigil(Sigil.WATER, 0.6).signs(SignType.COLUMN, 4, Orientation.OUTWARD, 0.3, 45).strokes, null);
            GlyphService.inscribe(l, floor(), sketch(0.5, 10, 1.4).ring(0, 362).sigil(Sigil.LIGHT, 0.6).strokes, null);
            GlyphService.inscribe(l, floor(), sketch(7, 9, 1.4).ring(0, 362).sigil(Sigil.WIND, 0.6).signs(SignType.COLUMN, 4, Orientation.OUTWARD, 0.3, 45).strokes, null);
        });
        stand(0.5, 1, 0, 12);
        pause(60);
        shot("spells");
        server((l, p) -> LOG.info("[check] spells inscribed: {}", GlyphService.activeSpells(l)));
        // a windowway between two walls
        server((l, p) -> {
            for (BlockPos at : BlockPos.betweenClosed(20, -60, 8, 26, -54, 8)) l.setBlock(at, Blocks.STONE_BRICKS.defaultBlockState(), 3);
            for (BlockPos at : BlockPos.betweenClosed(40, -60, 30, 46, -54, 30)) l.setBlock(at, Blocks.BRICKS.defaultBlockState(), 3);
            for (int i = 0; i < 6; i++) l.setBlock(new BlockPos(39 + i * 2, -60, 24), Blocks.CHERRY_LEAVES.defaultBlockState(), 3);
            window(l, new BlockPos(23, -58, 8));
            window(l, new BlockPos(43, -58, 30));
        });
        stand(23.5, 3, 0, -4);
        pause(120);
        shot("windowway");
        // the blocks
        server((l, p) -> {
            int i = 0;
            for (var r : com.fimkov.witchsatelier.registry.ModBlocks.BLOCKS.entries()) {
                var b = r.get();
                String id = b.toString();
                if (id.contains("windowway") || id.contains("cloud") || id.contains("star_block") || id.contains("statue") || id.contains("petrified_stone")) continue;
                l.setBlock(new BlockPos(-20 + (i % 8) * 2, -60 + (i / 8) * 2, -20 - 2 * (i / 8)), b.defaultBlockState(), 2);
                i++;
            }
        });
        stand(-12.5, -12, 180, 5);
        pause(30);
        shot("blocks");
        // a witch and the small creatures
        server((l, p) -> {
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.stream().filter(i -> i.toString().contains("witchsatelier") && i.toString().endsWith("apprentice_hat")).findFirst().orElseThrow()));
            net.minecraft.core.registries.BuiltInRegistries.ITEM.stream().filter(i -> i.toString().contains("witchsatelier") && (i.toString().contains("cloak") || i.toString().contains("cape"))).findFirst()
                    .ifPresent(i -> p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(i)));
            ModEntities.BRUSHBUDDY.get().spawn(l, new BlockPos(1, -60, -9), MobSpawnType.COMMAND);
            ModEntities.BRIMHAT.get().spawn(l, new BlockPos(-2, -60, -9), MobSpawnType.COMMAND);
        });
        stand(0.5, -10, 0, 5);
        client(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        pause(40);
        shot("witch_front");
        client(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        pause(5);
        shot("witch_back");
        client(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
        server((l, p) -> p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.WITCH_GRIMOIRE.get())));
        pause(20);
        client(() -> MC.setScreen(new PageScreen(InteractionHand.MAIN_HAND, 2)));
        pause(40);
        shot("grimoire");
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("jei")) {
            client(() -> com.fimkov.witchsatelier.compat.WitchsAtelierJeiPlugin.runtime.getRecipesGui().showTypes(List.of(com.fimkov.witchsatelier.compat.AwakeningJeiCategory.TYPE)));
            pause(20);
            shot("jei");
        }
        client(() -> MC.setScreen(null));
        // through the mist into the city
        server((l, p) -> { p.setGameMode(net.minecraft.world.level.GameType.CREATIVE); p.getInventory().clearContent(); city = LabyrinthLives.of(p.server).ready(p.server); });
        steps.add(n -> {
            if (n % 20 == 19) {
                var s = MC.getSingleplayerServer();
                s.execute(() -> {
                    var p = s.getPlayerList().getPlayers().getFirst();
                    if (p.level().dimension() == net.minecraft.world.level.Level.OVERWORLD) LabyrinthLives.debugEnter(p, city, new Vec3(0, 0, 1));
                });
            }
            if (n > 20 * 60) LOG.error("[check] never got into the city");
            return n > 20 * 60 || MC.level.dimension() != net.minecraft.world.level.Level.OVERWORLD;
        });
        pause(500);
        shot("city");
        steps.add(n -> {
            if (n == 0) {
                var s = MC.getSingleplayerServer();
                s.execute(() -> {
                    var p = s.getPlayerList().getPlayers().getFirst();
                    LOG.info("[check] in {}, life {}", p.level().dimension().location(), LabyrinthLives.of(s).lifeOf(p.getUUID()));
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                    p.teleportTo(p.serverLevel(), p.getX(), p.getY() + 38, p.getZ(), p.getYRot(), 30);
                });
            }
            return n > 140;
        });
        shot("city_above");
        client(() -> { if (MC.screen instanceof CreativeModeInventoryScreen) MC.player.closeContainer(); else MC.setScreen(null); });
        pause(5);
    }

    private static void window(ServerLevel l, BlockPos on) {
        SurfacePlane wall = SurfacePlane.of(on, Direction.NORTH);
        Pt c = wall.toUV(Vec3.atCenterOf(on));
        GlyphService.inscribe(l, wall, new GlyphSketch(c, 1.6).ring(0, 362).centerSign(SignType.WINDOW, 0.9).strokes, null);
    }
}
