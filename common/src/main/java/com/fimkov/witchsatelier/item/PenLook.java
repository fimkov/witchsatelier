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
public record PenLook(String wood, byte[] profile, String nib, String band, String end, float bandAt, String dye,
                      boolean branch, int twigs, byte[] bark) {
    /** How many places along the body the whittled shape is kept at, nib end first. */
    public static final int SAMPLES = 24;
    /**
     * The four faces of the body, each shaped on its own so a grip can be flattened: +x, -x, +z, -z. The profile keeps
     * each face's radius at each place, face by face ({@code profile[side * SAMPLES + i]}).
     */
    public static final int SIDES = 4, VALUES = SIDES * SAMPLES;
    /** Where a band sits by default along the body, 0 the nib end to 1 the top. */
    public static final float BAND_AT = 0.47f;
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
        this(wood, profile, nib, band, end, BAND_AT, "");
    }

    public PenLook(String wood, byte[] profile, String nib, String band, String end, float bandAt) {
        this(wood, profile, nib, band, end, bandAt, "");
    }

    /** A turned pen. */
    public PenLook(String wood, byte[] profile, String nib, String band, String end, float bandAt, String dye) {
        this(wood, profile, nib, band, end, bandAt, dye, false, 0, new byte[0]);
    }

    /** The same pen with another dye on its cord, plume or leather. */
    public PenLook withDye(String dye) {
        return new PenLook(wood, profile, nib, band, end, bandAt, dye, branch, twigs, bark);
    }

    /** The same body as a natural branch, with those of its twigs ({@code twigs}, a bit each) still on and its bark ({@code bark}, a bit a value) where it is not carved. */
    public PenLook asBranch(int twigs, byte[] bark) {
        return new PenLook(wood, profile, nib, band, end, bandAt, dye, true, twigs, bark);
    }

    /** How many bytes the bark mask takes: a bit for each of the profile's values, set where the bark is left. */
    public static final int BARK_BYTES = VALUES / 8;

    /** Bark all over: an uncarved branch. */
    public static byte[] allBark() {
        byte[] b = new byte[BARK_BYTES];
        Arrays.fill(b, (byte) 0xFF);
        return b;
    }

    /** Whether the bark is still on at profile value {@code i} (a branch only). */
    public boolean barkAt(int i) {
        return branch && i >= 0 && i < VALUES && (bark[i >> 3] >> (i & 7) & 1) != 0;
    }

    public boolean twigOn(int i) {
        return branch && (twigs >> i & 1) != 0;
    }

    public PenLook {
        wood = find(WOODS, wood) != null ? wood : "oak";
        if (branch) {
            byte[] cap = branchBlank(wood);
            profile = profile == null || profile.length != VALUES ? cap : clampProfile(profile);
            for (int i = 0; i < VALUES; i++) profile[i] = (byte) Math.min(Byte.toUnsignedInt(profile[i]), Byte.toUnsignedInt(cap[i]));
            bark = bark == null || bark.length != BARK_BYTES ? allBark() : bark.clone();
            twigs &= (1 << twigsOf(wood).size()) - 1;
        } else {
            profile = profile == null || profile.length != VALUES ? blank() : clampProfile(profile);
            bark = new byte[0];
            twigs = 0;
        }
        bandAt = Float.isFinite(bandAt) ? Math.clamp(bandAt, 0f, 0.85f) : BAND_AT;
        nib = find(NIBS, nib) != null ? nib : "iron";
        band = find(BANDS, band) != null ? band : "none";
        end = find(ENDS, end) != null ? end : "plain";
        dye = dye != null && find(DYES, dye) != null ? dye : "";
    }

    /**
     * Dyes for what is cloth or feather on a pen: the tassel's cord, a leather band, the plume. None keeps their own
     * colours (a red cord, brown leather, the ink pen's lavender plume).
     */
    public static final List<Part> DYES = java.util.Arrays.stream(net.minecraft.world.item.DyeColor.values())
            .map(c -> new Part(c.getName(), () -> net.minecraft.world.item.DyeItem.byColor(c), c.getTextureDiffuseColor() & 0xFFFFFF))
            .toList();

    /**
     * A fresh blank: turned on the table to the common ink pen's shape (a full grip body, a step at the band and a slim
     * shaft above it), to be shaped from there. Wood can be built back up to the log's full width (255) anywhere.
     */
    public static byte[] blank() {
        byte[] per = new byte[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            float t = i / (float) (SAMPLES - 1), r;
            if (t < 0.1f) r = 0.74f + 0.1f * t / 0.1f;             // eases out from the nib's collar
            else if (t < 0.46f) r = 0.84f;                         // the grip
            else if (t < 0.56f) r = 0.84f - (0.84f - 0.3f) * (float) Math.pow((t - 0.46f) / 0.1f, 0.6); // the shoulder under the band
            else r = 0.3f - 0.06f * (t - 0.56f) / 0.44f;          // the shaft, tapering to the top
            per[i] = (byte) Math.round(Math.max(MIN_RADIUS / 255f, r) * 255);
        }
        return round(per);
    }

    /**
     * The Stranger's pen, the one Coco draws with first: a plain straight handle of pale wood, a brass ferrule at the
     * nib, and its far end flared into a cup for the ball of ink (canon: episode 1).
     */
    public static final PenLook STRANGERS = new PenLook("oak", flared(), "iron", "gold", "plain", 0f);

    private static byte[] flared() {
        byte[] per = new byte[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            float t = i / (float) (SAMPLES - 1), r = 0.5f + 0.06f * t;
            if (t > 0.78f) r += 0.44f * (float) Math.pow((t - 0.78f) / 0.22f, 1.7);
            per[i] = (byte) Math.round(Math.min(1, r) * 255);
        }
        return round(per);
    }

    /**
     * A twig on a natural branch: where it grows from ({@code sample} along the body, on face {@code side}), how many
     * voxels long it reaches, how steeply it climbs (voxels up for each out), and what is on its tip: "" bare, "leaf",
     * "needles" or "blossom".
     */
    public record Twig(int sample, int side, int length, int rise, String tip) {}

    /** What grows on a wood's twigs: needles on spruce, blossom on cherry, a leaf on the rest. */
    static String tipOf(String wood) {
        return switch (wood) {
            case "spruce" -> "needles";
            case "cherry" -> "blossom";
            default -> "leaf";
        };
    }

    /** The two to four twigs a branch of that wood comes with, always the same for the same wood. */
    public static List<Twig> twigsOf(String wood) {
        java.util.Random r = new java.util.Random(wood.hashCode() * 31L + 7);
        int n = 2 + r.nextInt(3);
        List<Twig> out = new ArrayList<>();
        int lastSide = -1;
        for (int k = 0; k < n; k++) {
            // spread up the shaft above the grip, never two on one face in a row
            int sample = 9 + (k * 13) / n + r.nextInt(3);
            int side = r.nextInt(SIDES);
            if (side == lastSide) side = (side + 1 + r.nextInt(SIDES - 1)) % SIDES;
            lastSide = side;
            // a leaf or two: the first twig always, one more now and then
            String tip = k == 0 || (k == 2 && r.nextBoolean()) ? tipOf(wood) : "";
            out.add(new Twig(Math.min(SAMPLES - 2, sample), side, 3 + r.nextInt(3), 1 + r.nextInt(2), tip));
        }
        return out;
    }

    /** Every twig on: a fresh branch. */
    public static int allTwigs(String wood) {
        return (1 << twigsOf(wood).size()) - 1;
    }

    /**
     * A natural branch as cut, nib end first: thickest at the grip end and tapering, a little crooked face to face, and
     * swelling at a knot or two. Bark can be whittled off it but nothing built past it.
     */
    public static byte[] branchBlank(String wood) {
        java.util.Random r = new java.util.Random(wood.hashCode() * 17L + 3);
        int knotA = 6 + r.nextInt(5), knotB = 14 + r.nextInt(6), knotSideA = r.nextInt(SIDES), knotSideB = r.nextInt(SIDES);
        float px = r.nextFloat() * 6, pz = r.nextFloat() * 6;
        byte[] b = new byte[VALUES];
        for (int i = 0; i < SAMPLES; i++) {
            float t = i / (float) (SAMPLES - 1);
            float rad = 0.84f - 0.4f * t;
            // the branch wanders a little off straight: one face fuller where the other is thinner
            float wx = 0.26f * (float) Math.sin(t * 4.1f + px), wz = 0.22f * (float) Math.sin(t * 3.3f + pz);
            float[] side = {rad + wx, rad - wx, rad + wz, rad - wz};
            // a knot swells one face here and there
            if (Math.abs(i - knotA) <= 1) side[knotSideA] += 0.3f;
            if (i == knotB) side[knotSideB] += 0.3f;
            for (int s = 0; s < SIDES; s++) b[s * SAMPLES + i] = (byte) Math.round(Math.clamp(side[s], MIN_RADIUS / 255f + 0.06f, 1f) * 255);
        }
        return b;
    }

    /** The log's whole width everywhere: as far as wood can be built up. */
    public static byte[] full() {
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
            Codec.FLOAT.optionalFieldOf("band_at", BAND_AT).forGetter(PenLook::bandAt),
            Codec.STRING.optionalFieldOf("dye", "").forGetter(PenLook::dye),
            Codec.BOOL.optionalFieldOf("branch", false).forGetter(PenLook::branch),
            Codec.INT.optionalFieldOf("twigs", 0).forGetter(PenLook::twigs),
            BYTES.optionalFieldOf("bark", new byte[0]).forGetter(PenLook::bark)
    ).apply(i, PenLook::new));

    public static final StreamCodec<ByteBuf, byte[]> PROFILE_STREAM = ByteBufCodecs.byteArray(VALUES);

    public static final StreamCodec<ByteBuf, PenLook> STREAM_CODEC = StreamCodec.of((buf, l) -> {
        ByteBufCodecs.stringUtf8(32).encode(buf, l.wood);
        PROFILE_STREAM.encode(buf, l.profile);
        ByteBufCodecs.stringUtf8(32).encode(buf, l.nib);
        ByteBufCodecs.stringUtf8(32).encode(buf, l.band);
        ByteBufCodecs.stringUtf8(32).encode(buf, l.end);
        buf.writeFloat(l.bandAt);
        ByteBufCodecs.stringUtf8(32).encode(buf, l.dye);
        buf.writeBoolean(l.branch);
        if (l.branch) {
            buf.writeByte(l.twigs);
            buf.writeBytes(l.bark);
        }
    }, buf -> {
        String wood = ByteBufCodecs.stringUtf8(32).decode(buf);
        byte[] profile = PROFILE_STREAM.decode(buf);
        String nib = ByteBufCodecs.stringUtf8(32).decode(buf), band = ByteBufCodecs.stringUtf8(32).decode(buf), end = ByteBufCodecs.stringUtf8(32).decode(buf);
        float at = buf.readFloat();
        String dye = ByteBufCodecs.stringUtf8(32).decode(buf);
        boolean branch = buf.readBoolean();
        int twigs = 0;
        byte[] bark = new byte[0];
        if (branch) {
            twigs = buf.readUnsignedByte();
            bark = new byte[BARK_BYTES];
            buf.readBytes(bark);
        }
        return new PenLook(wood, profile, nib, band, end, at, dye, branch, twigs, bark);
    });

    @Override
    public boolean equals(Object o) {
        return o instanceof PenLook l && l.wood.equals(wood) && Arrays.equals(l.profile, profile) && l.nib.equals(nib)
                && l.band.equals(band) && l.end.equals(end) && l.bandAt == bandAt && l.dye.equals(dye)
                && l.branch == branch && l.twigs == twigs && Arrays.equals(l.bark, bark);
    }

    @Override
    public int hashCode() {
        return ((wood.hashCode() * 31 + Arrays.hashCode(profile)) * 31 + nib.hashCode()) * 31 + band.hashCode() * 7 + end.hashCode() + Float.hashCode(bandAt) + dye.hashCode() * 13
                + (branch ? 977 : 0) + twigs * 101 + Arrays.hashCode(bark);
    }
}
