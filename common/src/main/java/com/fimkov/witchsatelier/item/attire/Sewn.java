package com.fimkov.witchsatelier.item.attire;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.DyeColor;

import java.util.List;

/**
 * How a hat or a cloak from the tailor's table is cut (see TailorTableBlock): its shape, its pattern, what tops a hat, the dyes
 * of its parts and how much higher or longer it is than the shape's own. Only a look.
 * {@code second} dyes a hat's trim or a cloak's collar, {@code third} a hat's tip or a cloak's trim.
 */
public record Sewn(String cut, String pattern, String tip, DyeColor cloth, DyeColor second, DyeColor third, int size) {
    /** A shape and how many storeys or folds fewer and more it may have. */
    private record Cut(String id, int least, int most) {}

    private static final List<Cut> HAT = List.of(new Cut("tall", -3, 3), new Cut("short", -1, 3), new Cut("bent", -3, 3), new Cut("bell", -1, 3), new Cut("fold", -3, 3), new Cut("slouch", -2, 3), new Cut("needle", -3, 3)),
            CLOAK = List.of(new Cut("craft", -3, 1), new Cut("mantle", -2, 3), new Cut("robe", -3, 1), new Cut("ragged", -2, 3), new Cut("cape", -1, 3), new Cut("capelet", 0, 3), new Cut("vest", -2, 3));
    public static final List<String> HATS = HAT.stream().map(Cut::id).toList(), CLOAKS = CLOAK.stream().map(Cut::id).toList(), HAT_PATTERNS = List.of("plain", "patched", "rings", "stars"),
            CLOAK_PATTERNS = List.of("plain", "band", "checks", "stars"), TIPS = List.of("none", "tuft", "ball", "star");
    public static final Sewn A_HAT = new Sewn("bent", "plain", "none", DyeColor.BLUE, DyeColor.YELLOW, DyeColor.YELLOW, 0),
            A_CLOAK = new Sewn("craft", "plain", "none", DyeColor.BLUE, DyeColor.CYAN, DyeColor.YELLOW, 0);

    public Sewn {
        if (!HATS.contains(cut) && !CLOAKS.contains(cut)) cut = "bent";
        boolean cloak = CLOAKS.contains(cut);
        if (!(cloak ? CLOAK_PATTERNS : HAT_PATTERNS).contains(pattern)) pattern = "plain";
        if (cloak || !TIPS.contains(tip)) tip = "none";
        size = Math.clamp(size, least(cut), most(cut));
    }

    private static Cut find(String cut) {
        for (Cut c : HAT) if (c.id.equals(cut)) return c;
        for (Cut c : CLOAK) if (c.id.equals(cut)) return c;
        return HAT.getFirst();
    }

    public static int least(String cut) { return find(cut).least; }

    public static int most(String cut) { return find(cut).most; }

    public boolean cloak() { return CLOAKS.contains(cut); }

    public Sewn withCut(String c) { return new Sewn(c, pattern, tip, cloth, second, third, size); }

    public Sewn withPattern(String p) { return new Sewn(cut, p, tip, cloth, second, third, size); }

    public Sewn withTip(String t) { return new Sewn(cut, pattern, t, cloth, second, third, size); }

    public Sewn withSize(int n) { return new Sewn(cut, pattern, tip, cloth, second, third, n); }

    /** The dye of a part: 0 the cloth, 1 the second, 2 the third. */
    public DyeColor dye(int part) { return part == 0 ? cloth : part == 1 ? second : third; }

    public Sewn withDye(int part, DyeColor d) { return new Sewn(cut, pattern, tip, part == 0 ? d : cloth, part == 1 ? d : second, part == 2 ? d : third, size); }

    /** Whether the piece has that part at all: a plain hat has no trim and a bare one no tip. */
    public boolean has(int part) {
        if (part == 0) return true;
        if (cloak()) return part == 1 || !pattern.equals("plain") && (!cut.equals("vest") || pattern.equals("stars"));
        return part == 1 ? !pattern.equals("plain") : !tip.equals("none");
    }

    /** Whether this can be made of another piece with needle and thread alone, without new cloth. */
    public boolean sameCloth(Sewn o) { return cut.equals(o.cut) && size == o.size && cloth == o.cloth && (!cloak() || second == o.second); }

    public static final Codec<Sewn> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("cut").forGetter(Sewn::cut),
            Codec.STRING.optionalFieldOf("pattern", "plain").forGetter(Sewn::pattern),
            Codec.STRING.optionalFieldOf("tip", "none").forGetter(Sewn::tip),
            DyeColor.CODEC.optionalFieldOf("cloth", DyeColor.BLUE).forGetter(Sewn::cloth),
            DyeColor.CODEC.optionalFieldOf("second", DyeColor.YELLOW).forGetter(Sewn::second),
            DyeColor.CODEC.optionalFieldOf("third", DyeColor.YELLOW).forGetter(Sewn::third),
            Codec.INT.optionalFieldOf("size", 0).forGetter(Sewn::size)
    ).apply(i, Sewn::new));

    private static final StreamCodec<ByteBuf, String> WORD = ByteBufCodecs.stringUtf8(16);

    public static final StreamCodec<ByteBuf, Sewn> STREAM_CODEC = StreamCodec.of(Sewn::write, buf -> read(buf, false));
    /** As a player asks for it: what no table could make comes out as null. */
    public static final StreamCodec<ByteBuf, Sewn> ASKED = StreamCodec.of(Sewn::write, buf -> read(buf, true));

    private static void write(ByteBuf buf, Sewn s) {
        WORD.encode(buf, s.cut);
        WORD.encode(buf, s.pattern);
        WORD.encode(buf, s.tip);
        for (int p = 0; p < 3; p++) DyeColor.STREAM_CODEC.encode(buf, s.dye(p));
        buf.writeByte(s.size);
    }

    private static Sewn read(ByteBuf buf, boolean exact) {
        String cut = WORD.decode(buf), pattern = WORD.decode(buf), tip = WORD.decode(buf);
        DyeColor a = DyeColor.STREAM_CODEC.decode(buf), b = DyeColor.STREAM_CODEC.decode(buf), c = DyeColor.STREAM_CODEC.decode(buf);
        int size = buf.readByte();
        Sewn s = new Sewn(cut, pattern, tip, a, b, c, size);
        return exact && !(s.cut.equals(cut) && s.pattern.equals(pattern) && s.tip.equals(tip) && s.size == size) ? null : s;
    }
}
