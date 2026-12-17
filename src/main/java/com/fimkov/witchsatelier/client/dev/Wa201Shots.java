package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.artifact.VaporBubbleItem;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * WA 2.0.1 films (prefix {@code wa201c_}): a Tidal Ring drawn at the head of a dry hollow through a wood pours until the
 * hollow is a river; a fire pillar glyph burning, resting dimmed and lighting again; a charged Vapor Bubble pouring
 * until it runs dry, then refilled over a lit Water glyph.
 */
final class Wa201Shots {
    private Wa201Shots() {}

    private static final BlockPos B = VisualCheck.BASE;

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(new VisualCheck.Shot("wa201c_flood", 40, Wa201Shots::wood, new Vec3(0.5, B.getY() + 15, 19.5), 180, 38, true, 300,
                Wa201Shots::floodFilm));
        out.add(new VisualCheck.Shot("wa201c_flood_after", 40, l -> {}, new Vec3(-9.5, B.getY() + 6, 9.5), 215, 28, true));
        out.add(new VisualCheck.Shot("wa201c_rest", 30, Wa201Shots::pillar, new Vec3(0.5, B.getY() + 4.2, 5.5), 180, 32, true, 330,
                Wa201Shots::restFilm));
        out.add(new VisualCheck.Shot("wa201c_vapor", 30, Wa201Shots::bubble, new Vec3(0.5, B.getY() + 2.62, 0.5), 180, 10, true, 400,
                Wa201Shots::vaporFilm));
        return out;
    }

    // ------------------------------------------------------------------ the flood

    /** Where the hollow runs at {@code x}: a gentle bend. */
    private static int bend(int x) {
        return (int) Math.round(2.5 * Math.sin(x / 5.0));
    }

    private static final Block[] FLOWERS = {Blocks.DANDELION, Blocks.POPPY, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET};

    /** A grassy wood with a dry hollow (a block deep) winding through it from west to east. */
    private static void wood(ServerLevel l) {
        int r = 22;
        VisualCheck.clear(l, B, r);
        for (int x = -r - 2; x <= r + 2; x++) for (int z = -r - 2; z <= r + 2; z++) for (int y = 1; y <= 24; y++)
            if (!l.getBlockState(B.offset(x, y, z)).isAir()) l.setBlock(B.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        var src = l.getServer().createCommandSourceStack().withLevel(l).withSuppressedOutput();
        for (int bx = -24; bx < 24; bx += 24) for (int bz = -24; bz < 24; bz += 24)
            l.getServer().getCommands().performPrefixedCommand(src, "fillbiome " + bx + " " + (B.getY() - 4) + " " + bz + " " + (bx + 23) + " "
                    + (B.getY() + 18) + " " + (bz + 23) + " minecraft:plains");
        RandomSource rnd = RandomSource.create(201);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            for (int y = -3; y < 0; y++) l.setBlock(B.offset(x, y, z), (y < -2 ? Blocks.STONE : Blocks.DIRT).defaultBlockState(), 2);
            boolean hollow = Math.abs(x) <= 15 && Math.abs(z - bend(x)) <= (Math.abs(x) <= 3 ? 2 : 1);
            if (hollow) {
                l.setBlock(B.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                l.setBlock(B.offset(x, 0, z), Blocks.AIR.defaultBlockState(), 2);
                // grass and flowers down in the hollow, kept clear of where the glyph is drawn
                if (Math.abs(x) > 3 && rnd.nextFloat() < 0.45f)
                    l.setBlock(B.offset(x, 0, z), (rnd.nextFloat() < 0.75f ? Blocks.SHORT_GRASS : FLOWERS[rnd.nextInt(FLOWERS.length)]).defaultBlockState(), 2);
            } else {
                l.setBlock(B.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                if (rnd.nextFloat() < 0.3f)
                    l.setBlock(B.offset(x, 1, z), (rnd.nextFloat() < 0.8f ? Blocks.SHORT_GRASS : FLOWERS[rnd.nextInt(FLOWERS.length)]).defaultBlockState(), 2);
            }
        }
        var reg = l.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        var gen = l.getChunkSource().getGenerator();
        String[] kinds = {"minecraft:oak", "minecraft:oak", "minecraft:birch", "minecraft:fancy_oak", "minecraft:birch"};
        for (int x = -r + 2; x <= r - 2; x += 4) for (int z = -r + 2; z <= r - 2; z += 4) {
            int px = x + rnd.nextInt(3) - 1, pz = z + rnd.nextInt(3) - 1;
            if (Math.abs(pz - bend(px)) < 4 || rnd.nextFloat() > 0.75f) continue;
            // the near side stays open, so the hollow is seen
            if (pz > 6 && Math.abs(px) < 12) continue;
            var f = reg.get(ResourceLocation.parse(kinds[rnd.nextInt(kinds.length)]));
            if (f != null) f.place(l, gen, RandomSource.create(rnd.nextLong()), B.offset(px, 1, pz));
        }
        l.setDayTime(5000);
        l.setWeatherParameters(12000, 0, false, false);
    }

    private static void floodFilm(ServerLevel l, int t) {
        if (t == 12) libraryGlyph(l, B.offset(0, -1, bend(0)), "tidal_ring", 1.4);
        Minecraft mc = Minecraft.getInstance();
        if (t == 1) mc.execute(() -> mc.options.setCameraType(CameraType.FIRST_PERSON));
    }

    /** Draws a grimoire page's glyph on the top of {@code block}, {@code radius} blocks across its outer ring. */
    private static void libraryGlyph(ServerLevel l, BlockPos block, String recipe, double radius) {
        SurfacePlane plane = SurfacePlane.of(block, Direction.UP);
        Pt c = plane.toUV(Vec3.atCenterOf(block).add(0, 0.5, 0));
        var page = GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(11), false, InkType.CONJURING);
        double k = radius / GlyphLibrary.OUTER_RADIUS;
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
        GlyphService.inscribe(l, plane, strokes, InkType.LASTING, null);
    }

    private static void sketchGlyph(ServerLevel l, BlockPos block, GlyphSketch g) {
        SurfacePlane plane = SurfacePlane.of(block, Direction.UP);
        Pt c = plane.toUV(Vec3.atCenterOf(block).add(0, 0.5, 0));
        List<double[]> strokes = new ArrayList<>();
        for (double[] d : g.strokes) {
            double[] q = new double[d.length];
            for (int i = 0; i + 1 < d.length; i += 2) { q[i] = d[i] + c.x(); q[i + 1] = d[i + 1] + c.y(); }
            strokes.add(q);
        }
        GlyphService.inscribe(l, plane, strokes, InkType.LASTING, null);
    }

    // ------------------------------------------------------------------ a combat glyph's rest

    /** The flood film's river, let out: every water block left around the stage, gone. */
    private static void drain(ServerLevel l) {
        for (int x = -26; x <= 26; x++) for (int z = -26; z <= 26; z++) for (int y = -2; y <= 4; y++)
            if (!l.getFluidState(B.offset(x, y, z)).isEmpty()) l.setBlock(B.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 16);
    }

    private static void pillar(ServerLevel l) {
        VisualCheck.clear(l, B, 12);
        drain(l);
        VisualCheck.platform(l, B, 10);
        l.setDayTime(18000);
        l.setWeatherParameters(12000, 0, false, false);
    }

    /** Burns 60 ticks, rests 90 (dim, brightening), lights again: the film's own short burst and rest. */
    private static void restFilm(ServerLevel l, int t) {
        if (t == 8) sketchGlyph(l, B, new GlyphSketch(new Pt(0, 0), 1.6).ring(0, 362).sigil(Sigil.FIRE, 0.8)
                .signs(SignType.COLUMN, 4, Orientation.OUTWARD, 0.4, 45));
        for (ActiveSpell s : GlyphService.activeSpells(l)) {
            if (s.plane == null || s.burstTicks > 0) continue;
            s.quiet = true;
            s.burstTicks = 70;
            s.restTicks = 100;
        }
    }

    // ------------------------------------------------------------------ the Vapor Bubble's charge

    private static final BlockPos SPRING = B.offset(3, 0, -1);

    private static void bubble(ServerLevel l) {
        VisualCheck.clear(l, B, 10);
        drain(l);
        VisualCheck.platform(l, B, 8);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
        ServerConfig.VAPOR_BUBBLE_NEEDS_CHARGE.set(true);
        ServerConfig.VAPOR_BUBBLE_BUCKETS.set(4);
        sketchGlyph(l, SPRING, new GlyphSketch(new Pt(0, 0), 1.2).ring(0, 362).sigil(Sigil.WATER, 0.7));
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        p.getCooldowns().removeCooldown(ModItems.VAPOR_BUBBLE.get());
        ItemStack bubble = new ItemStack(ModItems.VAPOR_BUBBLE.get());
        bubble.set(ModComponents.VAPOR_CHARGE.get(), new VaporBubbleItem.Charge(1250, 4 * VaporBubbleItem.BUCKET));
        p.setItemSlot(EquipmentSlot.MAINHAND, bubble);
    }

    private static float ease(int t, int a, int b, float from, float to) {
        float k = Mth.clamp((t - a) / (float) (b - a), 0, 1);
        k = k * k * (3 - 2 * k);
        return Mth.lerp(k, from, to);
    }

    /**
     * First person: open, gather, tip to the floor: one source, then a measure on it, then dry (no stream). Look up, let
     * go, step onto the Water glyph beside her, open the saucers over it: the water rises into them until full (the bar
     * under the bubble fills). Tip again: it pours.
     */
    private static void vaporFilm(ServerLevel l, int t) {
        if (t == 190) {
            var p = VisualCheck.player(l.getServer());
            if (p != null) p.teleportTo(l, SPRING.getX() + 0.9, SPRING.getY() + 1, SPRING.getZ() + 0.5, 180, 20);
        }
        if (t == 398) {
            ServerConfig.VAPOR_BUBBLE_NEEDS_CHARGE.set(false);
            ServerConfig.VAPOR_BUBBLE_BUCKETS.set(16);
        }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player == null) return;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.keyUse.setDown((t >= 10 && t < 175) || (t >= 205 && t < 392));
            float pitch;
            if (t < 190) pitch = ease(t, 70, 82, 10, 55) - ease(t, 160, 172, 0, 45);
            else pitch = ease(t, 190, 200, 20, 30) + ease(t, 300, 312, 0, 28) - ease(t, 372, 384, 0, 40);
            mc.player.setXRot(pitch);
            if (t < 190) mc.player.setYRot(180);
            if (t >= 396) mc.options.keyUse.setDown(false);
        });
    }
}
