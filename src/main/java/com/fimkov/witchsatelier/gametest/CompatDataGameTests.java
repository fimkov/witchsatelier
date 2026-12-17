package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.registry.ModItems;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.SwordItem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.Reader;

/**
 * Data the mod ships for other mods to read. Better Combat and Epic Fight are not in the dev game, so these only check
 * that the files are where those mods look and say what their own documentation and data say they must.
 */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class CompatDataGameTests {
    private CompatDataGameTests() {}

    private static JsonObject read(GameTestHelper h, String path) {
        var rm = h.getLevel().getServer().getResourceManager();
        var res = rm.getResource(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, path));
        if (res.isEmpty()) throw new AssertionError("missing data file " + path);
        try (Reader r = res.get().openAsReader()) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (Exception e) {
            throw new AssertionError("unreadable data file " + path + ": " + e);
        }
    }

    /**
     * The Raincleaver stays a plain sword to the game (vanilla swing, sword class), and tells Better Combat
     * ({@code weapon_attributes/<item>.json}, preset {@code bettercombat:sword}) and Epic Fight
     * ({@code capabilities/weapons/<item>.json}, type {@code epicfight:sword}) to animate it as one.
     */
    @GameTest(template = "empty")
    public static void theRaincleaverIsASwordToCombatMods(GameTestHelper h) {
        h.assertTrue(ModItems.RAINCLEAVER.get() instanceof SwordItem, "the Raincleaver must stay a SwordItem");
        JsonObject bc = read(h, "weapon_attributes/raincleaver.json");
        h.assertTrue("bettercombat:sword".equals(bc.get("parent").getAsString()), "Better Combat preset: " + bc);
        JsonObject ef = read(h, "capabilities/weapons/raincleaver.json");
        h.assertTrue("epicfight:sword".equals(ef.get("type").getAsString()), "Epic Fight type: " + ef);
        h.succeed();
    }
}
