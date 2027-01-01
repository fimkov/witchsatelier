package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.block.Tailoring;
import com.fimkov.witchsatelier.client.BrimhatRenderer.Spring;
import com.fimkov.witchsatelier.client.model.MantleCloth;
import com.fimkov.witchsatelier.client.model.SewnLook;
import com.fimkov.witchsatelier.item.attire.Sewn;
import com.fimkov.witchsatelier.item.attire.SewnItem;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The tailor's table, worked: the shapes on the left, the pattern, the tip and the dyes on the right, and in the middle the player
 * themselves in what is being cut. A sewn piece held in the hand is loaded, and is altered instead of a new one made.
 */
public final class TailorScreen extends Screen {
    private static final int SHAPE = 36, CHOICE = 26, TOP = 40, BOTTOM = TOP + 4 * (SHAPE + 2) + 6, ON = 0xFF7A5430, OFF = 0xFF3A2A1C, HOVER = 0xFF4E3826, VEIL = 0xB0140E09;
    /** How long a piece is sewn, in seconds: the wind-up, the spin with the needle round the figure, and it is handed over. */
    private static final float WIND = 0.28f, SPUN = 1.25f, DONE = 1.95f;

    private final BlockPos pos;
    private final HintBar bar = new HintBar();
    private final Sewn[] look = {Sewn.A_HAT, Sewn.A_CLOAK};
    private final boolean loaded;
    private final Figure figure;
    private final Map<String, Figure> small = new HashMap<>();
    private int tab, part;

    // the figure: turned by hand, it spins on and settles; a new tab turns it to the side that matters
    private float yaw, spin, home, fit = 1;
    private boolean homing = true, turning;
    private final Spring puff = new Spring();
    private float sewing = -1;
    private ItemStack sewn = ItemStack.EMPTY;
    private final List<Snip> snips = new ArrayList<>();
    private final RandomSource rnd = RandomSource.create();
    private long last;

    private int mx, my;
    private Component named;
    /** For the films: where the hand is. */
    public static int[] debugHand;

