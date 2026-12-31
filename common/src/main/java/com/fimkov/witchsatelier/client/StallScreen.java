package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.entity.TownTrades;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.TradePayloads;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * At a stall of Kalhn: under the awning the trader, before them the counter with the goods. A good under the hand rises and
 * turns in the light; bought, it hops into the basket while the emeralds go over to the trader.
 */
public final class StallScreen extends Screen {
    private static final int W = 256, H = 196, TOP = 30, COUNTER = 112, PITCH = 38;
    private static final String[] CLOTH = {"white_wool", "light_blue_terracotta", "blue_terracotta", "red_terracotta", "yellow_terracotta", "green_terracotta", "purple_terracotta", "cyan_terracotta"};
    private static final ResourceLocation POST = tex("stripped_spruce_log"), PLANKS = tex("spruce_planks"), BACK = tex("dark_oak_planks"), WHITE = tex("white_wool"), SLATE = tex("gray_concrete"), RAIL = tex("stripped_dark_oak_log");

    private static ResourceLocation tex(String n) { return ResourceLocation.withDefaultNamespace("textures/block/" + n + ".png"); }

    private final int trader;
    private final List<MerchantOffer> offers;
    private final ResourceLocation cloth;
    /** For each good its rise, the speed of it, and its turn; for each tag how far it has swung and how red it is. */
    private final float[] rise = new float[8], riseV = new float[8], turn = new float[8], swing = new float[8], swingV = new float[8], red = new float[8];
    private final List<Flight> flights = new ArrayList<>();
    private int was = -1;
    private long overSince;
    private float opened, openedV, basket, basketV, lookX, lookY;
    private long last;
    private int x0, y0;
    /** For films: where the hand is, or -1. */
    public float handX = -1, handY;

    /** Something on its way over the counter. */
    private static final class Flight {
        ItemStack what;
        float x0, y0, x1, y1, t, wait, size, high;
        boolean toBasket;
    }

    private StallScreen(TradePayloads.Open o) {
        super(Component.translatable("block.witchsatelier.stall"));
        trader = o.trader();
        offers = o.offers();
        cloth = tex(CLOTH[o.kind() % CLOTH.length]);
    }

    /** Whether this is the one who trades here. */
    boolean of(int who) { return who == trader; }

    public static void open(TradePayloads.Open o) { Minecraft.getInstance().setScreen(new StallScreen(o)); }

    public static void sold(TradePayloads.Sold s) {
        if (Minecraft.getInstance().screen instanceof StallScreen q && q.trader == s.trader() && s.index() >= 0 && s.index() < q.offers.size()) q.answered(s);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
    }

    @Override
    public void removed() {
        Net.toServer(new TradePayloads.Buy(trader, -1));
        super.removed();
    }

    private TownWitchEntity who() { return Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(trader) instanceof TownWitchEntity e ? e : null; }

    @Override
    public void tick() {
        TownWitchEntity e = who();
        if (e == null || !e.trades() || minecraft.player == null || e.distanceToSqr(minecraft.player) > 64) onClose();
    }

    // ------------------------------------------------------------------------------------------------ where things are

    /** The middle of a good on the counter; the seventh is what the stall takes, on its board at the right. */
    private float goodX(int i) { return i < TownTrades.GOODS ? x0 + W / 2f + (i - 2.5f) * PITCH : x0 + W - 39; }

    private float goodY(int i) { return i < TownTrades.GOODS ? y0 + COUNTER + 13 : y0 + 74; }

    private int at(double mx, double my) {
        for (int i = 0; i < offers.size(); i++) {
            if (i < TownTrades.GOODS ? Math.abs(mx - goodX(i)) < PITCH / 2f && my > y0 + COUNTER - 8 && my < y0 + COUNTER + 52 : Math.abs(mx - goodX(i)) < 23 && Math.abs(my - goodY(i) - 2) < 24) return i;
        }
        return -1;
    }

    private float basketX() { return x0 + W - 34; }

    private float basketY() { return y0 + H - 8; }

    private float purseX() { return x0 + 30; }

