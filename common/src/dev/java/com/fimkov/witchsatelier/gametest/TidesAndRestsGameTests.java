package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.storage.GlyphLevelData;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.artifact.VaporBubbleItem;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.SpellKind;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** WA 2.0.1: the Tidal Ring's flood, combat glyphs that rest between bursts, and the Vapor Bubble's charge. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class TidesAndRestsGameTests {
    private TidesAndRestsGameTests() {}

    private static SurfacePlane floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        return SurfacePlane.of(h.absolutePos(new BlockPos(5, 0, 5)), Direction.UP);
    }

    private static Vec3 middle(GameTestHelper h) {
        return h.absoluteVec(new Vec3(5.5, 1, 5.5));
    }

    /** Draws a grimoire glyph on the floor's middle; returns its strokes' ids. */
    private static Set<Long> draw(GameTestHelper h, SurfacePlane plane, String recipe, double radius) {
        Pt c = plane.toUV(middle(h));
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
        Set<Long> ids = new HashSet<>();
        for (InkStroke st : GlyphService.inscribe(h.getLevel(), plane, strokes, InkType.LASTING, null)) ids.add(st.id());
        return ids;
    }

    private static ActiveSpell spell(GameTestHelper h, SurfacePlane plane) {
        return GlyphService.activeSpells(h.getLevel()).stream()
                .filter(s -> plane.equals(s.plane) && s.program.origin().distanceTo(middle(h)) < 3).findFirst().orElse(null);
    }

    /** Waits for the glyph's spell; a misfire (a fresh cast's roll) is drawn again. */
    private static void lit(GameTestHelper h, SurfacePlane plane, String recipe, Set<Long> ids) {
        ActiveSpell s = spell(h, plane);
        if (s != null) {
            s.quiet = true;
            return;
        }
        ids.clear();
        ids.addAll(draw(h, plane, recipe, 1.4));
        h.fail("waiting for " + recipe + " to light");
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aTidalRingFloodsTheGroundAndTheWaterStays(GameTestHelper h) {
        SurfacePlane plane = floor(h);
        // a walled basin, a flower in it
        for (int i = 0; i <= 10; i++) for (int y = 1; y <= 2; y++) {
            h.setBlock(i, y, 0, Blocks.STONE);
            h.setBlock(i, y, 10, Blocks.STONE);
            h.setBlock(0, y, i, Blocks.STONE);
            h.setBlock(10, y, i, Blocks.STONE);
        }
        h.setBlock(2, 1, 2, Blocks.POPPY);
        Set<Long> ids = new HashSet<>(draw(h, plane, "tidal_ring", 1.4));
        h.startSequence()
                .thenWaitUntil(() -> lit(h, plane, "tidal_ring", ids))
                .thenExecute(() -> {
                    var s = spell(h, plane);
                    if (!s.mending) h.fail("the Tidal Ring should be read with its Repetition band: " + s.program.summary());
                    if (SpellKind.combat(s.program)) h.fail("the Tidal Ring is a utility glyph");
                })
                .thenWaitUntil(() -> {
                    int wet = sources(h);
                    if (wet < 81) h.fail("the basin should fill with water sources, " + wet + " of 81 so far");
                })
                .thenExecute(() -> {
                    if (!h.getBlockState(new BlockPos(2, 1, 2)).is(Blocks.WATER)) h.fail("the flower should be washed away");
                    if (!h.getBlockState(new BlockPos(5, 2, 5)).isAir()) h.fail("the water should not climb above the ring");
                    // taken out with a bucket, it is poured again
                    h.setBlock(8, 1, 8, Blocks.AIR);
                })
                .thenWaitUntil(() -> { if (!h.getLevel().getFluidState(h.absolutePos(new BlockPos(8, 1, 8))).isSource()) h.fail("the flood should fill what was taken"); })
                .thenExecute(() -> {
                    ActiveSpell s = spell(h, plane);
                    GlyphService.eraseStrokes(h.getLevel(), new ArrayList<>(s.strokes));
                })
                .thenWaitUntil(() -> { if (spell(h, plane) != null) h.fail("rubbed out, the pouring should stop"); })
                .thenIdle(20)
                .thenExecute(() -> { if (sources(h) < 81) h.fail("the water poured should stay, " + sources(h) + " left"); })
                .thenSucceed();
    }

    private static int sources(GameTestHelper h) {
        int n = 0;
        for (int x = 1; x <= 9; x++) for (int z = 1; z <= 9; z++)
            if (h.getLevel().getFluidState(h.absolutePos(new BlockPos(x, 1, z))).isSourceOfType(Fluids.WATER)) n++;
        return n;
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aCombatGlyphRestsThenWorksAgain(GameTestHelper h) {
        SurfacePlane plane = floor(h);
        Set<Long> ids = new HashSet<>(draw(h, plane, "pillar_of_flame", 1.4));
        long[] restedAt = {0};
        h.startSequence()
                .thenWaitUntil(() -> lit(h, plane, "pillar_of_flame", ids))
                .thenExecute(() -> {
                    ActiveSpell s = spell(h, plane);
                    if (!s.limited()) h.fail("a lasting fire pillar on a block should be held to bursts: " + s.program.summary());
                    s.burstTicks = 20;
                    s.restTicks = 40;
                })
                .thenWaitUntil(() -> { if (!spell(h, plane).cooling()) h.fail("after its burst the pillar should rest"); })
                .thenExecute(() -> {
                    restedAt[0] = h.getLevel().getGameTime();
                    ActiveSpell s = spell(h, plane);
                    InkStroke st = GlyphLevelData.get(h.getLevel()).get(s.strokes.iterator().next());
                    if ((st.color() & 0xFF000000) != GlyphService.COOLING) h.fail("a resting glyph's ink should be marked dim, got " + Integer.toHexString(st.color()));
                })
                .thenWaitUntil(() -> {
                    ActiveSpell s = spell(h, plane);
                    if (s == null) h.fail("the resting glyph should not end");
                    if (s.cooling() || s.age() < 2) h.fail("after its rest the pillar should burn again");
                })
                .thenExecute(() -> {
                    long rest = h.getLevel().getGameTime() - restedAt[0];
                    if (rest < 38) h.fail("it should rest its whole rest, rested " + rest);
                    ActiveSpell s = spell(h, plane);
                    InkStroke st = GlyphLevelData.get(h.getLevel()).get(s.strokes.iterator().next());
                    if ((st.color() & 0xFF000000) != 0) h.fail("ready again, its ink should be fully lit, got " + Integer.toHexString(st.color()));
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void aLanternNeverRests(GameTestHelper h) {
        SurfacePlane plane = floor(h);
        Set<Long> ids = new HashSet<>(draw(h, plane, "lantern", 1.2));
        h.startSequence()
                .thenWaitUntil(() -> lit(h, plane, "lantern", ids))
                .thenExecute(() -> {
                    ActiveSpell s = spell(h, plane);
                    if (s.limited()) h.fail("a Lantern is a utility glyph");
                    s.burstTicks = 10;
                    s.restTicks = 40;
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    ActiveSpell s = spell(h, plane);
                    if (s == null || s.cooling()) h.fail("a Lantern should shine on with no rest");
                })
                .thenSucceed();
    }

    @SuppressWarnings("removal")
    private static ServerPlayer holder(GameTestHelper h, Vec3 rel) {
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "tide" + h.getLevel().random.nextInt(1000)), false);
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
            @Override
            public boolean isSpectator() { return false; }

            @Override
            public boolean isCreative() { return false; }
        };
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        h.getLevel().getServer().getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(rel);
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, 0, 90);
        p.setXRot(90);
        return p;
    }

    private static void hold(GameTestHelper h, ServerPlayer p, ItemStack stack, int from, int to) {
        VaporBubbleItem item = (VaporBubbleItem) stack.getItem();
        int duration = item.getUseDuration(stack, p);
        for (int used = from; used <= to; used++) item.onUseTick(h.getLevel(), p, stack, duration - used);
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void aChargedVaporBubbleRunsDryAndAWaterGlyphRefillsIt(GameTestHelper h) {
        SurfacePlane plane = floor(h);
        ServerPlayer p = holder(h, new Vec3(2.5, 1, 2.5));
        ItemStack stack = new ItemStack(ModItems.VAPOR_BUBBLE.get());
        stack.set(ModComponents.VAPOR_CHARGE.get(), new VaporBubbleItem.Charge(VaporBubbleItem.BUCKET, 4 * VaporBubbleItem.BUCKET));
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        int pour = VaporBubbleItem.FILL_TICKS + VaporBubbleItem.POUR_TICKS;
        hold(h, p, stack, 1, pour);
        BlockPos at = h.absolutePos(new BlockPos(2, 1, 2));
        if (!h.getLevel().getFluidState(at).isSourceOfType(Fluids.WATER)) h.fail("a bucket's charge should pour one source");
        if (VaporBubbleItem.charge(stack).water() != 0) h.fail("pouring a source should take its bucket, left " + VaporBubbleItem.charge(stack));
        h.getLevel().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        hold(h, p, stack, pour + 1, pour + VaporBubbleItem.POUR_EVERY * 2);
        if (!h.getLevel().getBlockState(at).isAir()) h.fail("dry, the bubble should pour nothing");
        // a glyph of water on the floor: held open over it, the saucers fill again
        Set<Long> ids = new HashSet<>();
        ids.addAll(com.fimkov.witchsatelier.glyph.GlyphService.inscribe(h.getLevel(), plane,
                new GlyphSketch(plane.toUV(middle(h)), 1.2).ring(0, 362).sigil(Sigil.WATER, 0.7).strokes, InkType.LASTING, null)
                .stream().map(InkStroke::id).toList());
        h.startSequence()
                .thenWaitUntil(() -> { if (spell(h, plane) == null) h.fail("waiting for the water glyph"); })
                .thenExecute(() -> {
                    p.teleportTo(h.getLevel(), middle(h).x + 0.6, middle(h).y, middle(h).z, 0, 90);
                    // (the holder's own ticks settle the charge to the server's setting, off here: it is given again)
                    stack.set(ModComponents.VAPOR_CHARGE.get(), new VaporBubbleItem.Charge(0, 4 * VaporBubbleItem.BUCKET));
                    p.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    hold(h, p, stack, 1, 40);
                    var c = VaporBubbleItem.charge(stack);
                    if (c.water() != c.capacity()) h.fail("held over a lit Water glyph the bubble should fill up, got " + c);
                    if (!h.getLevel().getBlockState(at).isAir()) h.fail("while it fills, it should pour nothing");
                    // with charges off, it carries none and its water never runs out
                    ItemStack plain = new ItemStack(ModItems.VAPOR_BUBBLE.get());
                    if (VaporBubbleItem.charge(plain) != null || !VaporBubbleItem.has(plain, 1000000)) h.fail("an uncharged bubble never runs out");
                })
                .thenSucceed();
    }
}
