package com.fimkov.witchsatelier.network;

import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.Passages;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** The way into the labyrinth and out of it ({@link Passages}), as the clients are told of it. */
public final class LabyrinthPayloads {
    private LabyrinthPayloads() {}

    /** Set by the client. */
    public static Consumer<Arch> arch = p -> {};
    public static Consumer<Gates> gates = p -> {};
    public static Runnable veil = () -> {}, over = () -> {};
    public static Consumer<Fall> fall = p -> {};
    public static IntConsumer moment = t -> {};
    public static Consumer<Lies> lies = p -> {};
    public static Consumer<Rubble> rubble = p -> {};

    /**
     * A passage on a wall: the middle of its sill, the way the wall faces, how many ticks ago it began to be drawn, in how many
     * it shuts (below 0 once it is shutting). Told again and again while it stands.
     */
    public record Arch(long id, Vec3 foot, Direction face, int age, int left) implements CustomPacketPayload {
        public static final Type<Arch> TYPE = Payloads.typeOf("labyrinth_arch");
        public static final StreamCodec<ByteBuf, Arch> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeLong(f.id);
            buf.writeDouble(f.foot.x);
            buf.writeDouble(f.foot.y);
            buf.writeDouble(f.foot.z);
            buf.writeByte(f.face.get3DDataValue());
            buf.writeInt(f.age);
            buf.writeInt(f.left);
        }, buf -> new Arch(buf.readLong(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), Direction.from3DDataValue(buf.readByte()), buf.readInt(), buf.readInt()));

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

    /** The labyrinth of that corner comes down, since so many ticks; whom he will come to, or null; and what stands in it to fall. */
    public record Fall(BlockPos corner, int age, UUID chosen, LabyrinthPlan.Face face, List<LabyrinthPlan.Box> boxes, List<LabyrinthPlan.Post> posts) implements CustomPacketPayload {
        public static final Type<Fall> TYPE = Payloads.typeOf("labyrinth_fall");
        public static final StreamCodec<ByteBuf, Fall> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeLong(f.corner.asLong());
            buf.writeInt(f.age);
            uuid(buf, f.chosen);
            for (int k : new int[]{f.face.x(), f.face.y(), f.face.z(), f.face.side(), f.face.wide(), f.face.high()}) buf.writeShort(k);
            buf.writeShort(f.boxes.size());
            for (LabyrinthPlan.Box b : f.boxes) for (int k : new int[]{b.x0(), b.z0(), b.x1(), b.z1(), b.floor(), b.roof(), b.tower()}) buf.writeShort(k);
            buf.writeShort(f.posts.size());
            for (LabyrinthPlan.Post p : f.posts) {
                for (float k : new float[]{p.x(), p.z(), p.leanX(), p.leanZ(), p.thick()}) buf.writeFloat(k);
                buf.writeShort(p.from());
                buf.writeShort(p.square());
            }
        }, buf -> {
            BlockPos corner = BlockPos.of(buf.readLong());
            int age = buf.readInt();
            UUID chosen = uuid(buf);
            LabyrinthPlan.Face face = new LabyrinthPlan.Face(buf.readShort(), buf.readShort(), buf.readShort(), buf.readShort(), buf.readShort(), buf.readShort());
            List<LabyrinthPlan.Box> boxes = new ArrayList<>();
            for (int n = buf.readUnsignedShort(); n > 0; n--) boxes.add(new LabyrinthPlan.Box(buf.readShort(), buf.readShort(), buf.readShort(), buf.readShort(), buf.readShort(), buf.readShort(), buf.readShort()));
            List<LabyrinthPlan.Post> posts = new ArrayList<>();
            for (int n = buf.readUnsignedShort(); n > 0; n--) {
                float x = buf.readFloat(), z = buf.readFloat(), leanX = buf.readFloat(), leanZ = buf.readFloat(), thick = buf.readFloat();
                posts.add(new LabyrinthPlan.Post(x, z, buf.readShort(), leanX, leanZ, thick, buf.readShort()));
            }
            return new Fall(corner, age, chosen, face, boxes, posts);
        });

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Blocks that have just given way under the dragon, for the client to throw about: from where they were struck, and which way. */
    public record Rubble(Vec3 at, Vec3 push, List<BlockPos> blocks, List<Integer> states) implements CustomPacketPayload {
        public static final Type<Rubble> TYPE = Payloads.typeOf("dragon_rubble");
        public static final StreamCodec<ByteBuf, Rubble> CODEC = StreamCodec.of((buf, f) -> {
            for (Vec3 v : new Vec3[]{f.at, f.push}) {
                buf.writeDouble(v.x);
                buf.writeDouble(v.y);
                buf.writeDouble(v.z);
            }
            buf.writeShort(f.blocks.size());
            for (int i = 0; i < f.blocks.size(); i++) {
                buf.writeLong(f.blocks.get(i).asLong());
                VarInt.write(buf, f.states.get(i));
            }
        }, buf -> {
            Vec3 at = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), push = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
            List<BlockPos> blocks = new ArrayList<>();
            List<Integer> states = new ArrayList<>();
            for (int n = buf.readUnsignedShort(); n > 0; n--) {
                blocks.add(BlockPos.of(buf.readLong()));
                states.add(VarInt.read(buf));
            }
            return new Rubble(at, push, blocks, states);
        });

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private static void uuid(ByteBuf buf, UUID id) {
        buf.writeLong(id == null ? 0 : id.getMostSignificantBits());
        buf.writeLong(id == null ? 0 : id.getLeastSignificantBits());
    }

    private static UUID uuid(ByteBuf buf) {
        long a = buf.readLong(), b = buf.readLong();
        return a == 0 && b == 0 ? null : new UUID(a, b);
    }

    /** How far the end has come on the server, told once a second: neither side waits for the other if one of them is slow. */
    public record Moment(int age) implements CustomPacketPayload {
        public static final Type<Moment> TYPE = Payloads.typeOf("labyrinth_moment");
        public static final StreamCodec<ByteBuf, Moment> CODEC = ByteBufCodecs.VAR_INT.map(Moment::new, Moment::age);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** What was drawn of the end is over: she is on her way home. */
    public record Over() implements CustomPacketPayload {
        public static final Type<Over> TYPE = Payloads.typeOf("labyrinth_over");
        public static final StreamCodec<ByteBuf, Over> CODEC = StreamCodec.unit(new Over());

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** She to whom he came has seen enough of it. */
    public record Hurry() implements CustomPacketPayload {
        public static final Type<Hurry> TYPE = Payloads.typeOf("labyrinth_hurry");
        public static final StreamCodec<ByteBuf, Hurry> CODEC = StreamCodec.unit(new Hurry());

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Somebody lies senseless, for so many ticks, or gets up since so many (below 0: not yet). Both below 0: she no longer does. */
    public record Lies(UUID who, int age, int woke) implements CustomPacketPayload {
        public static final Type<Lies> TYPE = Payloads.typeOf("labyrinth_lies");
        public static final StreamCodec<ByteBuf, Lies> CODEC = StreamCodec.of((buf, f) -> {
            uuid(buf, f.who);
            buf.writeInt(f.age);
            buf.writeInt(f.woke);
        }, buf -> new Lies(uuid(buf), buf.readInt(), buf.readInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    static void register(PayloadRegistrar r) {
        r.playToClient(Fall.TYPE, Fall.CODEC, (p, ctx) -> fall.accept(p));
        r.playToClient(Moment.TYPE, Moment.CODEC, (p, ctx) -> moment.accept(p.age()));
        r.playToClient(Over.TYPE, Over.CODEC, (p, ctx) -> over.run());
        r.playToClient(Lies.TYPE, Lies.CODEC, (p, ctx) -> lies.accept(p));
        r.playToServer(Hurry.TYPE, Hurry.CODEC, (p, ctx) -> { if (ctx.player() instanceof ServerPlayer sp) LabyrinthEnd.hurry(sp); });
        r.playToClient(Arch.TYPE, Arch.CODEC, (p, ctx) -> arch.accept(p));
        r.playToClient(Veil.TYPE, Veil.CODEC, (p, ctx) -> veil.run());
        r.playToClient(Gates.TYPE, Gates.CODEC, (p, ctx) -> gates.accept(p));
        r.playToClient(Rubble.TYPE, Rubble.CODEC, (p, ctx) -> rubble.accept(p));
        r.playToServer(Push.TYPE, Push.CODEC, (p, ctx) -> { if (ctx.player() instanceof ServerPlayer sp) Passages.push(sp, p.id()); });
    }
}
