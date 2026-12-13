package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.registry.ModComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.PolarBear;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import java.util.List;

/**
 * How hard the attack pages hit, side by side with a sword: each page is held and fired (V) as often as it will for ten
 * seconds at a polar bear that does not move, and the damage it took is logged as {@code [meter]} lines. A diamond
 * sword swung at full charge does about 11 a second. The test fails only when a page attack falls far below that.
 */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class DamageMeterGameTests {
    private static final Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final int SECONDS = 10;
    /** A page attack doing less than this a second is no match for a sword. */
    private static final float FLOOR_DPS = 5;

    private static void measure(GameTestHelper h, String recipe) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        @SuppressWarnings("removal") ServerPlayer player = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(1.5, 1, 5.5));
        player.moveTo(at.x, at.y, at.z, -90, 0);
        ItemStack page = new ItemStack(Items.PAPER);
        page.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(
                GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(5), false, InkType.CONJURING)), 0));
        player.setItemInHand(InteractionHand.OFF_HAND, page);
        PolarBear bear = h.spawn(EntityType.POLAR_BEAR, new Vec3(6.5, 1, 5.5));
        bear.setNoAi(true);
        bear.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        bear.setHealth(1000);
        bear.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        int ticks = SECONDS * 20;
        for (int t = 0; t < ticks; t += 5) {
            h.runAfterDelay(t + 1, () -> {
                // fired as fast as the page allows; one that holds its spell is closed once and left to run
                if (player.getOffhandItem().isEmpty()) player.setItemInHand(InteractionHand.OFF_HAND, page.copy());
                PageService.handleQuickClose(player);
                bear.moveTo(h.absoluteVec(new Vec3(6.5, 1, 5.5)));
            });
        }
        h.runAfterDelay(ticks + 2, () -> {
            float dealt = 1000 - bear.getHealth();
            float dps = dealt / SECONDS;
            LOGGER.info("[meter] {} from a page: {} in {} s, {} a second", recipe, Math.round(dealt), SECONDS, Math.round(dps * 10) / 10f);
            if (dps < FLOOR_DPS) h.fail(recipe + " does only " + dps + " a second from a page, a sword does about 11");
            else h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void meterLightBeam(GameTestHelper h) { measure(h, "light_beam"); }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void meterCrystalLance(GameTestHelper h) { measure(h, "crystal_lance"); }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void meterCrystalNeedles(GameTestHelper h) { measure(h, "crystal_needles"); }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void meterFireBolts(GameTestHelper h) { measure(h, "fire_bolts"); }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void meterWaterBolts(GameTestHelper h) { measure(h, "water_bolts"); }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void meterStoneSpear(GameTestHelper h) { measure(h, "stone_spear"); }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void meterFlareShot(GameTestHelper h) { measure(h, "flare_shot"); }
}
