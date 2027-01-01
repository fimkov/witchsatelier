package com.fimkov.witchsatelier.network;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.StrokeStream;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.windowway.FarFrame;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class Payloads {
    private Payloads() {}

    static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, name));
    }

    static final StreamCodec<ByteBuf, float[]> FLOATS = new StreamCodec<>() {
        @Override
        public float[] decode(ByteBuf buf) {
            int n = buf.readInt();
            if (n < 0 || n > InkStroke.MAX_POINTS * 2) throw new IllegalArgumentException("too many points: " + n);
            float[] f = new float[n];
            for (int i = 0; i < n; i++) f[i] = buf.readFloat();
            return f;
        }

        @Override
        public void encode(ByteBuf buf, float[] f) {
            buf.writeInt(f.length);
            for (float x : f) buf.writeFloat(x);
        }
    };

    /** The points of one rub: a few dozen at most. */
    static final StreamCodec<ByteBuf, float[]> RUB_PATH = new StreamCodec<>() {
        @Override
        public float[] decode(ByteBuf buf) {
            int n = ByteBufCodecs.VAR_INT.decode(buf);
            if (n < 0 || n > com.fimkov.witchsatelier.glyph.page.PageService.MAX_RUB_POINTS * 2) throw new IllegalArgumentException("rub too long: " + n);
            float[] f = new float[n];
            for (int i = 0; i < n; i++) f[i] = buf.readFloat();
            return f;
        }

        @Override
        public void encode(ByteBuf buf, float[] f) {
            ByteBufCodecs.VAR_INT.encode(buf, f.length);
            for (float x : f) buf.writeFloat(x);
        }
    };

    static final StreamCodec<ByteBuf, long[]> LONGS = new StreamCodec<>() {
        @Override
        public long[] decode(ByteBuf buf) {
            int n = buf.readInt();
            if (n < 0 || n > 65536) throw new IllegalArgumentException("too many ids: " + n);
            long[] l = new long[n];
            for (int i = 0; i < n; i++) l[i] = buf.readLong();
            return l;
        }

        @Override
        public void encode(ByteBuf buf, long[] l) {
            buf.writeInt(l.length);
            for (long x : l) buf.writeLong(x);
        }
    };

    public record DrawStroke(SurfacePlane plane, int au, int av, float[] rel, int width) implements CustomPacketPayload {
        public static final Type<DrawStroke> TYPE = typeOf("draw_stroke");
        public static final StreamCodec<ByteBuf, DrawStroke> CODEC = StreamCodec.composite(
                SurfacePlane.STREAM_CODEC, DrawStroke::plane, ByteBufCodecs.INT, DrawStroke::au, ByteBufCodecs.INT, DrawStroke::av,
                FLOATS, DrawStroke::rel, ByteBufCodecs.VAR_INT, DrawStroke::width, DrawStroke::new);

        public double[] absolute() {
            double[] out = new double[rel.length];
            for (int i = 0; i + 1 < rel.length; i += 2) {
                out[i] = au + (double) rel[i];
                out[i + 1] = av + (double) rel[i + 1];
            }
            return out;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record EraseAt(SurfacePlane plane, double u, double v, float radius) implements CustomPacketPayload {
        public static final Type<EraseAt> TYPE = typeOf("erase_at");
        public static final StreamCodec<ByteBuf, EraseAt> CODEC = StreamCodec.composite(
                SurfacePlane.STREAM_CODEC, EraseAt::plane, ByteBufCodecs.DOUBLE, EraseAt::u, ByteBufCodecs.DOUBLE, EraseAt::v,
                ByteBufCodecs.FLOAT, EraseAt::radius, EraseAt::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A live batch's points: at most one batch's worth, so a forged packet cannot grow large. */
    static final StreamCodec<ByteBuf, float[]> LIVE_FLOATS = new StreamCodec<>() {
        @Override
        public float[] decode(ByteBuf buf) {
            int n = ByteBufCodecs.VAR_INT.decode(buf);
            if (n < 0 || n > StrokeStream.MAX_BATCH * 2 || n % 2 != 0) throw new IllegalArgumentException("bad live batch: " + n);
            float[] f = new float[n];
            for (int i = 0; i < n; i++) f[i] = buf.readFloat();
            return f;
        }

        @Override
        public void encode(ByteBuf buf, float[] f) {
            ByteBufCodecs.VAR_INT.encode(buf, f.length);
            for (float x : f) buf.writeFloat(x);
        }
    };

    /** A batch of the stroke being drawn right now, as offsets from (au, av); {@code fresh} starts a new stroke. */
    public record StrokeLive(SurfacePlane plane, int au, int av, float[] rel, boolean fresh, int width) implements CustomPacketPayload {
        public static final Type<StrokeLive> TYPE = typeOf("stroke_live");
        public static final StreamCodec<ByteBuf, StrokeLive> CODEC = StreamCodec.composite(
                SurfacePlane.STREAM_CODEC, StrokeLive::plane, ByteBufCodecs.VAR_INT, StrokeLive::au, ByteBufCodecs.VAR_INT, StrokeLive::av,
                LIVE_FLOATS, StrokeLive::rel, ByteBufCodecs.BOOL, StrokeLive::fresh, ByteBufCodecs.VAR_INT, StrokeLive::width, StrokeLive::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The stroke being drawn was abandoned without being sent whole. */
    public record StrokeLiveEnd() implements CustomPacketPayload {
        public static final Type<StrokeLiveEnd> TYPE = typeOf("stroke_live_end");
        public static final StreamCodec<ByteBuf, StrokeLiveEnd> CODEC = StreamCodec.unit(new StrokeLiveEnd());

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Another player's stroke as it is drawn: a batch relayed by the server, coloured by the ink the server sees. */
    public record InkLive(int drawer, SurfacePlane plane, int au, int av, float[] rel, int color, boolean fresh, int width) implements CustomPacketPayload {
        public static final Type<InkLive> TYPE = typeOf("ink_live");
        public static final StreamCodec<ByteBuf, InkLive> CODEC = StreamCodec.of((buf, f) -> {
            ByteBufCodecs.VAR_INT.encode(buf, f.drawer);
            SurfacePlane.STREAM_CODEC.encode(buf, f.plane);
            ByteBufCodecs.VAR_INT.encode(buf, f.au);
            ByteBufCodecs.VAR_INT.encode(buf, f.av);
            LIVE_FLOATS.encode(buf, f.rel);
            buf.writeInt(f.color);
            buf.writeBoolean(f.fresh);
            buf.writeByte(f.width);
        }, buf -> new InkLive(ByteBufCodecs.VAR_INT.decode(buf), SurfacePlane.STREAM_CODEC.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf), LIVE_FLOATS.decode(buf), buf.readInt(), buf.readBoolean(), buf.readUnsignedByte()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The drawer's live stroke is over: committed (its ink arrived just before this) or abandoned. */
    public record InkLiveEnd(int drawer) implements CustomPacketPayload {
        public static final Type<InkLiveEnd> TYPE = typeOf("ink_live_end");
        public static final StreamCodec<ByteBuf, InkLiveEnd> CODEC = ByteBufCodecs.VAR_INT.map(InkLiveEnd::new, InkLiveEnd::drawer);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * The server's answer to one finished stroke the client drew, so the client can stop showing its own copy
     * of the line: {@link #KEPT} once the stroke is part of the page or the ground, {@link #TAKEN} when it went
     * in and the page was spent at once (a cast turned or burned it), {@link #REFUSED} when it was not drawn.
     * {@code key} names the stroke: {@link #keyOf} of the points the client sent.
     */
    public record StrokeAck(int key, byte result) implements CustomPacketPayload {
        public static final byte REFUSED = 0, KEPT = 1, TAKEN = 2;
        public static final Type<StrokeAck> TYPE = typeOf("stroke_ack");
        public static final StreamCodec<ByteBuf, StrokeAck> CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, StrokeAck::key, ByteBufCodecs.BYTE, StrokeAck::result, StrokeAck::new);

        public static int keyOf(float[] pts) {
            return java.util.Arrays.hashCode(pts);
        }

        public static int keyOf(int au, int av, float[] rel) {
            return (au * 31 + av) * 31 + java.util.Arrays.hashCode(rel);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The client's page screen is open ({@code state} 1), a stroke is under way (2), or the screen closed (0). */
    public record PageDrawing(InteractionHand hand, byte state) implements CustomPacketPayload {
        public static final Type<PageDrawing> TYPE = typeOf("page_drawing");
        public static final StreamCodec<ByteBuf, PageDrawing> CODEC = StreamCodec.composite(
                HAND, PageDrawing::hand, ByteBufCodecs.BYTE, PageDrawing::state, PageDrawing::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Tells the players nearby that one draws on a page held in {@code pageHand} with a carried {@code pen}; state 0 ends it. */
    public record DrawingPose(int entity, byte state, InteractionHand pageHand, ItemStack pen) implements CustomPacketPayload {
        public static final Type<DrawingPose> TYPE = typeOf("drawing_pose");
        public static final StreamCodec<RegistryFriendlyByteBuf, DrawingPose> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, DrawingPose::entity, ByteBufCodecs.BYTE, DrawingPose::state,
                HAND.cast(), DrawingPose::pageHand, ItemStack.OPTIONAL_STREAM_CODEC, DrawingPose::pen, DrawingPose::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    static final StreamCodec<ByteBuf, InteractionHand> HAND =ByteBufCodecs.BOOL.map(
            b -> b ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, h -> h == InteractionHand.OFF_HAND);

    public record PageStroke(InteractionHand hand, int page, float[] pts, int width) implements CustomPacketPayload {
        public static final Type<PageStroke> TYPE = typeOf("page_stroke");
        public static final StreamCodec<ByteBuf, PageStroke> CODEC = StreamCodec.composite(
                HAND, PageStroke::hand, ByteBufCodecs.VAR_INT, PageStroke::page, FLOATS, PageStroke::pts,
                ByteBufCodecs.VAR_INT, PageStroke::width, PageStroke::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * A rub on a page in hand: a round brush of that radius passed along the path (x, y pairs in page units). The
     * server cuts the strokes it crosses and answers with a {@link StrokeAck} keyed by the path.
     */
    public record PageRub(InteractionHand hand, int page, float radius, float[] path) implements CustomPacketPayload {
        public static final Type<PageRub> TYPE = typeOf("page_rub");
        public static final StreamCodec<ByteBuf, PageRub> CODEC = StreamCodec.composite(
                HAND, PageRub::hand, ByteBufCodecs.VAR_INT, PageRub::page, ByteBufCodecs.FLOAT, PageRub::radius,
                RUB_PATH, PageRub::path, PageRub::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record PageNote(InteractionHand hand, int page, String title, String notes) implements CustomPacketPayload {
        public static final Type<PageNote> TYPE = typeOf("page_note");
        public static final StreamCodec<ByteBuf, PageNote> CODEC = StreamCodec.composite(
                HAND, PageNote::hand, ByteBufCodecs.VAR_INT, PageNote::page,
                ByteBufCodecs.stringUtf8(256), PageNote::title, ByteBufCodecs.stringUtf8(2048), PageNote::notes, PageNote::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record PageTurn(InteractionHand hand, int page) implements CustomPacketPayload {
        public static final Type<PageTurn> TYPE = typeOf("page_turn");
        public static final StreamCodec<ByteBuf, PageTurn> CODEC = StreamCodec.composite(
                HAND, PageTurn::hand, ByteBufCodecs.VAR_INT, PageTurn::page, PageTurn::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record PageTear(InteractionHand hand, int page) implements CustomPacketPayload {
        public static final Type<PageTear> TYPE = typeOf("page_tear");
        public static final StreamCodec<ByteBuf, PageTear> CODEC = StreamCodec.composite(
                HAND, PageTear::hand, ByteBufCodecs.VAR_INT, PageTear::page, PageTear::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A stroke drawn on the Drawing Sheet lying at that place. */
    public record SheetStroke(net.minecraft.core.BlockPos pos, float[] pts, int width) implements CustomPacketPayload {
        public static final Type<SheetStroke> TYPE = typeOf("sheet_stroke");
        public static final StreamCodec<ByteBuf, SheetStroke> CODEC = StreamCodec.composite(
                net.minecraft.core.BlockPos.STREAM_CODEC, SheetStroke::pos, FLOATS, SheetStroke::pts,
                ByteBufCodecs.VAR_INT, SheetStroke::width, SheetStroke::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A rub on the Drawing Sheet lying at that place, as {@link PageRub} on a page in hand. */
    public record SheetRub(net.minecraft.core.BlockPos pos, float radius, float[] path) implements CustomPacketPayload {
        public static final Type<SheetRub> TYPE = typeOf("sheet_rub");
        public static final StreamCodec<ByteBuf, SheetRub> CODEC = StreamCodec.composite(
                net.minecraft.core.BlockPos.STREAM_CODEC, SheetRub::pos, ByteBufCodecs.FLOAT, SheetRub::radius,
                RUB_PATH, SheetRub::path, SheetRub::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * A creative player's stamp of a grimoire glyph (see GlyphStamp) on the page held in {@code hand}, or on the Drawing
     * Sheet at {@code sheet} when there is one: centred at ({@code x}, {@code y}) in page units, {@code scale} times the
     * grimoire's size. The server lays the glyph's strokes itself and refuses a player out of creative mode.
     */
    public record StampPage(InteractionHand hand, int page, Optional<net.minecraft.core.BlockPos> sheet, String glyph,
                            float x, float y, float scale, float turn, int width, boolean open) implements CustomPacketPayload {
        public static final Type<StampPage> TYPE = typeOf("stamp_page");
        public static final StreamCodec<ByteBuf, StampPage> CODEC = StreamCodec.of((buf, p) -> {
            HAND.encode(buf, p.hand);
            ByteBufCodecs.VAR_INT.encode(buf, p.page);
            ByteBufCodecs.optional(net.minecraft.core.BlockPos.STREAM_CODEC).encode(buf, p.sheet);
            ByteBufCodecs.stringUtf8(64).encode(buf, p.glyph);
            buf.writeFloat(p.x);
            buf.writeFloat(p.y);
            buf.writeFloat(p.scale);
            buf.writeFloat(p.turn);
            ByteBufCodecs.VAR_INT.encode(buf, p.width);
            buf.writeBoolean(p.open);
        }, buf -> new StampPage(HAND.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                ByteBufCodecs.optional(net.minecraft.core.BlockPos.STREAM_CODEC).decode(buf), ByteBufCodecs.stringUtf8(64).decode(buf),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), ByteBufCodecs.VAR_INT.decode(buf), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A creative player's stamp of a grimoire glyph on the world: centred at ({@code u}, {@code v}) of the plane, as GlyphStamp#stampBlock. */
    public record StampBlock(SurfacePlane plane, double u, double v, float turn, float scale, String glyph, int width, boolean open) implements CustomPacketPayload {
        public static final Type<StampBlock> TYPE = typeOf("stamp_block");
        public static final StreamCodec<ByteBuf, StampBlock> CODEC = StreamCodec.of((buf, p) -> {
            SurfacePlane.STREAM_CODEC.encode(buf, p.plane);
            buf.writeDouble(p.u);
            buf.writeDouble(p.v);
            buf.writeFloat(p.turn);
            buf.writeFloat(p.scale);
            ByteBufCodecs.stringUtf8(64).encode(buf, p.glyph);
            ByteBufCodecs.VAR_INT.encode(buf, p.width);
            buf.writeBoolean(p.open);
        }, buf -> new StampBlock(SurfacePlane.STREAM_CODEC.decode(buf), buf.readDouble(), buf.readDouble(), buf.readFloat(),
                buf.readFloat(), ByteBufCodecs.stringUtf8(64).decode(buf), ByteBufCodecs.VAR_INT.decode(buf), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A blank of that wood (a log from the inventory) set in the vise of the pen-maker's table at {@code pos}. */
    public record PenBlank(net.minecraft.core.BlockPos pos, String wood) implements CustomPacketPayload {
        public static final Type<PenBlank> TYPE = typeOf("pen_blank");
        public static final StreamCodec<ByteBuf, PenBlank> CODEC = StreamCodec.composite(
                net.minecraft.core.BlockPos.STREAM_CODEC, PenBlank::pos, ByteBufCodecs.stringUtf8(32), PenBlank::wood, PenBlank::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The blank in the vise at {@code pos} as it is shaped now, every face (see PenLook#profile). */
    public record PenWhittle(net.minecraft.core.BlockPos pos, byte[] profile) implements CustomPacketPayload {
        public static final Type<PenWhittle> TYPE = typeOf("pen_whittle");
        public static final StreamCodec<ByteBuf, PenWhittle> CODEC = StreamCodec.composite(
                net.minecraft.core.BlockPos.STREAM_CODEC, PenWhittle::pos, com.fimkov.witchsatelier.item.PenLook.PROFILE_STREAM, PenWhittle::profile,
                PenWhittle::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A part fitted to the blank at {@code pos}: slot 0 the nib, 1 the band (at {@code at} along the body), 2 the end; an empty id takes it off. */
    public record PenPart(net.minecraft.core.BlockPos pos, int slot, String id, float at) implements CustomPacketPayload {
        public static final Type<PenPart> TYPE = typeOf("pen_part");
        public static final StreamCodec<ByteBuf, PenPart> CODEC = StreamCodec.composite(
                net.minecraft.core.BlockPos.STREAM_CODEC, PenPart::pos, ByteBufCodecs.VAR_INT, PenPart::slot,
                ByteBufCodecs.stringUtf8(32), PenPart::id, ByteBufCodecs.FLOAT, PenPart::at, PenPart::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The blank at {@code pos} put together with the parts fitted on it into a pen. */
    public record PenAssemble(net.minecraft.core.BlockPos pos) implements CustomPacketPayload {
        public static final Type<PenAssemble> TYPE = typeOf("pen_assemble");
        public static final StreamCodec<ByteBuf, PenAssemble> CODEC = StreamCodec.composite(
                net.minecraft.core.BlockPos.STREAM_CODEC, PenAssemble::pos, PenAssemble::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A hat or a cloak to be sewn at the tailor's table at {@code pos}; with {@code alter}, out of the one in the player's hand. */
    public record TailorSew(net.minecraft.core.BlockPos pos, com.fimkov.witchsatelier.item.attire.Sewn look, boolean alter) implements CustomPacketPayload {
        public static final Type<TailorSew> TYPE = typeOf("tailor_sew");
        public static final StreamCodec<ByteBuf, TailorSew> CODEC = StreamCodec.composite(net.minecraft.core.BlockPos.STREAM_CODEC, TailorSew::pos,
                com.fimkov.witchsatelier.item.attire.Sewn.ASKED, TailorSew::look, ByteBufCodecs.BOOL, TailorSew::alter, TailorSew::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The quire's quick spell menu: turn the held palm quire to this page and close its ring. */
    public record QuireCast(int page) implements CustomPacketPayload {
        public static final Type<QuireCast> TYPE = typeOf("quire_cast");
        public static final StreamCodec<ByteBuf, QuireCast> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, QuireCast::page, QuireCast::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record QuickClose() implements CustomPacketPayload {
        public static final Type<QuickClose> TYPE = typeOf("quick_close");
        public static final StreamCodec<ByteBuf, QuickClose> CODEC = StreamCodec.unit(new QuickClose());

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record StrokesAdded(SurfacePlane plane, List<InkStroke> strokes) implements CustomPacketPayload {
        public static final Type<StrokesAdded> TYPE = typeOf("strokes_added");
        public static final StreamCodec<ByteBuf, StrokesAdded> CODEC = StreamCodec.composite(
                SurfacePlane.STREAM_CODEC, StrokesAdded::plane,
                InkStroke.STREAM_CODEC.apply(ByteBufCodecs.list(4096)), StrokesAdded::strokes,
                StrokesAdded::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record StrokeWear(long[] ids, List<byte[]> wear) implements CustomPacketPayload {
        public static final Type<StrokeWear> TYPE = typeOf("stroke_wear");
        public static final StreamCodec<ByteBuf, StrokeWear> CODEC = new StreamCodec<>() {
            @Override
            public StrokeWear decode(ByteBuf buf) {
                long[] ids = LONGS.decode(buf);
                List<byte[]> w = new ArrayList<>(ids.length);
                for (int i = 0; i < ids.length; i++) {
                    int n = buf.readInt();
                    if (n < 0 || n > InkStroke.MAX_POINTS) throw new IllegalArgumentException("wear too long: " + n);
                    byte[] b = new byte[n];
                    buf.readBytes(b);
                    w.add(b);
                }
                return new StrokeWear(ids, w);
            }

            @Override
            public void encode(ByteBuf buf, StrokeWear p) {
                LONGS.encode(buf, p.ids());
                for (byte[] b : p.wear()) {
                    buf.writeInt(b.length);
                    buf.writeBytes(b);
                }
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record StrokesRemoved(long[] ids) implements CustomPacketPayload {
        public static final Type<StrokesRemoved> TYPE = typeOf("strokes_removed");
        public static final StreamCodec<ByteBuf, StrokesRemoved> CODEC = LONGS.map(StrokesRemoved::new, StrokesRemoved::ids);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The marks a closed ring held that could not be read: their ink flickers once and smokes, {@code delay} ticks from now. */
    public record UnreadInk(long[] ids, int delay) implements CustomPacketPayload {
        public static final Type<UnreadInk> TYPE = typeOf("unread_ink");
        public static final StreamCodec<ByteBuf, UnreadInk> CODEC = StreamCodec.composite(LONGS, UnreadInk::ids, ByteBufCodecs.VAR_INT, UnreadInk::delay, UnreadInk::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record StrokeStates(long[] ids, byte state, int color, int ticksLeft) implements CustomPacketPayload {
        public static final Type<StrokeStates> TYPE = typeOf("stroke_states");
        public static final StreamCodec<ByteBuf, StrokeStates> CODEC = StreamCodec.composite(
                LONGS, StrokeStates::ids, ByteBufCodecs.BYTE, StrokeStates::state, ByteBufCodecs.INT, StrokeStates::color,
                ByteBufCodecs.VAR_INT, StrokeStates::ticksLeft, StrokeStates::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SpellFx(long id, int color, byte form, boolean handheld, UUID caster,
                          double ox, double oy, double oz, float nx, float ny, float nz, float dx, float dy, float dz,
                          float radius, float length, float width, int ticksLeft, int duration, int mods, byte stream) implements CustomPacketPayload {
        public static final Type<SpellFx> TYPE = typeOf("spell_fx");
        public static final StreamCodec<ByteBuf, SpellFx> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeLong(f.id); buf.writeInt(f.color); buf.writeByte(f.form); buf.writeBoolean(f.handheld);
            buf.writeLong(f.caster.getMostSignificantBits()); buf.writeLong(f.caster.getLeastSignificantBits());
            buf.writeDouble(f.ox); buf.writeDouble(f.oy); buf.writeDouble(f.oz);
            buf.writeFloat(f.nx); buf.writeFloat(f.ny); buf.writeFloat(f.nz);
            buf.writeFloat(f.dx); buf.writeFloat(f.dy); buf.writeFloat(f.dz);
            buf.writeFloat(f.radius); buf.writeFloat(f.length); buf.writeFloat(f.width);
            buf.writeInt(f.ticksLeft); buf.writeInt(f.duration); buf.writeInt(f.mods); buf.writeByte(f.stream);
        }, buf -> new SpellFx(buf.readLong(), buf.readInt(), buf.readByte(), buf.readBoolean(), new UUID(buf.readLong(), buf.readLong()),
                buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readInt(), buf.readInt(), buf.readInt(), buf.readByte()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record BirdFx(long spell, int bird, int color, float x, float y, float z, float vx, float vy, float vz, int age, int life)
            implements CustomPacketPayload {
        public static final Type<BirdFx> TYPE = typeOf("bird_fx");
        public static final StreamCodec<ByteBuf, BirdFx> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeLong(f.spell); buf.writeInt(f.bird); buf.writeInt(f.color);
            buf.writeFloat(f.x); buf.writeFloat(f.y); buf.writeFloat(f.z);
            buf.writeFloat(f.vx); buf.writeFloat(f.vy); buf.writeFloat(f.vz);
            buf.writeInt(f.age); buf.writeInt(f.life);
        }, buf -> new BirdFx(buf.readLong(), buf.readInt(), buf.readInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readInt(), buf.readInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record PennantFx(int caster, int target, float x, float y, float z, int hold) implements CustomPacketPayload {
        public static final Type<PennantFx> TYPE = typeOf("pennant_fx");
        public static final StreamCodec<ByteBuf, PennantFx> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeInt(f.caster); buf.writeInt(f.target);
            buf.writeFloat(f.x); buf.writeFloat(f.y); buf.writeFloat(f.z); buf.writeInt(f.hold);
        }, buf -> new PennantFx(buf.readInt(), buf.readInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The knights' binding holds this player for so many more ticks (0 lets them go): no eating or drinking. */
    public record KnightBound(int ticks) implements CustomPacketPayload {
        public static final Type<KnightBound> TYPE = typeOf("knight_bound");
        public static final StreamCodec<ByteBuf, KnightBound> CODEC = StreamCodec.of((buf, f) -> buf.writeInt(f.ticks),
                buf -> new KnightBound(buf.readInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * The rite of forgetting plays as a scene: {@code victim} and the knights ({@code knight} with the seal, the pennant
     * knights {@code pennantL} and {@code pennantR}, 0 where there is none to hand) rise {@code rise} blocks over
     * (x, y, z), the knight on the side {@code yaw} faces from her. Each client plays it from when this arrives.
     */
    public record RiteScene(int victim, int knight, int pennantL, int pennantR, float x, float y, float z, float yaw, float rise)
            implements CustomPacketPayload {
        public static final Type<RiteScene> TYPE = typeOf("rite_scene");
        public static final StreamCodec<ByteBuf, RiteScene> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeInt(f.victim); buf.writeInt(f.knight); buf.writeInt(f.pennantL); buf.writeInt(f.pennantR);
            buf.writeFloat(f.x); buf.writeFloat(f.y); buf.writeFloat(f.z); buf.writeFloat(f.yaw); buf.writeFloat(f.rise);
        }, buf -> new RiteScene(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The knights' rite of forgetting, with no scene, has taken this player: their screen is rubbed out to white and comes back. */
    public record RiteFade() implements CustomPacketPayload {
        public static final Type<RiteFade> TYPE = typeOf("rite_fade");
        public static final StreamCodec<ByteBuf, RiteFade> CODEC = StreamCodec.unit(new RiteFade());

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record TracePin(boolean pinned, SurfacePlane plane, double u, double v, double turn, double scale) implements CustomPacketPayload {
        public static final Type<TracePin> TYPE = typeOf("trace_pin");
        public static final StreamCodec<ByteBuf, TracePin> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeBoolean(f.pinned);
            SurfacePlane.STREAM_CODEC.encode(buf, f.plane);
            buf.writeDouble(f.u); buf.writeDouble(f.v); buf.writeDouble(f.turn); buf.writeDouble(f.scale);
        }, buf -> new TracePin(buf.readBoolean(), SurfacePlane.STREAM_CODEC.decode(buf), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** What a player has learned: the imagined ring, and how many blocks they have soared on enchanted shoes. */
    public record Techniques(boolean imaginedRing, double windHabit) implements CustomPacketPayload {
        public static final Type<Techniques> TYPE = typeOf("techniques");
        public static final StreamCodec<ByteBuf, Techniques> CODEC = StreamCodec.of((buf, t) -> {
            buf.writeBoolean(t.imaginedRing); buf.writeDouble(t.windHabit);
        }, buf -> new Techniques(buf.readBoolean(), buf.readDouble()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record StarShower(long start, int duration, long seed) implements CustomPacketPayload {
        public static final Type<StarShower> TYPE = typeOf("star_shower");
        public static final StreamCodec<ByteBuf, StarShower> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeLong(f.start); buf.writeInt(f.duration); buf.writeLong(f.seed);
        }, buf -> new StarShower(buf.readLong(), buf.readInt(), buf.readLong()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The shafts of light in the labyrinth the receiver is in: where each comes down, where it comes from, how broad it is there and how strong. */
    public record LabyrinthLight(List<float[]> shafts) implements CustomPacketPayload {
        public static final Type<LabyrinthLight> TYPE = typeOf("labyrinth_light");
        public static final StreamCodec<ByteBuf, LabyrinthLight> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeByte(f.shafts.size());
            for (float[] s : f.shafts) for (int i = 0; i < 9; i++) buf.writeFloat(s[i]);
        }, buf -> {
            int n = buf.readUnsignedByte();
            List<float[]> out = new java.util.ArrayList<>(n);
            for (int k = 0; k < n; k++) {
                float[] s = new float[9];
                for (int i = 0; i < 9; i++) s[i] = buf.readFloat();
                out.add(s);
            }
            return new LabyrinthLight(out);
        });

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Every window of the receiver's dimension, and the far ends of those that look somewhere she cannot see. */
    public record WindowwaySync(List<PortalFrame> frames, List<FarFrame> far) implements CustomPacketPayload {
        public static final Type<WindowwaySync> TYPE = typeOf("windowway_sync");
        public static final StreamCodec<ByteBuf, WindowwaySync> CODEC = StreamCodec.composite(
                PortalFrame.CODEC.apply(ByteBufCodecs.list(8192)), WindowwaySync::frames,
                FarFrame.CODEC.apply(ByteBufCodecs.list(8192)), WindowwaySync::far,
                WindowwaySync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Window {@code id} turned to look at {@code link}, {@code age} ticks ago; {@code far} is where that is when it is
     * not among the receiver's windows. Sent to those near the window only.
     */
    public record WindowwayLink(long id, long link, int flags, Optional<FarFrame> far, int age) implements CustomPacketPayload {
        public static final Type<WindowwayLink> TYPE = typeOf("windowway_link");
        public static final StreamCodec<ByteBuf, WindowwayLink> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, WindowwayLink::id,
                ByteBufCodecs.VAR_LONG, WindowwayLink::link,
                ByteBufCodecs.VAR_INT, WindowwayLink::flags,
                ByteBufCodecs.optional(FarFrame.CODEC), WindowwayLink::far,
                ByteBufCodecs.VAR_INT, WindowwayLink::age,
                WindowwayLink::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Entity {@code entity} went through window {@code from} and came out of {@code to}, both in the receiver's level.
     * Sent to those who may see it before its new place reaches them, so their clients carry it across the pair.
     */
    public record WindowwayCarried(int entity, long from, long to) implements CustomPacketPayload {
        public static final Type<WindowwayCarried> TYPE = typeOf("windowway_carried");
        public static final StreamCodec<ByteBuf, WindowwayCarried> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, WindowwayCarried::entity,
                ByteBufCodecs.VAR_LONG, WindowwayCarried::from,
                ByteBufCodecs.VAR_LONG, WindowwayCarried::to,
                WindowwayCarried::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Window {@code id} would not take {@code who} (an entity's id, or -1): its picture flickers and dims for a moment;
     * {@code quiet} when she had only asked ahead and is not at the window yet, which nobody is shown.
     */
    public record WindowwayRefuse(long id, int who, boolean quiet) implements CustomPacketPayload {
        public static final Type<WindowwayRefuse> TYPE = typeOf("windowway_refuse");
        public static final StreamCodec<ByteBuf, WindowwayRefuse> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, WindowwayRefuse::id, ByteBufCodecs.INT, WindowwayRefuse::who,
                ByteBufCodecs.BOOL, WindowwayRefuse::quiet, WindowwayRefuse::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A player went through window {@code id} while, on her screen, it looked at {@code expectedLink}. */
    /** A client went through window {@code id} looking at {@code expectedLink}; {@code carried} if it set its player down on the far side itself. */
    /** A vector that may be missing, written as three doubles with NaN for none. */
    static final StreamCodec<ByteBuf, Optional<Vec3>> MAYBE_VEC = new StreamCodec<>() {
        @Override
        public Optional<Vec3> decode(ByteBuf buf) {
            double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
            return Double.isNaN(x) || Double.isNaN(y) || Double.isNaN(z) ? Optional.empty() : Optional.of(new Vec3(x, y, z));
        }

        @Override
        public void encode(ByteBuf buf, Optional<Vec3> v) {
            buf.writeDouble(v.map(a -> a.x).orElse(Double.NaN));
            buf.writeDouble(v.map(a -> a.y).orElse(Double.NaN));
            buf.writeDouble(v.map(a -> a.z).orElse(Double.NaN));
        }
    };

    /**
     * A client saw its player go through a window. {@code carried}: it stepped her through itself, carrying her middle
     * {@code from} across and setting her feet at {@code feet}; {@code vel} is her speed as she went in. {@code ahead}:
     * she is only about to go in, and the server is asked early so its answer comes in time.
     */
    public record PortalCross(long id, long expectedLink, boolean carried, boolean ahead, Optional<Vec3> from, Optional<Vec3> vel, Optional<Vec3> feet)
            implements CustomPacketPayload {
        public static final Type<PortalCross> TYPE = typeOf("portal_cross");
        public static final StreamCodec<ByteBuf, PortalCross> CODEC = StreamCodec.of((buf, p) -> {
            ByteBufCodecs.VAR_LONG.encode(buf, p.id);
            ByteBufCodecs.VAR_LONG.encode(buf, p.expectedLink);
            buf.writeBoolean(p.carried);
            buf.writeBoolean(p.ahead);
            MAYBE_VEC.encode(buf, p.from);
            MAYBE_VEC.encode(buf, p.vel);
            MAYBE_VEC.encode(buf, p.feet);
        }, buf -> new PortalCross(ByteBufCodecs.VAR_LONG.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf), buf.readBoolean(), buf.readBoolean(),
                MAYBE_VEC.decode(buf), MAYBE_VEC.decode(buf), MAYBE_VEC.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * A part of the far-view snapshot of window {@code window}'s far side (see {@code FarView}): sections of the blocks
     * round the window {@code farFrame}, deflated. {@code reset} starts a new snapshot ({@code generation}); later parts
     * of the same generation add sections to it or replace them.
     */
    public record FarViewData(long window, long farFrame, int generation, boolean reset, byte[] data) implements CustomPacketPayload {
        public static final int MAX_BYTES = 1 << 20;
        public static final Type<FarViewData> TYPE = typeOf("far_view");
        public static final StreamCodec<ByteBuf, FarViewData> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, FarViewData::window, ByteBufCodecs.VAR_LONG, FarViewData::farFrame,
                ByteBufCodecs.VAR_INT, FarViewData::generation, ByteBufCodecs.BOOL, FarViewData::reset,
                ByteBufCodecs.byteArray(MAX_BYTES), FarViewData::data, FarViewData::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Breaking a block on the far side of window {@code window}, seen leading to {@code farFrame}, that this client has
     * only as a snapshot (see {@code FarHands}): her first blow, her client's word that it broke, or her letting go.
     */
    public record FarBreak(long window, long farFrame, byte action, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction face)
            implements CustomPacketPayload {
        public static final Type<FarBreak> TYPE = typeOf("far_break");
        public static final StreamCodec<ByteBuf, FarBreak> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, FarBreak::window, ByteBufCodecs.VAR_LONG, FarBreak::farFrame, ByteBufCodecs.BYTE, FarBreak::action,
                net.minecraft.core.BlockPos.STREAM_CODEC, FarBreak::pos, net.minecraft.core.Direction.STREAM_CODEC, FarBreak::face, FarBreak::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Using what she holds on a block on the far side of window {@code window} that this client has only as a snapshot. */
    public record FarUse(long window, long farFrame, net.minecraft.world.phys.BlockHitResult hit) implements CustomPacketPayload {
        public static final Type<FarUse> TYPE = typeOf("far_use");
        public static final StreamCodec<ByteBuf, FarUse> CODEC = new StreamCodec<>() {
            @Override
            public FarUse decode(ByteBuf buf) {
                long window = ByteBufCodecs.VAR_LONG.decode(buf), farFrame = ByteBufCodecs.VAR_LONG.decode(buf);
                return new FarUse(window, farFrame, new net.minecraft.network.FriendlyByteBuf(buf).readBlockHitResult());
            }

            @Override
            public void encode(ByteBuf buf, FarUse p) {
                ByteBufCodecs.VAR_LONG.encode(buf, p.window);
                ByteBufCodecs.VAR_LONG.encode(buf, p.farFrame);
                new net.minecraft.network.FriendlyByteBuf(buf).writeBlockHitResult(p.hit);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The far-view snapshot of a window is no longer kept up: its player went away from it, or it looks elsewhere. */
    public record FarViewDrop(long window) implements CustomPacketPayload {
        public static final Type<FarViewDrop> TYPE = typeOf("far_view_drop");
        public static final StreamCodec<ByteBuf, FarViewDrop> CODEC = ByteBufCodecs.VAR_LONG.map(FarViewDrop::new, FarViewDrop::window);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Where the window {@code frame}, on a ship under way that this client does not have, is seen now; sent every tick it moves. */
    public record WindowwayDrift(long frame, PortalFrame.Place at) implements CustomPacketPayload {
        public static final Type<WindowwayDrift> TYPE = typeOf("windowway_drift");
        public static final StreamCodec<ByteBuf, WindowwayDrift> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, WindowwayDrift::frame, PortalFrame.Place.CODEC, WindowwayDrift::at, WindowwayDrift::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record BootsJoin() implements CustomPacketPayload {
        public static final Type<BootsJoin> TYPE = typeOf("boots_join");
        public static final StreamCodec<ByteBuf, BootsJoin> CODEC = StreamCodec.unit(new BootsJoin());

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A witch's shoes threw a puff of air (0 takeoff out of a fall, 1 lift-off, 2 landing), for those watching. */
    public record FlightPuff(byte kind) implements CustomPacketPayload {
        public static final Type<FlightPuff> TYPE = typeOf("flight_puff");
        public static final StreamCodec<ByteBuf, FlightPuff> CODEC = ByteBufCodecs.BYTE.map(FlightPuff::new, FlightPuff::kind);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Another witch's {@link FlightPuff}, where the server has her. */
    public record FlightPuffFx(int entity, byte kind, double x, double y, double z) implements CustomPacketPayload {
        public static final Type<FlightPuffFx> TYPE = typeOf("flight_puff_fx");
        public static final StreamCodec<ByteBuf, FlightPuffFx> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeInt(f.entity); buf.writeByte(f.kind); buf.writeDouble(f.x); buf.writeDouble(f.y); buf.writeDouble(f.z);
        }, buf -> new FlightPuffFx(buf.readInt(), buf.readByte(), buf.readDouble(), buf.readDouble(), buf.readDouble()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record ResetGlyphs() implements CustomPacketPayload {
        public static final Type<ResetGlyphs> TYPE = typeOf("reset_glyphs");
        public static final StreamCodec<ByteBuf, ResetGlyphs> CODEC = StreamCodec.unit(new ResetGlyphs());

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record BadApple(SurfacePlane plane, double u, double v, float radius, float up, long[] ids) implements CustomPacketPayload {
        public static final Type<BadApple> TYPE = typeOf("bad_apple");
        public static final StreamCodec<ByteBuf, BadApple> CODEC = StreamCodec.of((buf, f) -> {
            SurfacePlane.STREAM_CODEC.encode(buf, f.plane);
            buf.writeDouble(f.u); buf.writeDouble(f.v); buf.writeFloat(f.radius); buf.writeFloat(f.up);
            LONGS.encode(buf, f.ids);
        }, buf -> new BadApple(SurfacePlane.STREAM_CODEC.decode(buf), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(), LONGS.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A Bad Apple show wiped away: every client stops the show on {@code plane} centred at (u, v). */
    public record BadAppleStop(SurfacePlane plane, double u, double v) implements CustomPacketPayload {
        public static final Type<BadAppleStop> TYPE = typeOf("bad_apple_stop");
        public static final StreamCodec<ByteBuf, BadAppleStop> CODEC = StreamCodec.of((buf, f) -> {
            SurfacePlane.STREAM_CODEC.encode(buf, f.plane);
            buf.writeDouble(f.u); buf.writeDouble(f.v);
        }, buf -> new BadAppleStop(SurfacePlane.STREAM_CODEC.decode(buf), buf.readDouble(), buf.readDouble()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
