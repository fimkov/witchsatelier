package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The palm quire's quick spell menu: the quire's drawn pages as small parchment discs on a thin ink ring round the
 * crosshair, twelve at a time (the wheel turns to the next twelve). Pointing at a page and letting the key go, or
 * clicking it, turns the quire to that page and closes its ring, as the close-ring key does.
 */
public class QuireMenuScreen extends Screen {
    private static final ResourceLocation PARCHMENT = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/gui/page_round.png");
    static final int PER_RING = 12;
    private static final int INK = 0xFF3B2A1E, RIM = 0xFF8A5A32, LIGHT_INK = 0xFFF4E2B0, RING_LINE = 0xCCEFE3C4;

    private final InteractionHand hand;
    /** The drawn pages of the quire, by page number; empty pages are left out. */
    private final List<Integer> pages = new ArrayList<>();
    private int set;
    private int hovered = -1;
    /** Shot-taking: the page to show as pointed at instead of the mouse's, or -1. */
    public static int debugHover = -1;

    public QuireMenuScreen(InteractionHand hand) {
        super(Component.translatable("screen.witchsatelier.quire_menu"));
        this.hand = hand;
        GlyphPages gp = stack().get(ModComponents.GLYPH_PAGES.get());
        if (gp != null) for (int i = 0; i < gp.pages().size(); i++) if (!gp.page(i).isEmpty()) pages.add(i);
        int cur = gp == null ? 0 : pages.indexOf(gp.current());
        set = cur < 0 ? 0 : cur / PER_RING;
    }

    /** The hand that holds a palm quire, the off hand's first, or null. */
    public static InteractionHand quireHand() {
        var p = Minecraft.getInstance().player;
        if (p == null) return null;
        if (PageKind.of(p.getOffhandItem()) == PageKind.PALM_QUIRE) return InteractionHand.OFF_HAND;
        if (PageKind.of(p.getMainHandItem()) == PageKind.PALM_QUIRE) return InteractionHand.MAIN_HAND;
        return null;
    }

