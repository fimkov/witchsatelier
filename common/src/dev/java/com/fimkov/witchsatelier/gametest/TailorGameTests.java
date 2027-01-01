package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.Tailoring;
import com.fimkov.witchsatelier.entity.FerryEntity;
import com.fimkov.witchsatelier.entity.TownTrades;
import com.fimkov.witchsatelier.item.attire.Sewn;
import com.fimkov.witchsatelier.item.attire.SewnItem;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.world.kalhn.KalhnHomeLook;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlan;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The tailor's table: what is asked for is sewn and paid for, and nothing else. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class TailorGameTests {
    private TailorGameTests() {}

    private static final BlockPos TABLE = new BlockPos(3, 1, 3);
    private static final Sewn HAT = new Sewn("needle", "stars", "star", DyeColor.RED, DyeColor.YELLOW, DyeColor.LIME, 2),
            CLOAK = new Sewn("robe", "band", "none", DyeColor.BLACK, DyeColor.WHITE, DyeColor.PINK, -2);

    @SuppressWarnings("removal")
    private static ServerPlayer tailor(GameTestHelper h, ItemStack... has) {
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) h.setBlock(x, 0, z, Blocks.STONE);
        h.setBlock(TABLE, ModBlocks.TAILOR_TABLE.get());
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(new Vec3(3.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, 0, 30);
        p.getInventory().clearContent();
        p.getInventory().selected = 8;
        for (ItemStack s : has) p.getInventory().add(s);
        return p;
    }

    private static void done(GameTestHelper h, ServerPlayer p) {
        p.getServer().getPlayerList().remove(p);
        h.succeed();
    }

    private static int wool(ServerPlayer p) { return Tailoring.count(p, s -> s.is(ItemTags.WOOL)); }

    private static int string(ServerPlayer p) { return Tailoring.count(p, s -> s.is(Items.STRING)); }

    private static ItemStack find(ServerPlayer p, net.minecraft.world.item.Item i) {
        for (int k = 0; k < p.getInventory().getContainerSize(); k++) if (p.getInventory().getItem(k).is(i)) return p.getInventory().getItem(k);
        return ItemStack.EMPTY;
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void sewingTakesItsPriceAndGivesThePiece(GameTestHelper h) {
        ServerPlayer p = tailor(h, new ItemStack(Items.GREEN_WOOL, 5), new ItemStack(Items.RED_WOOL, 1), new ItemStack(Items.WHITE_WOOL, 1), new ItemStack(Items.STRING, 6));
        BlockPos at = h.absolutePos(TABLE);
        h.assertTrue(Tailoring.sew(p, at, HAT, false), "the hat is not sewn");
        h.assertTrue(SewnItem.of(find(p, ModItems.SEWN_HAT.get())).equals(HAT), "another hat than was asked for");
        h.assertTrue(wool(p) == 5 && string(p) == 4, "a hat took " + (7 - wool(p)) + " wool and " + (6 - string(p)) + " string");
        h.assertTrue(find(p, Items.RED_WOOL).isEmpty() && find(p, Items.WHITE_WOOL).isEmpty(), "wool of the cloth's own colour should go first, then the white");
        h.assertTrue(Tailoring.sew(p, at, CLOAK, false), "the cloak is not sewn");
        h.assertTrue(SewnItem.of(find(p, ModItems.SEWN_CLOAK.get())).equals(CLOAK), "another cloak than was asked for");
        h.assertTrue(wool(p) == 1 && string(p) == 1, "the cloak left " + wool(p) + " wool and " + string(p) + " string");
        h.assertFalse(Tailoring.sew(p, at, HAT, false), "sewn without the wool for it");
        h.assertTrue(wool(p) == 1 && string(p) == 1, "what was refused was paid for");
        done(h, p);
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aPieceIsAlteredAndOnlyNewClothIsPaid(GameTestHelper h) {
        ServerPlayer p = tailor(h, new ItemStack(Items.WHITE_WOOL, 3), new ItemStack(Items.STRING, 3));
        BlockPos at = h.absolutePos(TABLE);
        ItemStack hat = Tailoring.piece(HAT);
        hat.setDamageValue(7);
        hat.set(DataComponents.CUSTOM_NAME, Component.literal("Mine"));
        p.getInventory().setItem(8, hat);
        h.assertFalse(Tailoring.sew(p, at, HAT, true), "nothing was to be changed");
        Sewn free = HAT.withPattern("rings").withTip("ball").withDye(1, DyeColor.CYAN).withDye(2, DyeColor.BLACK);
        h.assertTrue(Tailoring.sew(p, at, free, true) && wool(p) == 3 && string(p) == 3, "another trim needs no new cloth");
        h.assertTrue(Tailoring.sew(p, at, free.withCut("bell").withDye(0, DyeColor.BLUE), true) && wool(p) == 2 && string(p) == 2, "a new cut costs one wool and one string");
        ItemStack now = p.getMainHandItem();
        h.assertTrue(SewnItem.of(now).cut().equals("bell") && now.getDamageValue() == 7 && now.getHoverName().getString().equals("Mine"), "the piece in the hand should be the same one, cut anew");
        h.assertFalse(Tailoring.sew(p, at, CLOAK, true), "a hat does not become a cloak");
        p.getInventory().setItem(8, ItemStack.EMPTY);
        h.assertFalse(Tailoring.sew(p, at, HAT, true), "there is nothing in the hand to alter");
        h.assertTrue(wool(p) == 2 && string(p) == 2, "what was refused was paid for");
        done(h, p);
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aForgedRequestIsRefused(GameTestHelper h) {
        ServerPlayer p = tailor(h, new ItemStack(Items.WHITE_WOOL, 30), new ItemStack(Items.STRING, 30));
        BlockPos at = h.absolutePos(TABLE);
        h.assertTrue(asked(HAT.cut(), "stars", "star", 2).equals(HAT), "an honest request does not come through");
        for (Sewn s : new Sewn[]{asked("crown", "stars", "star", 0), asked("needle", "checks", "star", 0), asked("needle", "stars", "bell", 0), asked("needle", "stars", "star", 90), asked("robe", "plain", "star", 0)})
            h.assertTrue(s == null && !Tailoring.sew(p, at, s, false), "sewn what no table makes: " + s);
        h.assertFalse(Tailoring.sew(p, at.above(), HAT, false), "sewn where there is no table");
        Vec3 v = p.position();
        p.moveTo(v.x + 12, v.y, v.z);
        h.assertFalse(Tailoring.sew(p, at, HAT, false), "sewn from afar");
        p.moveTo(v.x, v.y, v.z);
        p.setGameMode(GameType.SPECTATOR);
        h.assertFalse(Tailoring.sew(p, at, HAT, false), "sewn by a spectator");
        h.assertTrue(wool(p) == 30 && string(p) == 30 && find(p, ModItems.SEWN_HAT.get()).isEmpty(), "what was refused was paid for");
        done(h, p);
    }

    private static Sewn asked(String cut, String pattern, String tip, int size) {
        var buf = Unpooled.buffer();
        BlockPos.STREAM_CODEC.encode(buf, BlockPos.ZERO);
        for (String s : new String[]{cut, pattern, tip}) net.minecraft.network.codec.ByteBufCodecs.stringUtf8(16).encode(buf, s);
        for (DyeColor d : new DyeColor[]{HAT.cloth(), HAT.second(), HAT.third()}) DyeColor.STREAM_CODEC.encode(buf, d);
        buf.writeByte(size);
        buf.writeBoolean(false);
        return Payloads.TailorSew.CODEC.decode(buf).look();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void theCutSurvivesSavingAndTheWayToTheClient(GameTestHelper h) {
        var all = h.getLevel().registryAccess();
        for (List<String> cuts : List.of(Sewn.HATS, Sewn.CLOAKS)) for (String c : cuts) for (int n : new int[]{Sewn.least(c), 0, Sewn.most(c)}) {
            Sewn l = new Sewn(c, "stars", "tuft", DyeColor.MAGENTA, DyeColor.ORANGE, DyeColor.BROWN, n);
            ItemStack s = Tailoring.piece(l);
            h.assertTrue(l.size() == n && l.cloak() == (cuts == Sewn.CLOAKS) && s.is(l.cloak() ? ModItems.SEWN_CLOAK.get() : ModItems.SEWN_HAT.get()), "wrong piece for " + l);
            ItemStack back = ItemStack.parse(all, s.save(all)).orElse(ItemStack.EMPTY);
            h.assertTrue(ItemStack.matches(s, back) && SewnItem.of(back).equals(l), "lost in the saving: " + l);
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), all);
            ItemStack.STREAM_CODEC.encode(buf, s);
            h.assertTrue(ItemStack.matches(s, ItemStack.STREAM_CODEC.decode(buf)) && buf.readableBytes() == 0, "lost on the way: " + l);
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aSewnHatIsAPointedHat(GameTestHelper h) {
        ServerPlayer p = tailor(h);
        h.assertFalse(FerryEntity.welcome(p), "a bare head is welcome on the ferry");
        p.setItemSlot(EquipmentSlot.CHEST, Tailoring.piece(CLOAK));
        h.assertFalse(FerryEntity.welcome(p), "a cloak alone is no hat");
        p.setItemSlot(EquipmentSlot.HEAD, Tailoring.piece(HAT));
        h.assertTrue(FerryEntity.welcome(p), "a sewn hat does not board the ferry");
        // as modest as what the hatters have always sold
        ArmorItem hat = ModItems.SEWN_HAT.get(), cloak = ModItems.SEWN_CLOAK.get(), old = ModItems.WITCH_HAT.get(), iguin = ModItems.IGUIN_CLOAK.get();
        h.assertTrue(hat.getDefense() == old.getDefense() && cloak.getDefense() == iguin.getDefense() && cloak.getEquipmentSlot() == EquipmentSlot.CHEST, "other protection than the hats and cloaks there are");
        h.assertTrue(new ItemStack(hat).getMaxDamage() == new ItemStack(old).getMaxDamage() && hat.getEnchantmentValue() == old.getEnchantmentValue() && new ItemStack(cloak).getMaxDamage() == new ItemStack(iguin).getMaxDamage(), "wears otherwise than they do");
        done(h, p);
    }

    /** The block can be made and comes back when it is broken, and every hatter of Kalhn has one. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void theTableIsMadeAndStandsAtTheHatters(GameTestHelper h) {
        var l = h.getLevel();
        var s = ModBlocks.TAILOR_TABLE.get().defaultBlockState();
        List<ItemStack> drops = Block.getDrops(s, l, h.absolutePos(TABLE), null);
        h.assertTrue(drops.size() == 1 && drops.getFirst().is(ModItems.TAILOR_TABLE.get()), "the table drops " + drops);
        h.assertTrue(l.getRecipeManager().getRecipes().stream().anyMatch(r -> r.value().getResultItem(l.registryAccess()).is(ModItems.TAILOR_TABLE.get())), "nothing makes the table");
        List<Integer> there = KalhnHomeLook.tailors(KalhnPlan.get());
        h.assertTrue(!there.isEmpty() && there.stream().allMatch(n -> n > 0), "tables at the hatters': " + there);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void theHatterHasAnotherPieceEveryDay(GameTestHelper h) {
        Set<Sewn> seen = new HashSet<>();
        for (int day = 0; day < 40; day++) {
            var offers = TownTrades.offers(TownTrades.HATTER, day);
            h.assertTrue(offers.size() == TownTrades.GOODS + 1, "the hatter's counter holds " + offers.size());
            ItemStack s = offers.get(3).getResult();
            h.assertTrue(s.getItem() instanceof SewnItem && SewnItem.of(s).equals(TownTrades.piece(day)) && SewnItem.of(s).cloak() == (day % 2 == 1), "on day " + day + " " + s);
            seen.add(SewnItem.of(s));
        }
        h.assertTrue(seen.size() >= 38, "only " + seen.size() + " pieces in 40 days");
        h.succeed();
    }
}
