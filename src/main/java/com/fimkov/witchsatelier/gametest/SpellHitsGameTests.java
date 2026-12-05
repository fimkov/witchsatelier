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
        h.assertTrue(old.with(stroke).version() == 1, "drawing more on an old page keeps its version");
        h.assertTrue(old.withStrokes(java.util.List.of()).version() == com.fimkov.witchsatelier.glyph.recognize.Templates.CURRENT,
                "a page rubbed clean takes the current version");
        h.succeed();
    }
}
