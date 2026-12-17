package com.fimkov.witchsatelier.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * How a pen made at the pen-maker's table looks (see PenBenchBlock): the wood of its body and the shape it was whittled
 * to, its nib, the band round its grip and what tops its end. Only a look: a made pen draws as any ink pen does.
 * <p>
 * Canon (Witch Hat Atelier): witches' wands are dip pens, made of wood, glass, reed or feather, often made to fit their
 * owner at a stationer's such as the Starry Sword, where Tartah carves them by hand. Coco's first wand, from the festival,
 * had a ball end with a hanging tassel and banded fittings; the common ink wand is a tapered wooden body with a metal
 * ferrule. The parts here are those.
 */
public record PenLook(String wood, byte[] profile, String nib, String band, String end, float bandAt) {
    /** How many places along the body the whittled shape is kept at, nib end first. */
    public static final int SAMPLES = 24;
    /**
     * The four faces of the body, each shaped on its own so a grip can be flattened: +x, -x, +z, -z. The profile keeps
     * each face's radius at each place, face by face ({@code profile[side * SAMPLES + i]}).
     */
    public static final int SIDES = 4, VALUES = SIDES * SAMPLES;
    /** Where a band sits by default along the body, 0 the nib end to 1 the top. */
    public static final float BAND_AT = 0.04f;
    /** The thinnest a body may be whittled, of the blank's full width (0..255). */
    public static final int MIN_RADIUS = 56;

    /** A part and what it is made from; {@code colour} is how the screen and the pile of shavings show it. */
    public record Part(String id, java.util.function.Supplier<Item> source, int colour) {
        /** The item this part is made from, or null when it takes none. */
        public Item item() {
            return source == null ? null : source.get();
        }

        public String key() {
            return "pen_part.witchsatelier." + id;
        }
    }

    public static final List<Part> WOODS = List.of(
            new Part("oak", () -> Items.OAK_LOG, 0xC29D62),
            new Part("spruce", () -> Items.SPRUCE_LOG, 0xA77A4C),
            new Part("birch", () -> Items.BIRCH_LOG, 0xDCC98F),
            new Part("dark_oak", () -> Items.DARK_OAK_LOG, 0x6A4A2C),
            new Part("cherry", () -> Items.CHERRY_LOG, 0xE2B3A6),
            new Part("mangrove", () -> Items.MANGROVE_LOG, 0x8E4A3A),
            new Part("silverwood", () -> com.fimkov.witchsatelier.registry.ModItems.SILVERWOOD_LOG.get(), 0xCFD6DC));
    public static final List<Part> NIBS = List.of(
            new Part("iron", () -> Items.IRON_NUGGET, 0xC9CFD8),
            new Part("gold", () -> Items.GOLD_NUGGET, 0xF2C94C),
            new Part("copper", () -> Items.COPPER_INGOT, 0xD9824F));
    public static final List<Part> BANDS = List.of(
            new Part("none", null, 0),
            new Part("iron", () -> Items.IRON_NUGGET, 0xC9CFD8),
            new Part("gold", () -> Items.GOLD_NUGGET, 0xF2C94C),
            new Part("copper", () -> Items.COPPER_INGOT, 0xD9824F),
            new Part("leather", () -> Items.LEATHER, 0x8A5232));
    public static final List<Part> ENDS = List.of(
            new Part("plain", null, 0),
            new Part("feather", () -> Items.FEATHER, 0xEDEDF2),
            new Part("tassel", () -> Items.STRING, 0x9C3A3A),
            new Part("gem", () -> Items.AMETHYST_SHARD, 0x9A6AD8));

    public PenLook(String wood, byte[] profile, String nib, String band, String end) {
        this(wood, profile, nib, band, end, BAND_AT);
    }

    public PenLook {
        profile = profile == null || profile.length != VALUES ? blank() : clampProfile(profile);
        bandAt = Float.isFinite(bandAt) ? Math.clamp(bandAt, 0f, 0.85f) : BAND_AT;
        wood = find(WOODS, wood) != null ? wood : "oak";
        nib = find(NIBS, nib) != null ? nib : "iron";
        band = find(BANDS, band) != null ? band : "none";
        end = find(ENDS, end) != null ? end : "plain";
    }

