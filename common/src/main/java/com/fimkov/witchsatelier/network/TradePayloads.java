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

/** Buying at the stalls of Kalhn ({@link TownTrades}). */
public final class TradePayloads {
    private TradePayloads() {}

    /** Set by the client. */
    public static Consumer<Open> opened;
    public static Consumer<Sold> sold;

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

    /** Whether it was sold, and how often it has been today. */
    public record Sold(int trader, int index, int uses, boolean ok) implements CustomPacketPayload {
        public static final Type<Sold> TYPE = Payloads.typeOf("trade_sold");
        public static final StreamCodec<RegistryFriendlyByteBuf, Sold> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeVarInt(f.trader);
            buf.writeByte(f.index);
            buf.writeVarInt(f.uses);
            buf.writeBoolean(f.ok);
        }, buf -> new Sold(buf.readVarInt(), buf.readByte(), buf.readVarInt(), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    static void register(Channel r) {
        r.playToClient(Open.TYPE, Open.CODEC, (p, ctx) -> { if (opened != null) opened.accept(p); });
        r.playToClient(Sold.TYPE, Sold.CODEC, (p, ctx) -> { if (sold != null) sold.accept(p); });
        r.playToServer(Buy.TYPE, Buy.CODEC, (p, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            if (p.index() >= 0) TownTrades.buy(sp, p.trader(), p.index());
            else if (sp.level().getEntity(p.trader()) instanceof TownWitchEntity e) e.leave(sp);
        });
    }
}