    private ItemStack stack() {
        return Minecraft.getInstance().player.getItemInHand(hand);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<Integer> shown() {
        int from = Math.min(set * PER_RING, Math.max(0, pages.size() - 1));
        return pages.subList(Math.min(from, pages.size()), Math.min(pages.size(), from + PER_RING));
    }

    private float ringRadius() {
        return Math.min(width, height) * 0.30f;
    }

    private float discRadius() {
        return Math.min(ringRadius() * 0.17f, 24);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0x48000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (PageKind.of(stack()) != PageKind.PALM_QUIRE) { onClose(); return; }
        List<Integer> shown = shown();
        float cx = width / 2f, cy = height / 2f, R = ringRadius(), dr = discRadius();
        hovered = debugHover >= 0 ? debugHover : pick(mouseX, mouseY, shown.size());

        RenderSystem.enableBlend();
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        // the thin dotted ring the pages sit on
        int dots = (int) (R * Math.PI * 2 / 7);
        for (int i = 0; i < dots; i++) {
            double a = i * Math.PI * 2 / dots;
            PageScreen.disc(vc, m, cx + (float) Math.cos(a) * R, cy + (float) Math.sin(a) * R, 0.6f, RING_LINE, 6);
        }
        if (hovered >= 0) {
            double a = angle(hovered, shown.size());
            float big = dr * 1.3f, centre = centreRadius();
            float x0 = cx + (float) Math.cos(a) * centre, y0 = cy + (float) Math.sin(a) * centre;
            float x1 = cx + (float) Math.cos(a) * (R - big - 4), y1 = cy + (float) Math.sin(a) * (R - big - 4);
            tick(vc, m, x0, y0, x1, y1, 1.2f, RING_LINE);
        }
        g.flush();

        GlyphPages gp = stack().get(ModComponents.GLYPH_PAGES.get());
        for (int i = 0; i < shown.size(); i++) {
            double a = angle(i, shown.size());
            boolean big = i == hovered;
            float r = big ? dr * 1.3f : dr;
            float x = cx + (float) Math.cos(a) * R, y = cy + (float) Math.sin(a) * R;
            parchmentDisc(g, x, y, r, big ? 1.6f : 1f);
            glyph(g, gp.page(shown.get(i)), x, y, r * 0.95f);
            String name = PageService.quireName(stack(), shown.get(i));
            if (!name.isEmpty()) {
                int w = font.width(name);
                int alpha = big ? 0xFF : 0xD8;
                g.drawString(font, name, Math.round(x - w / 2f), Math.round(y + r + 3), (alpha << 24) | (LIGHT_INK & 0xFFFFFF), true);
            }
        }

        // the middle: the page pointed at, by name and number
        float c = centreRadius();
        parchmentDisc(g, cx, cy, c, 1f);
        if (hovered >= 0) {
            int pg = shown.get(hovered);
            String name = PageService.quireName(stack(), pg);
            Component num = Component.translatable("screen.witchsatelier.quire_menu.page", pg + 1);
            if (!name.isEmpty()) {
                float scale = Math.min(1f, (c * 1.8f) / Math.max(1, font.width(name)));
                g.pose().pushPose();
                g.pose().translate(cx, cy - font.lineHeight * 0.9f, 0);
                g.pose().scale(scale, scale, 1);
                g.drawString(font, name, -font.width(name) / 2, 0, INK, false);
                g.pose().popPose();
                g.drawString(font, num, Math.round(cx - font.width(num) / 2f), Math.round(cy + 2), 0xB06A4A30, false);
            } else {
                g.drawString(font, num, Math.round(cx - font.width(num) / 2f), Math.round(cy - font.lineHeight / 2f), INK, false);
            }
        }

        if (pages.size() > PER_RING) {
            int from = set * PER_RING + 1, to = Math.min(pages.size(), from + PER_RING - 1);
            Component more = Component.translatable("screen.witchsatelier.quire_menu.more", from, to, pages.size());
            // under the ring, kept clear of the hotbar
            int y = Math.round(Math.min(cy + R + dr * 1.3f + font.lineHeight + 8, height - 26 - font.lineHeight));
            g.drawString(font, more, Math.round(cx - font.width(more) / 2f), y, 0xCCF4E2B0, true);
        }
        if (pages.isEmpty()) {
            Component none = Component.translatable("screen.witchsatelier.quire_menu.empty");
            g.drawString(font, none, Math.round(cx - font.width(none) / 2f), Math.round(cy + c + 6), 0xCCF4E2B0, true);
        }
    }

    private float centreRadius() {
        return Math.max(discRadius() * 1.75f, 30);
    }

    private static double angle(int i, int n) {
        return -Math.PI / 2 + i * Math.PI * 2 / Math.max(1, n);
    }

    /** The page pointed at: the one in the mouse's direction from the middle, once the mouse is off the middle disc. */
    private int pick(double mx, double my, int n) {
        if (n == 0) return -1;
        double dx = mx - width / 2.0, dy = my - height / 2.0;
        if (Math.hypot(dx, dy) < centreRadius() * 0.8) return -1;
        double a = Math.atan2(dy, dx) + Math.PI / 2;
        double step = Math.PI * 2 / n;
        return Math.floorMod((int) Math.round(a / step), n);
    }

    private static void tick(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, float w, int argb) {
        float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-3f) return;
        float nx = -dy / len * w / 2, ny = dx / len * w / 2;
        PageScreen.quad(vc, m, x0 - nx, y0 - ny, x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, argb);
    }

    private void parchmentDisc(GuiGraphics g, float x, float y, float r, float rim) {
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        PageScreen.disc(vc, m, x, y, r + rim, RIM, 48);
        g.flush();
        int size = Math.round(r * 2);
        RenderSystem.enableBlend();
        g.blit(PARCHMENT, Math.round(x - r), Math.round(y - r), size, size, 0, 0, 256, 256, 256, 256);
    }

    private void glyph(GuiGraphics g, GlyphPages.Page page, float x, float y, float r) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        float w = (float) Math.max(0.8, PageService.PAGE_INK * r * 0.4);
        for (GlyphPages.PageStroke s : page.strokes()) {
            int ink = s.ink().invisible ? 0x70503A90 : s.ink().color | 0xFF000000;
            PageScreen.line(vc, m, s.pts(), s.pts().length / 2, x, y, r, w * s.widthScale(), ink, 0.7f);
        }
        g.flush();
        g.pose().popPose();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        int sets = (pages.size() + PER_RING - 1) / PER_RING;
        if (sy != 0 && sets > 1) {
            set = Math.floorMod(set + (sy > 0 ? -1 : 1), sets);
            Minecraft.getInstance().player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.4f, 1.4f);
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && choose()) return true;
        if (button == 1) { onClose(); return true; }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        // letting go of the menu's key on a page casts it, as a pie menu does
        if (ClientKeys.QUIRE_MENU.matchesMouse(button) && choose()) return true;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (ClientKeys.QUIRE_MENU.matches(key, scan) && choose()) return true;
        return super.keyReleased(key, scan, mods);
    }

    private boolean choose() {
        List<Integer> shown = shown();
        if (hovered < 0 || hovered >= shown.size()) return false;
        PacketDistributor.sendToServer(new Payloads.QuireCast(shown.get(hovered)));
        onClose();
        return true;
    }
}
