package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.item.artifact.Awakening;
import com.fimkov.witchsatelier.item.artifact.GuidanceOrbItem;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class ArtifactGameTests {
    private ArtifactGameTests() {}

    private static List<Item> newArtifacts() {
        return List.of(ModItems.GUIDANCE_ORB.get());
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    private static String tag(GameTestHelper h) {
        return String.valueOf(10000 + h.getLevel().random.nextInt(90000));
    }

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper h, String name, Vec3 rel) {
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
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
        move(h, p, rel);
        return p;
    }

    private static void move(GameTestHelper h, ServerPlayer p, Vec3 rel) {
        Vec3 at = h.absoluteVec(rel);
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, 0, 0);
    }

    private static Awakening.Entry entry(Item item) {
        return Awakening.ALL.stream().filter(e -> e.artifact().get().asItem() == item).findFirst().orElseThrow();
    }

    @GameTest(template = "empty")
    public static void eachNewArtifactWakesOnlyFromItsOwnGlyph(GameTestHelper h) {
        for (Item item : newArtifacts()) {
            Awakening.Entry e = entry(item);
            if (Awakening.glyphOf(Awakening.dormantStack(e)) != e.glyph()) h.fail(e.glyph().name() + " should be looked up by its item");
            for (int seed = 0; seed < 6; seed++) {
                var page = GlyphLibrary.draw(e.glyph(), RandomSource.create(seed), false, InkType.CONJURING);
                var r = GlyphAnalyzer.analyze(PageService.pointsOf(page), PageService.PAGE_INK);
                if (!r.closed() || !GlyphLibrary.readsAs(e.glyph(), r)) h.fail(e.glyph().name() + " should read as itself: " + r.describe());
                for (Awakening.Entry other : Awakening.ALL)
                    if (other != e && GlyphLibrary.readsNearlyAs(other.glyph(), r)) h.fail(e.glyph().name() + " also wakes " + other.glyph().name());
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void theGuidanceOrbPointsWhereAFragmentCameFrom(GameTestHelper h) {
        floor(h);
        BlockPos lode = new BlockPos(8, 1, 8), ore = new BlockPos(2, 1, 8);
        h.setBlock(lode, Blocks.LODESTONE);
        h.setBlock(ore, Blocks.DEEPSLATE_IRON_ORE);
        ServerPlayer p = player(h, "wa_orb" + tag(h), new Vec3(2.5, 1, 2.5));
        ItemStack orb = new ItemStack(ModItems.GUIDANCE_ORB.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, orb);
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.LODESTONE, 3));
        p.setShiftKeyDown(true);
        orb.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        if (p.getOffhandItem().getCount() != 2) h.fail("one lodestone should go into the orb");
        var held = orb.get(ModComponents.FRAGMENT.get());
        if (held == null || !held.stack().is(Items.LODESTONE) || held.stack().getCount() != 1) h.fail("the orb should hold one lodestone");

        Vec3 to = GuidanceOrbItem.target(h.getLevel(), p, held.stack());
        if (to == null || to.distanceTo(Vec3.atCenterOf(h.absolutePos(lode))) > 0.01) h.fail("the thread should lead to the lodestone, got " + to);
        if (!h.absolutePos(ore).equals(GuidanceOrbItem.seekBlock(h.getLevel(), p.blockPosition(), new ItemStack(Items.RAW_IRON))))
            h.fail("raw iron should lead to iron ore");
        if (GuidanceOrbItem.seekBlock(h.getLevel(), p.blockPosition(), new ItemStack(Items.SPONGE)) != null)
            h.fail("with nothing like it in range, the orb should only spin");

        Cow cow = h.spawn(EntityType.COW, new Vec3(4.5, 1, 2.5));
        cow.setNoAi(true);
        if (GuidanceOrbItem.seekCreature(h.getLevel(), p.position(), new ItemStack(Items.LEATHER), p) != cow)
            h.fail("leather should lead to the cow");
        if (GuidanceOrbItem.seekCreature(h.getLevel(), p.position(), new ItemStack(Items.STONE), p) != null)
            h.fail("a stone is no creature's");

        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        orb.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        p.setShiftKeyDown(false);
        if (orb.has(ModComponents.FRAGMENT.get()) || !p.getOffhandItem().is(Items.LODESTONE)) h.fail("sneak-using it again should shake the lodestone out");
        h.succeed();
    }
}