    public TailorScreen(BlockPos pos) {
        super(Component.translatable("block.witchsatelier.tailor_table"));
        this.pos = pos;
        Player p = Minecraft.getInstance().player;
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST}) if (p.getItemBySlot(s).getItem() instanceof SewnItem) take(p.getItemBySlot(s));
        ItemStack held = Tailoring.held(p);
        loaded = !held.isEmpty();
        if (loaded) tab = take(held);
        figure = new Figure();
        home = side();
        yaw = home - 70;
    }

    private int take(ItemStack s) {
        Sewn l = SewnItem.of(s);
        int t = l.cloak() ? 1 : 0;
        look[t] = l;
        return t;
    }

    private float side() { return tab == 0 ? 28 : 205; }

    /** The player as the table shows them: their own skin and arms, in what is being cut. */
    private static final class Figure extends RemotePlayer {
        Figure() {
            super(Minecraft.getInstance().level, Minecraft.getInstance().player.getGameProfile());
            Player p = Minecraft.getInstance().player;
            setPos(p.position());
            xo = getX(); yo = getY(); zo = getZ();
            setOnGround(true);
        }

        void dress(Sewn hat, Sewn cloak) {
            getInventory().armor.set(EquipmentSlot.HEAD.getIndex(), Tailoring.piece(hat));
            getInventory().armor.set(EquipmentSlot.CHEST.getIndex(), Tailoring.piece(cloak));
        }

        void face(float yaw) {
            yBodyRot = yBodyRotO = yHeadRot = yHeadRotO = yRotO = 180 + yaw;
            setYRot(180 + yaw);
        }

        @Override
        public boolean isModelPartShown(PlayerModelPart part) { return Minecraft.getInstance().player != null && Minecraft.getInstance().player.isModelPartShown(part); }

        /** So that no name stands over it. */
        @Override
        public boolean isInvisibleTo(Player p) { return true; }
    }

    private record Snip(float[] at, float vx, float vr, int w, int colour) {}

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float t) {}

    @Override
    public void tick() {
        var p = minecraft.player;
        if (p == null || p.distanceToSqr(pos.getCenter()) > 64 || !minecraft.level.getBlockState(pos).is(ModBlocks.TAILOR_TABLE.get())) { onClose(); return; }
        figure.tickCount++;
        for (Figure f : small.values()) f.tickCount++;
    }

    // ------------------------------------------------------------------------------------------------ what is chosen

    /** The piece in the hand that is altered, or null when a new one is made. */
    private Sewn from() {
        ItemStack s = loaded ? Tailoring.held(minecraft.player) : ItemStack.EMPTY;
        return !s.isEmpty() && SewnItem.of(s).cloak() == (tab == 1) ? SewnItem.of(s) : null;
    }

    private boolean ready() { return sewing < 0 && !look[tab].equals(from()) && Tailoring.pays(minecraft.player, Tailoring.cost(look[tab], from())); }

    private void choose(Sewn l) {
        if (sewing >= 0 || l.equals(look[tab])) return;
        look[tab] = l;
        if (tab == 1) MantleCloth.kick(figure, 1.6f);
        puff.vel += 1.1f;
        sound(SoundEvents.UI_LOOM_SELECT_PATTERN, 0.9f + rnd.nextFloat() * 0.2f);
    }

    private void tab(int t) {
        if (t == tab || sewing >= 0) return;
        // the short way round, a little past it and back
        tab = t;
        homing = true;
        home = yaw + Mth.wrapDegrees(side() - yaw);
        sound(SoundEvents.BOOK_PAGE_TURN, 1.1f);
    }

    private void sew() {
        if (!ready()) { if (sewing < 0) sound(SoundEvents.UI_BUTTON_CLICK.value(), 0.6f); return; }
        Net.toServer(new Payloads.TailorSew(pos, look[tab], from() != null));
        sewn = Tailoring.piece(look[tab]);
        sewing = 0;
        homing = true;
        home = yaw + Mth.wrapDegrees(side() - yaw);
        spin = 0;
        sound(SoundEvents.SHEEP_SHEAR, 1.2f);
    }

    private void sound(SoundEvent s, float pitch) { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, 0.5f)); }

    // ------------------------------------------------------------------------------------------------ where things are

    private int[] shapeAt(int i) { return new int[]{14 + i % 2 * (SHAPE + 2), TOP + i / 2 * (SHAPE + 2), SHAPE, SHAPE}; }

    private int[] sewAt() { int[] c = shapeAt(7); return new int[]{c[0], c[1] + 19, SHAPE, 17}; }

    private int[] tabAt(int i) { return new int[]{width / 2 - 62 + i * 64, 6, 60, 15}; }

    private int right() { return width - 14 - 4 * (CHOICE + 2) + 2; }

    /** Row 0 the patterns, row 1 the tips of a hat. */
    private int[] choiceAt(int row, int i) { return new int[]{right() + i * (CHOICE + 2), 41 + row * 45, CHOICE, CHOICE}; }

    private int partsY() { return tab == 0 ? 120 : 75; }

    private int[] partAt(int i) { return new int[]{right() + i * 37, partsY(), 36, 24}; }

    private int[] dyeAt(int i) { return new int[]{right() + i % 8 * 14, partsY() + 30 + i / 8 * 14, 12, 12}; }

    private boolean over(int[] r) { return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]; }

    private float scale() { return fit * (height - 78) / 2.48f; }

    // ------------------------------------------------------------------------------------------------ the frame

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        mx = debugHand != null ? debugHand[0] : mouseX;
        my = debugHand != null ? debugHand[1] : mouseY;
        named = null;
        step();
        for (int y = 0; y < height; y += 32) for (int x = 0; x < width; x += 32) g.blit(PenBenchScreen.PLANKS, x, y, 0, 0, 32, 32, 32, 32);
        g.drawString(font, title, 8, 9, PenBenchScreen.GOLD, true);
        tabs(g);
        shapes(g);
        choices(g);
        needle(g, false);
        figure(g);
        needle(g, true);
        handed(g);
        bar.render(g, font, width, height, true, tabName(tab), List.of(hint("lmb", "pick"), hint("rmb", "turn"), hint("scroll", tab == 0 ? "height" : "length"), new HintBar.Hint(HintBar.key("tab"), tabName(1 - tab))),
                (gg, at) -> gg.renderItem(new ItemStack(Items.SHEARS), at[0] - 8, at[1] - 8));
        if (named != null) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.renderTooltip(font, named, mx, my);
            g.pose().popPose();
        }
        if (debugHand != null) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 900);
            for (int i = 0; i < 9; i++) g.fill(mx - 1, my + i - 1, mx + Math.max(1, (i + 1) / 2 + 1) + 1, my + i + 1, 0xFF000000);
            for (int i = 0; i < 8; i++) g.fill(mx, my + i, mx + Math.max(1, (i + 1) / 2), my + i + 1, 0xFFFFFFFF);
            g.pose().popPose();
        }
    }

    private static Component tabName(int t) { return say(t == 0 ? "hat" : "cloak"); }

    private static Component say(String key) { return Component.translatable("screen.witchsatelier.tailor_table." + key); }

    private static HintBar.Hint hint(String key, String does) { return new HintBar.Hint(HintBar.key(key), say(does)); }

    private void step() {
        long now = Util.getMillis();
        float dt = last == 0 ? 0 : Math.min(0.05f, (now - last) / 1000f);
        last = now;
        if (homing) {
            float a = 62 * (home - yaw) - 11.5f * spin;
            spin += a * dt;
            yaw += spin * dt;
            if (sewing < 0 && Math.abs(home - yaw) < 0.05f && Math.abs(spin) < 0.5f) homing = false;
        } else if (!turning) {
            yaw += spin * dt;
            spin *= (float) Math.exp(-3.2 * dt);
        }
        puff.step(0, 2.6f, 0.34f, dt);
        // in a very high hat the figure draws back, so that it stays below the tabs
        fit += (Math.min(1, (height - 72) / (scale() / fit * SewnLook.top(look[0]))) - fit) * (1 - (float) Math.exp(-7 * dt));
        if (sewing >= 0) {
            float was = sewing;
            sewing += dt;
            for (float t = 0.45f; t < SPUN; t += 0.2f) if (was < t && sewing >= t) sound(SoundEvents.UI_LOOM_SELECT_PATTERN, 1.2f + t * 0.3f);
            if (was < SPUN && sewing >= SPUN) {
                sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.1f);
                puff.vel += 2.2f;
                if (tab == 1) MantleCloth.kick(figure, 2.4f);
            }
            if (sewing > 0.12f && sewing < SPUN && rnd.nextFloat() < dt * 26) snip();
            if (sewing > DONE) sewing = -1;
        }
        for (Snip s : snips) { s.at[3] += 210 * dt; s.at[0] += s.vx * dt; s.at[1] += s.at[3] * dt; s.at[2] += s.vr * dt; s.at[4] += dt; }
        snips.removeIf(s -> s.at[4] > 1.1f);
    }

    private void snip() {
        int c = look[tab].dye(look[tab].has(1) ? rnd.nextInt(3) % 2 : 0).getTextureDiffuseColor();
        float side = rnd.nextBoolean() ? 1 : -1;
        snips.add(new Snip(new float[]{width / 2f - 2 + side * scale() * 0.28f, midY() + (rnd.nextFloat() - 0.5f) * scale() * 0.4f, rnd.nextFloat() * 90, -60 - rnd.nextFloat() * 50, 0}, side * (18 + rnd.nextFloat() * 50), (rnd.nextFloat() - 0.5f) * 500, 3 + rnd.nextInt(3), 0xFF000000 | PenGeometry.shade(c, 0.85f + rnd.nextFloat() * 0.3f)));
    }

    /** The height of what is sewn: the head or the back of the figure. */
    private float midY() { return height - 44 - scale() * (tab == 0 ? 1.95f : 1.0f); }

    private void tabs(GuiGraphics g) {
        for (int i = 0; i < 2; i++) {
            boolean on = tab == i;
            int[] r = tabAt(i);
            PenBenchScreen.button(g, r[0], r[1], r[2], r[3], on ? ON : over(r) ? HOVER : OFF, on);
            word(g, tabName(i), r[0] + 30, 10, on);
        }
    }

    private void word(GuiGraphics g, Component t, int mid, int y, boolean on) { g.drawString(font, t, mid - font.width(t) / 2, y + (on ? 1 : 0), on ? PenBenchScreen.CREAM : PenBenchScreen.MUTED, on); }

    /** The place of a thing that may be picked: framed in gold when it is, and named under the hand. */
    private void frame(GuiGraphics g, int[] r, boolean on, Component name) {
        boolean hand = over(r) && !turning;
        if (on || hand) PenBenchScreen.frame(g, r[0] - 1, r[1] - 1, r[2] + 2, r[3] + 2, on ? PenBenchScreen.GOLD : PenBenchScreen.CREAM);
        if (hand) named = Component.literal(org.apache.commons.lang3.StringUtils.capitalize(name.getString()));
    }

    /** On the left the shapes, each a small one of its own in the cloth that is chosen; in the last place what it costs, and the button. */
    private void shapes(GuiGraphics g) {
        List<String> all = tab == 0 ? Sewn.HATS : Sewn.CLOAKS;
        PenBenchScreen.panel(g, 6, 24, 14 + 2 * (SHAPE + 2) + 6, BOTTOM);
        g.drawString(font, say("shape"), 14, 30, PenBenchScreen.MUTED, false);
        for (int i = 0; i < all.size(); i++) {
            int[] r = shapeAt(i);
            PenBenchScreen.slot(g, r[0], r[1], r[2], r[3]);
            Sewn l = look[tab].withCut(all.get(i)).withSize(0);
            if (tab == 0) hat(g, l, r, 1.42f); else back(g, "cut" + i, l, r, 17, 29);
            frame(g, r, all.get(i).equals(look[tab].cut()), Component.translatable("sewn.witchsatelier.cut." + all.get(i)));
        }
        Tailoring.Cost c = Tailoring.cost(look[tab], from());
        int[] r = shapeAt(7), b = sewAt();
        if (c.wool() == 0) g.drawString(font, say("free"), r[0] + SHAPE / 2 - font.width(say("free")) / 2, r[1] + 5, PenBenchScreen.MUTED, false);
        else {
            cost(g, new ItemStack(Items.WHITE_WOOL), c.wool(), r[0], r[1], Tailoring.count(minecraft.player, s -> s.is(ItemTags.WOOL)), say("wool"));
            cost(g, new ItemStack(Items.STRING), c.string(), r[0] + 19, r[1], Tailoring.count(minecraft.player, s -> s.is(Items.STRING)), Items.STRING.getDescription());
        }
        boolean can = ready(), down = sewing >= 0 && sewing < 0.2f;
        PenBenchScreen.button(g, b[0], b[1], b[2], b[3], can || sewing >= 0 ? over(b) ? 0xFF4C8240 : 0xFF3F6B34 : OFF, down);
        Component t = say(from() != null ? "alter" : "sew");
        g.drawString(font, t, b[0] + SHAPE / 2 - font.width(t) / 2, b[1] + 5 + (down ? 1 : 0), can || sewing >= 0 ? PenBenchScreen.CREAM : PenBenchScreen.MUTED, can);
    }

    private void cost(GuiGraphics g, ItemStack s, int n, int x, int y, int have, Component name) {
        g.renderItem(s, x, y);
        String t = Integer.toString(n);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.drawString(font, t, x + 17 - font.width(t), y + 9, have >= n || minecraft.player.getAbilities().instabuild ? 0xFFFFFFFF : 0xFFFF6A50, true);
        g.pose().popPose();
        if (over(new int[]{x, y, 17, 17})) named = name;
    }

    /** On the right the pattern, the tip of a hat and the dye of each part. */
    private void choices(GuiGraphics g) {
        int x0 = right();
        PenBenchScreen.panel(g, x0 - 8, 24, width - 6, BOTTOM);
        for (int row = 0; row < 2 - tab; row++) {
            g.drawString(font, say(row == 0 ? "pattern" : "tip"), x0, choiceAt(row, 0)[1] - 11, PenBenchScreen.MUTED, false);
            List<String> all = row == 1 ? Sewn.TIPS : tab == 0 ? Sewn.HAT_PATTERNS : Sewn.CLOAK_PATTERNS;
            for (int i = 0; i < 4; i++) {
                int[] r = choiceAt(row, i);
                PenBenchScreen.slot(g, r[0], r[1], r[2], r[3]);
                Sewn l = (row == 0 ? look[tab].withPattern(all.get(i)) : look[tab].withTip(all.get(i))).withSize(0);
                if (tab == 0) hat(g, l, r, 1.05f); else back(g, "pattern" + i, l, r, 15, 24);
                frame(g, r, all.get(i).equals(row == 0 ? look[tab].pattern() : look[tab].tip()), Component.translatable("sewn.witchsatelier." + (row == 0 ? "pattern." : "tip.") + all.get(i)));
            }
        }
        // one part after another is dyed: the buttons show the colour each has now
        String[] parts = tab == 0 ? new String[]{"cloth", "trim", "tip"} : new String[]{"cloth", "collar", "trim"};
        for (int i = 0; i < 3; i++) {
            int[] r = partAt(i);
            boolean on = i == part;
            int d = on ? 1 : 0, x = r[0], y = r[1] + d;
            PenBenchScreen.button(g, x, r[1], r[2], r[3], on ? ON : over(r) ? HOVER : OFF, on);
            word(g, say(parts[i]), x + r[2] / 2, r[1] + 3, on);
            g.fill(x + 6, y + 14, x + r[2] - 6, y + 20, 0xFF140C07);
            g.fill(x + 7, y + 15, x + r[2] - 7, y + 19, 0xFF000000 | look[tab].dye(i).getTextureDiffuseColor());
            // there is none of it on this piece
            if (!look[tab].has(i)) g.fill(x + 7, y + 15, x + r[2] - 7, y + 19, VEIL);
        }
        for (DyeColor c : DyeColor.values()) {
            int[] r = dyeAt(c.getId());
            PenBenchScreen.slot(g, r[0], r[1], 12, 12);
            g.fill(r[0] + 1, r[1] + 1, r[0] + 11, r[1] + 11, 0xFF000000 | c.getTextureDiffuseColor());
            g.fill(r[0] + 1, r[1] + 1, r[0] + 10, r[1] + 2, 0x38FFFFFF);
            frame(g, r, look[tab].dye(part) == c, Component.translatable("color.minecraft." + c.getName()));
        }
    }

    // ------------------------------------------------------------------------------------------------ the figures

    /** Only the hat, small, a little from the side. */
    private void hat(GuiGraphics g, Sewn l, int[] r, float size) {
        g.pose().pushPose();
        g.pose().translate(r[0] + r[2] / 2f, r[1] + r[3] / 2f, 120);
        g.pose().scale(16, 16, -16);
        Lighting.setupForEntityInInventory();
        SewnLook.draw(l, g.pose(), g.bufferSource(), (r[2] - 3) / 16f, size, 0xF000F0, OverlayTexture.NO_OVERLAY, false);
        g.flush();
        Lighting.setupFor3DItems();
        g.pose().popPose();
    }

    /** A cloak on the player's back, cut off at the edge of its place. */
    private void back(GuiGraphics g, String which, Sewn l, int[] r, float k, int foot) {
        Figure f = small.computeIfAbsent(which, q -> new Figure());
        f.dress(look[0], l);
        g.enableScissor(r[0] + 1, r[1] + 1, r[0] + r[2] - 1, r[1] + r[3] - 1);
        stand(g, f, 205, r[0] + r[2] / 2f, r[1] + foot + 6, k, k);
        g.disableScissor();
    }

    private void figure(GuiGraphics g) {
        figure.dress(look[0], look[1]);
        float k = scale(), squash = puff.v * 0.35f, turn = yaw;
        if (sewing >= 0) {
            // a little back first, then once round, past it and back
            if (sewing < WIND) { float u = sewing / WIND; turn -= 26 * u * u * (3 - 2 * u); squash -= 0.035f * u; }
            else if (sewing < SPUN) { float u = (sewing - WIND) / (SPUN - WIND); u = u * u * (3 - 2 * u); turn += -26 + 398 * u; squash -= 0.035f * (1 - u); }
            else { float t = sewing - SPUN; turn += 12 * (float) (Math.exp(-5 * t) * Math.cos(8 * t)); }
        }
        stand(g, figure, turn, width / 2f - 2, height - 44, k * (1 - squash * 0.5f), k * (1 + squash));
    }

    private void stand(GuiGraphics g, Figure f, float yaw, float x, float y, float wide, float tall) {
        f.face(yaw);
        var all = minecraft.getEntityRenderDispatcher();
        g.pose().pushPose();
        g.pose().translate(x, y, 50);
        g.pose().scale(wide, tall, -wide);
        g.pose().mulPose(new Quaternionf().rotateZ(Mth.PI).rotateX(-0.12f));
        Lighting.setupForEntityInInventory();
        all.setRenderShadow(false);
        all.render(f, 0, 0, 0, 0, minecraft.getTimer().getGameTimeDeltaPartialTick(false), g.pose(), g.bufferSource(), 0xF000F0);
        g.flush();
        all.setRenderShadow(true);
        g.pose().popPose();
        Lighting.setupFor3DItems();
    }

    // ------------------------------------------------------------------------------------------------ the sewing

    /** Where the needle is at a time of the sewing, x and y, and whether before the figure (above 0) or behind it. */
    private float[] needleAt(float t) {
        float u = Mth.clamp((t - 0.2f) / (SPUN - 0.1f), 0, 1), a = -Mth.HALF_PI + Mth.TWO_PI * 2.5f * u, k = scale();
        float x = width / 2f - 2 + Mth.cos(a) * k * (tab == 0 ? 0.42f : 0.5f), y = midY() + k * (tab == 0 ? 0.3f - 0.55f * u : 0.55f - 1.0f * u) + Mth.sin(a) * k * 0.1f;
        // it comes from the button and goes back there
        int[] b = sewAt();
        float in = Mth.clamp(Math.min(t / 0.35f, (SPUN + 0.35f - t) / 0.35f), 0, 1);
        in = in * in * (3 - 2 * in);
        return new float[]{Mth.lerp(in, b[0] + SHAPE / 2f, x), Mth.lerp(in, b[1] + 8, y) - Mth.sin(in * Mth.PI) * 18, in < 1 ? 1 : Mth.sin(a)};
    }

    private void needle(GuiGraphics g, boolean before) {
        if (sewing >= 0 && sewing < SPUN + 0.35f) {
            int thread = 0xFF000000 | look[tab].dye(look[tab].has(1) ? 1 : 0).getTextureDiffuseColor();
            g.pose().pushPose();
            g.pose().translate(0, 0, before ? 300 : 1);
            for (float t = Math.max(0, sewing - 0.42f); t < sewing; t += 0.0035f) {
                float[] p = needleAt(t);
                if (p[2] >= 0 != before) continue;
                // it hangs a little after the needle
                float late = (sewing - t) / 0.42f, sag = 5 * late * late;
                dot(g, p[0], p[1] + sag, late > 0.75f ? 0.5f : 1, PenGeometry.shade(thread, before ? 1.05f : 0.7f));
            }
            float[] p = needleAt(sewing), q = needleAt(sewing + 0.02f);
            if (p[2] >= 0 == before) {
                g.pose().translate(p[0], p[1], 1);
                g.pose().mulPose(Axis.ZP.rotation((float) Mth.atan2(q[1] - p[1], q[0] - p[0])));
                g.fill(-3, -1, 9, 1, 0xFF6E747C);
                g.fill(-3, -1, 8, 0, 0xFFE9EEF2);
                g.fill(8, 0, 10, 1, 0xFFC4CAD0);
                g.fill(-2, 0, 0, 1, 0xFF2A1D13);
            }
            g.pose().popPose();
        }
        if (!before) return;
        for (Snip s : snips) {
            float k = s.at[4] > 0.8f ? Math.max(0, (1.1f - s.at[4]) / 0.3f) : 1;
            g.pose().pushPose();
            g.pose().translate(s.at[0], s.at[1], 290);
            g.pose().mulPose(Axis.ZP.rotationDegrees(s.at[2]));
            g.pose().scale(k, k * (0.4f + 0.6f * Math.abs(Mth.cos(s.at[2] * 0.03f))), 1);
            g.fill(-s.w / 2, -1, s.w - s.w / 2, 1, s.colour);
            g.pose().popPose();
        }
    }

    private static void dot(GuiGraphics g, float x, float y, float w, int argb) {
        g.pose().pushPose();
        g.pose().translate(x - w / 2, y - w / 2, 0);
        g.pose().scale(w, w, 1);
        g.fill(0, 0, 1, 1, argb);
        g.pose().popPose();
    }

    /** The finished piece goes into the bag: it grows off the figure, hangs a moment and drops away below. */
    private void handed(GuiGraphics g) {
        float t = sewing - SPUN;
        if (t < 0) return;
        float u = t / (DONE - SPUN), grow = Math.min(1, u * 3.2f), drop = Math.max(0, (u - 0.45f) / 0.55f);
        grow = 1 + 2.7f * (float) Math.pow(grow - 1, 3) + 1.7f * (float) Math.pow(grow - 1, 2);
        float k = 38 * grow * (1 - 0.45f * drop);
        g.pose().pushPose();
        g.pose().translate(width / 2f - 2 + scale() * 0.62f * Math.min(1, u * 2.4f), midY() - 10 * grow + drop * drop * (height - midY() + 30), 350);
        g.pose().mulPose(Axis.ZP.rotationDegrees(8 * Mth.sin(u * 7)));
        g.pose().scale(k, k, -k);
        Lighting.setupForEntityInInventory();
        SewnLook.draw(SewnItem.of(sewn), g.pose(), g.bufferSource(), 1, 9, 0xF000F0, OverlayTexture.NO_OVERLAY, false);
        g.flush();
        Lighting.setupFor3DItems();
        g.pose().popPose();
    }

    // ------------------------------------------------------------------------------------------------ the hand

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        mx = (int) x;
        my = (int) y;
        boolean boards = mx > 6 + 14 + 2 * (SHAPE + 2) && mx < right() - 8 && my > 24;
        if (button == 1 || button == 0 && boards) { turning = sewing < 0; if (turning) { homing = false; spin = 0; } return true; }
        if (button != 0) return false;
        for (int i = 0; i < 2; i++) if (over(tabAt(i))) tab(i);
        List<String> cuts = tab == 0 ? Sewn.HATS : Sewn.CLOAKS, patterns = tab == 0 ? Sewn.HAT_PATTERNS : Sewn.CLOAK_PATTERNS;
        for (int i = 0; i < cuts.size(); i++) if (over(shapeAt(i))) choose(look[tab].withCut(cuts.get(i)));
        for (int i = 0; i < 4; i++) {
            if (over(choiceAt(0, i))) choose(look[tab].withPattern(patterns.get(i)));
            if (tab == 0 && over(choiceAt(1, i))) choose(look[tab].withTip(Sewn.TIPS.get(i)));
        }
        for (int i = 0; i < 3; i++) if (over(partAt(i)) && part != i) { part = i; sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f); }
        for (DyeColor c : DyeColor.values()) if (over(dyeAt(c.getId()))) choose(look[tab].withDye(part, c));
        if (over(sewAt())) sew();
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) { turning = false; return true; }

    private long dragged;

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (!turning) return false;
        long now = Util.getNanos();
        float dt = Mth.clamp((now - dragged) / 1e9f, 0.004f, 0.1f), by = (float) -dx * 1.1f;
        dragged = now;
        yaw += by;
        spin = Mth.clamp(spin * 0.5f + by / dt * 0.5f, -900, 900);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (sy != 0) choose(look[tab].withSize(look[tab].size() + (sy > 0 ? 1 : -1)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_TAB) { tab(1 - tab); return true; }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { sew(); return true; }
        if (minecraft.options.keyInventory.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }
}
