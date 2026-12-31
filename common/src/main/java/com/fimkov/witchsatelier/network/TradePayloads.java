package com.fimkov.witchsatelier.network;

import com.fimkov.witchsatelier.entity.TownTrades;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.platform.Channel;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.function.Consumer;

/** Buying at the stalls of Kalhn ({@link TownTrades}), and what its people say. */
public final class TradePayloads {
    private TradePayloads() {}

    /** Set by the client. */
    public static Consumer<Open> opened;
    public static Consumer<Sold> sold;
    public static Consumer<Said> said;

    /** A trader shows their goods. */
    public record Open(int trader, int kind, MerchantOffers offers) implements CustomPacketPayload {
        public static final Type<Open> TYPE = Payloads.typeOf("trade_open");
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeVarInt(f.trader);
            buf.writeByte(f.kind);
            MerchantOffers.STREAM_CODEC.encode(buf, f.offers);
        }, buf -> new Open(buf.readVarInt(), buf.readByte(), MerchantOffers.STREAM_CODEC.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** One offer asked for; with {@code index} -1 the customer goes. */
    public record Buy(int trader, int index) implements CustomPacketPayload {
        public static final Type<Buy> TYPE = Payloads.typeOf("trade_buy");
        public static final StreamCodec<RegistryFriendlyByteBuf, Buy> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeVarInt(f.trader);
            buf.writeByte(f.index);
        }, buf -> new Buy(buf.readVarInt(), buf.readByte()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Whether it was sold, and how often it has been today; {@code yours} is false for those who only stand by while another buys. */
    public record Sold(int trader, int index, int uses, boolean ok, boolean yours) implements CustomPacketPayload {
        public static final Type<Sold> TYPE = Payloads.typeOf("trade_sold");
        public static final StreamCodec<RegistryFriendlyByteBuf, Sold> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeVarInt(f.trader);
            buf.writeByte(f.index);
            buf.writeVarInt(f.uses);
            buf.writeBoolean(f.ok);
            buf.writeBoolean(f.yours);
        }, buf -> new Sold(buf.readVarInt(), buf.readByte(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** One of them says a line; {@code talk} is the conversation it belongs to, -1 when it is meant for the player. */
    public record Said(int who, String name, String key, int talk) implements CustomPacketPayload {
        public static final Type<Said> TYPE = Payloads.typeOf("town_said");
        public static final StreamCodec<RegistryFriendlyByteBuf, Said> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeVarInt(f.who);
            buf.writeUtf(f.name);
            buf.writeUtf(f.key);
            buf.writeVarInt(f.talk);
        }, buf -> new Said(buf.readVarInt(), buf.readUtf(), buf.readUtf(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    static void register(Channel r) {
        r.playToClient(Said.TYPE, Said.CODEC, (p, ctx) -> { if (said != null) said.accept(p); });
        r.playToClient(Open.TYPE, Open.CODEC, (p, ctx) -> { if (opened != null) opened.accept(p); });
        r.playToClient(Sold.TYPE, Sold.CODEC, (p, ctx) -> { if (sold != null) sold.accept(p); });
        r.playToServer(Buy.TYPE, Buy.CODEC, (p, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            if (p.index() >= 0) TownTrades.buy(sp, p.trader(), p.index());
            else if (sp.level().getEntity(p.trader()) instanceof TownWitchEntity e) e.leave(sp);
        });
    }
}
