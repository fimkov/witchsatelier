package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.item.artifact.FluttergramItem;
import com.fimkov.witchsatelier.network.LetterPayloads;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A fluttergram opened as a letter. Write whom it is for on the line, click sheets you carry to enclose them (up to
 * three; click an enclosed one to take it back out) and press the seal: the stamp lifts, comes down, and once the
 * server has checked the name and the sheets the letter folds up and flies off. Tab finishes a name from the players
 * online. Its looks: a letter on parchment sealed in red wax, an envelope with a postage stamp to postmark, and a
 * postcard with a ledger of what is enclosed and an inked seal.
 */
public class FluttergramScreen extends Screen {
    /** Which look is drawn: 0 parchment letter, 1 envelope, 2 postcard. */
    public static int look = 0;
    /** Shot-taking: a name to show written, the satchel slots to show enclosed, and a stamp tick to freeze at (or -1). */
    public static String debugName;
    public static int[] debugEnclose;
    public static float debugStamp = -1;

    private static final ResourceLocation PAGE = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/gui/page_square.png");
    private static final int INK = 0xFF3B2A1E, SOFT_INK = 0xC06A4A30, FAINT_INK = 0x806A4A30, RED_INK = 0xFFA0302A, RIM = 0xFF8A5A32;
    private static final int WAX = 0xFFB03430, WAX_DARK = 0xFF7A2022, WAX_LIGHT = 0xFFD65C4C, BRASS = 0xFFC9A04A, BRASS_DARK = 0xFF8C6A2A;
    private static final int WOOD = 0xFF7A4E2C, WOOD_LIGHT = 0xFFA06A3E, VIOLET = 0xFF6A46B2, TEAL = 0xFF4E9690, TEAL_DARK = 0xFF2C6868;
    /** Ticks of the stamp: lifting (wind-up), coming down, the hit, the rebound; the letter flies off after. */
    private static final int LIFT = 3, HIT = 5, SETTLE = 8, FLY = 18;

    private final InteractionHand hand;
    private EditBox name;
    /** Satchel slots holding something a fluttergram carries, and which of them are enclosed, in order. */
    private final List<Integer> carried = new ArrayList<>();
    private final List<Integer> enclosed = new ArrayList<>();
    private Component note;
    private boolean noteBad;
    private float stamp = -1;
    private boolean asked, sent;
    private int flying = -1;
    private int completion;
    private String completionPrefix;
    private boolean completing;

    // the layout of the look in use
    private int x0, y0, w0, h0;
    private Rect nameLine, stampAt;
    private final Rect[] slots = new Rect[FluttergramItem.MAX_ENCLOSED];
    private final List<Rect> tiles = new ArrayList<>();

    record Rect(int x, int y, int w, int h) {
        boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }

        int cx() { return x + w / 2; }

