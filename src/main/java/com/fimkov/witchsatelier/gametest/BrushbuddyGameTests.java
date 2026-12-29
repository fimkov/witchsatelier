package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.block.InkwellBlockEntity;
import com.fimkov.witchsatelier.entity.InkScent;
import com.fimkov.witchsatelier.entity.BrushbuddyEntity;
import com.fimkov.witchsatelier.entity.BrushbuddyEntity.Act;
import com.fimkov.witchsatelier.entity.BrushbuddyEntity.Coat;
import com.fimkov.witchsatelier.entity.BrushbuddyPerch;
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

/** The Brushbuddy: won over with ink, harmless, hard to lose, and no trouble to a glyph. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class BrushbuddyGameTests {
    private BrushbuddyGameTests() {}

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

    private static BrushbuddyEntity buddy(GameTestHelper h, float x, float z) {
        return h.spawn(ModEntities.BRUSHBUDDY.get(), new Vec3(x, 1, z));
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void brushbuddy_won_over_with_ink(GameTestHelper h) {
        floor(h);
        BrushbuddyEntity q = buddy(h, 5, 5);
        ServerPlayer p = witch(h, new Vec3(5, 1, 3));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WATERPROOF_INK.get()));
        q.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(q.isTame() && q.isOwnedBy(p), "a witch's ink wins it over");
        h.assertTrue(p.getMainHandItem().is(Items.GLASS_BOTTLE), "the bottle comes back empty");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        BrushbuddyEntity dips = buddy(h, 8, 8);
        dips.dipIn(BrushbuddyEntity.tailColor(InkType.WATERPROOF));
        q.act(Act.NONE);
        q.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(q.act() == Act.PET && !q.isOrderedToSit(), "an empty hand strokes it");
        p.setShiftKeyDown(true);
        q.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(q.isOrderedToSit(), "a sneaking hand tells it to sit");
        q.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(!q.isOrderedToSit(), "and to get up");
        bye(h, p);
        h.assertTrue(dips.ink() == 0, "no ink before the tail is in");
        h.runAfterDelay(45, () -> {
            h.assertTrue((dips.ink() & 0xFFFFFF) == BrushbuddyEntity.tailColor(InkType.WATERPROOF), "that ink is on its tail");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void brushbuddy_kept_from_harm(GameTestHelper h) {
        floor(h);
        BrushbuddyEntity q = buddy(h, 5, 5);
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
    public static void brushbuddy_leaves_nothing(GameTestHelper h) {
        floor(h);
        BrushbuddyEntity q = buddy(h, 5, 5);
        q.hurt(h.getLevel().damageSources().lava(), 100);
        h.assertTrue(!q.isAlive(), "a wild one can die");
        h.runAfterDelay(30, () -> {
            var box = new AABB(h.absolutePos(new BlockPos(5, 1, 5))).inflate(5);
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, box).isEmpty(), "and drops nothing");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void brushbuddy_rides_and_hops_down(GameTestHelper h) {
        floor(h);
        BrushbuddyEntity q = buddy(h, 5, 5);
        ServerPlayer p = witch(h, new Vec3(5, 1, 3));
        q.tame(p);
        q.coat(Coat.BLACK);
        q.setCustomName(Component.literal("Blot"));
        q.dip(0x12707C);
        UUID id = q.getUUID();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.INK_PEN.get()));
        q.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(BrushbuddyPerch.rides(p) && q.isRemoved(), "shown a pen, it climbs up");
        BrushbuddyEntity other = buddy(h, 7, 7);
        other.tame(p);
        h.assertTrue(!BrushbuddyPerch.climb(p, other), "there is room for one");
        // the rider is saved with her
        CompoundTag saved = p.saveWithoutId(new CompoundTag());
        h.assertTrue(saved.toString().contains("Blot"), "it is kept through a relog");
        BrushbuddyEntity down = BrushbuddyPerch.hopDown(p, p.position());
        h.assertTrue(down != null && down.isAlive() && !BrushbuddyPerch.rides(p), "it hops down");
        h.assertTrue(down.getUUID().equals(id) && down.isOwnedBy(p) && down.coat() == Coat.BLACK && down.ink() != 0
                && "Blot".equals(down.getName().getString()), "the very same one");
        BrushbuddyPerch.climb(p, down);
        p.kill();
        ServerPlayer back = h.getLevel().getServer().getPlayerList().respawn(p, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
        h.assertTrue(BrushbuddyPerch.rides(back), "it holds on through her death");
        BrushbuddyEntity again = BrushbuddyPerch.hopDown(back, h.absoluteVec(new Vec3(5, 1, 5)));
        h.assertTrue(again != null && again.isAlive() && again.getUUID().equals(id), "the very same one, once");
        p = back;
        bye(h, p);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void brushbuddy_dips_in_a_well(GameTestHelper h) {
        floor(h);
        BlockPos rel = new BlockPos(7, 1, 5), at = h.absolutePos(rel);
        h.setBlock(rel, ModBlocks.INKWELL.get());
        InkwellBlockEntity well = (InkwellBlockEntity) h.getLevel().getBlockEntity(at);
        well.pour(InkType.LASTING, 1024);
        int before = well.amount();
        h.assertTrue(h.getLevel().getBlockState(at).getValue(InkwellBlock.FILL) > 0, "the well has ink");
        BrushbuddyEntity q = buddy(h, 3, 5);
        h.succeedWhen(() -> {
            h.assertTrue((q.ink() & 0xFFFFFF) == BrushbuddyEntity.tailColor(InkType.LASTING), "its tail is in the ink");
            h.assertTrue(well.amount() == before, "and none is missing");
        });
    }

    /** Going on is asked every other tick only: whichever tick the dip falls on, what follows it must hold. */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void brushbuddies_go_on_after_a_dip(GameTestHelper h) {
        floor(h);
        BrushbuddyEntity[] q = new BrushbuddyEntity[6];
        for (int i = 0; i < q.length; i++) {
            BlockPos rel = new BlockPos(2 + 3 * (i % 3), 1, 2 + 5 * (i / 3));
            h.setBlock(rel, ModBlocks.INKWELL.get());
            ((InkwellBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel))).pour(InkType.LASTING, 1024);
            q[i] = buddy(h, rel.getX() + 0.5f, rel.getZ() + 2.5f);
        }
        int[] since = {0};
        h.onEachTick(() -> {
            for (BrushbuddyEntity b : q) if (b.ink() == 0) return;
            if (++since[0] == 40) h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void brushbuddy_watches_the_pen(GameTestHelper h) {
        floor(h);
        ServerPlayer p = witch(h, new Vec3(9, 1, 9));
        SurfacePlane plane = SurfacePlane.of(h.absolutePos(new BlockPos(7, 0, 5)), Direction.UP);
        Vec3 spot = h.absoluteVec(new Vec3(7.5, 1, 5.5));
        Pt c = plane.toUV(spot);
        var ink = GlyphService.inkWithoutReading(h.getLevel(), plane, List.of(new double[]{c.x() - 0.3, c.y(), c.x() + 0.3, c.y()}), InkType.CONJURING, p.getUUID());
        h.assertTrue(!ink.isEmpty(), "a line is drawn");
        BrushbuddyEntity q = buddy(h, 2, 5);
        boolean[] watched = {false};
        h.onEachTick(() -> {
            if (h.getTick() < 160) InkScent.drawn(p, spot, BrushbuddyEntity.tailColor(InkType.CONJURING));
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
    public static void brushbuddy_saved_whole(GameTestHelper h) {
        floor(h);
        BrushbuddyEntity q = buddy(h, 5, 5);
        q.coat(Coat.STRIPED);
        q.dip(0x8A5216);
        CompoundTag t = q.saveWithoutId(new CompoundTag());
        BrushbuddyEntity back = ModEntities.BRUSHBUDDY.get().create(h.getLevel());
        back.load(t);
        h.assertTrue(back.coat() == Coat.STRIPED && back.ink() == q.ink(), "coat and ink come back");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void brushbuddy_young_takes_after_its_parents(GameTestHelper h) {
        floor(h);
        ServerPlayer p = witch(h, new Vec3(5, 1, 3));
        BrushbuddyEntity a = buddy(h, 5, 5), b = buddy(h, 6, 5);
        a.tame(p);
        b.tame(p);
        a.coat(Coat.BLACK);
        b.coat(Coat.BLACK);
        var young = a.getBreedOffspring(h.getLevel(), b);
        h.assertTrue(young instanceof BrushbuddyEntity k && k.coat() == Coat.BLACK && k.isOwnedBy(p), "its parents' coat and witch");
        bye(h, p);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "brushbuddy_window")
    public static void brushbuddy_walks_through_a_windowway(GameTestHelper h) {
        floor(h);
        for (int y = 1; y <= 4; y++) for (int z = 2; z <= 8; z++) { h.setBlock(1, y, z, Blocks.STONE); h.setBlock(9, y, z, Blocks.STONE); }
        BlockPos a = h.absolutePos(new BlockPos(1, 2, 5)), b = h.absolutePos(new BlockPos(9, 2, 5));
        SurfacePlane pa = SurfacePlane.of(a, Direction.EAST), pb = SurfacePlane.of(b, Direction.WEST);
        Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0, 0)), cb = pb.toUV(Vec3.atCenterOf(b).add(-0.5, 0, 0));
        GlyphService.inscribe(h.getLevel(), pa, new GlyphSketch(ca, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
        GlyphService.inscribe(h.getLevel(), pb, new GlyphSketch(cb, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
        BrushbuddyEntity[] q = new BrushbuddyEntity[1];
        boolean[] crossed = {false};
        h.runAfterDelay(4, () -> {
            q[0] = buddy(h, 2.6f, 5.5f);
            q[0].coat(Coat.BLACK);
            q[0].dip(0x12707C);
        });
        h.onEachTick(() -> {
            if (q[0] == null || crossed[0]) return;
            double x = h.relativeVec(q[0].position()).x;
            if (x > 6) crossed[0] = true;
            else q[0].setDeltaMovement(-0.2, q[0].getDeltaMovement().y, 0);
        });
        h.runAfterDelay(60, () -> {
            var here = h.getLevel().getEntitiesOfClass(BrushbuddyEntity.class, new AABB(h.absolutePos(new BlockPos(5, 2, 5))).inflate(6));
            for (var s : GlyphService.activeSpells(h.getLevel())) if (pa.equals(s.plane) || pb.equals(s.plane)) GlyphService.stop(h.getLevel(), s);
            h.assertTrue(crossed[0], "it comes out of the other window, is at " + h.relativeVec(q[0].position()));
            h.assertTrue(here.size() == 1 && here.get(0).coat() == Coat.BLACK && here.get(0).ink() != 0, "one of it, as it was");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void brushbuddy_rides_to_another_world(GameTestHelper h) {
        floor(h);
        var nether = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        if (nether == null) { h.succeed(); return; }
        BrushbuddyEntity q = buddy(h, 5, 5);
        ServerPlayer p = witch(h, new Vec3(5, 1, 3));
        q.tame(p);
        q.coat(Coat.BLACK);
        UUID id = q.getUUID();
        h.assertTrue(BrushbuddyPerch.climb(p, q), "it climbs up");
        BlockPos o = new BlockPos(h.absolutePos(BlockPos.ZERO).getX() / 8, 100, h.absolutePos(BlockPos.ZERO).getZ() / 8);
        nether.getChunk(o);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = -1; y <= 3; y++)
            nether.setBlockAndUpdate(o.offset(x, y, z), (y < 0 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
        p.teleportTo(nether, o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 0, 0);
        h.assertTrue(p.level() == nether && BrushbuddyPerch.rides(p), "and rides along to the Nether");
        BrushbuddyEntity down = BrushbuddyPerch.hopDown(p, p.position());
        h.assertTrue(down != null && down.level() == nether && down.getUUID().equals(id) && down.coat() == Coat.BLACK && down.isOwnedBy(p), "the same one hops down there");
        down.discard();
        bye(h, p);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void brushbuddy_eats_fruit(GameTestHelper h) {
        floor(h);
        BrushbuddyEntity q = buddy(h, 5, 5);
        ServerPlayer p = witch(h, new Vec3(5, 1, 3));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SWEET_BERRIES, 64));
        for (int i = 0; i < 60 && !q.isTame(); i++) q.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(q.isOwnedBy(p), "berries win it over in the end");
        h.assertTrue(q.act() == Act.EAT && q.ink() == 0, "it eats them, and no ink comes of it");
        q.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(q.isInLove(), "fed again it is in the mood for company");
        BrushbuddyEntity young = buddy(h, 7, 5);
        young.tame(p);
        young.setAge(-24000);
        young.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(young.isBaby() && young.getAge() > -24000, "a young one grows a little");
        BrushbuddyEntity wild = buddy(h, 3, 5);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.INK_SAC));
        wild.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(!wild.isTame() && p.getMainHandItem().getCount() == 1, "a squid's ink is no witch's ink");
        bye(h, p);
        h.succeed();
    }

    /** Sneaking with an empty hand sets it down on plain ground, but never in place of opening a chest. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void brushbuddy_set_down_on_plain_ground(GameTestHelper h) {
        floor(h);
        h.setBlock(7, 1, 5, Blocks.CHEST);
        BrushbuddyEntity q = buddy(h, 5, 5);
        ServerPlayer p = witch(h, new Vec3(5, 1, 3));
        q.tame(p);
        BrushbuddyPerch.climb(p, q);
        p.setShiftKeyDown(true);
        use(h, p, new BlockPos(7, 1, 5));
        h.assertTrue(BrushbuddyPerch.rides(p), "a chest is a chest");
        use(h, p, new BlockPos(5, 0, 5));
        h.assertTrue(!BrushbuddyPerch.rides(p), "the ground is where it hops down");
        bye(h, p);
        h.succeed();
    }

    private static void use(GameTestHelper h, ServerPlayer p, BlockPos rel) {
        BlockPos at = h.absolutePos(rel);
        p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at).add(0, 0.5, 0), Direction.UP, at, false));
    }

    /** Falling out of the world with its witch away, it is back where it last stood, not dead. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void brushbuddy_not_lost_below_the_world(GameTestHelper h) {
        floor(h);
        BrushbuddyEntity q = buddy(h, 5, 5);
        q.setOwnerUUID(UUID.randomUUID());
        q.setTame(true, true);
        q.setOrderedToSit(true);
        h.runAfterDelay(90, () -> q.teleportTo(q.getX(), h.getLevel().getMinBuildHeight() - 80, q.getZ()));
        h.runAfterDelay(110, () -> {
            h.assertTrue(q.isAlive() && h.relativeVec(q.position()).y > 0.5, "it stands where it stood, is at " + h.relativeVec(q.position()));
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void brushbuddy_lives_in_its_places(GameTestHelper h) {
        var biomes = h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        for (var key : List.of(net.minecraft.world.level.biome.Biomes.WINDSWEPT_FOREST, net.minecraft.world.level.biome.Biomes.MEADOW, net.minecraft.world.level.biome.Biomes.CHERRY_GROVE)) {
            var here = biomes.getOrThrow(key).modifiableBiomeInfo().get().mobSpawnSettings().getMobs(net.minecraft.world.entity.MobCategory.CREATURE).unwrap();
            int all = here.stream().mapToInt(s -> s.getWeight().asInt()).sum();
            int its = here.stream().filter(s -> s.type == ModEntities.BRUSHBUDDY.get()).mapToInt(s -> s.getWeight().asInt()).sum();
            h.assertTrue(its > 0 && its * 5 <= all, "rare in " + key.location() + ": " + its + " of " + all);
        }
        h.succeed();
    }
}