    /** The blank's full, unwhittled profile. */
    public static byte[] blank() {
        byte[] b = new byte[VALUES];
        Arrays.fill(b, (byte) 255);
        return b;
    }

    static byte[] clampProfile(byte[] p) {
        byte[] out = new byte[VALUES];
        for (int i = 0; i < VALUES; i++) out[i] = (byte) Math.max(MIN_RADIUS, Byte.toUnsignedInt(p[i]));
        return out;
    }

    /** The widest face's radius at sample {@code i}, 0..1 of the blank's. */
    public float radius(int i) {
        float r = 0;
        for (int side = 0; side < SIDES; side++) r = Math.max(r, radius(side, i));
        return r;
    }

    /** One face's radius at sample {@code i}, 0..1 of the blank's. */
    public float radius(int side, int i) {
        return Byte.toUnsignedInt(profile[side * SAMPLES + Math.clamp(i, 0, SAMPLES - 1)]) / 255f;
    }

    /** The same radius on every face at each place: a round-turned profile, nib end first. */
    public static byte[] round(byte[] perPlace) {
        byte[] b = new byte[VALUES];
        for (int side = 0; side < SIDES; side++) System.arraycopy(perPlace, 0, b, side * SAMPLES, SAMPLES);
        return b;
    }

    public static Part find(List<Part> parts, String id) {
        for (Part p : parts) if (p.id().equals(id)) return p;
        return null;
    }

    public Part woodPart() {
        return find(WOODS, wood);
    }

    public Part nibPart() {
        return find(NIBS, nib);
    }

    public Part bandPart() {
        return find(BANDS, band);
    }

    public Part endPart() {
        return find(ENDS, end);
    }

    private static final Codec<byte[]> BYTES = Codec.INT.listOf().xmap(l -> {
        byte[] b = new byte[l.size()];
        for (int i = 0; i < b.length; i++) b[i] = (byte) (int) l.get(i);
        return b;
    }, b -> {
        List<Integer> l = new ArrayList<>(b.length);
        for (byte x : b) l.add(Byte.toUnsignedInt(x));
        return l;
    });

    public static final Codec<PenLook> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("wood").forGetter(PenLook::wood),
            BYTES.fieldOf("profile").forGetter(PenLook::profile),
            Codec.STRING.fieldOf("nib").forGetter(PenLook::nib),
            Codec.STRING.fieldOf("band").forGetter(PenLook::band),
            Codec.STRING.fieldOf("end").forGetter(PenLook::end),
            Codec.FLOAT.optionalFieldOf("band_at", BAND_AT).forGetter(PenLook::bandAt)
    ).apply(i, PenLook::new));

    public static final StreamCodec<ByteBuf, byte[]> PROFILE_STREAM = ByteBufCodecs.byteArray(VALUES);

    public static final StreamCodec<ByteBuf, PenLook> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(32), PenLook::wood, PROFILE_STREAM, PenLook::profile,
            ByteBufCodecs.stringUtf8(32), PenLook::nib, ByteBufCodecs.stringUtf8(32), PenLook::band,
            ByteBufCodecs.stringUtf8(32), PenLook::end, ByteBufCodecs.FLOAT, PenLook::bandAt, PenLook::new);

    @Override
    public boolean equals(Object o) {
        return o instanceof PenLook l && l.wood.equals(wood) && Arrays.equals(l.profile, profile) && l.nib.equals(nib)
                && l.band.equals(band) && l.end.equals(end) && l.bandAt == bandAt;
    }

    @Override
    public int hashCode() {
        return ((wood.hashCode() * 31 + Arrays.hashCode(profile)) * 31 + nib.hashCode()) * 31 + band.hashCode() * 7 + end.hashCode() + Float.hashCode(bandAt);
    }
}