        int cy() { return y + h / 2; }
    }

    public FluttergramScreen(InteractionHand hand) {
        super(Component.translatable("screen.witchsatelier.fluttergram"));
        this.hand = hand;
    }

    public static int lookIndex() {
        return Mth.clamp(look, 0, 2);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private Inventory inv() {
        return Minecraft.getInstance().player.getInventory();
    }

    private int ownSlot() {
        return hand == InteractionHand.MAIN_HAND ? inv().selected : Inventory.SLOT_OFFHAND;
    }

    @Override
    protected void init() {
        String typed = name == null ? "" : name.getValue();
        carried.clear();
        Inventory inv = inv();
        for (int s = 0; s < inv.items.size(); s++) if (s != ownSlot() && inv.getItem(s).is(FluttergramItem.LETTERS)) carried.add(s);
        if (ownSlot() != Inventory.SLOT_OFFHAND && inv.getItem(Inventory.SLOT_OFFHAND).is(FluttergramItem.LETTERS)) carried.add(Inventory.SLOT_OFFHAND);
        enclosed.removeIf(s -> !carried.contains(s));
        layout();
        name = new EditBox(font, nameLine.x(), nameLine.y(), nameLine.w(), nameLine.h(), Component.translatable("screen.witchsatelier.fluttergram.to"));
        name.setBordered(false);
        name.setMaxLength(FluttergramItem.MAX_NAME);
        name.setTextColor(INK);
        name.setTextColorUneditable(INK);
        name.setFilter(t -> t.chars().allMatch(c -> c == '_' || Character.isLetterOrDigit(c) && c < 128));
        name.setResponder(t -> {
            if (completing) return;
            completion = 0;
            completionPrefix = null;
            name.setSuggestion(suggest(t));
            if (noteBad) note = null;
        });
        name.setValue(debugName != null ? debugName : typed);
        addWidget(name);
        setInitialFocus(name);
        if (debugEnclose != null) {
            enclosed.clear();
            for (int s : debugEnclose) if (carried.contains(s) && enclosed.size() < slots.length) enclosed.add(s);
        }
    }

    /** Where everything sits for the look in use, centred on the screen. */
    private void layout() {
        tiles.clear();
        int look = lookIndex();
        if (look == 1) {
            w0 = 268; h0 = 150;
            x0 = (width - w0) / 2; y0 = Math.max(46, (height - h0) / 2 - 2);
            for (int i = 0; i < slots.length; i++) slots[i] = new Rect(x0 + 26 + i * 46, y0 - 34, 38, 44);
            nameLine = new Rect(x0 + 128, y0 + 76, 112, 10);
            stampAt = new Rect(x0 + w0 - 50, y0 + 12, 36, 42);
            int n = Math.min(carried.size(), 11);
            int tx = width / 2 - (n * 22 - 2) / 2;
            for (int i = 0; i < n; i++) tiles.add(new Rect(tx + i * 22, y0 + h0 + 22, 20, 20));
        } else if (look == 2) {
            w0 = 288; h0 = 178;
            x0 = (width - w0) / 2; y0 = (height - h0) / 2;
            for (int i = 0; i < slots.length; i++) slots[i] = new Rect(x0 + 14, y0 + 34 + i * 24, 140, 22);
            nameLine = new Rect(x0 + 190, y0 + 82, 86, 10);
            stampAt = new Rect(x0 + w0 - 54, y0 + 14, 40, 44);
            for (int i = 0; i < Math.min(carried.size(), 12); i++)
                tiles.add(new Rect(x0 + 14 + (i % 6) * 23, y0 + 126 + (i / 6) * 23, 20, 20));
        } else {
            w0 = 256; h0 = 196;
            x0 = (width - w0) / 2; y0 = (height - h0) / 2;
            nameLine = new Rect(x0 + 40, y0 + 18, 128, 10);
            for (int i = 0; i < slots.length; i++) slots[i] = new Rect(x0 + 18 + i * 52, y0 + 56, 42, 52);
            stampAt = new Rect(x0 + w0 - 62, y0 + 58, 44, 44);
            for (int i = 0; i < Math.min(carried.size(), 10); i++) tiles.add(new Rect(x0 + 18 + i * 22, y0 + h0 - 38, 20, 20));
        }
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (asked || sent) return true;
        if (stampAt.in(mx, my) && button == 0) {
            press();
            return true;
        }
        for (int i = 0; i < slots.length; i++) {
            if (slots[i].in(mx, my) && i < enclosed.size()) {
                enclosed.remove(i);
                sound(SoundEvents.BOOK_PAGE_TURN, 1.2f);
                return true;
            }
        }
        for (int i = 0; i < tiles.size(); i++) {
            if (!tiles.get(i).in(mx, my)) continue;
            Integer s = carried.get(i);
            if (enclosed.contains(s)) enclosed.remove(s);
            else if (enclosed.size() < slots.length) enclosed.add(s);
            else { say("screen.witchsatelier.fluttergram.full", true); return true; }
            if (noteBad) note = null;
            sound(SoundEvents.BOOK_PAGE_TURN, 1.4f);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            press();
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB && name.isFocused()) {
            complete();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private List<String> online(String prefix) {
        List<String> out = new ArrayList<>();
        var conn = Minecraft.getInstance().getConnection();
        if (conn == null) return out;
        String me = Minecraft.getInstance().player.getGameProfile().getName();
        String p = prefix.toLowerCase(Locale.ROOT);
        for (PlayerInfo info : conn.getOnlinePlayers()) {
            String n = info.getProfile().getName();
            if (!n.equals(me) && n.toLowerCase(Locale.ROOT).startsWith(p)) out.add(n);
        }
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    private String suggest(String typed) {
        if (typed.isEmpty()) return null;
        List<String> names = online(typed);
        return names.isEmpty() ? null : names.get(0).substring(typed.length());
    }

    /** Tab: the next online name starting with what was typed before the first Tab. */
    private void complete() {
        if (completionPrefix == null) completionPrefix = name.getValue();
        List<String> names = online(completionPrefix);
        if (names.isEmpty()) return;
        completing = true;
        name.setValue(names.get(Math.floorMod(completion, names.size())));
        completing = false;
        name.setSuggestion(null);
        completion++;
    }

    private void press() {
        if (asked || sent) return;
        if (name.getValue().isBlank()) { say("screen.witchsatelier.fluttergram.need_name", true); return; }
        if (enclosed.isEmpty()) { say("screen.witchsatelier.fluttergram.need_sheet", true); return; }
        note = null;
        asked = true;
        stamp = 0;
    }

    private void say(String key, boolean bad) {
        note = Component.translatable(key);
        noteBad = bad;
    }

    /** The server's word on the letter: it flew, and the screen folds it away; or it did not, and says why. */
    public void reply(LetterPayloads.Reply r) {
        note = Component.translatable(r.key(), r.arg());
        noteBad = !r.sent();
        if (r.sent()) {
            sent = true;
            flying = 0;
        } else {
            asked = false;
            stamp = -1;
        }
    }

    @Override
    public void tick() {
        super.tick();
        var p = Minecraft.getInstance().player;
        if (p == null || (!sent && !p.getItemInHand(hand).is(ModItems.FLUTTERGRAM.get()))) { onClose(); return; }
        if (debugStamp >= 0) { stamp = debugStamp; return; }
        if (stamp >= 0) {
            stamp++;
            if (stamp == HIT) sound(lookIndex() == 1 ? SoundEvents.BOOK_PUT : SoundEvents.WOOD_PLACE, lookIndex() == 1 ? 1.5f : 1.8f);
            if (stamp == HIT + 1 && asked) {
                PacketDistributor.sendToServer(new LetterPayloads.Send(hand, name.getValue().trim(), List.copyOf(enclosed)));
            }
        }
        if (flying >= 0 && stamp >= SETTLE && ++flying > FLY) onClose();
    }

    private static void sound(net.minecraft.sounds.SoundEvent s, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, 0.6f));
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float pt) {
        g.fill(0, 0, width, height, 0x58000000);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g, mx, my, pt);
        float t = stamp < 0 ? -1 : Math.min(stamp + (debugStamp >= 0 ? 0 : pt), 40);
        g.pose().pushPose();
        if (flying >= 0) {
            // folded up and away to the upper right, smaller as it goes
            float f = ease(Math.min(1, (flying + pt) / FLY));
            float cx = x0 + w0 / 2f, cy = y0 + h0 / 2f;
            g.pose().translate(cx + f * width * 0.45f, cy - f * height * 0.55f, 0);
            g.pose().scale(1 - 0.85f * f, 1 - 0.85f * f * 1.2f, 1);
            g.pose().translate(-cx, -cy, 0);
        }
        switch (lookIndex()) {
            case 1 -> envelope(g, mx, my, t);
            case 2 -> postcard(g, mx, my, t);
            default -> letter(g, mx, my, t);
        }
        g.pose().popPose();
        if (flying < 0) tooltip(g, mx, my);
    }

    /** The parchment letter: the name on a dotted line, three sheets clipped under it, a brass seal to press in wax. */
    private void letter(GuiGraphics g, int mx, int my, float t) {
        parchment(g, x0, y0, w0, h0, 1, 1, 1);
        g.drawString(font, Component.translatable("screen.witchsatelier.fluttergram.to"), x0 + 18, y0 + 19, SOFT_INK, false);
        dots(g, x0 + 38, y0 + 30, x0 + 172, FAINT_INK);
        drawName(g);
        noteLine(g, x0 + 40, y0 + 34);
        Component from = Component.translatable("screen.witchsatelier.fluttergram.from", Minecraft.getInstance().player.getGameProfile().getName());
        g.drawString(font, from, x0 + w0 - 18 - font.width(from), y0 + 19, FAINT_INK, false);
        g.drawString(font, Component.translatable("screen.witchsatelier.fluttergram.enclosed"), x0 + 18, y0 + 44, SOFT_INK, false);
        for (int i = 0; i < slots.length; i++) {
            Rect r = slots[i];
            if (i < enclosed.size()) {
                parchment(g, r.x(), r.y() + 2, r.w(), r.h() - 2, 0.97f, 0.94f, 0.88f);
                frame(g, r.x(), r.y() + 2, r.w(), r.h() - 2, RIM);
                sheet(g, inv().getItem(enclosed.get(i)), r.cx(), r.cy() + 3, 15);
                clip(g, r.cx() + 6, r.y() - 2);
            } else {
                dashed(g, r.x(), r.y() + 2, r.w(), r.h() - 2, FAINT_INK);
            }
        }
        // the seal: a brass stamp on a turned wooden knob, and the red wax it leaves
        Rect s = stampAt;
        float lift = stampLift(t, s.in(mx, my));
        if (t >= HIT) waxSeal(g, s.cx(), s.cy() + 4, 15, t);
        if (t < SETTLE + 6) brassStamp(g, s.cx(), s.cy() + 4 + lift, t >= SETTLE ? 1 - (t - SETTLE) / 6f : 1, t >= HIT && t < HIT + 2);
        Component press = Component.translatable("screen.witchsatelier.fluttergram.stamp");
        g.drawString(font, press, s.cx() - font.width(press) / 2, s.y() + s.h() + 6, SOFT_INK, false);
        g.drawString(font, Component.translatable("screen.witchsatelier.fluttergram.satchel"), x0 + 18, y0 + h0 - 50, SOFT_INK, false);
        satchel(g, mx, my, x0 + 18, y0 + h0 - 38);
    }

    /** The envelope: sheets tucked into its open pocket, the name written on its front, a postage stamp to postmark. */
    private void envelope(GuiGraphics g, int mx, int my, float t) {
        int lining = 0xFF96B0CE, paper = 0xFFE9DCBF, edge = 0xFFB89C70;
        // the open flap behind, lined in blue, and the sheets standing in the pocket
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        float top = y0, apex = y0 - 46;
        for (int side = 0; side < 2; side++) {
            float a = side == 0 ? x0 : x0 + w0, b = side == 0 ? x0 + w0 : x0, inA = side == 0 ? x0 + 3 : x0 + w0 - 3, inB = side == 0 ? x0 + w0 - 3 : x0 + 3;
            PageScreen.quad(vc, m, a, top, x0 + w0 / 2f, apex, x0 + w0 / 2f, apex, b, top, edge);
            PageScreen.quad(vc, m, inA, top, x0 + w0 / 2f, apex + 3, x0 + w0 / 2f, apex + 3, inB, top, lining);
        }
        g.flush();
        for (int i = 0; i < slots.length; i++) {
            Rect r = slots[i];
            if (i < enclosed.size()) {
                int lift = r.in(mx, my) && !asked ? -3 : 0;
                parchment(g, r.x(), r.y() + lift, r.w(), r.h() + 20, 0.98f, 0.95f, 0.9f);
                frame(g, r.x(), r.y() + lift, r.w(), r.h() + 20, RIM);
                sheet(g, inv().getItem(enclosed.get(i)), r.cx(), r.y() + 17 + lift, 13);
            } else {
                dashed(g, r.x() + 2, r.y() + 8, r.w() - 4, r.h() - 8, 0x90506070);
            }
        }
        // the envelope's front: the paper, the folds of its side flaps meeting in a V
        parchment(g, x0, y0, w0, h0, 1.0f, 0.95f, 0.86f);
        m = g.pose().last().pose();
        vc = g.bufferSource().getBuffer(RenderType.gui());
        tick(vc, m, x0 + 2, y0 + h0 - 2, x0 + w0 * 0.42f, y0 + h0 * 0.42f, 1, 0x50806040);
        tick(vc, m, x0 + w0 - 2, y0 + h0 - 2, x0 + w0 * 0.58f, y0 + h0 * 0.42f, 1, 0x50806040);
        g.flush();
        frame(g, x0, y0, w0, h0, edge);
        // the sender in the corner, the addressee across the middle
        Component from = Component.translatable("screen.witchsatelier.fluttergram.from", Minecraft.getInstance().player.getGameProfile().getName());
        g.drawString(font, from, x0 + 14, y0 + 14, FAINT_INK, false);
        g.drawString(font, Component.translatable("screen.witchsatelier.fluttergram.to"), x0 + 108, y0 + 77, SOFT_INK, false);
        line(g, x0 + 126, y0 + 88, x0 + 244, FAINT_INK);
        line(g, x0 + 126, y0 + 102, x0 + 244, 0x406A4A30);
        line(g, x0 + 126, y0 + 116, x0 + 244, 0x406A4A30);
        drawName(g);
        noteLine(g, x0 + 128, y0 + 92);
        // the postage stamp, and the postmark pressed over it
        Rect s = stampAt;
        float lift = stampLift(t, s.in(mx, my)) * 0.5f;
        postageStamp(g, s.x(), s.y() + Math.round(lift), s.w(), s.h());
        if (t >= 0) postmark(g, s.x() - 4, s.cy() + 2, 17, t);
        Component press = Component.translatable("screen.witchsatelier.fluttergram.stamp");
        g.drawString(font, press, Math.min(s.cx() - font.width(press) / 2, x0 + w0 - 8 - font.width(press)), s.y() + s.h() + 4, SOFT_INK, false);
        // what one carries, laid out on a strip of paper below
        int n = tiles.size();
        int bx = tiles.isEmpty() ? width / 2 - 80 : tiles.get(0).x() - 8, bw = Math.max(160, n * 22 + 14);
        parchment(g, bx, y0 + h0 + 8, bw, 40, 0.98f, 0.95f, 0.9f);
        Component sat = Component.translatable("screen.witchsatelier.fluttergram.satchel");
        g.drawString(font, sat, bx + 6, y0 + h0 + 11, SOFT_INK, false);
        satchel(g, mx, my, bx + 8, y0 + h0 + 22);
    }

    /** The postcard: a ledger of the enclosed sheets on the left, the address on the right, an inked seal in its box. */
    private void postcard(GuiGraphics g, int mx, int my, float t) {
        parchment(g, x0, y0, w0, h0, 1, 0.97f, 0.92f);
        frame(g, x0 + 4, y0 + 4, w0 - 8, h0 - 8, 0x60806040);
        int split = x0 + 166;
        vline(g, split, y0 + 16, y0 + h0 - 16, FAINT_INK);
        g.drawString(font, Component.translatable("screen.witchsatelier.fluttergram.enclosed"), x0 + 14, y0 + 18, SOFT_INK, false);
        for (int i = 0; i < slots.length; i++) {
            Rect r = slots[i];
            line(g, r.x(), r.y() + r.h(), r.x() + r.w(), FAINT_INK);
            g.drawString(font, (i + 1) + ".", r.x(), r.y() + 8, FAINT_INK, false);
            if (i < enclosed.size()) {
                ItemStack st = inv().getItem(enclosed.get(i));
                sheet(g, st, r.x() + 20, r.y() + 11, 9);
                String label = font.plainSubstrByWidth(st.getHoverName().getString(), r.w() - 40);
                g.drawString(font, label, r.x() + 34, r.y() + 8, INK, false);
                if (r.in(mx, my) && !asked) g.drawString(font, "x", r.x() + r.w() - 8, r.y() + 8, RED_INK, false);
            }
        }
        g.drawString(font, Component.translatable("screen.witchsatelier.fluttergram.satchel"), x0 + 14, y0 + 114, SOFT_INK, false);
        satchel(g, mx, my, -1, -1);
        // the address side
        g.drawString(font, Component.translatable("screen.witchsatelier.fluttergram.to"), split + 8, y0 + 83, SOFT_INK, false);
        line(g, split + 22, y0 + 94, x0 + w0 - 14, FAINT_INK);
        Component from = Component.translatable("screen.witchsatelier.fluttergram.from", Minecraft.getInstance().player.getGameProfile().getName());
        g.drawString(font, from, split + 8, y0 + 118, FAINT_INK, false);
        line(g, split + 8, y0 + 130, x0 + w0 - 14, 0x406A4A30);
        line(g, split + 8, y0 + 146, x0 + w0 - 14, 0x406A4A30);
        drawName(g);
        noteLine(g, split + 8, y0 + 98);
        Rect s = stampAt;
        dashed(g, s.x(), s.y(), s.w(), s.h(), FAINT_INK);
        float lift = stampLift(t, s.in(mx, my));
        if (t >= HIT) inkSeal(g, s.cx(), s.cy(), 16, t);
        if (t < SETTLE + 6) inkStamp(g, s.cx() - (t < 0 ? 22 : Math.max(0, 22 - t * 6)), s.cy() + lift - (t < 0 ? 8 : 0),
                t >= SETTLE ? 1 - (t - SETTLE) / 6f : 1);
        Component press = Component.translatable("screen.witchsatelier.fluttergram.stamp");
        g.drawString(font, press, Math.min(s.cx() - font.width(press) / 2, x0 + w0 - 8 - font.width(press)), s.y() + s.h() + 4, SOFT_INK, false);
    }

    /** The sheets one carries, as small parchment tiles; the enclosed ones sunk and faded. */
    private void satchel(GuiGraphics g, int mx, int my, int x, int y) {
        if (tiles.isEmpty()) {
            if (x >= 0) g.drawString(font, Component.translatable("screen.witchsatelier.fluttergram.none"), x, y + 6, FAINT_INK, false);
            else g.drawString(font, Component.translatable("screen.witchsatelier.fluttergram.none"), x0 + 14, y0 + 132, FAINT_INK, false);
            return;
        }
        for (int i = 0; i < tiles.size(); i++) {
            Rect r = tiles.get(i);
            boolean in = enclosed.contains(carried.get(i));
            boolean hover = r.in(mx, my) && !asked;
            int dy = hover && !in ? -1 : 0;
            if (in) {
                dashed(g, r.x(), r.y(), r.w(), r.h(), FAINT_INK);
                RenderSystem.enableBlend();
                g.setColor(1, 1, 1, 0.35f);
                g.renderItem(inv().getItem(carried.get(i)), r.x() + 2, r.y() + 2);
                g.setColor(1, 1, 1, 1);
            } else {
                parchment(g, r.x(), r.y() + dy, r.w(), r.h(), hover ? 1 : 0.96f, hover ? 0.98f : 0.92f, hover ? 0.92f : 0.85f);
                frame(g, r.x(), r.y() + dy, r.w(), r.h(), hover ? INK : RIM);
                g.renderItem(inv().getItem(carried.get(i)), r.x() + 2, r.y() + 2 + dy);
            }
        }
    }

    private void tooltip(GuiGraphics g, int mx, int my) {
        if (asked) return;
        for (int i = 0; i < tiles.size(); i++)
            if (tiles.get(i).in(mx, my)) { g.renderTooltip(font, inv().getItem(carried.get(i)), mx, my); return; }
        for (int i = 0; i < Math.min(slots.length, enclosed.size()); i++)
            if (slots[i].in(mx, my)) { g.renderTooltip(font, inv().getItem(enclosed.get(i)), mx, my); return; }
    }

    /** The name as written in ink, with no shadow under it: the edit box only takes the typing. */
    private void drawName(GuiGraphics g) {
        String v = name.getValue();
        int x = nameLine.x(), y = nameLine.y() + 1;
        g.drawString(font, v, x, y, INK, false);
        String rest = suggest(v);
        if (rest != null && !asked) g.drawString(font, rest, x + font.width(v), y, FAINT_INK, false);
        if (name.isFocused() && !asked && (System.currentTimeMillis() / 500) % 2 == 0) {
            int cx = x + font.width(v.substring(0, Math.min(v.length(), name.getCursorPosition())));
            g.fill(cx, y - 1, cx + 1, y + font.lineHeight - 1, INK);
        }
    }

    private void noteLine(GuiGraphics g, int x, int y) {
        if (note == null) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1);
        g.drawString(font, note, 0, 0, noteBad ? RED_INK : SOFT_INK, false);
        g.pose().popPose();
    }

    /**
     * How high the stamp rides over its mark: a little up when pointed at; pressed, it lifts first (the wind-up), comes
     * down fast onto the paper, sinks a touch on the hit and comes back to rest.
     */
    private static float stampLift(float t, boolean hover) {
        if (t < 0) return hover ? -3 : 0;
        if (t < LIFT) return Mth.lerp(ease(t / LIFT), hover ? -3 : 0, -9);
        if (t < HIT) { float u = (t - LIFT) / (HIT - LIFT); return Mth.lerp(u * u, -9, 1.5f); }
        if (t < SETTLE) return Mth.lerp(ease((t - HIT) / (SETTLE - HIT)), 1.5f, 0);
        return Mth.lerp(ease((t - SETTLE) / 6f), 0, -14);
    }

    static float ease(float u) {
        u = Mth.clamp(u, 0, 1);
        return u * u * (3 - 2 * u);
    }

    // ---------------------------------------------------------------- pieces

    private void parchment(GuiGraphics g, int x, int y, int w, int h, float r, float gr, float b) {
        g.setColor(r, gr, b, 1);
        g.blit(PAGE, x, y, w, h, 0, 0, 256, 256, 256, 256);
        g.setColor(1, 1, 1, 1);
    }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int argb) {
        g.fill(x, y, x + w, y + 1, argb);
        g.fill(x, y + h - 1, x + w, y + h, argb);
        g.fill(x, y, x + 1, y + h, argb);
        g.fill(x + w - 1, y, x + w, y + h, argb);
    }

    private static void dashed(GuiGraphics g, int x, int y, int w, int h, int argb) {
        for (int i = 0; i < w; i += 4) {
            g.fill(x + i, y, Math.min(x + w, x + i + 2), y + 1, argb);
            g.fill(x + i, y + h - 1, Math.min(x + w, x + i + 2), y + h, argb);
        }
        for (int i = 0; i < h; i += 4) {
            g.fill(x, y + i, x + 1, Math.min(y + h, y + i + 2), argb);
            g.fill(x + w - 1, y + i, x + w, Math.min(y + h, y + i + 2), argb);
        }
    }

    private static void dots(GuiGraphics g, int x, int y, int x1, int argb) {
        for (int i = x; i < x1; i += 3) g.fill(i, y, i + 1, y + 1, argb);
    }

    private static void line(GuiGraphics g, int x, int y, int x1, int argb) {
        g.fill(x, y, x1, y + 1, argb);
    }

    private static void vline(GuiGraphics g, int x, int y, int y1, int argb) {
        g.fill(x, y, x + 1, y1, argb);
    }

    private static void tick(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, float w, int argb) {
        float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-3f) return;
        float nx = -dy / len * w / 2, ny = dx / len * w / 2;
        PageScreen.quad(vc, m, x0 - nx, y0 - ny, x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, argb);
    }

    private static void ring(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, float w, int argb, int seg) {
        float r0 = Math.max(0, r - w / 2), r1 = r + w / 2;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            PageScreen.quad(vc, m, cx + c1 * r1, cy + s1 * r1, cx + c0 * r1, cy + s0 * r1, cx + c0 * r0, cy + s0 * r0, cx + c1 * r0, cy + s1 * r0, argb);
        }
    }

    /** A sheet as it is shown: a drawn page as its glyph in ink on a scrap of parchment, anything else as its item. */
    private void sheet(GuiGraphics g, ItemStack st, int cx, int cy, int r) {
        GlyphPages gp = st.get(ModComponents.GLYPH_PAGES.get());
        GlyphPages.Page page = gp == null || gp.pages().isEmpty() ? null : gp.page(Math.floorMod(gp.current(), gp.pages().size()));
        if (page != null && !page.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 50);
            Matrix4f m = g.pose().last().pose();
            VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
            float w = (float) Math.max(0.7, PageService.PAGE_INK * r * 0.4);
            for (GlyphPages.PageStroke s : page.strokes()) {
                int ink = s.ink().invisible ? 0x70503A90 : s.ink().color | 0xFF000000;
                PageScreen.line(vc, m, s.pts(), s.pts().length / 2, cx, cy, r, w, ink);
            }
            g.flush();
            g.pose().popPose();
            return;
        }
        g.pose().pushPose();
        float k = r / 9f;
        g.pose().translate(cx - 8 * k, cy - 8 * k, 0);
        g.pose().scale(k, k, 1);
        g.renderItem(st, 0, 0);
        g.pose().popPose();
    }

    /** A brass paper clip holding a sheet. */
    private static void clip(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 5, y + 1, BRASS_DARK);
        g.fill(x, y, x + 1, y + 11, BRASS_DARK);
        g.fill(x + 4, y, x + 5, y + 9, BRASS);
        g.fill(x + 2, y + 2, x + 3, y + 9, BRASS);
        g.fill(x, y + 10, x + 3, y + 11, BRASS_DARK);
    }

    /** The seal stamp seen from above and a little in front: a brass foot, a wooden knob; squashed a touch on the hit. */
    private static void brassStamp(GuiGraphics g, float cx, float cy, float alpha, boolean hit) {
        if (alpha <= 0) return;
        int a = Math.round(alpha * 255) << 24;
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        float sq = hit ? 1.08f : 1;
        // its shadow on the paper, closer and darker the lower it comes
        PageScreen.disc(vc, m, cx + 2, cy + 3, 14 * sq, 0x30000000, 32);
        PageScreen.disc(vc, m, cx, cy, 14 * sq, a | (BRASS_DARK & 0xFFFFFF), 32);
        PageScreen.disc(vc, m, cx, cy - 1, 12.5f * sq, a | (BRASS & 0xFFFFFF), 32);
        ring(vc, m, cx, cy - 1, 8, 1, a | (BRASS_DARK & 0xFFFFFF), 24);
        // the knob rising from it
        PageScreen.disc(vc, m, cx, cy - 8, 7, a | (WOOD & 0xFFFFFF), 24);
        PageScreen.quad(vc, m, cx - 4, cy - 1, cx + 4, cy - 1, cx + 4, cy - 8, cx - 4, cy - 8, a | (WOOD & 0xFFFFFF));
        PageScreen.disc(vc, m, cx - 2, cy - 10, 2.5f, a | (WOOD_LIGHT & 0xFFFFFF), 12);
        g.flush();
    }

    /** The red wax it leaves: a blob a little out of round, its rim darker, the fluttergram's mark pressed into it. */
    private static void waxSeal(GuiGraphics g, float cx, float cy, float r, float t) {
        float grow = ease((t - HIT) / 2f);
        r *= 0.8f + 0.2f * grow;
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        for (int i = 0; i < 7; i++) {
            double a = i * Math.PI * 2 / 7 + 0.4;
            PageScreen.disc(vc, m, cx + (float) Math.cos(a) * r * 0.62f, cy + (float) Math.sin(a) * r * 0.62f, r * 0.42f, WAX_DARK, 16);
        }
        PageScreen.disc(vc, m, cx, cy, r * 0.86f, WAX_DARK, 32);
        PageScreen.disc(vc, m, cx, cy, r * 0.74f, WAX, 32);
        ring(vc, m, cx, cy, r * 0.52f, 1.2f, WAX_DARK, 28);
        mark(vc, m, cx, cy, r * 0.34f, WAX_DARK);
        PageScreen.disc(vc, m, cx - r * 0.35f, cy - r * 0.4f, r * 0.12f, WAX_LIGHT, 10);
        g.flush();
    }

    /** The fluttergram's mark: a folded letter, its flap a V. */
    private static void mark(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, int argb) {
        float w = r, h = r * 0.68f, lw = Math.max(1f, r * 0.18f);
        tick(vc, m, cx - w, cy - h, cx + w, cy - h, lw, argb);
        tick(vc, m, cx - w, cy + h, cx + w, cy + h, lw, argb);
        tick(vc, m, cx - w, cy - h, cx - w, cy + h, lw, argb);
        tick(vc, m, cx + w, cy - h, cx + w, cy + h, lw, argb);
        tick(vc, m, cx - w, cy - h, cx, cy + h * 0.2f, lw, argb);
        tick(vc, m, cx + w, cy - h, cx, cy + h * 0.2f, lw, argb);
    }

    /** A postage stamp: a perforated edge, a teal field, the folded letter drawn on it. */
    private static void postageStamp(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y + 1, x + w + 1, y + h + 1, 0x30000000);
        g.fill(x, y, x + w, y + h, 0xFFF2EAD6);
        for (int i = 1; i < w; i += 3) {
            g.fill(x + i, y, x + i + 1, y + 1, 0x00000000);
            g.fill(x + i, y, x + i + 1, y + 1, 0xFFB89C70);
            g.fill(x + i, y + h - 1, x + i + 1, y + h, 0xFFB89C70);
        }
        for (int i = 1; i < h; i += 3) {
            g.fill(x, y + i, x + 1, y + i + 1, 0xFFB89C70);
            g.fill(x + w - 1, y + i, x + w, y + i + 1, 0xFFB89C70);
        }
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, TEAL);
        frame(g, x + 3, y + 3, w - 6, h - 6, TEAL_DARK);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        float cx = x + w / 2f, cy = y + h / 2f + 1;
        PageScreen.quad(vc, m, cx - 9, cy - 6, cx - 9, cy + 6, cx + 9, cy + 6, cx + 9, cy - 6, 0xFFF2EAD6);
        mark(vc, m, cx, cy, 9, TEAL_DARK);
        PageScreen.disc(vc, m, cx + 9, cy - 9, 2.2f, 0xFFE0C060, 12);
        g.flush();
    }

    /** The postmark: an inked ring with the wavy cancel lines, pressed down over the stamp's corner. */
    private static void postmark(GuiGraphics g, float cx, float cy, float r, float t) {
        float u = ease(Math.min(1, t / HIT));
        float scale = t >= HIT ? 1 : 1.35f - 0.35f * u;
        float alpha = t >= HIT ? 0.85f : 0.18f + 0.25f * u;
        int ink = (Math.round(alpha * 255) << 24) | 0x2E2A4A;
        g.pose().pushPose();
        g.pose().translate(cx, cy - (t >= HIT ? 0 : 10 * (1 - u)), 0);
        g.pose().scale(scale, scale, 1);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        ring(vc, m, 0, 0, r, 1.6f, ink, 36);
        ring(vc, m, 0, 0, r - 4, 0.9f, ink, 30);
        for (int k = 0; k < 3; k++) {
            float yy = -6 + k * 6;
            for (int i = 0; i < 10; i++) {
                float xa = r + 2 + i * 3, xb = xa + 3;
                tick(vc, m, xa, yy + Mth.sin(i * 1.3f) * 1.4f, xb, yy + Mth.sin((i + 1) * 1.3f) * 1.4f, 1.2f, ink);
            }
        }
        mark(vc, m, 0, 0, r * 0.38f, ink);
        g.flush();
        g.pose().popPose();
    }

    /** The postcard's stamp: a round wooden-handled stamp, its face inked violet. */
    private static void inkStamp(GuiGraphics g, float cx, float cy, float alpha) {
        if (alpha <= 0) return;
        int a = Math.round(alpha * 255) << 24;
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        PageScreen.disc(vc, m, cx + 2, cy + 4, 13, 0x28000000, 28);
        PageScreen.disc(vc, m, cx, cy, 13, a | 0x4A3A60, 28);
        PageScreen.disc(vc, m, cx, cy - 2, 11.5f, a | (WOOD & 0xFFFFFF), 28);
        PageScreen.quad(vc, m, cx - 3, cy - 2, cx + 3, cy - 2, cx + 3, cy - 14, cx - 3, cy - 14, a | (WOOD & 0xFFFFFF));
        PageScreen.disc(vc, m, cx, cy - 15, 5, a | (WOOD_LIGHT & 0xFFFFFF), 16);
        PageScreen.disc(vc, m, cx - 1.5f, cy - 16.5f, 1.6f, a | 0xD8A070, 8);
        g.flush();
    }

    /** What the ink stamp leaves: a violet ring round the fluttergram's mark, a little broken where the ink ran thin. */
    private static void inkSeal(GuiGraphics g, float cx, float cy, float r, float t) {
        float grow = ease((t - HIT) / 2f);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        int ink = (Math.round((0.55f + 0.35f * grow) * 255) << 24) | (VIOLET & 0xFFFFFF);
        int seg = 40;
        for (int i = 0; i < seg; i++) {
            if (i % 9 == 4) continue;
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            tick(vc, m, cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, 2f, ink);
        }
        ring(vc, m, cx, cy, r - 4, 0.8f, ink, 30);
        mark(vc, m, cx, cy, r * 0.45f, ink);
        g.flush();
    }
}
