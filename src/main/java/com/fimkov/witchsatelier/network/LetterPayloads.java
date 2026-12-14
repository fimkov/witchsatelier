package com.fimkov.witchsatelier.network;

import com.fimkov.witchsatelier.item.artifact.FluttergramItem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;

import java.util.List;
import java.util.function.Consumer;

/** The fluttergram's letter screen: the seal pressed, with whom it is for and which satchel slots go in; and the reply. */
public final class LetterPayloads {
    private LetterPayloads() {}

    /** Set by the client: shows the server's reply on the open letter screen. */
    public static Consumer<Reply> clientReply = r -> {};

    public record Send(InteractionHand hand, String to, List<Integer> slots) implements CustomPacketPayload {
        public static final Type<Send> TYPE = Payloads.typeOf("fluttergram_send");
        public static final StreamCodec<ByteBuf, Send> CODEC = StreamCodec.composite(
                Payloads.HAND, Send::hand,
                ByteBufCodecs.stringUtf8(64), Send::to,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(8)), Send::slots,
                Send::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Reply(boolean sent, String key, String arg) implements CustomPacketPayload {
        public static final Type<Reply> TYPE = Payloads.typeOf("fluttergram_reply");
        public static final StreamCodec<ByteBuf, Reply> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Reply::sent,
                ByteBufCodecs.stringUtf8(128), Reply::key,
                ByteBufCodecs.stringUtf8(64), Reply::arg,
                Reply::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    static void handle(Send p, net.minecraft.server.level.ServerPlayer sp) {
        FluttergramItem.Outcome o = FluttergramItem.sendFromScreen(sp, p.hand(), p.to(), p.slots());
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp, new Reply(o.sent(), o.key(), o.arg()));
    }
}
