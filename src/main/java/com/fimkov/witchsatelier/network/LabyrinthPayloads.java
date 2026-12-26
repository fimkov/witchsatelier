package com.fimkov.witchsatelier.network;

import com.fimkov.witchsatelier.world.labyrinth.Mists;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The way into the labyrinth and out of it ({@link Mists}), as the clients are told of it. */
public final class LabyrinthPayloads {
    private LabyrinthPayloads() {}

    /** Set by the client. */
    public static Consumer<Mist> mist = p -> {};
    public static Consumer<Bank> bank = p -> {};
    public static Consumer<Gates> gates = p -> {};
    /** Told how far it is free before her over there, as a way of that length; none if that is not known. */
    public static Consumer<Vec3> cross = p -> {}, astray = p -> {};
    public static Runnable soon = () -> {};

    /** How thick the mist about her is that comes up while she runs after him, 0 to 1. */
    public record Mist(float thick) implements CustomPacketPayload {
        public static final Type<Mist> TYPE = Payloads.typeOf("labyrinth_mist");
        public static final StreamCodec<ByteBuf, Mist> CODEC = StreamCodec.of((buf, f) -> buf.writeFloat(f.thick), buf -> new Mist(buf.readFloat()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A bank of mist that leads home, told again and again while it is there. */
    public record Bank(long id, Vec3 at) implements CustomPacketPayload {
        public static final Type<Bank> TYPE = Payloads.typeOf("labyrinth_bank");
        public static final StreamCodec<ByteBuf, Bank> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeLong(f.id);
            buf.writeDouble(f.at.x);
            buf.writeDouble(f.at.y);
            buf.writeDouble(f.at.z);
        }, buf -> new Bank(buf.readLong(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble())));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private static void way(ByteBuf buf, Vec3 way) {
        buf.writeFloat((float) way.x);
        buf.writeFloat((float) way.z);
    }

    private static Vec3 way(ByteBuf buf) {
        return new Vec3(buf.readFloat(), 0, buf.readFloat());
    }

    /** In the thick of the mist she is about to be set down in another world, and is to notice nothing of it. */
    public record Cross(Vec3 free) implements CustomPacketPayload {
        public static final Type<Cross> TYPE = Payloads.typeOf("labyrinth_cross");
        public static final StreamCodec<ByteBuf, Cross> CODEC = StreamCodec.of((buf, f) -> way(buf, f.free), buf -> new Cross(way(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** In the mist of a window that leads nowhere she is about to be set down in another street of the same city. */
    public record Astray(Vec3 free) implements CustomPacketPayload {
        public static final Type<Astray> TYPE = Payloads.typeOf("labyrinth_astray");
        public static final StreamCodec<ByteBuf, Astray> CODEC = StreamCodec.of((buf, f) -> way(buf, f.free), buf -> new Astray(way(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** She may be led into the labyrinth before long: what takes time to be made ready for that is best done now. */
    public record Soon() implements CustomPacketPayload {
        public static final Type<Soon> TYPE = Payloads.typeOf("labyrinth_soon");
        public static final StreamCodec<ByteBuf, Soon> CODEC = StreamCodec.unit(new Soon());

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The gates of the city she is in: of each the middle of its sill, the way it opens (as {@code LabyrinthPlan} counts them), its breadth and height. */
    public record Gates(List<int[]> all) implements CustomPacketPayload {
        public static final Type<Gates> TYPE = Payloads.typeOf("labyrinth_gates");
        public static final StreamCodec<ByteBuf, Gates> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeByte(f.all.size());
            for (int[] g : f.all) for (int k = 0; k < 6; k++) buf.writeInt(g[k]);
        }, buf -> {
            List<int[]> out = new ArrayList<>();
            for (int n = buf.readUnsignedByte(); n > 0; n--) out.add(new int[]{buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt()});
            return new Gates(out);
        });

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    static void register(PayloadRegistrar r) {
        r.playToClient(Mist.TYPE, Mist.CODEC, (p, ctx) -> mist.accept(p));
        r.playToClient(Bank.TYPE, Bank.CODEC, (p, ctx) -> bank.accept(p));
        r.playToClient(Cross.TYPE, Cross.CODEC, (p, ctx) -> cross.accept(p.free()));
        r.playToClient(Astray.TYPE, Astray.CODEC, (p, ctx) -> astray.accept(p.free()));
        r.playToClient(Soon.TYPE, Soon.CODEC, (p, ctx) -> soon.run());
        r.playToClient(Gates.TYPE, Gates.CODEC, (p, ctx) -> gates.accept(p));
    }
}
