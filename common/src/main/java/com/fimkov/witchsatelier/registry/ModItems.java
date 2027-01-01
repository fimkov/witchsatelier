package com.fimkov.witchsatelier.registry;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.item.DrawingSheetItem;
import com.fimkov.witchsatelier.item.GlyphArrowItem;
import com.fimkov.witchsatelier.item.GlyphPlateItem;
import com.fimkov.witchsatelier.item.GrimoireItem;
import com.fimkov.witchsatelier.item.InkBottleItem;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.InkwellItem;
import com.fimkov.witchsatelier.item.PalmQuireItem;
import com.fimkov.witchsatelier.item.RagItem;
import com.fimkov.witchsatelier.item.SearneedleItem;
import com.fimkov.witchsatelier.item.TornPageItem;
import com.fimkov.witchsatelier.item.WitchGrimoireItem;
import com.fimkov.witchsatelier.item.WoodcruorWandItem;
import com.fimkov.witchsatelier.item.artifact.CapturePennantItem;
import com.fimkov.witchsatelier.item.artifact.LightTracerBangleItem;
import com.fimkov.witchsatelier.item.artifact.RaincleaverItem;
import com.fimkov.witchsatelier.item.artifact.SnugstoneItem;
import com.fimkov.witchsatelier.item.artifact.TentStaffItem;
import com.fimkov.witchsatelier.item.artifact.VaporBubbleItem;
import com.fimkov.witchsatelier.item.attire.SewnItem;
import com.fimkov.witchsatelier.item.attire.WitchAttireItem;
import com.fimkov.witchsatelier.platform.Reg;
import com.fimkov.witchsatelier.platform.Registrar;
import com.fimkov.witchsatelier.platform.Platform;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.SpawnEggItem;

public final class ModItems {
    public static final Registrar.Items ITEMS = Registrar.items();
    public static final Registrar<CreativeModeTab> TABS = Registrar.of(Registries.CREATIVE_MODE_TAB);

    public static final Reg<Item, InkPenItem> INK_PEN = ITEMS.registerItem("ink_pen", InkPenItem::new);

    public static final Reg<Item, WoodcruorWandItem> WOODCRUOR_WAND = ITEMS.registerItem("woodcruor_wand",
            WoodcruorWandItem::new, new Item.Properties().durability(512));

    public static final Reg<Item, SearneedleItem> SEARNEEDLE = ITEMS.registerItem("searneedle",
            SearneedleItem::new, new Item.Properties().durability(1024).rarity(Rarity.UNCOMMON).fireResistant());

    public static final Reg<Item, BlockItem> PEN_BENCH = ITEMS.registerSimpleBlockItem(ModBlocks.PEN_BENCH);
    public static final Reg<Item, BlockItem> TAILOR_TABLE = ITEMS.registerSimpleBlockItem(ModBlocks.TAILOR_TABLE);

    public static final Reg<Item, RagItem> RAG = ITEMS.registerItem("rag", RagItem::new);

    public static final Reg<Item, PalmQuireItem> PALM_QUIRE = ITEMS.registerItem("palm_quire", PalmQuireItem::new);

    public static final Reg<Item, InkwellItem> INKWELL = ITEMS.registerItem("inkwell",
            p -> new InkwellItem(ModBlocks.INKWELL.get(), p));
    /** The round vial off the Stranger's pen, a tiny inkwell. */
    public static final Reg<Item, InkwellItem> INK_VIAL = ITEMS.registerItem("ink_vial",
            p -> new InkwellItem(ModBlocks.INK_VIAL.get(), p));
    /** The furniture of Kalhn, to be taken home or made. */
    public static final Reg<Item, BlockItem> HOUSE_TABLE = ITEMS.registerSimpleBlockItem(ModBlocks.HOUSE_TABLE),
            ATELIER_TABLE = ITEMS.registerSimpleBlockItem(ModBlocks.ATELIER_TABLE),
            STOOL = ITEMS.registerSimpleBlockItem(ModBlocks.STOOL),
            SLATE_BOARD = ITEMS.registerSimpleBlockItem(ModBlocks.SLATE_BOARD),
            TOY_BOX = ITEMS.registerSimpleBlockItem(ModBlocks.TOY_BOX),
            HAT_BLOCK = ITEMS.registerSimpleBlockItem(ModBlocks.HAT_BLOCK),
            HERB_BUNDLE = ITEMS.registerSimpleBlockItem(ModBlocks.HERB_BUNDLE),
            STALL = ITEMS.registerSimpleBlockItem(ModBlocks.STALL);
    public static final Reg<Item, BlockItem> SILVERWOOD_LOG = ITEMS.registerSimpleBlockItem(ModBlocks.SILVERWOOD_LOG);
    public static final Reg<Item, BlockItem> SILVERWOOD_LEAVES = ITEMS.registerSimpleBlockItem(ModBlocks.SILVERWOOD_LEAVES);
    public static final Reg<Item, BlockItem> SILVERWOOD_SAPLING = ITEMS.registerSimpleBlockItem(ModBlocks.SILVERWOOD_SAPLING);

