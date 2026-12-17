package com.fimkov.witchsatelier.network;

import com.fimkov.witchsatelier.entity.StrangerEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.Consumer;

/** The Stranger offers the book to one visitor. Only that visitor may answer the live offer. */
public final class StrangerPayloads {
    public static final byte CLOSE = 0, TAKE = 1, REFUSE = 2;
    public static Consumer<Offer> client;

    private StrangerPayloads() {}

    public record Offer(int entity, long token, boolean open) implements CustomPacketPayload {
        public static final Type<Offer> TYPE = Payloads.typeOf("stranger_offer");
        public static final StreamCodec<ByteBuf, Offer> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Offer::entity, ByteBufCodecs.VAR_LONG, Offer::token,
                ByteBufCodecs.BOOL, Offer::open, Offer::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Answer(int entity, long token, byte choice) implements CustomPacketPayload {
        public static final Type<Answer> TYPE = Payloads.typeOf("stranger_answer");
        public static final StreamCodec<ByteBuf, Answer> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Answer::entity, ByteBufCodecs.VAR_LONG, Answer::token,
                ByteBufCodecs.BYTE, Answer::choice, Answer::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    static void register(PayloadRegistrar registrar) {
        registrar.playToClient(Offer.TYPE, Offer.CODEC, (offer, context) -> {
            if (client != null) client.accept(offer);
        });
        registrar.playToServer(Answer.TYPE, Answer.CODEC, (answer, context) -> {
            if (context.player() instanceof ServerPlayer player
                    && player.serverLevel().getEntity(answer.entity()) instanceof StrangerEntity stranger) {
                stranger.answerOffer(player, answer.token(), answer.choice());
            }
        });
    }
}
