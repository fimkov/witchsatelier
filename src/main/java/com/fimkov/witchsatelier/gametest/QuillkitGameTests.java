package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.block.InkwellBlockEntity;
import com.fimkov.witchsatelier.entity.InkScent;
import com.fimkov.witchsatelier.entity.QuillkitEntity;
import com.fimkov.witchsatelier.entity.QuillkitEntity.Act;
import com.fimkov.witchsatelier.entity.QuillkitEntity.Coat;
import com.fimkov.witchsatelier.entity.QuillkitPerch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.SpellHits;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** The Quillkit: won over with ink, harmless, hard to lose, and no trouble to a glyph. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class QuillkitGameTests {
    private QuillkitGameTests() {}

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.GRASS_BLOCK);
    }

    @SuppressWarnings("removal")
    private static ServerPlayer witch(GameTestHelper h, Vec3 rel) {
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "test-witch"), false);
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
        p.moveTo(at.x, at.y, at.z, 0, 0);
        return p;
    }

    private static void bye(GameTestHelper h, ServerPlayer p) {
        h.getLevel().getServer().getPlayerList().remove(p);
    }

    private static QuillkitEntity kit(GameTestHelper h, float x, float z) {
        return h.spawn(ModEntities.QUILLKIT.get(), new Vec3(x, 1, z));
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void quillkit_won_over_with_ink(GameTestHelper h) {
        floor(h);
        QuillkitEntity q = kit(h, 5, 5);
        ServerPlayer p = witch(h, new Vec3(5, 1, 3));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WATERPROOF_INK.get()));
        q.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(q.isTame() && q.isOwnedBy(p), "a witch's ink wins it over");
        h.assertTrue(p.getMainHandItem().is(Items.GLASS_BOTTLE), "the bottle comes back empty");
        h.assertTrue((q.ink() & 0xFFFFFF) == QuillkitEntity.tailColor(InkType.WATERPROOF), "that ink is on its tail");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        q.act(Act.NONE);
        q.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(q.act() == Act.PET && !q.isOrderedToSit(), "an empty hand strokes it");
        p.setShiftKeyDown(true);
        q.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(q.isOrderedToSit(), "a sneaking hand tells it to sit");
        q.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(!q.isOrderedToSit(), "and to get up");
        bye(h, p);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void quillkit_kept_from_harm(GameTestHelper h) {
        floor(h);
        QuillkitEntity q = kit(h, 5, 5);
        ServerPlayer p = witch(h, new Vec3(5, 1, 3));
        var src = h.getLevel().damageSources();
        h.assertTrue(!q.hurt(src.fall(), 50) && !q.hurt(src.cactus(), 5) && !q.hurt(src.sweetBerryBush(), 5), "falls and thorns do nothing");
        q.tame(p);
        float before = q.getHealth();
        q.hurt(src.playerAttack(p), 5);
        SpellHits.magic(h.getLevel(), q, p, 5);
        h.assertTrue(q.getHealth() == before, "its own witch cannot hurt it, by hand or by spell");
        q.hurt(src.lava(), 100);
        h.assertTrue(q.isAlive() && q.getHealth() > 0, "a tame one bolts home instead of dying");
        h.assertTrue(q.distanceTo(p) < 6, "to its witch's side");
        bye(h, p);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void quillkit_leaves_nothing(GameTestHelper h) {
        floor(h);
        QuillkitEntity q = kit(h, 5, 5);
        q.hurt(h.getLevel().damageSources().lava(), 100);
        h.assertTrue(!q.isAlive(), "a wild one can die");
        h.runAfterDelay(30, () -> {
            var box = new AABB(h.absolutePos(new BlockPos(5, 1, 5))).inflate(5);
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, box).isEmpty(), "and drops nothing");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void quillkit_rides_and_hops_down(GameTestHelper h) {
        floor(h);
        QuillkitEntity q = kit(h, 5, 5);
        ServerPlayer p = witch(h, new Vec3(5, 1, 3));
        q.tame(p);
        q.coat(Coat.SOOT);
        q.setCustomName(Component.literal("Blot"));
        q.dip(0x12707C);
        UUID id = q.getUUID();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.INK_PEN.get()));
        q.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(QuillkitPerch.rides(p) && q.isRemoved(), "shown a pen, it climbs up");
        QuillkitEntity other = kit(h, 7, 7);
        other.tame(p);
        h.assertTrue(!QuillkitPerch.climb(p, other), "there is room for one");
        // the rider is saved with her
        CompoundTag saved = p.saveWithoutId(new CompoundTag());
        h.assertTrue(saved.toString().contains("Blot"), "it is kept through a relog");
        QuillkitEntity down = QuillkitPerch.hopDown(p, p.position());
        h.assertTrue(down != null && down.isAlive() && !QuillkitPerch.rides(p), "it hops down");
        h.assertTrue(down.getUUID().equals(id) && down.isOwnedBy(p) && down.coat() == Coat.SOOT && down.ink() != 0
                && "Blot".equals(down.getName().getString()), "the very same one");
        QuillkitPerch.climb(p, down);
        p.kill();
        h.assertTrue(!QuillkitPerch.rides(p), "when she dies it is back on its feet");
        h.assertTrue(h.getLevel().getEntity(id) instanceof QuillkitEntity k && k.isAlive(), "alive");
        bye(h, p);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void quillkit_dips_in_a_well(GameTestHelper h) {
        floor(h);
        BlockPos rel = new BlockPos(7, 1, 5), at = h.absolutePos(rel);
        h.setBlock(rel, ModBlocks.INKWELL.get());
        InkwellBlockEntity well = (InkwellBlockEntity) h.getLevel().getBlockEntity(at);
        well.pour(InkType.LASTING, 1024);
        int before = well.amount();
        h.assertTrue(h.getLevel().getBlockState(at).getValue(InkwellBlock.FILL) > 0, "the well has ink");
        QuillkitEntity q = kit(h, 3, 5);
        h.succeedWhen(() -> {
            h.assertTrue((q.ink() & 0xFFFFFF) == QuillkitEntity.tailColor(InkType.LASTING), "its tail is in the ink");
            h.assertTrue(well.amount() == before, "and none is missing");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void quillkit_watches_the_pen(GameTestHelper h) {
        floor(h);
        ServerPlayer p = witch(h, new Vec3(9, 1, 9));
        SurfacePlane plane = SurfacePlane.of(h.absolutePos(new BlockPos(7, 0, 5)), Direction.UP);
        Vec3 spot = h.absoluteVec(new Vec3(7.5, 1, 5.5));
        Pt c = plane.toUV(spot);
        var ink = GlyphService.inkWithoutReading(h.getLevel(), plane, List.of(new double[]{c.x() - 0.3, c.y(), c.x() + 0.3, c.y()}), InkType.CONJURING, p.getUUID());
        h.assertTrue(!ink.isEmpty(), "a line is drawn");
        QuillkitEntity q = kit(h, 2, 5);
        boolean[] watched = {false};
        h.onEachTick(() -> {
            if (h.getTick() < 160) InkScent.drawn(p, spot, QuillkitEntity.tailColor(InkType.CONJURING));
            if (q.act() == Act.WATCH) watched[0] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(watched[0], "it comes and watches");
            h.assertTrue(q.ink() != 0, "then a little ink is on its tail");
            var left = GlyphService.inkWhere(h.getLevel(), v -> v.distanceTo(spot) < 1.5);
            h.assertTrue(left.size() == ink.size(), "and the line is as it was drawn");
            InkScent.forget(p.getUUID());
            bye(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void quillkit_saved_whole(GameTestHelper h) {
        floor(h);
        QuillkitEntity q = kit(h, 5, 5);
        q.coat(Coat.CREAM);
        q.dip(0x8A5216);
        q.act(Act.SLEEP);
        CompoundTag t = q.saveWithoutId(new CompoundTag());
        QuillkitEntity back = ModEntities.QUILLKIT.get().create(h.getLevel());
        back.load(t);
        h.assertTrue(back.coat() == Coat.CREAM && back.ink() == q.ink() && back.dozing(), "coat, ink and sleep come back");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void quillkit_kit_takes_after_its_parents(GameTestHelper h) {
        floor(h);
        ServerPlayer p = witch(h, new Vec3(5, 1, 3));
        QuillkitEntity a = kit(h, 5, 5), b = kit(h, 6, 5);
        a.tame(p);
        b.tame(p);
        a.coat(Coat.ASH);
        b.coat(Coat.ASH);
        var kit = a.getBreedOffspring(h.getLevel(), b);
        h.assertTrue(kit instanceof QuillkitEntity k && k.coat() == Coat.ASH && k.isOwnedBy(p), "its parents' coat and witch");
        bye(h, p);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "quillkit_window")
    public static void quillkit_walks_through_a_windowway(GameTestHelper h) {
        floor(h);
        for (int y = 1; y <= 4; y++) for (int z = 2; z <= 8; z++) { h.setBlock(1, y, z, Blocks.STONE); h.setBlock(9, y, z, Blocks.STONE); }
        BlockPos a = h.absolutePos(new BlockPos(1, 2, 5)), b = h.absolutePos(new BlockPos(9, 2, 5));
        SurfacePlane pa = SurfacePlane.of(a, Direction.EAST), pb = SurfacePlane.of(b, Direction.WEST);
        Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0, 0)), cb = pb.toUV(Vec3.atCenterOf(b).add(-0.5, 0, 0));
        GlyphService.inscribe(h.getLevel(), pa, new GlyphSketch(ca, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
        GlyphService.inscribe(h.getLevel(), pb, new GlyphSketch(cb, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
        QuillkitEntity[] q = new QuillkitEntity[1];
        boolean[] crossed = {false};
        h.runAfterDelay(4, () -> {
            q[0] = kit(h, 2.6f, 5.5f);
            q[0].coat(Coat.SOOT);
            q[0].dip(0x12707C);
        });
        h.onEachTick(() -> {
            if (q[0] == null || crossed[0]) return;
            double x = h.relativeVec(q[0].position()).x;
            if (x > 6) crossed[0] = true;
            else q[0].setDeltaMovement(-0.2, q[0].getDeltaMovement().y, 0);
        });
        h.runAfterDelay(60, () -> {
            var here = h.getLevel().getEntitiesOfClass(QuillkitEntity.class, new AABB(h.absolutePos(new BlockPos(5, 2, 5))).inflate(6));
            for (var s : GlyphService.activeSpells(h.getLevel())) if (pa.equals(s.plane) || pb.equals(s.plane)) GlyphService.stop(h.getLevel(), s);
            h.assertTrue(crossed[0], "it comes out of the other window, is at " + h.relativeVec(q[0].position()));
            h.assertTrue(here.size() == 1 && here.get(0).coat() == Coat.SOOT && here.get(0).ink() != 0, "one of it, as it was");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void quillkit_rides_to_another_world(GameTestHelper h) {
        floor(h);
        var nether = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        if (nether == null) { h.succeed(); return; }
        QuillkitEntity q = kit(h, 5, 5);
        ServerPlayer p = witch(h, new Vec3(5, 1, 3));
        q.tame(p);
        q.coat(Coat.ASH);
        UUID id = q.getUUID();
        h.assertTrue(QuillkitPerch.climb(p, q), "it climbs up");
        BlockPos o = new BlockPos(h.absolutePos(BlockPos.ZERO).getX() / 8, 100, h.absolutePos(BlockPos.ZERO).getZ() / 8);
        nether.getChunk(o);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = -1; y <= 3; y++)
            nether.setBlockAndUpdate(o.offset(x, y, z), (y < 0 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
        p.teleportTo(nether, o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 0, 0);
        h.assertTrue(p.level() == nether && QuillkitPerch.rides(p), "and rides along to the Nether");
        QuillkitEntity down = QuillkitPerch.hopDown(p, p.position());
        h.assertTrue(down != null && down.level() == nether && down.getUUID().equals(id) && down.coat() == Coat.ASH && down.isOwnedBy(p), "the same one hops down there");
        down.discard();
        bye(h, p);
        h.succeed();
    }
}