    public static final Reg<Item, Item> BLACKENED_TWIG = ITEMS.registerSimpleItem("blackened_silverwood_twig");

    public static final Reg<Item, Item> WOODCRUOR = ITEMS.registerSimpleItem("woodcruor", new Item.Properties().stacksTo(16));

    public static final Reg<Item, WitchAttireItem> APPRENTICE_HAT = attire("apprentice_hat", WitchAttireItem.Style.APPRENTICE_HAT);
    public static final Reg<Item, WitchAttireItem> WITCH_HAT = attire("witch_hat", WitchAttireItem.Style.WITCH_HAT);

    /** What is sewn at the tailor's table. */
    public static final Reg<Item, SewnItem> SEWN_HAT = ITEMS.registerItem("sewn_hat", p -> new SewnItem(WitchAttireItem.Style.SEWN_HAT, p));
    public static final Reg<Item, SewnItem> SEWN_CLOAK = ITEMS.registerItem("sewn_cloak", p -> new SewnItem(WitchAttireItem.Style.SEWN_CLOAK, p));

    private static Reg<Item, WitchAttireItem> attire(String name, WitchAttireItem.Style style) {
        return ITEMS.registerItem(name, p -> new WitchAttireItem(style, p));
    }

    public static final Reg<Item, GrimoireItem> GRIMOIRE = ITEMS.registerItem("grimoire", GrimoireItem::new,
            new Item.Properties().rarity(Rarity.RARE));

    public static final Reg<Item, GlyphArrowItem> GLYPH_ARROW = ITEMS.registerItem("glyph_arrow",
            GlyphArrowItem::new, new Item.Properties());

    public static final Reg<Item, WitchGrimoireItem> WITCH_GRIMOIRE = ITEMS.registerItem("witch_grimoire",
            WitchGrimoireItem::new, new Item.Properties().stacksTo(16));

    public static final Reg<Item, SpawnEggItem> STRANGER_SPAWN_EGG = ITEMS.registerItem("stranger_spawn_egg",
            p -> Platform.INSTANCE.spawnEgg(ModEntities.STRANGER, 0x1C1626, 0xC9A65A, p));

    public static final Reg<Item, SnugstoneItem> SNUGSTONE = ITEMS.registerItem("snugstone",
            SnugstoneItem::new);
    public static final Reg<Item, VaporBubbleItem> VAPOR_BUBBLE = ITEMS.registerItem("vapor_bubble",
            VaporBubbleItem::new, new Item.Properties().durability(128));
    public static final Reg<Item, LightTracerBangleItem> LIGHT_TRACER_BANGLE = ITEMS.registerItem("light_tracer_bangle",
            LightTracerBangleItem::new, new Item.Properties().stacksTo(8).rarity(Rarity.UNCOMMON));
    public static final Reg<Item, RaincleaverItem> RAINCLEAVER = ITEMS.registerItem("raincleaver",
            p -> new RaincleaverItem(Tiers.IRON,
                    p.attributes(SwordItem.createAttributes(Tiers.IRON, 3, -2.4f)).rarity(Rarity.RARE)));
    public static final Reg<Item, CapturePennantItem> CAPTURE_PENNANT = ITEMS.registerItem("capture_pennant",
            CapturePennantItem::new, new Item.Properties().durability(64).rarity(Rarity.RARE));
    public static final Reg<Item, TentStaffItem> TENT_STAFF = ITEMS.registerItem("tent_staff",
            TentStaffItem::new, new Item.Properties().durability(16).rarity(Rarity.UNCOMMON));
    public static final Reg<Item, WitchAttireItem> IGUIN_HAT = attire("iguin_hat", WitchAttireItem.Style.IGUIN_HAT);
    public static final Reg<Item, WitchAttireItem> IGUIN_CLOAK = attire("iguin_cloak", WitchAttireItem.Style.IGUIN_CLOAK);
    public static final Reg<Item, WitchAttireItem> BRIMHAT_HAT = attire("brimhat_hat", WitchAttireItem.Style.BRIMHAT_HAT);
    public static final Reg<Item, WitchAttireItem> MIRROR_MANTLE = attire("mirror_mantle", WitchAttireItem.Style.MIRROR_MANTLE);
    public static final Reg<Item, BlockItem> WASHING_BARREL = ITEMS.registerSimpleBlockItem(ModBlocks.WASHING_BARREL);
    public static final Reg<Item, BlockItem> ARCANE_LENS = ITEMS.registerSimpleBlockItem(ModBlocks.ARCANE_LENS);
    public static final Reg<Item, BlockItem> VOID_BASIN = ITEMS.registerSimpleBlockItem(ModBlocks.VOID_BASIN);
    public static final Reg<Item, BlockItem> GLOWSTONE_PATH = ITEMS.registerSimpleBlockItem(ModBlocks.GLOWSTONE_PATH);

