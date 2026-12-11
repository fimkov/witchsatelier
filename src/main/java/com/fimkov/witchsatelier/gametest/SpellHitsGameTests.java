package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.spell.SpellHits;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Template versions and the shared rules every spell hit follows: merged volleys, the caster's credit, spared friends, shoves and falls. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class SpellHitsGameTests {
    private SpellHitsGameTests() {}

    private static Zombie zombie(GameTestHelper h) {
        Zombie z = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        z.setHealth(20);
        return z;
    }

    @GameTest(template = "empty")
    public static void aVolleyInOneFlinchCountsUpToItsCap(GameTestHelper h) {
        Zombie z = zombie(h);
        for (int i = 0; i < 4; i++) SpellHits.magic(h.getLevel(), z, null, 4);
        // 4 + 4 + 2 (cap 2.5 x 4 = 10), the fourth adds nothing
        h.assertTrue(Math.abs(z.getHealth() - 10) < 0.01, "expected 10 health after a capped volley, got " + z.getHealth());
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void aSpellKillIsTheCastersKill(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Zombie z = zombie(h);
        SpellHits.magic(h.getLevel(), z, p, 40);
        h.assertTrue(z.isDeadOrDying(), "the zombie should be dead");
        h.assertTrue(z.getLastHurtByMob() == p, "the kill should be credited to the caster");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void theCastersPetsAndVillagersAreSpared(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Wolf wolf = h.spawnWithNoFreeWill(EntityType.WOLF, new BlockPos(1, 2, 1));
        wolf.tame(p);
        Villager villager = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(2, 2, 2));
        float w = wolf.getHealth(), v = villager.getHealth();
        SpellHits.magic(h.getLevel(), wolf, p, 6);
        SpellHits.magic(h.getLevel(), villager, p, 6);
        SpellHits.ignite(wolf, p, 3);
        SpellHits.magic(h.getLevel(), p, p, 6);
        h.assertTrue(wolf.getHealth() == w && !wolf.isOnFire(), "the caster's wolf was hurt");
        h.assertTrue(villager.getHealth() == v, "a villager was hurt");
        h.assertTrue(p.getHealth() == p.getMaxHealth(), "the caster hurt themself");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void withPvpOffSpellsSparePlayers(GameTestHelper h) {
        var server = h.getLevel().getServer();
        boolean was = server.isPvpAllowed();
        server.setPvpAllowed(false);
        try {
            ServerPlayer a = h.makeMockServerPlayerInLevel(), b = h.makeMockServerPlayerInLevel();
            SpellHits.magic(h.getLevel(), b, a, 6);
            SpellHits.ignite(b, a, 3);
            h.assertTrue(b.getHealth() == b.getMaxHealth() && !b.isOnFire(), "pvp is off, yet a spell hurt a player");
        } finally {
            server.setPvpAllowed(was);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void anAbsentCastersGlyphStillSparesFriendsAndPlayers(GameTestHelper h) {
        // the glyph's author is offline (or in another dimension): no entity, only the UUID the spell carries
        var server = h.getLevel().getServer();
        boolean was = server.isPvpAllowed();
        server.setPvpAllowed(false);
        try {
            java.util.UUID author = java.util.UUID.randomUUID();
            ServerPlayer b = h.makeMockServerPlayerInLevel();
            Wolf wolf = h.spawnWithNoFreeWill(EntityType.WOLF, new BlockPos(1, 2, 1));
            wolf.setTame(true, false);
            wolf.setOwnerUUID(author);
            Villager villager = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(2, 2, 2));
            Zombie z = zombie(h);
            float w = wolf.getHealth(), v = villager.getHealth();
            SpellHits.runFor(author, () -> {
                SpellHits.magic(h.getLevel(), b, null, 6);
                SpellHits.ignite(b, null, 3);
                SpellHits.magic(h.getLevel(), wolf, null, 6);
                SpellHits.magic(h.getLevel(), villager, null, 6);
                SpellHits.magic(h.getLevel(), z, null, 6);
                return null;
            });
            h.assertTrue(b.getHealth() == b.getMaxHealth() && !b.isOnFire(), "pvp is off, yet an offline witch's glyph hurt a player");
            h.assertTrue(wolf.getHealth() == w, "an offline witch's glyph hurt her own wolf");
            h.assertTrue(villager.getHealth() == v, "an offline witch's glyph hurt a villager");
            h.assertTrue(z.getHealth() < 20, "an offline witch's glyph should still hurt a zombie");
            // an unowned glyph (no author at all) hurts everyone, as before
            SpellHits.magic(h.getLevel(), villager, null, 2);
            h.assertTrue(villager.getHealth() < v, "an unowned glyph should still hurt a villager");
        } finally {
            server.setPvpAllowed(was);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void anAbsentCasterChangesNoBlocks(GameTestHelper h) {
        // claim mods answer through events for a loaded player only: an offline author's glyph must not break or place
        var level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(1, 2, 1));
        h.assertFalse(com.fimkov.witchsatelier.spell.Earthworks.mayChange(level, at, java.util.UUID.randomUUID(), true),
                "an offline caster's spell may break a block");
        h.assertFalse(com.fimkov.witchsatelier.spell.Earthworks.mayChange(level, at, java.util.UUID.randomUUID(), false),
                "an offline caster's spell may place a block");
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        h.assertTrue(com.fimkov.witchsatelier.spell.Earthworks.mayChange(level, at, p.getUUID(), true), "a caster who is here may break a block");
        var rules = level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING);
        boolean was = rules.get();
        try {
            rules.set(false, level.getServer());
            h.assertFalse(com.fimkov.witchsatelier.spell.Earthworks.mayChange(level, at, null, true), "an unowned glyph ignores mobGriefing");
            rules.set(true, level.getServer());
            h.assertTrue(com.fimkov.witchsatelier.spell.Earthworks.mayChange(level, at, null, true), "an unowned glyph follows mobGriefing");
        } finally {
            rules.set(was, level.getServer());
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void shovesRespectKnockbackResistanceAndBosses(GameTestHelper h) {
        Zombie z = zombie(h);
        z.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
        h.assertTrue(SpellHits.shove(z, new Vec3(1, 0, 0)).lengthSqr() == 0, "a fully resistant zombie was shoved");
        z.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.5);
        h.assertTrue(Math.abs(SpellHits.shove(z, new Vec3(1, 0, 0)).x - 0.5) < 1e-6, "half resistance should halve the shove");
        h.assertTrue(EntityType.WITHER.is(Tags.EntityTypes.BOSSES) && EntityType.ENDER_DRAGON.is(Tags.EntityTypes.BOSSES), "bosses tag");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void windCatchesOnlyFriendsFromAFall(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Zombie z = zombie(h);
        Wolf wolf = h.spawnWithNoFreeWill(EntityType.WOLF, new BlockPos(2, 2, 2));
        wolf.tame(p);
        z.fallDistance = 10;
        wolf.fallDistance = 10;
        p.fallDistance = 10;
        SpellHits.catchFall(z, p, p.getUUID());
        SpellHits.catchFall(wolf, p, p.getUUID());
        SpellHits.catchFall(p, p, p.getUUID());
        h.assertTrue(z.fallDistance == 10, "an enemy was caught from its fall");
        h.assertTrue(wolf.fallDistance == 0 && p.fallDistance == 0, "the caster or their wolf was not caught");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void spellFireLeavesDroppedItemsAlone(GameTestHelper h) {
        ItemEntity it = new ItemEntity(h.getLevel(), h.absoluteVec(new Vec3(1.5, 2, 1.5)).x, h.absoluteVec(new Vec3(1.5, 2, 1.5)).y,
                h.absoluteVec(new Vec3(1.5, 2, 1.5)).z, new ItemStack(Items.BREAD));
        h.getLevel().addFreshEntity(it);
        SpellHits.ignite(it, null, 3);
        h.assertTrue(!it.isOnFire(), "a dropped item caught fire");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void pagesSavedBeforeVersionsReadAsVersionOne(GameTestHelper h) {
        var stroke = new com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke(new float[]{0, 0, 0.5f, 0.5f},
                com.fimkov.witchsatelier.glyph.ink.InkType.CONJURING);
        var legacy = com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke.CODEC.listOf()
                .encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, java.util.List.of(stroke)).getOrThrow();
        var old = com.fimkov.witchsatelier.glyph.page.GlyphPages.Page.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, legacy).getOrThrow();
        h.assertTrue(old.version() == 1 && old.strokes().size() == 1, "a page saved as a bare list should load as version 1");
        var fresh = new com.fimkov.witchsatelier.glyph.page.GlyphPages.Page(java.util.List.of(stroke));
        h.assertTrue(fresh.version() == com.fimkov.witchsatelier.glyph.recognize.Templates.CURRENT, "a new page takes the current version");
        var saved = com.fimkov.witchsatelier.glyph.page.GlyphPages.Page.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, old).getOrThrow();
        var back = com.fimkov.witchsatelier.glyph.page.GlyphPages.Page.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).getOrThrow();
        h.assertTrue(back.version() == 1, "an old page keeps version 1 when saved again");
        h.assertTrue(old.with(stroke).version() == com.fimkov.witchsatelier.glyph.recognize.Templates.CURRENT,
                "more ink on an old page makes it a new drawing, read with the current shapes");
        h.assertTrue(old.withStrokes(java.util.List.of()).version() == com.fimkov.witchsatelier.glyph.recognize.Templates.CURRENT,
                "a page rubbed clean takes the current version");
        h.succeed();
    }

    /** A glyph drawn with an old shape: the ring and the version 1 shape of {@code sigil}. */
    private static java.util.List<java.util.List<com.fimkov.witchsatelier.glyph.recognize.Pt>> oldShapeGlyph(com.fimkov.witchsatelier.glyph.model.Sigil sigil) {
        var sketch = com.fimkov.witchsatelier.glyph.recognize.Templates.readingAs(1, () ->
                new GlyphSketch(new com.fimkov.witchsatelier.glyph.recognize.Pt(0, 0), 0.9).ring(0, 362).sigil(sigil, 0.9));
        var out = new java.util.ArrayList<java.util.List<com.fimkov.witchsatelier.glyph.recognize.Pt>>();
        for (double[] f : sketch.strokes) {
            var pts = new java.util.ArrayList<com.fimkov.witchsatelier.glyph.recognize.Pt>();
            for (int i = 0; i + 1 < f.length; i += 2) pts.add(new com.fimkov.witchsatelier.glyph.recognize.Pt(f[i], f[i + 1]));
            out.add(pts);
        }
        return out;
    }

    @GameTest(template = "empty")
    public static void oldShapesReadOnlyOnGlyphsSavedUnderThem(GameTestHelper h) {
        double ink = com.fimkov.witchsatelier.glyph.page.PageService.PAGE_INK;
        int oldRead = 0;
        java.util.List<String> report = new java.util.ArrayList<>();
        for (var sigil : java.util.List.of(com.fimkov.witchsatelier.glyph.model.Sigil.WIND, com.fimkov.witchsatelier.glyph.model.Sigil.EARTH,
                com.fimkov.witchsatelier.glyph.model.Sigil.WATER)) {
            // (the old Light and Fire are near enough the canon ones that the canon shapes read them too)
            var strokes = oldShapeGlyph(sigil);
            var saved = com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer.analyze(strokes, ink, 1);
            var fresh = com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer.analyze(strokes, ink,
                    com.fimkov.witchsatelier.glyph.recognize.Templates.CURRENT);
            report.add(sigil + ": v1 " + saved.sigil() + ", now " + fresh.sigil());
            if (saved.sigil() != sigil) continue;
            oldRead++;
            h.assertTrue(fresh.sigil() != sigil, "a new drawing with the old " + sigil + " should not be read: " + report);
        }
        h.assertTrue(oldRead >= 1, "glyphs saved under version 1 should still read with their old shapes: " + report);
        // the current set holds no old shape of a mark that has a canon one
        for (var sigil : com.fimkov.witchsatelier.glyph.model.Sigil.values()) {
            if (sigil == com.fimkov.witchsatelier.glyph.model.Sigil.APPLE) continue;
            long n = com.fimkov.witchsatelier.glyph.recognize.Templates.sigils().stream().filter(t -> t.sigil() == sigil).count();
            h.assertTrue(n <= 1, "new drawings should have only the canon " + sigil + ", have " + n);
        }
        h.succeed();
    }
}
