package com.fimkov.witchsatelier.registry;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.ink.LoadedInk;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.platform.Reg;
import com.fimkov.witchsatelier.platform.Registrar;
import com.mojang.serialization.Codec;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;

import java.util.List;
import java.util.UUID;

public final class ModComponents {
    public static final Registrar.Components COMPONENTS = Registrar.components();

    public static final Reg<DataComponentType<?>, DataComponentType<LoadedInk>> LOADED_INK =
            COMPONENTS.registerComponentType("loaded_ink", b -> b.persistent(LoadedInk.CODEC).networkSynchronized(LoadedInk.STREAM_CODEC));

    public static final Reg<DataComponentType<?>, DataComponentType<GlyphPages>> GLYPH_PAGES =
            COMPONENTS.registerComponentType("glyph_pages", b -> b.persistent(GlyphPages.CODEC).networkSynchronized(GlyphPages.STREAM_CODEC));

    /** A pen with its ink vial still capped on its top end, as the Stranger gives it: it draws nothing until the vial is pulled off. */
    public static final Reg<DataComponentType<?>, DataComponentType<Boolean>> INK_ATTACHED =
            COMPONENTS.registerComponentType("ink_attached", b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /** The look of a pen made at the pen-maker's table: its wood and whittled shape, nib, band and end. */
    public static final Reg<DataComponentType<?>, DataComponentType<com.fimkov.witchsatelier.item.PenLook>> PEN_LOOK =
            COMPONENTS.registerComponentType("pen_look", b -> b.persistent(com.fimkov.witchsatelier.item.PenLook.CODEC)
                    .networkSynchronized(com.fimkov.witchsatelier.item.PenLook.STREAM_CODEC));

    /** How a hat or a cloak from the tailor's table is cut. */
    public static final Reg<DataComponentType<?>, DataComponentType<com.fimkov.witchsatelier.item.attire.Sewn>> SEWN =
            COMPONENTS.registerComponentType("sewn", b -> b.persistent(com.fimkov.witchsatelier.item.attire.Sewn.CODEC)
                    .networkSynchronized(com.fimkov.witchsatelier.item.attire.Sewn.STREAM_CODEC));

    public static final Reg<DataComponentType<?>, DataComponentType<LoadedInk>> INKWELL_INK =
            COMPONENTS.registerComponentType("inkwell_ink", b -> b.persistent(LoadedInk.CODEC).networkSynchronized(LoadedInk.STREAM_CODEC));

    public static final Reg<DataComponentType<?>, DataComponentType<List<String>>> GRIMOIRE_ENTRIES =
            COMPONENTS.registerComponentType("grimoire_entries", b -> b.persistent(Codec.STRING.listOf())
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64))));

    public static final Reg<DataComponentType<?>, DataComponentType<List<String>>> PAGE_TITLES =
            COMPONENTS.registerComponentType("page_titles", b -> b.persistent(Codec.STRING.listOf())
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64))));

    public static final Reg<DataComponentType<?>, DataComponentType<List<String>>> PAGE_NOTES =
            COMPONENTS.registerComponentType("page_notes", b -> b.persistent(Codec.STRING.listOf())
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64))));

    public static final Reg<DataComponentType<?>, DataComponentType<String>> KEEPER =
            COMPONENTS.registerComponentType("keeper", b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    public static final Reg<DataComponentType<?>, DataComponentType<UUID>> BOND =
            COMPONENTS.registerComponentType("bond", b -> b.persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC));

    public static final Reg<DataComponentType<?>, DataComponentType<UUID>> SELF_ID =
            COMPONENTS.registerComponentType("self_id", b -> b.persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC));

    public static final Reg<DataComponentType<?>, DataComponentType<Boolean>> DORMANT =
            COMPONENTS.registerComponentType("dormant", b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    public static final Reg<DataComponentType<?>, DataComponentType<Integer>> SEAL_CHARGE =
            COMPONENTS.registerComponentType("seal_charge", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final Reg<DataComponentType<?>, DataComponentType<Boolean>> LENT =
            COMPONENTS.registerComponentType("lent", b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    public static final Reg<DataComponentType<?>, DataComponentType<com.fimkov.witchsatelier.item.artifact.GuidanceOrbItem.Fragment>> FRAGMENT =
            COMPONENTS.registerComponentType("fragment", b -> b.persistent(com.fimkov.witchsatelier.item.artifact.GuidanceOrbItem.Fragment.CODEC)
                    .networkSynchronized(com.fimkov.witchsatelier.item.artifact.GuidanceOrbItem.Fragment.STREAM_CODEC));

    /**
     * Legacy: shoes whose soles were reinforced, a feature that is gone. Nothing reads it; it stays registered so that old shoes
     * carrying it still load, instead of being lost with an unknown component.
     */
    public static final Reg<DataComponentType<?>, DataComponentType<Boolean>> REINFORCED_SOLES =
            COMPONENTS.registerComponentType("reinforced_soles", b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /**
     * A fingerprint of the sole glyph that has already lifted its wearer once: that glyph has proved itself, so later
     * clicks of the heels light it quietly, without the misfire roll a fresh glyph makes. Redrawing the soles changes the
     * fingerprint and the next lift may misfire again.
     */
    public static final Reg<DataComponentType<?>, DataComponentType<Integer>> SOLES_PROVEN =
            COMPONENTS.registerComponentType("soles_proven", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.INT));

    /** Minutes of soaring the glyph on these soles has worn ({@link com.fimkov.witchsatelier.item.attire.SoleWear}). */
    public static final Reg<DataComponentType<?>, DataComponentType<Integer>> SOLE_WEAR =
            COMPONENTS.registerComponentType("sole_wear", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Casts the earthwork glyph on this pickaxe or shovel head has worn ({@link com.fimkov.witchsatelier.glyph.page.ToolGlyphs}). */
    public static final Reg<DataComponentType<?>, DataComponentType<Integer>> TOOL_WEAR =
            COMPONENTS.registerComponentType("tool_wear", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Steps of wear on the glyph drawn on armour or a weapon ({@link com.fimkov.witchsatelier.item.attire.GearWear}). */
    public static final Reg<DataComponentType<?>, DataComponentType<Integer>> GEAR_WEAR =
            COMPONENTS.registerComponentType("gear_wear", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * Marks of the glyphs on a page (or on a palm quire's pages) whose ring was closed and that held their spell: such a
     * page wakes its spell again by itself when it comes back into the hand with the glyph unchanged
     * ({@link com.fimkov.witchsatelier.glyph.page.PageWake}). Each mark is {@link com.fimkov.witchsatelier.glyph.page.HeldPages#mark}
     * of the drawing; a changed or rubbed glyph no longer matches its mark and needs closing again.
     */
    public static final Reg<DataComponentType<?>, DataComponentType<List<Integer>>> CLOSED_GLYPHS =
            COMPONENTS.registerComponentType("closed_glyphs", b -> b.persistent(Codec.INT.listOf())
                    .networkSynchronized(ByteBufCodecs.INT.apply(ByteBufCodecs.list(64))));

    /** A Mirror Mantle whose Mirror sign was rubbed out: it lends the shadows instead of a borrowed look. */
    public static final Reg<DataComponentType<?>, DataComponentType<Boolean>> MIRROR_STRUCK =
            COMPONENTS.registerComponentType("mirror_struck", b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /**
     * The water a Vapor Bubble holds, in millibuckets, and how much it can hold, while the server has it hold a limited
     * charge (vaporBubbleNeedsCharge). Absent, its water never runs out.
     */
    public static final Reg<DataComponentType<?>, DataComponentType<com.fimkov.witchsatelier.item.artifact.VaporBubbleItem.Charge>> VAPOR_CHARGE =
            COMPONENTS.registerComponentType("vapor_charge", b -> b.persistent(com.fimkov.witchsatelier.item.artifact.VaporBubbleItem.Charge.CODEC)
                    .networkSynchronized(com.fimkov.witchsatelier.item.artifact.VaporBubbleItem.Charge.STREAM_CODEC));

    private ModComponents() {}
}