    public static final Reg<Item, com.fimkov.witchsatelier.item.artifact.GuidanceOrbItem> GUIDANCE_ORB = ITEMS.registerItem("guidance_orb",
            com.fimkov.witchsatelier.item.artifact.GuidanceOrbItem::new, new Item.Properties().durability(128).rarity(Rarity.UNCOMMON));

    public static final Reg<Item, SpawnEggItem> BRIMHAT_SPAWN_EGG = ITEMS.registerItem("brimhat_spawn_egg",
            p -> Platform.INSTANCE.spawnEgg(ModEntities.BRIMHAT, 0x16101A, 0xB02030, p));
    public static final Reg<Item, SpawnEggItem> KNIGHT_MORALIS_SPAWN_EGG = ITEMS.registerItem("knight_moralis_spawn_egg",
            p -> Platform.INSTANCE.spawnEgg(ModEntities.KNIGHT_MORALIS, 0xE8ECF2, 0x6A7A9A, p));

    public static final Reg<Item, SpawnEggItem> BRUSHBUDDY_SPAWN_EGG = ITEMS.registerItem("brushbuddy_spawn_egg",
            p -> Platform.INSTANCE.spawnEgg(ModEntities.BRUSHBUDDY, 0xFBF3E6, 0x4A3638, p));

    public static final Reg<Item, GlyphPlateItem> GLYPH_PLATE = ITEMS.registerItem("glyph_plate",
            p -> new GlyphPlateItem(ModBlocks.GLYPH_PLATE.get(), p));

    /** A plate of copper to be cut at a stonecutter, and the stencils that come of it: one for every sigil, then every sign. */
    public static final Reg<Item, Item> STENCIL_BLANK = ITEMS.registerItem("stencil_blank", com.fimkov.witchsatelier.item.StencilBlankItem::new);
    public static final java.util.List<Reg<Item, com.fimkov.witchsatelier.item.StencilItem>> STENCILS = stencils();

    private static java.util.List<Reg<Item, com.fimkov.witchsatelier.item.StencilItem>> stencils() {
        java.util.List<Reg<Item, com.fimkov.witchsatelier.item.StencilItem>> all = new java.util.ArrayList<>();
        for (var s : com.fimkov.witchsatelier.glyph.model.Sigil.values()) all.add(stencil(s, null, s.name()));
        for (var s : com.fimkov.witchsatelier.glyph.model.SignType.values()) all.add(stencil(null, s, s.name()));
        return java.util.List.copyOf(all);
    }

    private static Reg<Item, com.fimkov.witchsatelier.item.StencilItem> stencil(com.fimkov.witchsatelier.glyph.model.Sigil sigil, com.fimkov.witchsatelier.glyph.model.SignType sign, String name) {
        return ITEMS.registerItem("stencil_" + name.toLowerCase(java.util.Locale.ROOT), p -> new com.fimkov.witchsatelier.item.StencilItem(sigil, sign, p));
    }

    public static final Reg<Item, DrawingSheetItem> DRAWING_SHEET = ITEMS.registerItem("drawing_sheet",
            p -> new DrawingSheetItem(ModBlocks.DRAWING_SHEET.get(), p));

    public static final Reg<Item, TornPageItem> TORN_PAGE = ITEMS.registerItem("torn_page", TornPageItem::new);

    public static final Reg<Item, InkBottleItem> CONJURING_INK = ink(InkType.CONJURING, Rarity.COMMON);
    public static final Reg<Item, InkBottleItem> WATERPROOF_INK = ink(InkType.WATERPROOF, Rarity.UNCOMMON);
    public static final Reg<Item, InkBottleItem> INVISIBLE_INK = ink(InkType.INVISIBLE, Rarity.UNCOMMON);
    public static final Reg<Item, InkBottleItem> LASTING_INK = ink(InkType.LASTING, Rarity.UNCOMMON);
    public static final Reg<Item, InkBottleItem> BLOOD_INK = ink(InkType.BLOOD, Rarity.RARE);