    // ------------------------------------------------------------------------------------------------ buying

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = at(mx, my);
        if (i < 0 || button != 0) return super.mouseClicked(mx, my, button);
        press(i);
        return true;
    }

    /** Asks for offer {@code i}. */
    public void press(int i) {
        riseV[i] -= 60;
        Net.toServer(new TradePayloads.Buy(trader, i));
    }

    /** Where a good is on the screen, for a film's hand. */
    public float[] spot(int i) { return new float[]{goodX(i), goodY(i)}; }

    private void answered(TradePayloads.Sold s) {
        int i = s.index();
        MerchantOffer o = offers.get(i);
        if (!s.ok()) {
            red[i] = 1;
            swingV[i] += 3.2f;
            sound(SoundEvents.WOOL_HIT, 0.8f, 0.6f);
            return;
        }
        while (o.getUses() < s.uses()) o.increaseUses();
        if (!s.yours()) return;
        swingV[i] -= 2f;
        boolean sells = i < TownTrades.GOODS;
        fly(o.getResult(), goodX(i), goodY(i) - 8, sells ? basketX() : purseX(), sells ? basketY() - 8 : basketY() - 8, 0, 30, 52, true);
        int n = Math.min(5, o.getCostA().getCount());
        for (int k = 0; k < n; k++)
            fly(o.getCostA().copyWithCount(1), sells ? purseX() : basketX(), basketY() - 10, x0 + W / 2f + (k - (n - 1) / 2f) * 7, y0 + COUNTER - 14, 0.05f + 0.07f * k, 15, 34, false);
        sound(SoundEvents.ITEM_PICKUP, 0.8f, 0.4f);
    }

    private void fly(ItemStack what, float x, float y, float tx, float ty, float wait, float size, float high, boolean toBasket) {
        Flight f = new Flight();
        f.what = what.copy(); f.x0 = x; f.y0 = y; f.x1 = tx; f.y1 = ty; f.wait = wait; f.size = size; f.high = high; f.toBasket = toBasket;
        flights.add(f);
    }

    private static void sound(SoundEvent s, float pitch, float volume) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume)); }

    // ------------------------------------------------------------------------------------------------ motion

    private boolean round(int i) { ItemStack s = offers.get(i).getResult(); return Minecraft.getInstance().getItemRenderer().getModel(s, Minecraft.getInstance().level, null, 0).isGui3d(); }

    private void step(float dt, int over) {
        openedV += ((1 - opened) * 130 - openedV * 15) * dt;
        opened += openedV * dt;
        basketV += (-basket * 260 - basketV * 13) * dt;
        basket += basketV * dt;
        for (int i = 0; i < offers.size(); i++) {
            float want = i == over && !offers.get(i).isOutOfStock() ? 9 : 0;
            riseV[i] += ((want - rise[i]) * 190 - riseV[i] * 15) * dt;
            rise[i] += riseV[i] * dt;
            // what has a body goes all the way round, a flat thing only sways
            if (want > 0 && round(i)) turn[i] += 1.5f * dt;
            else if (want > 0) turn[i] += (0.65f * Mth.sin((net.minecraft.Util.getMillis() - overSince) / 420f) - turn[i]) * Math.min(1, 9 * dt);
            else {
                // home by the shorter way
                float full = Mth.TWO_PI, off = turn[i] % full;
                if (off > Mth.PI) off -= full;
                turn[i] = off * (float) Math.exp(-7 * dt);
            }
            swingV[i] += (-swing[i] * 70 - swingV[i] * 4.5f) * dt;
            swing[i] += swingV[i] * dt;
            red[i] = Math.max(0, red[i] - dt * 0.9f);
        }
        for (Flight f : new ArrayList<>(flights)) {
            if (f.wait > 0) { f.wait -= dt; continue; }
            f.t += dt / 0.62f;
            if (f.t >= 1) {
                flights.remove(f);
                if (f.toBasket) { basketV += 46; sound(SoundEvents.BUNDLE_INSERT, 1, 0.8f); } else sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, 0.35f);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the picture

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) { g.fillGradient(0, 0, width, height, 0x90100C0A, 0xC0100C0A); }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        float mx = handX >= 0 ? handX : mouseX, my = handX >= 0 ? handY : mouseY;
        long now = net.minecraft.Util.getMillis();
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1000f);
        last = now;
        int over = at(mx, my);
        if (over != was) { was = over; overSince = now; }
        for (float d = dt; d > 0; d -= 0.01f) step(Math.min(d, 0.01f), over);
        renderBackground(g, mouseX, mouseY, partial);
        PoseStack ps = g.pose();
        ps.pushPose();
        // it all comes up from below, a little past its place and back
        ps.translate(0, (1 - opened) * 70, 0);
        int l = x0 + 6, r = x0 + W - 6, c = y0 + COUNTER;
        // the back of the stall in shade, and the light of its lamp on it
        tile(g, BACK, l, y0 + 14, r, c, 0xFF6E6660);
        g.fillGradient(l, y0 + 14, r, y0 + 60, 0xB0080504, 0x00080504);
        glow(g, x0 + W / 2, y0 + 62);
        shelf(g, l + 8, y0 + 62, 46);
        seller(g, mx, my, over, dt);
        ps.pushPose();
        ps.translate(0, 0, 300);
        board(g);
        // posts
        tile(g, POST, l, y0 + 12, l + 8, y0 + H - 14, 0xFFFFFFFF);
        tile(g, POST, r - 8, y0 + 12, r, y0 + H - 14, 0xFFD8D0C8);
        g.fill(l + 7, y0 + 12, l + 8, c, 0x60000000);
        g.fill(r - 8, y0 + 12, r - 7, c, 0x60000000);
        counter(g, l, r, c);
        awning(g, now);
        ps.popPose();
        for (int i = 0; i < offers.size(); i++) if (i != over) good(g, i, false);
        if (over >= 0) good(g, over, true);
        foot(g);
        for (Flight f : flights) if (f.wait <= 0) flight(g, f);
        ps.popPose();
        if (over >= 0) name(g, over);
        if (over >= 0 && hasShiftDown()) {
            MerchantOffer o = offers.get(over);
            ps.pushPose();
            ps.translate(0, 0, 500);
            g.renderTooltip(font, over < TownTrades.GOODS ? o.getResult() : o.getCostA(), (int) mx, (int) my + (over < TownTrades.GOODS ? 62 : 0));
            ps.popPose();
        }
        TownSubtitles.draw(g, height - 4);
        if (handX >= 0) hand(g, (int) mx, (int) my);
    }

    /** Fills a box with a block's texture, texel for texel. */
    private static void tile(GuiGraphics g, ResourceLocation t, int x0, int y0, int x1, int y1, int argb) {
        g.setColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, 1);
        for (int y = y0; y < y1; y += 16) for (int x = x0; x < x1; x += 16) g.blit(t, x, y, 0, 0, Math.min(16, x1 - x), Math.min(16, y1 - y), 16, 16);
        g.setColor(1, 1, 1, 1);
    }

    /** Lamplight in steps, as pixels have it. */
    private static void glow(GuiGraphics g, int x, int y) {
        for (int k = 5; k > 0; k--) { int w = k * 17, h = k * 9; g.fill(x - w, y - h + 4, x + w, Math.min(y + h, y + 50), 0x0EFFC46A); g.fill(x - w + 6, y - h, x + w - 6, Math.min(y + h + 4, y + 50), 0x0EFFC46A); }
    }

    /** A shelf on the back wall with more of what is sold. */
    private void shelf(GuiGraphics g, int x, int y, int w) {
        for (int row = 0; row < 2; row++) {
            int sy = y + row * 27;
            tile(g, PLANKS, x, sy, x + w, sy + 4, 0xFF9A8A7C);
            g.fill(x, sy + 4, x + w, sy + 6, 0x70000000);
            for (int k = 0; k < 3; k++) {
                ItemStack s = offers.get((row * 3 + k) % Math.min(TownTrades.GOODS, offers.size())).getResult();
                g.setColor(0.62f, 0.58f, 0.55f, 1);
                g.renderFakeItem(s.copyWithCount(1), x + k * 15, sy - 16);
                g.setColor(1, 1, 1, 1);
            }
        }
    }

    private void seller(GuiGraphics g, float mx, float my, int over, float dt) {
        TownWitchEntity e = who();
        if (e == null) return;
        float cx = x0 + W / 2f, scale = 43, foot = y0 + COUNTER + 0.78f * scale;
        // the eyes go to the good under the customer's hand, or to the customer
        float wx = over >= 0 ? (goodX(over) - cx) / 90 : 0, wy = over >= 0 && over < TownTrades.GOODS ? 0.55f : 0.05f, k = 1 - (float) Math.exp(-6 * dt);
        lookX += (wx - lookX) * k;
        lookY += (wy - lookY) * k;
        float body = e.yBodyRot, bodyO = e.yBodyRotO, yr = e.getYRot(), xr = e.getXRot(), xo = e.xRotO, h = e.yHeadRot, ho = e.yHeadRotO;
        e.yBodyRot = e.yBodyRotO = 180 + lookX * 14;
        e.setYRot(180 + lookX * 14);
        e.yHeadRot = e.yHeadRotO = 180 + lookX * 46;
        e.setXRot(e.xRotO = lookY * 34);
        g.enableScissor(x0 + 14, (int) (y0 + 14 + (1 - opened) * 70), x0 + W - 14, (int) (y0 + COUNTER + 4 + (1 - opened) * 70));
        InventoryScreen.renderEntityInInventory(g, cx, foot, scale / e.getScale() * (e.child() ? 0.8f : 1), new Vector3f(), new Quaternionf().rotateZ(Mth.PI), null, e);
        g.disableScissor();
        e.yBodyRot = body; e.yBodyRotO = bodyO; e.setYRot(yr); e.setXRot(xr); e.xRotO = xo; e.yHeadRot = h; e.yHeadRotO = ho;
    }

    /** What the stall takes: a slate on the post, the thing, an arrow down and what is paid. */
    private void board(GuiGraphics g) {
        if (offers.size() <= TownTrades.GOODS) return;
        int x = (int) goodX(6) - 21, y = y0 + 50;
        g.fill(x + 10, y - 14, x + 11, y, 0xFF3A2A1C);
        g.fill(x + 31, y - 14, x + 32, y, 0xFF3A2A1C);
        tile(g, RAIL, x - 2, y - 2, x + 44, y + 52, 0xFFFFFFFF);
        tile(g, SLATE, x + 1, y + 1, x + 41, y + 49, 0xFFFFFFFF);
        g.fill(x + 1, y + 1, x + 41, y + 2, 0x60000000);
        // a chalk arrow
        int ax = x + 21, ay = y + 27;
        g.fill(ax - 1, ay, ax + 1, ay + 5, 0xFFE8E4DA);
        for (int k = 0; k < 3; k++) g.fill(ax - 3 + k, ay + 4 + k, ax + 3 - k, ay + 5 + k, 0xFFE8E4DA);
    }

    private void counter(GuiGraphics g, int l, int r, int c) {
        // the board, seen from a little above, under its cloth
        tile(g, cloth, l + 4, c, r - 4, c + 30, 0xFFFFFFFF);
        g.fillGradient(l + 4, c, r - 4, c + 30, 0x58000000, 0x00000000);
        g.fill(l + 4, c, r - 4, c + 1, 0x30FFFFFF);
        tile(g, RAIL, l - 2, c + 30, r + 2, c + 35, 0xFFFFFFFF);
        g.fill(l - 2, c + 30, r + 2, c + 31, 0x40FFFFFF);
        tile(g, PLANKS, l + 4, c + 35, r - 4, y0 + H - 14, 0xFFB8ACA0);
        g.fillGradient(l + 4, c + 35, r - 4, c + 47, 0x70000000, 0x00000000);
    }

    /** Stripes of the stall's cloth and white, their scalloped ends moved a little by the air. */
    private void awning(GuiGraphics g, long now) {
        int n = 16, w = (W + 8) / n;
        int left = x0 - 4;
        for (int i = 0; i < n; i++) {
            ResourceLocation t = i % 2 == 0 ? cloth : WHITE;
            int x = left + i * w;
            float wave = Mth.sin(now / 900f + i * 0.55f) * 1.6f + (1 - opened) * -10;
            int d = TOP - 8 + Math.round(wave);
            tile(g, t, x, y0, x + w, y0 + d, 0xFFFFFFFF);
            // a scallop: two steps in
            tile(g, t, x + 1, y0 + d, x + w - 1, y0 + d + 3, 0xFFE4E0DC);
            tile(g, t, x + 3, y0 + d + 3, x + w - 3, y0 + d + 5, 0xFFD0CCC8);
            g.fill(x, y0, x + 1, y0 + d, 0x20000000);
        }
        g.fillGradient(left, y0, left + n * w, y0 + 12, 0x38FFFFFF, 0x00FFFFFF);
        g.fillGradient(left, y0 + 12, left + n * w, y0 + TOP - 10, 0x00000000, 0x30000000);
        tile(g, RAIL, left - 2, y0 - 4, left + n * w + 2, y0 + 1, 0xFFFFFFFF);
        g.fill(left - 2, y0 - 4, left + n * w + 2, y0 - 3, 0x40FFFFFF);
    }

    private void good(GuiGraphics g, int i, boolean over) {
        MerchantOffer o = offers.get(i);
        boolean sells = i < TownTrades.GOODS, gone = o.isOutOfStock();
        float x = goodX(i), y = goodY(i);
        ItemStack s = sells ? o.getResult() : o.getCostA();
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(0, 0, over ? 420 : 340);
        if (sells) {
            // its shadow on the cloth grows smaller as it rises
            float h = Mth.clamp(rise[i], 0, 12), w = 11 - h * 0.45f;
            if (!gone) g.fill((int) (x - w), (int) y + 11, (int) (x + w), (int) y + 14, (int) (0x58 - h * 3) << 24);
            if (!gone) {
                item(g, s, x, y - rise[i], 27 + rise[i] * 0.55f, turn[i], over ? 1 : 0.94f);
                if (s.getCount() > 1) number(g, s.getCount(), x + 8, y + 5);
            }
        } else {
            item(g, s, x, y - 9 - rise[i] * 0.3f, 17, 0, gone ? 0.4f : 1);
            number(g, s.getCount(), x + 5, y - 6);
            item(g, o.getResult(), x, y + 14, 13, 0, gone ? 0.4f : 1);
        }
        ps.popPose();
        if (sells) price(g, i, o, x, gone);
    }

    private void number(GuiGraphics g, int n, float x, float y) {
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(0, 0, 60);
        g.drawString(font, Integer.toString(n), (int) x, (int) y, 0xFFFFFFFF, true);
        ps.popPose();
    }

    /** A paper tag on a string over the rail; it swings when touched, and blushes when the purse is too light. */
    private void price(GuiGraphics g, int i, MerchantOffer o, float x, boolean gone) {
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(x, y0 + COUNTER + 32, 360);
        ps.mulPose(Axis.ZP.rotation(swing[i]));
        g.fill(0, 0, 1, 5, 0xFF4A3826);
        boolean poor = minecraft.player != null && !TownTrades.canPay(minecraft.player, o);
        int paper = blend(gone ? 0xFFA89C88 : 0xFFF0E2C0, 0xFFE06A50, red[i]);
        g.fill(-14, 6, 15, 19, 0xFF4A3826);
        g.fill(-13, 5, 14, 20, 0xFF4A3826);
        g.fill(-13, 6, 14, 19, paper);
        g.fill(-13, 17, 14, 19, 0x24000000);
        if (gone) g.fill(-7, 12, 8, 13, 0xFF6A5A48);
        else {
            item(g, new ItemStack(Items.EMERALD), 6, 12.5f, 10, 0, 1);
            String t = Integer.toString(o.getCostA().getCount());
            g.drawString(font, t, -3 - font.width(t) / 2 - 1, 9, poor ? 0xFFB03A28 : 0xFF3A2614, false);
        }
        ps.popPose();
        // how many are left today
        int left = Math.min(8, o.getMaxUses() - o.getUses());
        ps.pushPose();
        ps.translate(0, 0, 360);
        for (int k = 0; k < left; k++) g.fill((int) (x - left * 1.5f + k * 3), y0 + COUNTER + 55, (int) (x - left * 1.5f + k * 3) + 2, y0 + COUNTER + 57, 0xFFE8D4A0);
        ps.popPose();
    }

    private static int blend(int a, int b, float k) {
        int r = 0;
        for (int s = 0; s < 32; s += 8) r |= (int) Mth.lerp(k, a >>> s & 255, b >>> s & 255) << s;
        return r;
    }

    /** The name of the thing under the hand, on a plate between the purse and the basket; its whole description comes with Shift. */
    private void name(GuiGraphics g, int i) {
        MerchantOffer o = offers.get(i);
        Component t = (i < TownTrades.GOODS ? o.getResult() : o.getCostA()).getHoverName();
        float in = Mth.clamp((net.minecraft.Util.getMillis() - overSince) / 140f, 0, 1);
        int w = font.width(t) / 2 + 6, x = x0 + W / 2 + 8, y = y0 + H - 18 + Math.round((1 - in) * 4);
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(0, 0, 420);
        g.fill(x - w - 1, y, x + w + 1, y + 16, 0xFF2A1C12);
        g.fill(x - w, y - 1, x + w, y + 17, 0xFF2A1C12);
        tile(g, PLANKS, x - w, y, x + w, y + 16, 0xFFD8BE9C);
        g.fill(x - w, y, x + w, y + 1, 0x40FFFFFF);
        g.drawCenteredString(font, t, x, y + 4, 0xFFFFF4D8);
        ps.popPose();
    }

    /** The purse at the left, the basket at the right. */
    private void foot(GuiGraphics g) {
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(0, 0, 400);
        int n = 0;
        if (minecraft.player != null) for (ItemStack s : minecraft.player.getInventory().items) if (s.is(Items.EMERALD)) n += s.getCount();
        int px = (int) purseX(), py = y0 + H - 16;
        String t = Integer.toString(n);
        g.fill(px - 14, py - 2, px + 18 + font.width(t), py + 16, 0xFF2A1C12);
        tile(g, PLANKS, px - 13, py - 1, px + 17 + font.width(t), py + 15, 0xFFC0A890);
        item(g, new ItemStack(Items.EMERALD), px - 3, py + 7, 15, 0, 1);
        g.drawString(font, t, px + 8, py + 3, 0xFFFFF0C8, true);
        // the basket: its back rim, and before what falls in its woven side
        ps.translate(basketX(), basketY() + 8, 0);
        float sq = Mth.clamp(basket * 0.02f, -0.18f, 0.18f);
        ps.scale(1 + sq, 1 - sq, 1);
        g.fill(-19, -24, 19, -21, 0xFF3E2814);
        g.fill(-18, -21, 18, -16, 0xFF24160A);
        ps.translate(0, 0, 140);
        for (int row = 0; row < 5; row++) {
            int in = row / 2, y = -18 + row * 4;
            g.fill(-19 + in, y, 19 - in, y + 4, 0xFF3E2814);
            for (int k = -18 + in; k < 18 - in; k += 4) g.fill(k, y, Math.min(k + 4, 18 - in), y + 3, ((k + 40) / 4 + row) % 2 == 0 ? 0xFFB98A50 : 0xFF966A38);
        }
        g.fill(-20, -20, 20, -16, 0xFF3E2814);
        g.fill(-19, -19, 19, -17, 0xFFCFA064);
        ps.popPose();
    }

    private void flight(GuiGraphics g, Flight f) {
        // wound up a little, then over in an arc and down
        float t = Mth.clamp(f.t, 0, 1), k = t * t * (3 - 2 * t);
        float x = Mth.lerp(k, f.x0, f.x1), y = Mth.lerp(k, f.y0, f.y1) - f.high * 4 * t * (1 - t) * 0.8f;
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(0, 0, f.toBasket && t > 0.72f ? 440 : 640);
        item(g, f.what, x, y, f.size * (f.toBasket ? 1 - 0.35f * k : 1), t * 5, 1);
        ps.popPose();
    }

    /** An item of {@code size} pixels about its middle, turned about its height. */
    private void item(GuiGraphics g, ItemStack s, float x, float y, float size, float turn, float bright) {
        var mc = Minecraft.getInstance();
        var model = mc.getItemRenderer().getModel(s, mc.level, null, 0);
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(x, y, 0);
        ps.scale(size, -size, size);
        ps.mulPose(Axis.YP.rotation(turn));
        if (model.usesBlockLight()) Lighting.setupFor3DItems(); else Lighting.setupForFlatItems();
        g.setColor(bright, bright, bright, 1);
        mc.getItemRenderer().render(s, ItemDisplayContext.GUI, false, ps, g.bufferSource(), 0xF000F0, OverlayTexture.NO_OVERLAY, model);
        g.flush();
        g.setColor(1, 1, 1, 1);
        Lighting.setupFor3DItems();
        ps.popPose();
    }

    /** The film's hand, as the system's pointer would be. */
    private static void hand(GuiGraphics g, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 900);
        for (int i = 0; i < 9; i++) g.fill(x - 1, y + i - 1, x + Math.max(1, (i + 1) / 2 + 1) + 1, y + i + 1, 0xFF000000);
        for (int i = 0; i < 8; i++) g.fill(x, y + i, x + Math.max(1, (i + 1) / 2), y + i + 1, 0xFFFFFFFF);
        g.pose().popPose();
    }
}
