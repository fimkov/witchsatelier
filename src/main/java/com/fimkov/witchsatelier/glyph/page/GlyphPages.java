package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.recognize.Templates;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.StrokeWidth;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public record GlyphPages(List<Page> pages, int current) {
    public record PageStroke(float[] pts, InkType ink, int width) {
        public static final int LEGACY_WIDTH = StrokeWidth.FULL;
        public static final int MIN_WIDTH = StrokeWidth.MIN, MAX_WIDTH = StrokeWidth.FULL;

        public PageStroke {
            width = StrokeWidth.clamp(width);
        }

        public PageStroke(float[] pts, InkType ink) {
            this(pts, ink, LEGACY_WIDTH);
        }

        public float widthScale() {
            return StrokeWidth.scale(width);
        }

        static final Codec<float[]> FLOATS = Codec.FLOAT.listOf().xmap(l -> {
            float[] f = new float[l.size()];
            for (int i = 0; i < f.length; i++) f[i] = l.get(i);
            return f;
        }, f -> {
            List<Float> l = new ArrayList<>(f.length);
            for (float x : f) l.add(x);
            return l;
        });
        public static final Codec<PageStroke> CODEC = RecordCodecBuilder.create(i -> i.group(
                FLOATS.fieldOf("pts").forGetter(PageStroke::pts),
                InkType.CODEC.fieldOf("ink").forGetter(PageStroke::ink),
                Codec.intRange(MIN_WIDTH, MAX_WIDTH).optionalFieldOf("width", LEGACY_WIDTH).forGetter(PageStroke::width)
        ).apply(i, PageStroke::new));
        public static final StreamCodec<ByteBuf, PageStroke> STREAM_CODEC = StreamCodec.of(
                (buf, s) -> {
                    InkStroke.writeFloats(buf, s.pts);
                    InkType.STREAM_CODEC.encode(buf, s.ink);
                    buf.writeByte(s.width);
                },
                buf -> new PageStroke(InkStroke.readFloats(buf), InkType.STREAM_CODEC.decode(buf), buf.readUnsignedByte()));

        public List<Pt> points() {
            List<Pt> out = new ArrayList<>(pts.length / 2);
            for (int i = 0; i + 1 < pts.length; i += 2) out.add(new Pt(pts[i], pts[i + 1]));
            return out;
        }

        public double length() {
            double d = 0;
            for (int i = 2; i + 1 < pts.length; i += 2) d += Math.hypot(pts[i] - pts[i - 2], pts[i + 1] - pts[i - 1]);
            return d;
        }

        @Override public boolean equals(Object o) {
            return o instanceof PageStroke p && p.ink == ink && p.width == width && Arrays.equals(p.pts, pts);
        }

        @Override public int hashCode() {
            return (Arrays.hashCode(pts) * 31 + ink.hashCode()) * 31 + width;
        }
    }

    /**
     * One page's strokes and the template version they were drawn under ({@link Templates#CURRENT} for new drawing).
     * Pages saved before versions existed load as version 1. A page keeps its version while it has ink; once wiped
     * clean it takes the current one.
     */
    public record Page(List<PageStroke> strokes, int version) {
        public static final Page EMPTY = new Page(List.of());
        private static final Codec<Page> VERSIONED = RecordCodecBuilder.create(i -> i.group(
                PageStroke.CODEC.listOf().fieldOf("strokes").forGetter(Page::strokes),
                Codec.INT.fieldOf("v").forGetter(Page::version)
        ).apply(i, Page::new));
        private static final Codec<Page> LEGACY = PageStroke.CODEC.listOf().xmap(l -> new Page(l, 1), Page::strokes);
        public static final Codec<Page> CODEC = Codec.withAlternative(VERSIONED, LEGACY);
        public static final StreamCodec<ByteBuf, Page> STREAM_CODEC = StreamCodec.composite(
                PageStroke.STREAM_CODEC.apply(ByteBufCodecs.list(512)), Page::strokes,
                ByteBufCodecs.VAR_INT, Page::version, Page::new);

        /** A new drawing, under the current shapes. */
        public Page(List<PageStroke> strokes) {
            this(strokes, Templates.CURRENT);
        }

        /** These strokes in place of this page's, keeping its version unless nothing is left. */
        public Page withStrokes(List<PageStroke> next) {
            return new Page(next, next.isEmpty() ? Templates.CURRENT : version);
        }

        public boolean isEmpty() { return strokes.isEmpty(); }

        public Page with(PageStroke s) {
            List<PageStroke> l = new ArrayList<>(strokes);
            l.add(s);
            return new Page(List.copyOf(l), Templates.CURRENT);
        }
    }

    public static final Codec<GlyphPages> CODEC = RecordCodecBuilder.create(i -> i.group(
            Page.CODEC.listOf().fieldOf("pages").forGetter(GlyphPages::pages),
            Codec.INT.fieldOf("current").forGetter(GlyphPages::current)
    ).apply(i, GlyphPages::new));
    public static final StreamCodec<ByteBuf, GlyphPages> STREAM_CODEC = StreamCodec.composite(
            Page.STREAM_CODEC.apply(ByteBufCodecs.list(64)), GlyphPages::pages,
            ByteBufCodecs.VAR_INT, GlyphPages::current, GlyphPages::new);

    public static GlyphPages blank(int count) {
        List<Page> l = new ArrayList<>();
        for (int i = 0; i < count; i++) l.add(Page.EMPTY);
        return new GlyphPages(List.copyOf(l), 0);
    }

    public Page page(int i) {
        return i >= 0 && i < pages.size() ? pages.get(i) : Page.EMPTY;
    }

    public GlyphPages withPage(int i, Page p) {
        List<Page> l = new ArrayList<>(pages);
        l.set(i, p);
        return new GlyphPages(List.copyOf(l), current);
    }

    public GlyphPages withCurrent(int c) {
        return new GlyphPages(pages, Math.floorMod(c, pages.size()));
    }
}