    public static final Reg<CreativeModeTab, CreativeModeTab> TAB = TABS.register("witchsatelier", () -> Platform.INSTANCE.creativeTab()
            .title(Component.translatable("itemGroup.witchsatelier"))
            .icon(() -> new ItemStack(INK_PEN.get()))
            .displayItems((params, out) -> {
                // to draw with
                out.accept(INK_PEN.get());
                out.accept(PEN_BENCH.get());
                out.accept(WOODCRUOR_WAND.get());
                out.accept(SEARNEEDLE.get());
                // ink
                out.accept(CONJURING_INK.get());
                out.accept(WATERPROOF_INK.get());
                out.accept(INVISIBLE_INK.get());
                out.accept(LASTING_INK.get());
                out.accept(BLOOD_INK.get());
                out.accept(INK_VIAL.get().full(InkType.CONJURING));
                out.accept(INKWELL.get());
                out.accept(RAG.get());
                // to draw on
                out.accept(DRAWING_SHEET.get());
                out.accept(PALM_QUIRE.get());
                out.accept(GLYPH_PLATE.get());
                var rnd = RandomSource.create(7);
                out.accept(GlyphPlateItem.drawn(new ItemStack(GLYPH_PLATE.get()), GlyphLibrary.byName("lantern"), rnd));
                out.accept(GLYPH_ARROW.get());
                // books
                out.accept(GlyphLibrary.volumeBook(GlyphLibrary.PRIMER, rnd));
                for (var v : GlyphLibrary.VOLUMES) out.accept(GlyphLibrary.volumeBook(v, rnd));
                out.accept(GlyphLibrary.contraptionsBook());
                out.accept(GlyphLibrary.volumeBook(GlyphLibrary.RING_NOTES, rnd));
                out.accept(GlyphLibrary.volumeBook(GlyphLibrary.FORBIDDEN_BOOK, rnd));
                out.accept(GlyphLibrary.volumeBook(GlyphLibrary.BRIMHAT_NOTEBOOK, rnd));
                out.accept(WITCH_GRIMOIRE.get());
                // to wear
                out.accept(TAILOR_TABLE.get());
                out.accept(APPRENTICE_HAT.get());
                out.accept(WITCH_HAT.get());
                out.accept(SEWN_HAT.get());
                out.accept(SEWN_CLOAK.get());
                out.accept(MIRROR_MANTLE.get());
                out.accept(LIGHT_TRACER_BANGLE.get());
                out.accept(BRIMHAT_HAT.get());
                out.accept(IGUIN_HAT.get());
                out.accept(IGUIN_CLOAK.get());
                // contraptions: to carry, then to set up
                out.accept(SNUGSTONE.get());
                out.accept(VAPOR_BUBBLE.get());
                out.accept(GUIDANCE_ORB.get());
                out.accept(RAINCLEAVER.get());
                out.accept(CAPTURE_PENNANT.get());
                out.accept(ARCANE_LENS.get());
                out.accept(TENT_STAFF.get());
                out.accept(WASHING_BARREL.get());
                out.accept(VOID_BASIN.get());
                out.accept(GLOWSTONE_PATH.get());
                // from the woods
                out.accept(SILVERWOOD_SAPLING.get());
                out.accept(SILVERWOOD_LOG.get());
                out.accept(SILVERWOOD_LEAVES.get());
                out.accept(WOODCRUOR.get());
                out.accept(BLACKENED_TWIG.get());
                // stencils
                out.accept(STENCIL_BLANK.get());
                for (var s : STENCILS) out.accept(s.get());
                // spawn eggs
                out.accept(BRUSHBUDDY_SPAWN_EGG.get());
                out.accept(STRANGER_SPAWN_EGG.get());
                out.accept(BRIMHAT_SPAWN_EGG.get());
                out.accept(KNIGHT_MORALIS_SPAWN_EGG.get());
                // furniture
                for (var b : java.util.List.of(HOUSE_TABLE, ATELIER_TABLE, STOOL, STALL, SLATE_BOARD, TOY_BOX)) out.accept(b.get());
                for (int k = 0; k < 3; k++) out.accept(com.fimkov.witchsatelier.block.HatBlock.of(k));
                for (int k = 0; k < 4; k++) out.accept(com.fimkov.witchsatelier.block.HerbBundleBlock.of(k));
            })
            .build());

    private static Reg<Item, InkBottleItem> ink(InkType type, Rarity rarity) {
        return ITEMS.registerItem(type.id + "_ink", p -> new InkBottleItem(type, p.rarity(rarity)));
    }

    public static InkBottleItem bottleFor(InkType type) {
        return switch (type) {
            case CONJURING -> CONJURING_INK.get();
            case WATERPROOF -> WATERPROOF_INK.get();
            case INVISIBLE -> INVISIBLE_INK.get();
            case LASTING -> LASTING_INK.get();
            case BLOOD -> BLOOD_INK.get();
            default -> CONJURING_INK.get();
        };
    }

    private ModItems() {}
}
