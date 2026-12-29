package com.fimkov.witchsatelier.network;

import com.fimkov.witchsatelier.entity.Recruitment;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.Consumer;

/** The Brimhat's asking ({@link Recruitment}): the stage, to the caught witch's client, and her answer back. */
public final class RecruitPayloads {
    private RecruitPayloads() {}

    /** Set by the client: plays the scene. */
    public static Consumer<Stage> client;

    /** Her scene with Brimhat {@code brimhat} is at {@code stage} ({@link Recruitment#ASK} and on) from now. */
    public record Stage(int brimhat, int stage) implements CustomPacketPayload {
        public static final Type<Stage> TYPE = Payloads.typeOf("recruit_stage");
        public static final StreamCodec<ByteBuf, Stage> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeInt(f.brimhat);
            buf.writeByte(f.stage);
        }, buf -> new Stage(buf.readInt(), buf.readByte()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Her answer to the asking: yes or no. */
    public record Answer(boolean yes) implements CustomPacketPayload {
        public static final Type<Answer> TYPE = Payloads.typeOf("recruit_answer");
        public static final StreamCodec<ByteBuf, Answer> CODEC = StreamCodec.of((buf, f) -> buf.writeBoolean(f.yes), buf -> new Answer(buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    static void register(PayloadRegistrar r) {
        r.playToClient(Stage.TYPE, Stage.CODEC, (p, ctx) -> { if (client != null) client.accept(p); });
        r.playToServer(Answer.TYPE, Answer.CODEC, (p, ctx) -> { if (ctx.player() instanceof ServerPlayer sp) Recruitment.answer(sp, p.yes()); });
    }
}
