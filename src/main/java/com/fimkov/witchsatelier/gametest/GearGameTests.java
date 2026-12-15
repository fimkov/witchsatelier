package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.Forgetting;
import com.fimkov.witchsatelier.entity.Taboo;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.attire.GearGlyphs;
import com.fimkov.witchsatelier.item.attire.GearWear;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.SpellProgram;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Glyphs on armour and weapons ({@link GearGlyphs}): drawn with the pen on each kind of piece, a lasting spell running
 * while the piece is worn, a weapon's spell going off when a swing connects (and waiting its cooldown), armour's when
 * its wearer is struck, the glyph wearing off with use, water and the rag taking it off, forbidden glyphs counting
 * against the Pact and rubbed out by the knights' rite, and the glyph kept through a save.
 */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class GearGameTests {
    private GearGameTests() {}

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    @SuppressWarnings("removal")
    private static ServerPlayer witch(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(2.5, 1, 5.5));
        p.moveTo(at.x, at.y, at.z, -90, 0);
        p.setDeltaMovement(Vec3.ZERO);
        p.getInventory().clearContent();
        return p;
    }

    public static Page drawn(String recipe) {
        var r = GlyphLibrary.byName(recipe);
        if (r == null) for (var f : GlyphLibrary.FORBIDDEN) if (f.name().equals(recipe)) r = f;
        return GlyphLibrary.draw(r, RandomSource.create(5), false, InkType.CONJURING);
    }

    /**
     * A blade carrying that spell in the first {@code rings} of its small rings, each drawn into its slot, the rings
     * joined one to the next by a short linking stroke when {@code linked}.
     */
    public static Page blade(String recipe, int rings, boolean linked) {
        Page one = drawn(recipe);
        float R = PageKind.BLADE_SLOT_R;
        List<PageStroke> out = new ArrayList<>();
        for (int k = 0; k < rings; k++) {
            float c = PageKind.BLADE_SLOTS[k];
            for (PageStroke s : one.strokes()) {
                float[] p = s.pts().clone();
                for (int i = 0; i + 1 < p.length; i += 2) {
                    p[i] = c + p[i] * R;
                    p[i + 1] = p[i + 1] * R;
                }
                out.add(new PageStroke(p, s.ink()));
            }
            if (linked && k + 1 < rings) {
                float a = c + R * 0.82f, b = PageKind.BLADE_SLOTS[k + 1] - R * 0.82f;
                float[] link = new float[16];
                for (int i = 0; i < 8; i++) {
                    link[i * 2] = a + (b - a) * i / 7f;
                    link[i * 2 + 1] = -0.02f;
                }
                out.add(new PageStroke(link, InkType.CONJURING));
            }
        }
        return new Page(List.copyOf(out));
    }

    public static ItemStack with(ItemStack st, Page page) {
        st.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(1).withPage(0, page));
        return st;
    }

    private static void tickGear(ServerPlayer p) {
        p.tickCount = (p.tickCount / 10 + 1) * 10;
        GearGlyphs.tick(p);
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void armourAndWeaponsAreDrawnOn(GameTestHelper h) {
        if (PageKind.of(new ItemStack(Items.IRON_HELMET)) != PageKind.HELMET) h.fail("a helmet takes a ring on the forehead");
        if (PageKind.of(new ItemStack(Items.TURTLE_HELMET)) != PageKind.HELMET) h.fail("so does a turtle shell");
        if (PageKind.of(new ItemStack(Items.DIAMOND_CHESTPLATE)) != PageKind.CHESTPLATE) h.fail("a chestplate takes a ring on the back");
        if (PageKind.of(new ItemStack(Items.LEATHER_LEGGINGS)) != PageKind.LEGGINGS) h.fail("leggings take a ring on the thigh");
        if (PageKind.of(new ItemStack(Items.NETHERITE_SWORD)) != PageKind.BLADE) h.fail("a sword takes rings along the blade");
        if (PageKind.of(new ItemStack(Items.STONE_AXE)) != PageKind.BLADE) h.fail("so does an axe");
        if (PageKind.of(new ItemStack(Items.IRON_BOOTS)) != PageKind.BOOTS) h.fail("boots stay sylph soles");
        if (PageKind.of(new ItemStack(Items.IRON_PICKAXE)) != PageKind.TOOL) h.fail("a pickaxe head takes the earthworks, not blade rings");
        if (PageKind.of(new ItemStack(Items.SHIELD)) != null) h.fail("shields come later");
        if (PageKind.of(new ItemStack(ModItems.RAINCLEAVER.get())) == PageKind.BLADE) h.fail("the Raincleaver carries its own glyphs");
        if (PageKind.of(new ItemStack(ModItems.WITCH_HAT.get())) == PageKind.HELMET) h.fail("a hat is not a helmet");
        h.succeed();
    }

    /** Each kind is drawn on with the pen as a page is, stroke by stroke, the piece in one hand and the pen in the other. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void eachPieceIsDrawnOnWithThePen(GameTestHelper h) {
        floor(h);
        ServerPlayer p = witch(h);
        var pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, 4096);
        p.setItemInHand(InteractionHand.MAIN_HAND, pen);
        Object[][] cases = {
                {Items.IRON_HELMET, drawn("lantern"), PageKind.HELMET},
                {Items.IRON_CHESTPLATE, drawn("warming_hearth"), PageKind.CHESTPLATE},
                {Items.IRON_LEGGINGS, drawn("feather_fall"), PageKind.LEGGINGS},
                {Items.IRON_SWORD, blade("fire_bolts", 3, true), PageKind.BLADE},
                {Items.IRON_AXE, blade("fire_bolts", 1, false), PageKind.BLADE}};
        for (Object[] c : cases) {
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack((net.minecraft.world.item.Item) c[0]));
            Page want = (Page) c[1];
            for (PageStroke s : want.strokes()) PageService.handleStroke(p, InteractionHand.OFF_HAND, 0, s.pts());
            ItemStack st = p.getOffhandItem();
            if (PageKind.of(st) != c[2]) h.fail(c[0] + " should draw as " + c[2]);
            GlyphPages gp = st.get(ModComponents.GLYPH_PAGES.get());
            if (gp == null || gp.page(0).strokes().size() != want.strokes().size())
                h.fail(c[0] + ": every stroke should go on, got " + (gp == null ? 0 : gp.page(0).strokes().size()));
            if (GearGlyphs.read(st) == null) h.fail(c[0] + ": the drawn glyph should read as a closed ring");
        }
        if (GearGlyphs.read(p.getOffhandItem()).links() != 1) h.fail("one ring on the axe is one ring");
        ItemStack sword = with(new ItemStack(Items.IRON_SWORD), blade("fire_bolts", 3, true));
        if (GearGlyphs.read(sword).links() != 3) h.fail("three linked rings should read as one chain of three");
        ItemStack loose = with(new ItemStack(Items.IRON_SWORD), blade("fire_bolts", 3, false));
        if (GearGlyphs.read(loose).links() != 1) h.fail("rings not linked work one at a time");
        if (GearGlyphs.read(sword).scale() <= GearGlyphs.read(loose).scale()) h.fail("linked rings should be stronger");
        h.succeed();
    }

    /** A Lantern on a helmet lights as soon as it is worn and keeps lighting; taken off, it goes out. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void aLastingGlyphRunsWhileWorn(GameTestHelper h) {
        floor(h);
        ServerPlayer p = witch(h);
        p.setItemSlot(EquipmentSlot.HEAD, with(new ItemStack(Items.IRON_HELMET), drawn("lantern")));
        if (GearGlyphs.use(p.getItemBySlot(EquipmentSlot.HEAD)) != GearGlyphs.Use.STEADY) h.fail("a Lantern lasts");
        h.startSequence()
                .thenExecute(() -> tickGear(p))
                .thenExecuteAfter(5, () -> {
                    ActiveSpell s = GearGlyphs.lit(p, EquipmentSlot.HEAD);
                    if (s == null) h.fail("worn, the helmet's Lantern should light by itself");
                    if (s.program.form() != SpellProgram.Form.MANIFEST) h.fail("cast " + s.program.summary());
                    tickGear(p);
                    if (GearGlyphs.lit(p, EquipmentSlot.HEAD) != s) h.fail("it should keep the one light going, not light again");
                    p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                })
                .thenExecuteAfter(2, () -> {
                    if (GearGlyphs.lit(p, EquipmentSlot.HEAD) != null) h.fail("taken off, the helmet's light should go out");
                    if (GlyphLibrary.byName("lantern") == null) h.fail("no lantern");
                })
                .thenSucceed();
    }

    /** A weapon's volley goes off when a swing connects, at what it struck, and not again until its cooldown has passed. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aWeaponFiresOnAHitWithACooldown(GameTestHelper h) {
        floor(h);
        ServerPlayer p = witch(h);
        GearGlyphs.ready(p);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(5.5, 1, 5.5));
        pig.setNoAi(true);
        p.setItemInHand(InteractionHand.MAIN_HAND, with(new ItemStack(Items.IRON_SWORD), blade("fire_bolts", 3, true)));
        h.startSequence()
                .thenExecute(() -> {
                    p.attack(pig);
                    if (GearWear.of(p.getMainHandItem()) != 1) h.fail("a hit should fire the blade's glyph and wear it a step");
                    var mine = GlyphServiceView.mine(h, p);
                    if (mine.size() != 1 || mine.get(0).aimAt != pig) h.fail("the volley should go at the pig struck, got " + mine.size());
                    if (GearGlyphs.struck(p, EquipmentSlot.MAINHAND, pig)) h.fail("the blade should wait its cooldown");
                })
                .thenExecuteAfter(GearGlyphs.WEAPON_COOLDOWN + 2, () -> {
                    if (!GearGlyphs.struck(p, EquipmentSlot.MAINHAND, pig)) h.fail("after its cooldown the blade should fire again");
                    if (GearWear.of(p.getMainHandItem()) != 2) h.fail("two firings, two steps of wear");
                })
                .thenSucceed();
    }

    /** A volley on a chestplate goes off when its wearer is struck, at the attacker. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void armourFiresWhenItsWearerIsStruck(GameTestHelper h) {
        floor(h);
        ServerPlayer p = witch(h);
        GearGlyphs.ready(p);
        Zombie z = h.spawn(EntityType.ZOMBIE, new Vec3(5.5, 1, 5.5));
        z.setNoAi(true);
        p.setItemSlot(EquipmentSlot.CHEST, with(new ItemStack(Items.IRON_CHESTPLATE), drawn("fire_bolts")));
        h.startSequence()
                .thenExecute(() -> {
                    p.getAbilities().invulnerable = false;
                    p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    p.invulnerableTime = 0;
                    // a player who has just come in is spared a moment: not this one
                    try {
                        var f = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
                        f.setAccessible(true);
                        f.setInt(p, 0);
                    } catch (ReflectiveOperationException ex) {
                        h.fail("cannot end the spawn grace: " + ex);
                    }
                    // struck by the zombie (thorns: damage from it that does not scale with the difficulty)
                    p.hurt(p.damageSources().thorns(z), 1);
                    var mine = GlyphServiceView.mine(h, p);
                    if (mine.size() != 1 || mine.get(0).aimAt != z) h.fail("struck, the chestplate should fire at the zombie, got " + mine.size());
                    if (GearWear.of(p.getItemBySlot(EquipmentSlot.CHEST)) != 1) h.fail("one firing, one step of wear");
                    tickGear(p);
                    if (GearGlyphs.lit(p, EquipmentSlot.CHEST) != null) h.fail("a volley does not run all the while");
                })
                .thenSucceed();
    }

    /** Use wears a glyph off: a blade's after so many firings. Wiped and drawn again, it starts fresh. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void useWearsTheGlyphOff(GameTestHelper h) {
        ItemStack sword = with(new ItemStack(Items.IRON_SWORD), blade("fire_bolts", 1, false));
        if (!GearWear.wear(sword, GearWear.WEAPON - 1)) h.fail("not yet worn off");
        if (GearWear.fade(sword) < 0.9) h.fail("well worn, the ink should have faded");
        if (GearWear.wear(sword, 1)) h.fail("the last step should wear the glyph off");
        if (!sword.get(ModComponents.GLYPH_PAGES.get()).page(0).isEmpty()) h.fail("worn off, the blade should be clean");
        if (GearWear.of(sword) != 0) h.fail("a clean blade starts fresh");
        ItemStack helmet = with(new ItemStack(Items.IRON_HELMET), drawn("lantern"));
        if (!GearWear.wear(helmet, GearWear.WEAPON)) h.fail("a worn piece lasts longer than a weapon");
        h.succeed();
    }

    /** Water washes a glyph in plain ink off a worn helmet, and the rag rubs one off on the drawing screen; waterproof ink stays. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void waterAndTheRagRubItOff(GameTestHelper h) {
        floor(h);
        for (int x = 1; x <= 4; x++) for (int z = 4; z <= 7; z++) for (int y = 1; y <= 3; y++) h.setBlock(x, y, z, Blocks.WATER);
        ServerPlayer p = witch(h);
        p.setItemSlot(EquipmentSlot.HEAD, with(new ItemStack(Items.IRON_HELMET), drawn("lantern")));
        Page lasting = GlyphLibrary.draw(GlyphLibrary.byName("lantern"), RandomSource.create(5), false, InkType.WATERPROOF);
        p.setItemSlot(EquipmentSlot.LEGS, with(new ItemStack(Items.IRON_LEGGINGS), lasting));
        h.startSequence()
                .thenExecuteFor(3, p::baseTick)
                .thenExecute(() -> {
                    if (!p.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) h.fail("the witch should be under water");
                    tickGear(p);
                    if (!p.getItemBySlot(EquipmentSlot.HEAD).get(ModComponents.GLYPH_PAGES.get()).page(0).isEmpty())
                        h.fail("the water should wash the helmet's glyph off");
                    if (p.getItemBySlot(EquipmentSlot.LEGS).get(ModComponents.GLYPH_PAGES.get()).page(0).isEmpty())
                        h.fail("waterproof ink should stay on");
                    // the rag: rubbed on the drawing screen, the ink under it goes
                    var pen = new ItemStack(ModItems.INK_PEN.get());
                    InkPenItem.setLoaded(pen, InkType.CONJURING, 256);
                    p.setItemInHand(InteractionHand.MAIN_HAND, pen);
                    Page lantern = drawn("lantern");
                    p.setItemInHand(InteractionHand.OFF_HAND, with(new ItemStack(Items.IRON_SWORD), blade("lantern", 1, false)));
                    float[] ring = blade("lantern", 1, false).strokes().get(0).pts();
                    int n = ring.length / 2, per = PageService.MAX_RUB_POINTS;
                    for (int from = 0; from < n; from += per - 1) {
                        int to = Math.min(n, from + per);
                        PageService.handleRub(p, InteractionHand.OFF_HAND, 0, java.util.Arrays.copyOfRange(ring, from * 2, to * 2), PageService.RUB_RADIUS);
                        if (to == n) break;
                    }
                    if (GearGlyphs.read(p.getOffhandItem()) != null) h.fail("rubbed through its ring, the blade's glyph should no longer read, " + lantern.strokes().size());
                })
                .thenSucceed();
    }

    /** A forbidden glyph on a blade counts against the Pact each time it fires, and the knights' rite rubs it out. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void forbiddenGearCountsAgainstThePact(GameTestHelper h) {
        floor(h);
        ServerPlayer p = witch(h);
        GearGlyphs.ready(p);
        p.getPersistentData().remove(Taboo.KEY);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(5.5, 1, 5.5));
        pig.setNoAi(true);
        p.setItemInHand(InteractionHand.MAIN_HAND, with(new ItemStack(Items.IRON_SWORD), blade("petrification", 1, false)));
        p.setItemSlot(EquipmentSlot.HEAD, with(new ItemStack(Items.IRON_HELMET), drawn("petrification")));
        if (!Forgetting.forbidden(p.getMainHandItem().get(ModComponents.GLYPH_PAGES.get()).page(0), PageKind.BLADE))
            h.fail("petrification on a blade is forbidden magic");
        h.startSequence()
                .thenExecute(() -> {
                    if (!GearGlyphs.struck(p, EquipmentSlot.MAINHAND, pig)) h.fail("the forbidden blade should fire");
                    if (Taboo.of(p) <= 0) h.fail("a forbidden firing should count as a forbidden cast");
                    int n = Forgetting.rubOutForbidden(p);
                    if (n != 2) h.fail("the rite should rub out the blade's and the helmet's glyphs, got " + n);
                    if (GearGlyphs.read(p.getMainHandItem()) != null || GearGlyphs.read(p.getItemBySlot(EquipmentSlot.HEAD)) != null)
                        h.fail("rubbed out, nothing should read");
                })
                .thenSucceed();
    }

    /** The glyph and its wear stay on the piece through a save and load. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void theGlyphSurvivesSaveAndLoad(GameTestHelper h) {
        var reg = h.getLevel().registryAccess();
        ItemStack sword = with(new ItemStack(Items.DIAMOND_SWORD), blade("fire_bolts", 3, true));
        GearWear.wear(sword, 7);
        Tag saved = sword.save(reg);
        ItemStack back = ItemStack.parse(reg, saved).orElseThrow();
        if (!back.get(ModComponents.GLYPH_PAGES.get()).equals(sword.get(ModComponents.GLYPH_PAGES.get()))) h.fail("the glyph should load as saved");
        if (GearWear.of(back) != 7) h.fail("its wear should load as saved");
        if (GearGlyphs.read(back) == null || GearGlyphs.read(back).links() != 3) h.fail("loaded, it should read as before");
        h.succeed();
    }

    private static final class GlyphServiceView {
        static List<ActiveSpell> mine(GameTestHelper h, ServerPlayer p) {
            return com.fimkov.witchsatelier.glyph.GlyphService.activeSpells(h.getLevel()).stream()
                    .filter(s -> p.getUUID().equals(s.caster) && !s.stopped()).toList();
        }
    }
}
