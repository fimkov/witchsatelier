package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.item.attire.ReinforcedSoles;
import com.fimkov.witchsatelier.recipe.ReinforcedSolesRecipe;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.SoaringSpeed;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.spell.WindHabit;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.armortrim.TrimMaterials;
import net.minecraft.world.item.armortrim.TrimPatterns;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * How fast enchanted shoes fly: the base for any glyph, more for a neat one, more on reinforced soles, and more as the
 * habit of the wind grows. Speed is checked where the server decides it, the flight's fx length that the wearer's
 * client flies by; one block a tick is twenty blocks a second.
 */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class BootsFlightGameTests {
    private BootsFlightGameTests() {}

    private static final double TOLERANCE = 0.002;

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    /** A survival player in the player list, so they can log out, log back in and respawn like a real one. */
    @SuppressWarnings("removal")
    private static ServerPlayer join(GameTestHelper h, GameProfile profile) {
        var cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        h.getLevel().getServer().getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    private static ServerPlayer witch(GameTestHelper h) {
        ServerPlayer p = join(h, new GameProfile(UUID.randomUUID(), "test-soarer"));
        Vec3 at = h.absoluteVec(new Vec3(5.5, 1, 5.5));
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, 0, 0);
        return p;
    }

    private static GlyphPages.Page page(List<float[]> soles) {
        return new GlyphPages.Page(soles.stream().map(f -> new GlyphPages.PageStroke(f, InkType.CONJURING)).toList());
    }

    private static final List<float[]> SLOPPY = SoleSketches.sloppy();

    private static ItemStack shoes(ItemStack boots, List<float[]> glyph) {
        GlyphPages.Page page = page(glyph);
        // the hurried sketch is an old pair of shoes, drawn under the version 1 shapes
        if (glyph == SLOPPY) page = new GlyphPages.Page(page.strokes(), 1);
        boots.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(1).withPage(0, page));
        return boots;
    }

    private static ActiveSpell flight(GameTestHelper h, ServerPlayer p) {
        ActiveSpell s = GlyphService.wornSpell(p.serverLevel(), p.getUUID());
        if (s == null) h.fail("the heels were clicked but nothing flies");
        if (s.program.form() != SpellProgram.Form.LIFT) h.fail("the shoes cast " + s.program.summary() + " instead of flight");
        return s;
    }

    private static void land(ServerPlayer p) {
        var s = GlyphService.wornSpell(p.serverLevel(), p.getUUID());
        if (s != null) GlyphService.stop(p.serverLevel(), s);
    }

    private static void expectSpeed(GameTestHelper h, ActiveSpell s, double want, String what) {
        if (Math.abs(s.fxLength - want) > TOLERANCE)
            h.fail(what + ": flies at " + SoaringSpeed.blocksPerSecond(s.fxLength) + " b/s, expected " + SoaringSpeed.blocksPerSecond(want));
    }

    /** Clicks the heels with these shoes on and checks the flight speed a few ticks later. */
    private static void flyAndCheck(GameTestHelper h, ItemStack boots, Consumer<ActiveSpell> check) {
        floor(h);
        ServerPlayer p = witch(h);
        p.setItemSlot(EquipmentSlot.FEET, boots);
        h.startSequence()
                .thenExecute(() -> PageService.handleBootsJoin(p))
                .thenExecuteAfter(3, () -> check.accept(flight(h, p)))
                .thenExecute(() -> land(p))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "boots_flight")
    public static void sloppyGlyphFliesAtTheBaseSpeed(GameTestHelper h) {
        flyAndCheck(h, shoes(new ItemStack(net.minecraft.world.item.Items.LEATHER_BOOTS), SLOPPY), s -> {
            if (s.soleNeatness > 0.05) h.fail("a hurried glyph was judged " + s.soleNeatness + " neat");
            expectSpeed(h, s, SoaringSpeed.BASE, "a hurried glyph on plain soles");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "boots_flight")
    public static void neatGlyphFliesFaster(GameTestHelper h) {
        flyAndCheck(h, shoes(new ItemStack(Items.LEATHER_BOOTS), SoleSketches.neat()), s -> {
            if (s.soleNeatness < 0.9) h.fail("a careful glyph was judged only " + s.soleNeatness + " neat");
            expectSpeed(h, s, SoaringSpeed.blocksPerTick(s.soleNeatness, s.soleRing, 0), "a careful glyph");
            if (s.fxLength < SoaringSpeed.BASE + 0.9 * SoaringSpeed.NEAT - TOLERANCE)
                h.fail("a careful glyph should fly near " + SoaringSpeed.blocksPerSecond(SoaringSpeed.BASE + SoaringSpeed.NEAT) + " b/s, not "
                        + SoaringSpeed.blocksPerSecond(s.fxLength));
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "boots_flight")
    public static void reinforcedSolesKeepTheShoesAndAddNothingByThemselves(GameTestHelper h) {
        floor(h);
        var reg = h.getLevel().registryAccess();
        ItemStack boots = shoes(new ItemStack(net.minecraft.world.item.Items.LEATHER_BOOTS), SLOPPY);
        boots.enchant(reg.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.FEATHER_FALLING), 3);
        boots.set(DataComponents.TRIM, new ArmorTrim(reg.registryOrThrow(Registries.TRIM_MATERIAL).getHolderOrThrow(TrimMaterials.GOLD),
                reg.registryOrThrow(Registries.TRIM_PATTERN).getHolderOrThrow(TrimPatterns.COAST)));
        boots.set(DataComponents.DYED_COLOR, new DyedItemColor(0x3B5DA8, true));
        boots.set(DataComponents.CUSTOM_NAME, Component.literal("Gale Steps"));
        boots.setDamageValue(17);

        ItemStack f = new ItemStack(Items.FEATHER), m = new ItemStack(Items.PHANTOM_MEMBRANE);
        var grid = CraftingInput.of(3, 2, List.of(f, boots, f.copy(), m, m.copy(), m.copy()));
        var found = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, h.getLevel());
        if (found.isEmpty() || !(found.get().value() instanceof ReinforcedSolesRecipe)) h.fail("feathers, shoes and membranes should reinforce the soles, found " + found);
        ItemStack out = found.get().value().assemble(grid, reg);

        if (!ReinforcedSoles.on(out)) h.fail("the soles came out plain");
        if (!out.is(net.minecraft.world.item.Items.LEATHER_BOOTS) || out.getCount() != 1) h.fail("crafted " + out);
        for (var type : List.of(ModComponents.GLYPH_PAGES.get(), DataComponents.ENCHANTMENTS, DataComponents.TRIM, DataComponents.DYED_COLOR,
                DataComponents.CUSTOM_NAME, DataComponents.DAMAGE, DataComponents.ENCHANTMENT_GLINT_OVERRIDE)) {
            if (!java.util.Objects.equals(boots.get(type), out.get(type))) h.fail("reinforcing lost " + type + ": " + boots.get(type) + " became " + out.get(type));
        }
        var again = CraftingInput.of(3, 2, List.of(f, out, f.copy(), m, m.copy(), m.copy()));
        if (h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, again, h.getLevel()).isPresent())
            h.fail("reinforced soles should not take the recipe twice");
        var iron = CraftingInput.of(3, 2, List.of(f, new ItemStack(Items.IRON_BOOTS), f.copy(), m, m.copy(), m.copy()));
        if (h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, iron, h.getLevel()).isEmpty())
            h.fail("any shoes take reinforced soles");
        var hat = CraftingInput.of(3, 2, List.of(f, new ItemStack(Items.LEATHER_HELMET), f.copy(), m, m.copy(), m.copy()));
        if (h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, hat, h.getLevel()).isPresent())
            h.fail("only shoes take reinforced soles");

        ServerPlayer p = witch(h);
        p.setItemSlot(EquipmentSlot.FEET, out);
        h.startSequence()
                .thenExecute(() -> PageService.handleBootsJoin(p))
                .thenExecuteAfter(3, () -> expectSpeed(h, flight(h, p), SoaringSpeed.BASE, "the shoes themselves add nothing: a small hurried glyph on reinforced soles"))
                .thenExecute(() -> p.setItemSlot(EquipmentSlot.FEET, boots))
                .thenExecuteAfter(2, () -> expectSpeed(h, flight(h, p), SoaringSpeed.BASE, "the same glyph back on plain soles"))
                .thenExecute(() -> land(p))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "boots_habit")
    public static void habitGrowsWithDistanceAndOutlivesRelogAndDeath(GameTestHelper h) {
        floor(h);
        var server = h.getLevel().getServer();
        ServerPlayer first = witch(h);
        GameProfile profile = first.getGameProfile();
        first.setItemSlot(EquipmentSlot.FEET, shoes(new ItemStack(net.minecraft.world.item.Items.LEATHER_BOOTS), SLOPPY));
        Vec3 sky = h.absoluteVec(new Vec3(1.5, 6, 1.5));
        ServerPlayer[] p = {first};
        double[] mark = new double[1];
        int ticks = 40;
        double step = 0.8;
        h.startSequence()
                .thenExecute(() -> {
                    PageService.handleBootsJoin(p[0]);
                    p[0].setPos(sky.x, sky.y, sky.z);
                    p[0].setOnGround(false);
                })
                .thenExecuteAfter(2, () -> {
                    flight(h, p[0]);
                    if (WindHabit.of(p[0]) != 0) h.fail("a new witch should start with no habit, not " + WindHabit.of(p[0]));
                })
                // soar east, 0.8 blocks a tick (16 a second)
                .thenExecuteFor(ticks, () -> {
                    p[0].setPos(p[0].getX() + step, sky.y, sky.z);
                    p[0].setOnGround(false);
                })
                .thenExecuteAfter(1, () -> {
                    double habit = WindHabit.of(p[0]);
                    if (Math.abs(habit - step * ticks) > step * 3) h.fail("soared " + step * ticks + " blocks but the habit counts " + habit);
                    mark[0] = habit;
                    // a leap no flight makes, through a window or a command, counts for nothing
                    p[0].setPos(p[0].getX() + 50, sky.y, sky.z);
                    p[0].setOnGround(false);
                })
                .thenExecuteAfter(2, () -> {
                    if (WindHabit.of(p[0]) - mark[0] > step * 2.5) h.fail("a fifty-block jump added " + (WindHabit.of(p[0]) - mark[0]));
                    // standing on the ground counts for nothing either
                    p[0].setOnGround(true);
                    mark[0] = WindHabit.of(p[0]);
                })
                .thenExecuteFor(5, () -> {
                    p[0].setPos(p[0].getX() + step, sky.y, sky.z);
                    p[0].setOnGround(true);
                })
                .thenExecuteAfter(1, () -> {
                    if (WindHabit.of(p[0]) != mark[0]) h.fail("walking added to the habit of the wind: " + (WindHabit.of(p[0]) - mark[0]));
                    // half the way: three quarters of the habit's speed
                    WindHabit.set(p[0], SoaringSpeed.HABIT_FULL / 2);
                    mark[0] = WindHabit.of(p[0]);
                })
                .thenExecuteAfter(2, () -> expectSpeed(h, flight(h, p[0]), SoaringSpeed.BASE + 0.75 * SoaringSpeed.HABIT,
                        "halfway to a whole habit"))
                .thenExecute(() -> {
                    land(p[0]);
                    server.getPlayerList().remove(p[0]);
                    p[0] = join(h, profile);
                })
                .thenExecuteAfter(1, () -> {
                    if (WindHabit.of(p[0]) != mark[0]) h.fail("after logging back in the habit is " + WindHabit.of(p[0]) + ", was " + mark[0]);
                    p[0] = server.getPlayerList().respawn(p[0], false, Entity.RemovalReason.KILLED);
                })
                .thenExecuteAfter(1, () -> {
                    if (WindHabit.of(p[0]) != mark[0]) h.fail("after dying the habit is " + WindHabit.of(p[0]) + ", was " + mark[0]);
                    server.getPlayerList().remove(p[0]);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 40, batch = "boots_flight")
    public static void flightWearsTheGlyphNotTheShoes(GameTestHelper h) {
        ItemStack boots = shoes(new ItemStack(net.minecraft.world.item.Items.LEATHER_BOOTS), SoleSketches.neat());
        int damage = boots.getDamageValue();
        for (int i = 1; i < com.fimkov.witchsatelier.item.attire.SoleWear.MAX; i++) {
            com.fimkov.witchsatelier.item.attire.SoleWear.wear(boots);
            if (com.fimkov.witchsatelier.item.attire.SoleWear.of(boots) != i) h.fail("wear should count minutes: " + i);
        }
        if (boots.getDamageValue() != damage) h.fail("flight wore the shoes: damage " + damage + " became " + boots.getDamageValue());
        if (!PageService.hasBootsGlyphOn(boots)) h.fail("the glyph wore off a minute early");
        com.fimkov.witchsatelier.item.attire.SoleWear.wear(boots);
        if (PageService.hasBootsGlyphOn(boots)) h.fail("after four hours the glyph should be worn off the soles");
        if (com.fimkov.witchsatelier.item.attire.SoleWear.of(boots) != 0) h.fail("worn-off soles should start fresh");
        if (boots.getDamageValue() != damage) h.fail("wearing the glyph off damaged the shoes");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "boots_flight")
    public static void bothSealsFlyAndDrive(GameTestHelper h) {
        flyAndCheck(h, shoes(new ItemStack(Items.LEATHER_BOOTS), SoleSketches.twoSeals(true, true)), s -> {
            if (!(s.soleThrust >= 0.6)) h.fail("the heel seal should drive the flight, thrust " + s.soleThrust);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "boots_flight")
    public static void forefootSealAloneOnlyHolds(GameTestHelper h) {
        flyAndCheck(h, shoes(new ItemStack(Items.LEATHER_BOOTS), SoleSketches.twoSeals(true, false)), s -> {
            if (s.soleThrust > 0) h.fail("with no heel seal nothing should drive her, thrust " + s.soleThrust);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "boots_flight")
    public static void heelSealAloneLeaps(GameTestHelper h) {
        floor(h);
        ServerPlayer p = witch(h);
        p.setItemSlot(EquipmentSlot.FEET, shoes(new ItemStack(Items.LEATHER_BOOTS), SoleSketches.twoSeals(false, true)));
        h.startSequence()
                .thenExecute(() -> PageService.handleBootsJoin(p))
                .thenExecute(() -> {
                    if (GlyphService.wornSpell(p.serverLevel(), p.getUUID()) != null) h.fail("the heel seal alone should not hold her up");
                    if (p.getDeltaMovement().y < 0.4) h.fail("the heel seal alone should throw her up and forward: " + p.getDeltaMovement());
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "boots_flight")
    public static void shoesLitBeforeKeepFlying(GameTestHelper h) {
        ItemStack boots = shoes(new ItemStack(Items.LEATHER_BOOTS), SoleSketches.neat());
        // lit before the soles carried two seals: the proven print is the plain one
        boots.set(ModComponents.SOLES_PROVEN.get(), PageService.soleFingerprintOf(boots));
        flyAndCheck(h, boots, s -> {
            if (s.soleThrust != 1) h.fail("shoes lit before should fly as they did, thrust " + s.soleThrust);
        });
    }
}
