package com.fimkov.witchsatelier.network;

import com.fimkov.witchsatelier.world.labyrinth.Passages;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The way into the labyrinth and out of it ({@link Passages}), as the clients are told of it. */
public final class LabyrinthPayloads {
    private LabyrinthPayloads() {}

    /** Set by the client. */
    public static Consumer<Arch> arch = p -> {};
    public static Consumer<Gates> gates = p -> {};
    public static Runnable veil = () -> {};

    /**
     * A passage on a wall: the middle of its sill, the way the wall faces, how many ticks ago it began to be drawn, in how many
     * it shuts (below 0 once it is shutting), and how long ago he ran in (-1 if he did not). Told again and again while it stands.
     */
    public record Arch(long id, Vec3 foot, Direction face, int age, int left, int ran) implements CustomPacketPayload {
        public static final Type<Arch> TYPE = Payloads.typeOf("labyrinth_arch");
        public static final StreamCodec<ByteBuf, Arch> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeLong(f.id);
            buf.writeDouble(f.foot.x);
            buf.writeDouble(f.foot.y);
            buf.writeDouble(f.foot.z);
            buf.writeByte(f.face.get3DDataValue());
            buf.writeInt(f.age);
            buf.writeInt(f.left);
            buf.writeInt(f.ran);
        }, buf -> new Arch(buf.readLong(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), Direction.from3DDataValue(buf.readByte()), buf.readInt(), buf.readInt(), buf.readInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** She walks on against the wall inside an open passage. */
    public record Push(long id) implements CustomPacketPayload {
        public static final Type<Push> TYPE = Payloads.typeOf("labyrinth_push");
        public static final StreamCodec<ByteBuf, Push> CODEC = StreamCodec.of((buf, f) -> buf.writeLong(f.id), buf -> new Push(buf.readLong()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** She is on her way through: dark before her eyes until the place she comes to is there. */
    public record Veil() implements CustomPacketPayload {
        public static final Type<Veil> TYPE = Payloads.typeOf("labyrinth_veil");
        public static final StreamCodec<ByteBuf, Veil> CODEC = StreamCodec.unit(new Veil());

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
        r.playToClient(Arch.TYPE, Arch.CODEC, (p, ctx) -> arch.accept(p));
        r.playToClient(Veil.TYPE, Veil.CODEC, (p, ctx) -> veil.run());
        r.playToClient(Gates.TYPE, Gates.CODEC, (p, ctx) -> gates.accept(p));
        r.playToServer(Push.TYPE, Push.CODEC, (p, ctx) -> { if (ctx.player() instanceof ServerPlayer sp) Passages.push(sp, p.id()); });
    }
}
