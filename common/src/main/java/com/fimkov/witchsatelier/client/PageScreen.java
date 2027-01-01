package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.DrawingSheetBlockEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.DrawingPoses;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageFlow;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.ImaginedRing;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.recognize.RingFinder;
import com.fimkov.witchsatelier.item.StencilItem;
import com.fimkov.witchsatelier.item.artifact.Awakening;
import com.fimkov.witchsatelier.glyph.page.GlyphStamp;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.network.Net;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class PageScreen extends Screen {
    private static final int PARCHMENT = 0xFFE9DEC2;
    private static final int PAPER = 0xFFF3EFE4;
    private static final int EDGE = 0xFF6B4E2E;

    private final InteractionHand hand;
    /** The Drawing Sheet this screen draws on where it lies, or null for a page held in {@link #hand}. */
    private final BlockPos sheet;
    private int page;
    /** Which spread of the current entry's text is open, when the text runs on past one page. */
    private int part;
    private float[] cur = new float[512];
    private int count;
    private int strokeWidth = BrushSize.width();
    private final DrawArms.InkOverlap inkOverlap = new DrawArms.InkOverlap();
    private boolean drawing, erasing;
    /** The rub under way: the brush's path not yet sent, in page units, and on which page. */
    private final float[] rubPath = new float[PageService.MAX_RUB_POINTS * 2];
    private int rubCount, rubFresh, rubPage;
    private long lastRub;
    /** How far the rubbing hand has travelled, which rocks it to and fro. */
    private float rubTravel;
    private double rubLastX, rubLastY;
    private long lastScratch;
    /** Ink left for the stroke under way, in the same units the server charges, so a long stroke stops where the pen runs dry. */
    private double budget;
    private boolean dryWarned;
    /** The pen cursor's tilt, -1..1, following the hand's sideways speed. */
    private float lean;
    private long leanNanos;
    private double leanX;

    /**
     * The shortest move that adds a point: the same share of the line's width as on the ground, so a page
     * stroke is as evenly spaced as a ground stroke and does not use the page's point allowance up faster.
     */
    private static final float STEP = (float) (PageService.PAGE_INK * ClientDrawing.STEP_PER_WIDTH);

    public PageScreen(InteractionHand hand) {
        super(Component.translatable("screen.witchsatelier.page"));
        this.hand = hand;
        this.sheet = null;
        ItemStack st = stack();
        GlyphPages gp = st.get(ModComponents.GLYPH_PAGES.get());
        this.page = gp == null ? 0 : gp.current();
    }

    public PageScreen(InteractionHand hand, int page) {
        this(hand);
        this.page = page;
    }

    /** Opens the Drawing Sheet lying at that place. */
    public PageScreen(BlockPos sheet) {
        super(Component.translatable("screen.witchsatelier.page"));
        this.hand = InteractionHand.MAIN_HAND;
        this.sheet = sheet.immutable();
        this.page = 0;
    }

    private ItemStack stack() {
        if (sheet != null) return sheetStack();
        return Minecraft.getInstance().player.getItemInHand(hand);
    }

    private PageKind kind() {
        if (sheet != null) return sheetEntity() == null ? null : PageKind.SHEET;
        return PageKind.of(stack());
    }

    /**
     * A book only read here (an old grimoire): its glyphs are lasting ink, copied by tracing them in the world, so the
     * screen shows it held open to read, with no pen hand, rag, drawing cursor or stroke.
     */
    private boolean reading() {
        PageKind k = kind();
        return k != null && k.readOnly();
    }

    private GlyphPages.Page sheetPage;
    private ItemStack sheetStack = ItemStack.EMPTY;

    private DrawingSheetBlockEntity sheetEntity() {
        var level = Minecraft.getInstance().level;
        return sheet != null && level != null && level.getBlockEntity(sheet) instanceof DrawingSheetBlockEntity be ? be : null;
    }

    /**
     * The sheet's page dressed as a held page, so the screen reads it as it reads any other. It is made again only when
     * the sheet's page changes, which keeps the answered-on page of a stroke on its way the same object until then.
     */
    private ItemStack sheetStack() {
        DrawingSheetBlockEntity be = sheetEntity();
        if (be == null) return ItemStack.EMPTY;
        if (sheetStack.isEmpty() || be.page() != sheetPage) {
            sheetPage = be.page();
            sheetStack = new ItemStack(ModItems.DRAWING_SHEET.get());
            sheetStack.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(sheetPage), 0));
        }
        return sheetStack;
    }

    /** The drawing pose shows a page held in a hand; drawing on a sheet lying on a desk takes none. */
    private void pose(byte state) {
        if (sheet == null) PenPoses.local(hand, state);
    }

    @Override
    public void tick() {
        super.tick();
        if (closing() && Util.getMillis() - closingAt >= CLOSE_MS) {
            super.onClose();
            return;
        }
        var player = Minecraft.getInstance().player;
        if (sheet != null && (player == null || sheetEntity() == null || !player.canInteractWithBlock(sheet, 1.0))) onClose();
    }

    private float radius() {
        PageKind k = kind();
        // armour and weapons are held a little further off, so the whole piece shows round the ring
        float fit = k == PageKind.HELMET ? 0.5f : k == PageKind.CHESTPLATE ? 0.45f : k == PageKind.LEGGINGS ? 0.42f : k == PageKind.BLADE ? 0.62f : 1;
        return Math.min(width, height) * 0.36f * fit;
    }

    private float[] toPage(double mx, double my) {
        PageKind k = kind();
        float r = radius(), cx = width / 2f;
        if (k != null && k.book()) {
            r = Math.min(r, width / 4.5f);
            cx = width / 2f + r;
        }
        return new float[]{(float) ((mx - cx) / r), (float) (-(my - height / 2.0) / r)};
    }

    private boolean onPage(float[] p) {
        PageKind k = kind();
        if (k == null || pageCount() == 0) return false;
        if (k == PageKind.BOOTS) return PageKind.Soles.PLAIN.contains(p[0], p[1]);
        // anywhere on the flat of the blade, so a stroke may run from one small ring into the next and link them
        if (k == PageKind.BLADE) return Math.abs(p[1]) <= 0.56f && Math.abs(p[0]) <= 1.56f;
        return k.round ? p[0] * p[0] + p[1] * p[1] <= 1.0f : Math.abs(p[0]) <= 1 && Math.abs(p[1]) <= 1;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float shown = shown() * debugDim;
        DrawSurface.blur(shown, partialTick);
        DrawSurface.background(g, width, height, shown);
    }

    // ---- coming up and going away ------------------------------------------------------------------------------

    private static final float OPEN_MS = 340, CLOSE_MS = 260;
    private long openedAt = -1, closingAt = -1;

    /**
     * How far the screen is up, 0..1: the thing is lifted into view from below and the world behind softens as it comes,
     * and both go back the same way when it is put away.
     */
    float shown() {
        long now = Util.getMillis();
        if (openedAt < 0) openedAt = now;
        float up = Mth.clamp((now - openedAt) / OPEN_MS, 0, 1);
        up = 1 - (1 - up) * (1 - up) * (1 - up);
        if (closingAt < 0) return up;
        float down = Mth.clamp((now - closingAt) / CLOSE_MS, 0, 1);
        return Math.min(up, 1 - down * down);
    }

    private boolean closing() {
        return closingAt >= 0;
    }

    @Override
    public void onClose() {
        if (closing()) return;
        closingAt = Util.getMillis();
    }

    /** For the visual check's films: a call each frame before the screen is drawn, to move the pen as a hand would. */
    public static java.util.function.Consumer<PageScreen> debugFrame;
    /** For the harness: how much of the dimming and blur behind the screen is kept (1 in play). */
    public static float debugDim = 1f;

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (debugMouseX >= 0) {
            mouseX = debugMouseX;
            mouseY = debugMouseY;
        }
        super.render(g, mouseX, mouseY, partialTick);
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        if (debugFrame != null && !closing()) debugFrame.accept(this);
        PageKind k = kind();
        // gone from the hand, or woken and no longer a thing to draw on: the screen goes away over the world
        if (k == null) { onClose(); return; }
        float up = shown();
        g.pose().pushPose();
        float sc = 0.9f + 0.1f * up;
        g.pose().translate(width / 2f, height / 2f + (1 - up) * height * 0.55f, 0);
        g.pose().scale(sc, sc, 1);
        g.pose().translate(-width / 2f, -height / 2f, 0);
        if (erasing && rubFresh > 0 && Util.getMillis() - lastRub > RUB_SEND_MS) sendRub();
        // a rub or stroke on show lets go once the page has it, not only when the next answer comes: else a rub whose
        // answer came before its page kept rubbing out, on screen, what was drawn over the same place afterwards
        if (!rubs.isEmpty() || !pending.isEmpty()) settle(stack().get(ModComponents.GLYPH_PAGES.get()));

        float cx = width / 2f, cy = height / 2f, r = radius();
        if (k.book()) {
            r = Math.min(r, width / 4.5f);
            cx = width / 2f + r;
            DrawSurface.shadowBox(g, width / 2f - 2.1f * r, cy - 1.1f * r, width / 2f + 2.1f * r, cy + 1.15f * r, r, false);
            renderBookBody(g, width / 2f, cy, r);
            renderExplanation(g, width / 2f - r, cy, r);
        }

        if (k == PageKind.PALM_QUIRE && pageCount() > 0) renderNameSlip(g, cx, cy, r);
        String tex = k == PageKind.PLATE ? "page_plate" : k.round ? "page_round" : k == PageKind.BOOK || k.book() ? "page_book" : "page_square";
        int size = Math.round(r * 2);
        RenderSystem.enableBlend();
        // where the hand that holds the thing takes it, at its left edge; none for the sheet lying on its desk
        float holdX = Float.NaN, holdY = 0;
        if (k == PageKind.BOOTS) {
            DrawSurface.soles(g, cx, cy, r);
            PageKind.Soles soles = PageKind.Soles.PLAIN;
            holdX = cx - r * (soles.centre() + soles.halfWidth(-0.25f));
            holdY = cy + r * 0.25f;
        } else if (k == PageKind.ARTIFACT) {
            ArtifactFaces.Face face = ArtifactFaces.render(g, stack(), cx, cy, r);
            holdX = cx + face.holdU() * r;
            holdY = cy - face.holdV() * r;
        } else if (k == PageKind.TOOL) {
            ArtifactFaces.Face face = ToolFaces.render(g, stack(), cx, cy, r);
            holdX = cx + face.holdU() * r;
            holdY = cy - face.holdV() * r;
        } else if (k.gear()) {
            GearFaces.Face face = GearFaces.render(g, stack(), k, cx, cy, r);
            holdX = cx + face.holdU() * r;
            holdY = cy - face.holdV() * r;
        } else {
            ResourceLocation texLoc = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/gui/" + tex + ".png");
            // the pages still to come show as the page's thickness; the quire's are under it, not a bar at its side
            if (!k.book()) DrawSurface.underPage(g, texLoc, cx, cy, r, Math.min(6, Math.max(0, pageCount() - 1 - page) / 3));
            g.blit(texLoc, Math.round(cx - r), Math.round(cy - r), size, size, 0, 0, 256, 256, 256, 256);
            if (k.book()) {
                holdX = width / 2f - 1.97f * r;
                holdY = cy + r * 0.66f;
            } else if (sheet == null) {
                holdX = cx - r * (k.round ? 0.94f : 1f);
                holdY = cy + r * (k.round ? 0.34f : 0.55f);
            }
            if (k != PageKind.PLATE) {
                DrawSurface.paperOver(g, cx, cy, r, k.round);
                if (k.book()) DrawSurface.paperOver(g, cx - 2 * r, cy, r, false);
            }
        }

        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());

        var guide = Awakening.guideFor(stack());
        guideButton = guide != null;
        if (guide != null && !GuideToggle.shown(k)) guide = null;
        if (guide != null && k == PageKind.BOOTS) {
            // two seals: the flight seal under the forefoot, the small one that drives it on the heels
            PageKind.Soles soles = PageKind.Soles.PLAIN;
            renderSoleGuide(vc, m, guide, cx, cy, r, soles.toeRadius(), soles.toeCentre(), 1);
            // the heel seal is small: drawn stronger, or it is lost on the darker heel leather
            renderSoleGuide(vc, m, GlyphLibrary.SYLPH_HEEL, cx, cy, r, soles.heelRadius(), soles.heelCentre(), 2.2f);
        } else if (guide != null) renderGuide(vc, m, guide, cx, cy, r, 0);
        if (k == PageKind.GRIMOIRE && isBasics()) renderAnatomy(g, vc, m, cx, cy, r);
        if (k == PageKind.GRIMOIRE && isEntry(GlyphLibrary.IMAGINED_RING)) renderImaginedDiagram(g, vc, m, cx, cy, r);

        float w = (float) (PageService.PAGE_INK * r * k.nib());
        GlyphPages gp = stack().get(ModComponents.GLYPH_PAGES.get());
        settle(gp);
        DrawingSheetBlockEntity onSheet = sheetEntity();
        GlyphPages.Page shown = shownPage(gp);
        if (gp != null && onSheet != null && onSheet.glow() != 0) {
            int wash = (onSheet.glow() & 0xFFFFFF) | 0x50000000;
            for (GlyphPages.PageStroke s : shown.strokes()) line(vc, m, s.pts(), s.pts().length / 2, cx, cy, r, w * 2.6f * s.widthScale(), wash);
        }
        boolean paper = k != PageKind.BOOTS && k != PageKind.ARTIFACT && k != PageKind.PLATE && k != PageKind.TOOL && !k.gear();
        inkOverlap.startFrame(m, cx, cy, r);
        for (GlyphPages.PageStroke s : shown.strokes()) {
            DrawSurface.inkLine(vc, m, s.pts(), s.pts().length / 2, cx, cy, r, w * s.widthScale(), inkColor(s.ink()), paper);
            inkOverlap.add(s.pts(), s.pts().length / 2);
        }
        for (Pending p : pending) {
            if (p.page != page) continue;
            for (float[] part : rubbedLater(p)) {
                DrawSurface.inkLine(vc, m, part, part.length / 2, cx, cy, r, w * p.width / 100f, inkColor(p.ink), paper);
                inkOverlap.add(part, part.length / 2);
            }
        }
        if (count > 0 && imagining) {
            g.pose().pushPose();
            g.pose().translate(0, -3, 0);
            Matrix4f lifted = g.pose().last().pose();
            if (imaginedGuide != null) line(vc, lifted, imaginedGuide, imaginedGuide.length / 2, cx, cy, r, w * 0.6f, 0x40B8A8FF);
            line(vc, m, cur, count, cx, cy + 3, r, w * 0.7f, 0x203A2A1A);
            line(vc, lifted, cur, count, cx, cy, r, w * 2.2f, 0x389A84FF);
            line(vc, lifted, cur, count, cx, cy, r, w * 0.7f, 0xC0B4A4FF);
            g.pose().popPose();
        } else if (count > 0) {
            DrawSurface.inkLine(vc, m, cur, count, cx, cy, r, w * strokeWidth / 100f, inkColor(ClientDrawing.inkOf(pen())), paper);
            inkOverlap.add(cur, count);
        }
        if (stamping() && !GlyphPicker.over(mouseX, mouseY)) renderStampGhost(vc, m, cx, cy, r, w);
        g.flush();
        renderStencil(g, shown, cx, cy, r);
        g.pose().popPose();
        // a book only read is held by both lower corners, under the text and the glyph, as at the chest
        if (reading() && !Float.isNaN(holdX)) DrawSurface.readingHands(g, holdX, width / 2f + 1.97f * r, cy + r * 1.06f, width, height);
        else if (!Float.isNaN(holdX)) DrawSurface.holdingHand(g, holdX, holdY, width, height);
        if (guideButton) renderGuideButton(g, k, cx, cy, r, mouseX, mouseY);
        updateLean(mouseX);
        if (erasing) DrawArms.rub(g, mouseX, mouseY, rubTravel, lean, width, height, inkOverlap);
        else if (!reading()) renderPenCursor(g, mouseX, mouseY);
        if (!reading() && k.erasable && !pen().isEmpty()) {
            float since = (Util.getMillis() - sizedAt) / 900f;
            float show = !erasing && hasShiftDown() && plate.item == null ? 1 : since < 1 ? 1 - since * since : 0;
            if (show > 0) renderRubRadius(g, mouseX, mouseY, r, show * 0.8f);
        }

        if (k.book()) renderGutter(g, width / 2f, cy, r);
        int count = pageCount();
        if (count > 1) {
            if (!k.book() && !k.round) renderPageEdges(g, cx, cy, r, count, false);
            renderBookmark(g, k.book() ? cx - r * 1.6f : cx, cy, r, page + 1);
        }
        renderFlip(g, k, cx, cy, r);
        if (reading()) renderReadingHint(g, cy, r, up);
        g.pose().popPose();
        boolean plateBar = plate.item != null && !pickerHides() && !drawing;
        StencilGuide.bar(stencilBar, g, width, height, plateBar ? plate.item : null, plate, true);
        if (pickerShown()) {
            GlyphPicker.render(g, font, mouseX, mouseY, height);
            // the glyph's name stays up while it is on the pen, through each click that stamps it
            BlockStamp.bar(stampBar, g, width, height, GlyphPicker.chosen(), true);
        }
    }

    // ---- the stencil held beside the page --------------------------------------------------------------------------

    private final StencilPlate plate = new StencilPlate();
    private final HintBar stencilBar = new HintBar();
    /** Sizes in page units, kept from page to page; and how far it is turned by hand. */
    private static double sigilSize = 0.3, signSize = 0.17, plateTurned;
    private static final double PLATE_SMALLEST = 0.05, PLATE_LARGEST = 0.85;
    private long plateNanos;
    private List<RingFinder.Ring> pageRings = List.of();
    private GlyphPages.Page ringsOf;

    /** The stencil in the hand that does not hold this page, with a pen to go along it. */
    private StencilItem stencil() {
        var player = Minecraft.getInstance().player;
        PageKind k = kind();
        if (player == null || k == null || k.readOnly() || pen().isEmpty() || contents || closing() || pickerHides()) return null;
        return StencilItem.held(player).getItem() instanceof StencilItem s ? s : null;
    }

    private boolean pickerHides() {
        return pickerShown() && GlyphPicker.chosen() != null;
    }

    /** Its size, and the way it lies at {@code at}: a sign stands with its foot to the middle of the ring. */
    private void aimPlate(Pt at) {
        plate.size = plate.item.sigil != null ? sigilSize : signSize;
        double way = Math.PI / 2;
        if (plate.item.sign != null) {
            PageKind k = kind();
            // with no ring yet, on a page the middle of the page is where one goes
            if (pageRings.isEmpty() && k != PageKind.BOOTS && k != PageKind.BLADE && Math.hypot(at.x(), at.y()) > 0.25) way = Math.atan2(at.y(), at.x());
            else way = StencilGuide.outward(at, pageRings, way);
        }
        plate.turn = way + plateTurned;
    }

    private void pressPlate(Pt at) {
        aimPlate(at);
        plate.press(at);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.COPPER_PLACE, 1.5f, 0.35f));
    }

    private void plateOff() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.COPPER_HIT, 1.8f, 0.35f));
    }

    private void renderStencil(GuiGraphics g, GlyphPages.Page page, float cx, float cy, float r) {
        long now = System.nanoTime();
        float dt = plateNanos == 0 ? 0.016f : (now - plateNanos) / 1e9f;
        plateNanos = now;
        plate.take(stencil());
        if (plate.item == null) return;
        if (page != ringsOf) {
            ringsOf = page;
            List<List<Pt>> lines = new ArrayList<>();
            for (GlyphPages.PageStroke s : page.strokes()) {
                List<Pt> l = new ArrayList<>();
                for (int i = 0; i + 1 < s.pts().length; i += 2) l.add(new Pt(s.pts()[i], s.pts()[i + 1]));
                lines.add(l);
            }
            pageRings = lines.isEmpty() ? List.of() : RingFinder.find(lines, PageService.PAGE_INK);
        }
        if (!plate.pinned && plate.off < 0) {
            float[] p = toPage(mouseX, mouseY);
            plate.shown = onPage(p) && !drawing && !erasing;
            if (plate.shown) {
                plate.at = new Pt(p[0], p[1]);
                aimPlate(plate.at);
            }
        }
        plate.move(dt);
        if (plate.there <= 0) return;
        float half = (float) (plate.wide * StencilPlate.EDGE * r) * (1 + 0.06f * plate.lift), up = plate.lift * (2 + half * 0.05f);
        float x = cx + (float) plate.x * r, y = cy - (float) plate.y * r;
        ResourceLocation tex = StencilGuide.texture(plate.item);
        for (int pass = 0; pass < 2; pass++) {
            g.pose().pushPose();
            if (pass == 0) g.pose().translate(x + 1 + up * 0.6f, y + 1.5f + up, 10);
            else g.pose().translate(x, y - up, 12);
            g.pose().mulPose(Axis.ZP.rotation((float) (Math.PI / 2 - plate.angle)));
            g.pose().scale(half / 32, half / 32, 1);
            if (pass == 0) RenderSystem.setShaderColor(0, 0, 0, 0.34f * plate.there);
            else RenderSystem.setShaderColor(1, 1, 1, plate.there);
            RenderSystem.enableBlend();
            g.blit(tex, -32, -32, 64, 64, 0, 0, 64, 64, 64, 64);
            g.pose().popPose();
        }
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    public String debugInk() { return plate.trace == null ? "off" : plate.trace.debugMap(); }

    /** For the films: where on the page the slots of the pressed-on stencil run; empty when none is pressed on. */
    public List<List<Pt>> debugSlots() {
        List<List<Pt>> out = new ArrayList<>();
        if (plate.pinned) for (List<Pt> s : plate.item.slots()) out.add(s.stream().map(p -> p.rotate(plate.turn - Math.PI / 2).scale(plate.size).plus(plate.at)).toList());
        return out;
    }

    // ---- the creative glyph stamp (see GlyphPicker) ---------------------------------------------------------------

    /** The picker shows in creative mode on anything drawn on here, never on a book only read. */
    private boolean pickerShown() {
        PageKind k = kind();
        return k != null && !k.readOnly() && GlyphPicker.available() && !closing();
    }

    private final HintBar stampBar = new HintBar();

    private boolean stamping() {
        return pickerShown() && GlyphPicker.chosen() != null && !erasing && !drawing;
    }

    /** Where a stamp under the cursor would be centred, in page units: kept near enough the page for the server to take it. */
    private float[] stampAt() {
        float[] at = toPage(mouseX, mouseY);
        at[0] = Mth.clamp(at[0], -1.5f, 1.5f);
        at[1] = Mth.clamp(at[1], -1.5f, 1.5f);
        return at;
    }

    /** The chosen glyph under the cursor, faint, as it will be stamped. */
    private void renderStampGhost(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, float w) {
        float[] at = stampAt();
        int ink = inkColor(ClientDrawing.inkOf(pen())) & 0xFFFFFF;
        float pulse = 0.8f + 0.2f * (float) Math.sin(Util.getMillis() / 400.0);
        for (float[] st : GlyphStamp.placed(GlyphPicker.chosen(), at[0], at[1], GlyphPicker.pageScale, Math.PI / 2 + GlyphPicker.pageTurn, GlyphPicker.leaveOpen))
            line(vc, m, st, st.length / 2, cx, cy, r, w * BrushSize.width() / 100f, (int) (0x90 * pulse) << 24 | ink, 1f);
    }

    private void stamp() {
        var player = Minecraft.getInstance().player;
        if (pen().isEmpty()) {
            player.displayClientMessage(Component.translatable("screen.witchsatelier.page.no_pen"), true);
            return;
        }
        float[] at = stampAt();
        Net.toServer(new Payloads.StampPage(hand, page, java.util.Optional.ofNullable(sheet), GlyphPicker.chosen().name(),
                at[0], at[1], GlyphPicker.pageScale, (float) (Math.PI / 2 + GlyphPicker.pageTurn), BrushSize.width(), GlyphPicker.leaveOpen));
        player.playNotifySound(SoundEvents.BOOK_PUT, SoundSource.PLAYERS, 0.6f, 1.2f);
    }

    /**
     * The line over a book only read here: its glyphs are not drawn on in the screen but copied by tracing them in the
     * world, the book held with a pen in the other hand. Above the book, or under it where there is no room above.
     */
    private void renderReadingHint(GuiGraphics g, float cy, float r, float up) {
        int maxW = Math.max(120, Math.min(width - 16, Math.round(4.2f * r)));
        List<FormattedCharSequence> lines = font.split(Component.translatable("screen.witchsatelier.grimoire.read_only"), maxW);
        int step = font.lineHeight + 1, h = lines.size() * step;
        int y = Math.round(cy - 1.1f * r) - 4 - h;
        if (y < 2) y = Math.min(height - h - 2, Math.round(cy + 1.15f * r) + 4);
        int alpha = Math.max(4, Math.round(0xE0 * up));
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, Math.round(width / 2f - font.width(line) / 2f), y, alpha << 24 | 0xF2E6CC, true);
            y += step;
        }
    }

    /** Whether the open thing has a guide to hide or show, and where its button is (x0, y0, x1, y1). */
    private boolean guideButton;
    private final int[] guideRect = new int[4];

    /**
     * The guide's switch: a small round tag at the upper right of the thing with a ring on it, lit when the guide shows
     * and struck through when it is hidden. H does the same.
     */
    private void renderGuideButton(GuiGraphics g, PageKind k, float cx, float cy, float r, int mouseX, int mouseY) {
        boolean on = GuideToggle.shown(k);
        int s = Math.max(14, Math.round(r * 0.2f));
        int x0 = Math.min(width - s - 4, Math.round(cx + r * 1.12f)), y0 = Math.max(4, Math.round(cy - r * 1.18f));
        guideRect[0] = x0; guideRect[1] = y0; guideRect[2] = x0 + s; guideRect[3] = y0 + s;
        boolean over = mouseX >= x0 && mouseX < x0 + s && mouseY >= y0 && mouseY < y0 + s;
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        float mx = x0 + s / 2f, my = y0 + s / 2f;
        disc(vc, m, mx + 1, my + 1.5f, s / 2f, 0x60000000, 24);
        disc(vc, m, mx, my, s / 2f, over ? 0xFF6E4A2C : 0xFF4E3420, 24);
        disc(vc, m, mx, my, s / 2f - 1.5f, over ? 0xFFF4E8CC : 0xFFE6D6B2, 24);
        int ink = on ? 0xFFC8902E : 0xFF8A7A66;
        ring(vc, m, mx, my, s * 0.27f, Math.max(1.5f, s * 0.09f), ink, 24);
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            disc(vc, m, mx + (float) Math.cos(a) * s * 0.27f, my + (float) Math.sin(a) * s * 0.27f, Math.max(1, s * 0.07f), ink, 8);
        }
        if (!on) {
            float hw = Math.max(1f, s * 0.06f), d = s * 0.32f;
            quad(vc, m, mx - d - hw, my - d + hw, mx + d - hw, my + d + hw, mx + d + hw, my + d - hw, mx - d + hw, my - d - hw, 0xFF7A2E22);
        }
        g.flush();
        g.pose().popPose();
        if (over) g.renderTooltip(font, Component.translatable(on ? "screen.witchsatelier.guide.hide" : "screen.witchsatelier.guide.show"), mouseX, mouseY);
    }

    /** The guide switch's middle on screen, or null when there is none (for the visual check's films). */
    public int[] debugGuideButton() {
        return guideButton ? new int[]{(guideRect[0] + guideRect[2]) / 2, (guideRect[1] + guideRect[3]) / 2} : null;
    }

    private void toggleGuide() {
        PageKind k = kind();
        if (k == null) return;
        GuideToggle.toggle(k);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.6f, 0.4f));
    }

    private static final long FLIP_MS = 420;

    private void renderFlip(GuiGraphics g, PageKind k, float cx, float cy, float r) {
        long dt = Util.getMillis() - flipStart;
        if (dt > FLIP_MS || k == PageKind.BOOTS || flipDir == 0) return;
        float t = dt / (float) FLIP_MS;
        float e = t * t * (3 - 2 * t);

        double angle = flipDir > 0 ? e * Math.PI : (1 - e) * Math.PI;
        float spine = k.book() ? width / 2f : cx - r;
        float size = r * 2;
        String tex = k == PageKind.PLATE ? "page_plate" : k.round ? "page_round" : k == PageKind.BOOK || k.book() ? "page_book" : "page_square";
        var loc = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/gui/" + tex + ".png");

        g.pose().pushPose();
        g.pose().translate(0, 0, 200);

        float lift = (float) Math.sin(angle);
        int shadowA = (int) (70 * lift);
        if (shadowA > 0) {
            float reach = (float) (size * Math.abs(Math.cos(angle)) + size * 0.12f * lift);
            boolean over = Math.cos(angle) < 0;
            int x0 = Math.round(over ? spine - reach : spine), x1 = Math.round(over ? spine : spine + reach);
            g.fill(x0, Math.round(cy - r), x1, Math.round(cy + r), shadowA << 24 | 0x1A1008);
        }
        int strips = 28;
        double x = spine;
        double curl = 0.55 * lift;
        for (int i = 0; i < strips; i++) {
            double s0 = (double) i / strips, s1 = (double) (i + 1) / strips;
            double a = angle - curl * (s0 + s1) / 2 * (flipDir > 0 ? 1 : -1);
            double nx = x + Math.cos(a) * size / strips;
            float h = (float) (r * (1 + 0.07 * Math.sin(a) * s1));
            int xa = (int) Math.round(Math.min(x, nx)), xb = (int) Math.round(Math.max(x, nx));
            if (xb > xa) {
                float shade = (float) (0.62 + 0.38 * Math.abs(Math.cos(a)));
                RenderSystem.setShaderColor(shade, shade, shade * 0.96f, 1);
                boolean back = Math.cos(a) < 0;
                int u = (int) Math.round((back ? 1 - s1 : s0) * 256);
                int uw = Math.max(1, (int) Math.round(256.0 / strips));
                g.blit(loc, xa, Math.round(cy - h), xb - xa, Math.round(h * 2), u, 0, uw, 256, 256, 256);
            }
            x = nx;
        }
        RenderSystem.setShaderColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    private boolean isBasics() {
        return isEntry(GlyphLibrary.BASICS);
    }

    private boolean isEntry(String name) {
        List<String> names = stack().get(ModComponents.GRIMOIRE_ENTRIES.get());
        return names != null && page < names.size() && name.equals(names.get(page));
    }

    private void renderImaginedDiagram(GuiGraphics g, VertexConsumer vc, Matrix4f m, float cx, float cy, float r) {
        float w = (float) (PageService.PAGE_INK * r) * 0.8f;
        float rr = 0.55f, lift = 0.07f;
        double gap = Math.toRadians(26), a0 = Math.toRadians(60);
        int n = 96;
        float[] inked = new float[(n + 1) * 2];
        for (int i = 0; i <= n; i++) {
            double a = a0 + (Math.PI * 2 - gap) * i / n;
            inked[i * 2] = (float) (Math.cos(a) * rr);
            inked[i * 2 + 1] = (float) (Math.sin(a) * rr - 0.04f);
        }
        line(vc, m, inked, n + 1, cx, cy, r, w, faded(0xFF2A1E3A));

        for (int lap = 0; lap < 2; lap++) {
            float lr = rr * (lap == 0 ? 1.04f : 0.97f), ly = lift * (lap == 0 ? 1.5f : 1f);
            for (int i = lap; i < 48; i += 2) {
                float[] dash = new float[8];
                for (int k = 0; k < 4; k++) {
                    double a = Math.PI * 2 * (i + k / 3.0) / 48;
                    dash[k * 2] = (float) (Math.cos(a) * lr);
                    dash[k * 2 + 1] = (float) (Math.sin(a) * lr + ly);
                }
                line(vc, m, dash, 4, cx, cy, r, w * 0.6f, faded(lap == 0 ? 0x808A6AE8 : 0xB08A6AE8));
            }
        }
        g.flush();
        int ink = faded(0xFF5A3A2A);
        // The two labels under the ring share a line; on a small page they would run into each other,
        // so the left one then sits a line higher.
        int both = font.width(Component.translatable("glyph.witchsatelier.part.imagined"))
                + font.width(Component.translatable("glyph.witchsatelier.part.inked")) + 6;
        float low = both > Math.round(cx + 0.84f * r) - Math.round(cx - 0.84f * r) ? -0.8f + (font.lineHeight + 3) / r : -0.8f;
        label(g, cx, cy, r, -rr * 0.74f, -rr * 0.74f + lift * 1.5f, -0.84f, low, "glyph.witchsatelier.part.imagined", ink);
        label(g, cx, cy, r, (float) Math.cos(a0 - gap / 2) * rr, (float) Math.sin(a0 - gap / 2) * rr - 0.04f, 0.84f, 0.8f, "glyph.witchsatelier.part.gap", ink);
        label(g, cx, cy, r, rr * 0.71f, -rr * 0.71f - 0.04f, 0.84f, -0.8f, "glyph.witchsatelier.part.inked", ink);
    }

    private static GlyphPages.Page anatomy;

    private void renderAnatomy(GuiGraphics g, VertexConsumer vc, Matrix4f m, float cx, float cy, float r) {
        if (anatomy == null) anatomy = GlyphLibrary.draw(GlyphLibrary.byName("pillar_of_flame"),
                RandomSource.create(3), true, InkType.CONJURING);
        float w = (float) (PageService.PAGE_INK * r) * 0.8f;
        float s = 0.62f;
        for (GlyphPages.PageStroke st : anatomy.strokes()) {
            float[] p = st.pts().clone();
            for (int i = 0; i < p.length; i++) p[i] *= s;
            line(vc, m, p, p.length / 2, cx, cy, r, w, faded(0xFF2A1E3A));
        }
        g.flush();
        int ink = faded(0xFF5A3A2A);

        label(g, cx, cy, r, -0.85f * s * 0.71f, 0.85f * s * 0.71f, -0.84f, 0.8f, "glyph.witchsatelier.part.ring", ink);
        label(g, cx, cy, r, 0.0f, -0.12f * s, -0.84f, -0.8f, "glyph.witchsatelier.part.sigil", ink);
        label(g, cx, cy, r, 0.53f * s * 0.71f, -0.53f * s * 0.71f, 0.84f, -0.8f, "glyph.witchsatelier.part.sign", ink);

        float[] ring = anatomy.strokes().get(0).pts();
        float gx = ring[0] + ring[ring.length - 2], gy = ring[1] + ring[ring.length - 1];
        float gl = (float) Math.hypot(gx, gy);
        if (gl > 1e-3) {
            gx = gx / gl * 0.85f * s;
            gy = gy / gl * 0.85f * s;
            label(g, cx, cy, r, gx, gy, gx < 0 ? -0.84f : 0.84f, gy < -0.2f ? -0.55f : 0.8f, "glyph.witchsatelier.part.gap", ink);
        }
    }

    private void label(GuiGraphics g, float cx, float cy, float r, float px, float py, float tx, float ty, String key, int color) {
        Component text = Component.translatable(key);
        int tw = font.width(text);
        int left = Math.round(cx - r * 0.9f), right = Math.round(cx + r * 0.9f);
        int ax = Math.round(cx + px * r), ay = Math.round(cy - py * r), bx = Math.round(cx + tx * r), by = Math.round(cy - ty * r);
        int textX = tx < 0 ? bx : bx - tw;
        textX = Math.max(left, Math.min(right - tw, textX));
        int textY = ty > 0 ? by - font.lineHeight - 1 : by + 2;

        bx = tx < 0 ? textX : textX + tw;
        int steps = Math.max(Math.abs(bx - ax), Math.abs(by - ay));
        for (int i = 0; i <= steps; i += 2) {
            int x = ax + (bx - ax) * i / Math.max(1, steps), y = ay + (by - ay) * i / Math.max(1, steps);
            g.fill(x, y, x + 1, y + 1, color);
        }
        g.fill(textX, by, textX + tw, by + 1, (color & 0x00FFFFFF) | 0x50000000);
        g.drawString(font, text, textX, textY, color, false);
    }

    private static final ResourceLocation COVER =
            ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/gui/grimoire_cover.png");
    private static final ResourceLocation BOOK_PAGE =
            ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/gui/page_book.png");

    private void renderBookBody(GuiGraphics g, float spine, float cy, float r) {
        RenderSystem.enableBlend();
        float pad = r * 0.075f;
        int x0 = Math.round(spine - 2 * r - pad), x1 = Math.round(spine + 2 * r + pad);
        int y0 = Math.round(cy - r - pad), y1 = Math.round(cy + r + pad * 1.4f);

        for (int i = 1; i <= 4; i++) g.fill(x0 - i + 2, y0 + i + 1, x1 + i - 2, y1 + i + 1, (0x16 << 24));
        g.blit(COVER, x0, y0, x1 - x0, y1 - y0, 0, 0, 512, 256, 512, 256);
        int count = Math.max(1, pageCount());
        int before = Math.min(4, (page + 2) / 3), after = Math.min(4, (count - page + 1) / 3);
        int top = Math.round(cy - r), bottom = Math.round(cy + r);
        for (int side = 0; side < 2; side++) {
            int layers = side == 0 ? before : after;
            for (int i = layers; i >= 1; i--) {
                int shade = i % 2 == 0 ? 0xFFD9CBA6 : 0xFFCDBE97;
                float o = i * 1.3f;
                if (side == 0) {
                    g.fill(Math.round(spine - 2 * r - o), top + Math.round(o * 0.6f), Math.round(spine), bottom + Math.round(o), shade);
                } else {
                    g.fill(Math.round(spine), top + Math.round(o * 0.6f), Math.round(spine + 2 * r + o), bottom + Math.round(o), shade);
                }
            }
        }
    }

    private void renderGutter(GuiGraphics g, float spine, float cy, float r) {
        int top = Math.round(cy - r), bottom = Math.round(cy + r);
        int reach = Math.max(6, Math.round(r * 0.16f));
        int sx = Math.round(spine);
        for (int i = 0; i < reach; i++) {
            float t = 1 - i / (float) reach;
            int a = Math.round(0x58 * t * t);
            g.fill(sx + i, top, sx + i + 1, bottom, a << 24 | 0x2A1A10);
            g.fill(sx - i - 1, top, sx - i, bottom, a << 24 | 0x2A1A10);
        }
        g.fill(sx - 1, top, sx + 1, bottom, 0x803A2418);
    }

    private void renderExplanation(GuiGraphics g, float cx, float cy, float r) {
        int size = Math.round(r * 2);
        RenderSystem.enableBlend();

        g.blit(BOOK_PAGE, Math.round(cx - r), Math.round(cy - r), size, size, 256, 0, -256, 256, 256, 256);
        renderContentsTab(g, cx, cy, r);
        if (kind() == PageKind.WITCH_GRIMOIRE) {
            renderNotesPage(g, cx, cy, r);
            return;
        }
        List<String> names = stack().get(ModComponents.GRIMOIRE_ENTRIES.get());
        if (contents && names != null) {
            renderContents(g, cx, cy, r, names.stream().map(n -> n.isEmpty() ? null
                    : (Component) Component.translatable("glyph.witchsatelier." + n)).toList());
            return;
        }
        String entry = names == null || page >= names.size() ? "" : names.get(page);
        if (entry.isEmpty()) return;
        Flow flow = flow(entry);
        int parts = Math.max(1, flow.parts().size());
        part = Math.min(part, parts - 1);
        int[] span = flow.parts().isEmpty() ? new int[]{0, 0} : flow.parts().get(part);
        boolean more = part < parts - 1;
        int x0 = Math.round(cx - r * 0.8f), w = Math.round(r * 1.6f);
        int y = Math.round(cy - r * 0.8f);
        Component title = Component.translatable("glyph.witchsatelier." + entry);
        List<FormattedCharSequence> head = heading(title, w, part == 0);
        if (part == 0) {
            g.pose().pushPose();
            g.pose().translate(x0, y, 0);
            g.pose().scale(TITLE_SCALE, TITLE_SCALE, 1);
            for (int i = 0; i < head.size(); i++) g.drawString(font, head.get(i), 0, i * font.lineHeight, 0xFF4A2414, false);
            g.pose().popPose();
        } else {
            for (int i = 0; i < head.size(); i++) g.drawString(font, head.get(i), x0, y + i * font.lineHeight, 0x904A2414, false);
            int lastW = head.isEmpty() ? 0 : font.width(head.get(head.size() - 1));
            if (lastW + 17 <= w) continuedMark(g, x0 + lastW + 17, y + (Math.max(1, head.size()) - 1) * font.lineHeight + font.lineHeight / 2f, r, 0);
        }
        y += headingHeight(head.size(), part == 0);
        g.fill(x0, y - 3, x0 + w, y - 2, 0x553A2A1A);
        int top = y;
        float step = (font.lineHeight + 1) * BODY_SCALE, ly = y;
        for (int i = span[0]; i < span[1]; i++) {
            if (ly > cy + r * 0.86f) break;
            g.pose().pushPose();
            g.pose().translate(x0, ly, 0);
            g.pose().scale(BODY_SCALE, BODY_SCALE, 1);
            g.drawString(font, Language.getInstance().getVisualOrder(flow.lines().get(i)), 0, 0, 0xFF3B2A1E, false);
            g.pose().popPose();
            ly += step;
        }
        if (more) {
            int slot = Math.round(top + (Math.max(1, part == 0 ? flow.first() : flow.rest()) - 1) * step);
            continuedMark(g, x0 + w, slot + font.lineHeight / 2f, r, 1);
        }
    }

    /** An entry's text wrapped to the page, with the spreads it is laid out over. */
    private record Flow(List<FormattedText> lines, List<int[]> parts, int first, int rest) {}

    private float bookRadius() {
        return Math.min(radius(), width / 4.5f);
    }

    private static final float TITLE_SCALE = 1.35f;
    /** The grimoire's running text, a size up from the game's own so it reads on the page without peering. */
    private static final float BODY_SCALE = 1.2f;

    /**
     * An entry's title wrapped to the page: large on its first spread, as a small running head on the
     * ones after. A title too long for one line goes on to a second rather than past the page edge.
     */
    private List<FormattedCharSequence> heading(Component title, int w, boolean first) {
        return font.split(title, Math.max(1, (int) (w / (first ? TITLE_SCALE : 1f))));
    }

    private int headingHeight(int lines, boolean first) {
        return Math.round(font.lineHeight * (first ? TITLE_SCALE : 1f) * Math.max(1, lines)) + 6;
    }

    private static int linesBetween(int y0, float limit, float step) {
        return y0 > limit ? 0 : (int) ((limit - y0) / step) + 1;
    }

    /** Wraps an entry's text with the real font at the current page size; called every frame, so a resize or a new GUI scale or language lays it out again. */
    private Flow flow(String entry) {
        float r = bookRadius(), cy = height / 2f, limit = cy + r * 0.86f;
        int w = Math.round(r * 1.6f), top = Math.round(cy - r * 0.8f);
        float step = (font.lineHeight + 1) * BODY_SCALE;
        Component title = Component.translatable("glyph.witchsatelier." + entry);
        int first = linesBetween(top + headingHeight(heading(title, w, true).size(), true), limit, step);
        int rest = linesBetween(top + headingHeight(heading(title, w, false).size(), false), limit, step);
        List<FormattedText> lines = new ArrayList<>();
        List<Boolean> hard = new ArrayList<>();
        font.getSplitter().splitLines(Component.translatable("glyph.witchsatelier." + entry + ".desc"), Math.round(w / BODY_SCALE), Style.EMPTY, (t, wrapped) -> {
            lines.add(t);
            hard.add(!wrapped);
        });
        boolean[] blank = new boolean[lines.size()], para = new boolean[lines.size()];
        for (int i = 0; i < blank.length; i++) {
            blank[i] = lines.get(i).getString().isBlank();
            para[i] = hard.get(i);
        }
        return new Flow(lines, PageFlow.parts(blank, para, first, rest), first, rest);
    }

    private int partsOf(int at) {
        if (kind() != PageKind.GRIMOIRE) return 1;
        List<String> names = stack().get(ModComponents.GRIMOIRE_ENTRIES.get());
        String entry = names == null || at < 0 || at >= names.size() ? "" : names.get(at);
        return entry.isEmpty() ? 1 : Math.max(1, flow(entry).parts().size());
    }

    private boolean continuation() {
        return part > 0 && !contents && kind() == PageKind.GRIMOIRE;
    }

    /** Ink on soles worn by flight fades toward the sole's leather (SoleWear), up to most of the way at the end. */
    private int soleWorn(int argb) {
        if (kind() == PageKind.TOOL) return ToolInk.worn(argb, com.fimkov.witchsatelier.glyph.page.ToolGlyphs.fade(stack()));
        PageKind k = kind();
        if (k != PageKind.BOOTS && (k == null || !k.gear())) return argb;
        double f = k == PageKind.BOOTS ? com.fimkov.witchsatelier.item.attire.SoleWear.fade(stack())
                : com.fimkov.witchsatelier.item.attire.GearWear.fade(stack());
        if (f <= 0) return argb;
        int sole = 0xFFC9AB88, out = argb & 0xFF000000;
        for (int sh = 0; sh <= 16; sh += 8) {
            int c = argb >> sh & 0xFF, p = sole >> sh & 0xFF;
            out |= (int) Math.round(c + (p - c) * 0.75 * f) << sh;
        }
        return out;
    }

    /**
     * Ink on the drawing side, a little paler while the text beside it is a continuation. The colour
     * moves toward the paper rather than losing alpha, so overlapping stroke pieces do not show as beads.
     */
    private int faded(int argb) {
        if (!continuation()) return argb;
        int out = argb & 0xFF000000;
        for (int sh = 0; sh <= 16; sh += 8) {
            int c = argb >> sh & 0xFF, p = PAPER >> sh & 0xFF;
            out |= Math.round(c + (p - c) * 0.42f) << sh;
        }
        return out;
    }

    /**
     * A quill flourish with its point at (tx, ty): a wavy tail with an arrowhead pointing right
     * ({@code dir} 1, the text goes on) or left ({@code dir} -1, back to the rows before), or with no
     * head ({@code dir} 0, after a running head, to the left of the point).
     */
    private void continuedMark(GuiGraphics g, float tx, float ty, float r, int dir) {
        boolean head = dir != 0;
        int back = dir < 0 ? -1 : 1;
        float len = head ? 18 : 12;
        float wid = Math.max(1.1f, r * 0.012f);
        int ink = head ? 0xC05A3A2A : 0x805A3A2A;
        int n = 14;
        float[] tail = new float[n * 2];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            tail[i * 2] = tx - back * (len - t * (len - (head ? 1 : 0)));
            tail[i * 2 + 1] = -(ty + (float) Math.sin(t * Math.PI * 2.2) * 1.4f * (1 - t * 0.6f));
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        line(vc, m, tail, n, 0, 0, 1, wid, ink);
        if (head) {
            float hx = tx - back * 4.5f;
            line(vc, m, new float[]{hx, -(ty - 3), tx, -ty, hx, -(ty + 3)}, 3, 0, 0, 1, wid, ink);
        }
        g.flush();
        g.pose().popPose();
    }

    private boolean contents;

    private final List<int[]> contentRows = new ArrayList<>();
    private int[] tabRect = new int[4];
    private int mouseX, mouseY;

    private void renderContentsTab(GuiGraphics g, float cx, float cy, float r) {
        Component label = Component.translatable("screen.witchsatelier.contents");
        int w = font.width(label) + 10, h = 13;
        int x0 = Math.round(cx - r * 0.78f), y1 = Math.round(cy - r) + 2, y0 = y1 - h;
        boolean hover = mouseX >= x0 && mouseX < x0 + w && mouseY >= y0 && mouseY < y1;
        int cloth = contents ? 0xFF2F5A3A : hover ? 0xFF3E7A4C : 0xFF356A43;
        g.fill(x0, y0, x0 + w, y1, cloth);
        g.fill(x0, y0, x0 + w, y0 + 1, 0xFF5E9A6A);
        g.fill(x0, y0, x0 + 1, y1, 0xFF22432B);
        g.drawString(font, label, x0 + 5, y0 + 3, 0xFFEDE6C8, false);
        tabRect = new int[]{x0, y0, x0 + w, y1};
    }

    private int contentsChunk = -1, shownChunk;
    private int[] contentsPrev, contentsNext;

    /**
     * The contents list; when it is longer than the page holds it is shown a page of rows at a time,
     * the one with the open entry first, with quill marks to leaf to the rows before and after.
     */
    private void renderContents(GuiGraphics g, float cx, float cy, float r, List<Component> names) {
        contentRows.clear();
        contentsPrev = contentsNext = null;
        int x0 = Math.round(cx - r * 0.8f), x1 = Math.round(cx + r * 0.8f);
        int y = Math.round(cy - r * 0.8f);
        int headY = y;
        g.pose().pushPose();
        g.pose().translate(x0, y, 0);
        g.pose().scale(1.35f, 1.35f, 1);
        g.drawString(font, Component.translatable("screen.witchsatelier.contents"), 0, 0, 0xFF4A2414, false);
        g.pose().popPose();
        y += Math.round(font.lineHeight * 1.35f) + 6;
        g.fill(x0, y - 3, x1, y - 2, 0x553A2A1A);
        int rowStep = font.lineHeight + 3, top = y;
        int cap = Math.max(1, linesBetween(y, cy + r * 0.86f, rowStep));
        List<Integer> listed = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) if (names.get(i) != null) listed.add(i);
        int per = listed.size() <= cap ? cap : Math.max(1, cap - 1);
        int chunks = Math.max(1, (listed.size() + per - 1) / per);
        // The open page's place among the listed rows; a page that is not listed (an untitled, empty
        // page of the Witch Grimoire) counts as where it would stand, so the rows around it are shown.
        int here = 0;
        while (here < listed.size() && listed.get(here) < page) here++;
        here = Math.min(here, Math.max(0, listed.size() - 1));
        shownChunk = Math.min(chunks - 1, contentsChunk >= 0 ? contentsChunk : here / per);
        int from = listed.isEmpty() ? 0 : listed.get(shownChunk * per);
        int to = shownChunk * per + per >= listed.size() ? names.size() : listed.get(shownChunk * per + per);
        if (shownChunk > 0) {
            float my = headY + font.lineHeight * 1.35f / 2f;
            continuedMark(g, x1 - 24, my, r, -1);
            contentsPrev = new int[]{x1 - 28, Math.round(my) - 6, x1 - 2, Math.round(my) + 6};
        }
        if (shownChunk < chunks - 1) {
            float my = top + (cap - 1) * rowStep + font.lineHeight / 2f;
            continuedMark(g, x1, my, r, 1);
            contentsNext = new int[]{x1 - 22, Math.round(my) - 6, x1 + 2, Math.round(my) + 6};
        }
        for (int i = from; i < to; i++) {
            if (names.get(i) == null) continue;
            if (y > cy + r * 0.86f) break;
            int rowH = font.lineHeight + 3;
            boolean hover = mouseX >= x0 && mouseX < x1 && mouseY >= y - 1 && mouseY < y - 1 + rowH;
            if (hover || i == page) g.fill(x0 - 2, y - 1, x1, y - 1 + rowH, hover ? 0x30A0602A : 0x18A0602A);
            String num = Integer.toString(i + 1);
            Component name = names.get(i);
            g.drawString(font, name, x0, y + 1, 0xFF3B2A1E, false);

            int nameEnd = x0 + font.width(name) + 3, numX = x1 - font.width(num);
            for (int d = nameEnd; d < numX - 3; d += 3) g.fill(d, y + font.lineHeight - 1, d + 1, y + font.lineHeight, 0x803A2A1A);
            g.drawString(font, num, numX, y + 1, 0xFF6A4A30, false);
            contentRows.add(new int[]{x0 - 2, y - 1, x1, y - 1 + rowH, i});
            y += rowH;
        }
    }

    private int pageCount() {
        GlyphPages gp = stack().get(ModComponents.GLYPH_PAGES.get());
        PageKind k = kind();
        return gp != null ? gp.pages().size() : k == null ? 0 : k.pages;
    }

    private void renderPageEdges(GuiGraphics g, float cx, float cy, float r, int count, boolean round) {
        int left = Math.max(0, count - 1 - page);
        int layers = Math.min(6, (left + 2) / 3);
        for (int i = layers; i >= 1; i--) {
            int shade = 0xFFE2D6B8 - i * 0x00080808;
            float o = i * 1.6f;
            if (round) {
                g.fill(Math.round(cx + r - 2), Math.round(cy - r * 0.55f + o), Math.round(cx + r + o), Math.round(cy + r * 0.55f + o), shade);
            } else {
                g.fill(Math.round(cx + r - 1), Math.round(cy - r + o), Math.round(cx + r + o), Math.round(cy + r + o), shade);
            }
        }
    }

    private void renderBookmark(GuiGraphics g, float cx, float cy, float r, int number) {
        int x0 = Math.round(cx + r * 0.42f), x1 = x0 + 12;
        int y0 = Math.round(cy - r * 0.92f) - 6, y1 = y0 + 34;
        int ribbon = 0xFF8E2A3C, dark = 0xFF5E1A28;
        g.fill(x0, y0, x1, y1, ribbon);
        g.fill(x0, y0, x0 + 1, y1, dark);

        for (int k = 0; k < 4; k++) {
            g.fill(x0, y1 + k, x0 + 5 - k, y1 + k + 1, ribbon);
            g.fill(x1 - 5 + k, y1 + k, x1, y1 + k + 1, ribbon);
        }
        String n = Integer.toString(number);
        g.drawString(font, n, x0 + 6 - font.width(n) / 2, y1 - 11, 0xFFF4E2B0, false);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (closing()) return true;
        if (pickerShown() && GlyphPicker.click(x, y, button)) return true;
        if (stamping()) {
            if (button == 0) stamp();
            else if (button == 1) GlyphPicker.disarm();
            else if (button == 2) GlyphPicker.toggleOpen();
            return true;
        }
        if (guideButton && x >= guideRect[0] && x < guideRect[2] && y >= guideRect[1] && y < guideRect[3]) {
            toggleGuide();
            return true;
        }
        if (kind() == PageKind.PALM_QUIRE && pageCount() > 0) {
            boolean onSlip = x >= slipRect[0] && x < slipRect[2] && y >= slipRect[1] && y < slipRect[3];
            if (button == 0 && onSlip) {
                if (naming == null) startNaming();
                return true;
            }
            if (naming != null) keepName();
        }
        if (kind() == PageKind.WITCH_GRIMOIRE && !contents && titleBox != null) {
            if (titleBox.isMouseOver(x, y) || notesBox.isMouseOver(x, y)) return super.mouseClicked(x, y, button);
            setFocused(null);
            titleBox.setFocused(false);
            notesBox.setFocused(false);
        }
        if (button == 0 && kind() != null && kind().book()) {
            if (x >= tabRect[0] && x < tabRect[2] && y >= tabRect[1] && y < tabRect[3]) {
                contents = !contents;
                contentsChunk = -1;
                Minecraft.getInstance().player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.6f, 1.4f);
                return true;
            }
            if (contents) {
                for (int s = 0; s < 2; s++) {
                    int[] mark = s == 0 ? contentsPrev : contentsNext;
                    if (mark != null && x >= mark[0] && x < mark[2] && y >= mark[1] && y < mark[3]) {
                        contentsChunk = Math.max(0, shownChunk + (s == 0 ? -1 : 1));
                        Minecraft.getInstance().player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.5f, 1.2f);
                        return true;
                    }
                }
                for (int[] row : contentRows) {
                    if (x >= row[0] && x < row[2] && y >= row[1] && y < row[3]) {
                        contents = false;
                        if (row[4] != page) jump(row[4]);
                        else part = 0;
                        return true;
                    }
                }
            }
        }
        if (reading()) return true;
        if (button == 0 && !erasing) {
            drawing = true;
            strokeWidth = BrushSize.width();
            count = 0;
            laid = false;
            imagining = false;
            budget = penBudget();
            dryWarned = false;
            if (!pen().isEmpty()) pose(DrawingPoses.STROKING);
            float[] at = toPage(x, y);
            plate.guided = false;
            if (plate.item != null && onPage(at)) {
                Pt hand = new Pt(at[0], at[1]);
                plate.again();
                if (!plate.pinned && plate.shown) pressPlate(hand);
                // beside a stencil that lies there the pen draws freely
                plate.guided = plate.pinned && plate.covers(hand);
            }
            addPoint(x, y);
        } else if (button == 1 && kind() != null && kind().erasable && !drawing) {
            if (pen().isEmpty()) {
                Minecraft.getInstance().player.displayClientMessage(Component.translatable("screen.witchsatelier.page.no_pen_rub"), true);
                return true;
            }
            erasing = true;
            rubCount = 0;
            rubFresh = 0;
            rubTravel = 0;
            rubLastX = x;
            rubLastY = y;
            setCursorHidden(true);
            addRubPoint(x, y);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (closing()) return true;
        if (!drawing && getFocused() != null) return super.mouseDragged(x, y, button, dx, dy);
        if (button == 0 && drawing) addPoint(x, y);
        if (button == 1 && erasing) addRubPoint(x, y);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0 && drawing) {
            drawing = false;
            if (plate.guided && plate.trace != null) plate.trace.up(slot);
            send();
            slotsFull();
            plate.guided = false;
            if (!pen().isEmpty()) pose(DrawingPoses.OPEN);
        }
        if (button == 1 && erasing) {
            addRubPoint(x, y);
            sendRub();
            erasing = false;
            // the rag is lifted: nothing is left to carry on from (see LiveRub)
            rubCount = 0;
            rubVersion++;
            setCursorHidden(true);
        }
        if (!drawing) super.mouseReleased(x, y, button);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (closing()) return true;
        if (naming != null) keepName();
        if (sy == 0) return true;
        if (pickerShown() && GlyphPicker.scroll(x, y, sy)) return true;
        if (stamping()) {
            if (hasControlDown()) GlyphPicker.pageTurn = GlyphPicker.turned(GlyphPicker.pageTurn, sy);
            else GlyphPicker.sizePage(sy);
            return true;
        }
        if (plate.item != null && plate.shown && !drawing && !erasing && !hasShiftDown()) {
            if (hasControlDown()) plateTurned = Math.toRadians(Mth.wrapDegrees(Math.toDegrees(plateTurned) + (sy > 0 ? 15 : -15)));
            else if (plate.item.sigil != null) sigilSize = StencilGuide.sized(sigilSize, sy, PLATE_SMALLEST, PLATE_LARGEST);
            else signSize = StencilGuide.sized(signSize, sy, PLATE_SMALLEST, PLATE_LARGEST);
            aimPlate(plate.at);
            if (plate.pinned) plate.press(plate.at);
            return true;
        }
        PageKind k = kind();
        boolean editable = k != null && !k.readOnly();
        if (erasing || hasShiftDown() && editable && k.erasable && !pen().isEmpty()) {
            if (erasing) sendRub();
            rubRadius = Mth.clamp(rubRadius * (sy > 0 ? 1.15f : 1 / 1.15f), RUB_SMALLEST, PageService.RUB_MAX);
            sizedAt = Util.getMillis();
        } else if (editable && !contents && !hasControlDown()) {
            BrushSize.scroll(sy);
        } else {
            turn(sy > 0 ? -1 : 1);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (closing()) return true;
        if (naming != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) naming = null;
            else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) keepName();
            else if (key == GLFW.GLFW_KEY_BACKSPACE && !naming.isEmpty()) naming = naming.substring(0, naming.length() - 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && stamping()) {
            GlyphPicker.disarm();
            return true;
        }
        if ((key == GLFW.GLFW_KEY_LEFT_SHIFT || key == GLFW.GLFW_KEY_RIGHT_SHIFT) && plate.item != null && !writing() && !drawing) {
            if (plate.pinned) {
                plate.release();
                plateOff();
            } else {
                float[] p = toPage(mouseX, mouseY);
                if (onPage(p)) plate.again();
                if (plate.shown && plate.off < 0) pressPlate(onPage(p) ? new Pt(p[0], p[1]) : plate.at);
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_H && guideButton) {
            toggleGuide();
            return true;
        }
        if (key == GLFW.GLFW_KEY_N && kind() == PageKind.PALM_QUIRE && pageCount() > 0) {
            startNaming();
            return true;
        }
        if (writing()) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                setFocused(null);
                titleBox.setFocused(false);
                notesBox.setFocused(false);
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }
        if (key == GLFW.GLFW_KEY_T && kind() == PageKind.PALM_QUIRE && pageCount() > 0) {
            Net.toServer(new Payloads.PageTear(hand, page));
            page = Math.max(0, Math.min(page, pageCount() - 2));
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT) { turn(-1); return true; }
        if (key == GLFW.GLFW_KEY_RIGHT) { turn(1); return true; }
        if (minecraft != null && minecraft.options.keyInventory.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (closing()) return true;
        if (naming == null) return super.charTyped(c, mods);
        if (c >= ' ' && c != 127 && naming.length() < PageService.QUIRE_NAME_MAX) naming += c;
        return true;
    }

    // ---- a palm quire page's name, on a paper slip tucked under the page ----

    /** The name being written on the slip, or null when not writing. */
    private String naming;
    private final int[] slipRect = new int[4];

    private void startNaming() {
        naming = PageService.quireName(stack(), page);
    }

    private void keepName() {
        String name = naming == null ? "" : naming.strip();
        naming = null;
        if (name.equals(PageService.quireName(stack(), page))) return;
        Net.toServer(new Payloads.PageNote(hand, page, name, ""));
    }

    private void renderNameSlip(GuiGraphics g, float cx, float cy, float r) {
        // a paper slip tucked under the page, its lower part showing with the page's name written large on it
        float top = cy + r * 0.84f, bottom = cy + r * 1.3f, half = r * 0.55f, inset = r * 0.03f;
        slipRect[0] = Math.round(cx - half);
        slipRect[1] = Math.round(cy + r * 0.98f);
        slipRect[2] = Math.round(cx + half);
        slipRect[3] = Math.round(bottom);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        quad(vc, m, cx - half + 2, top + 3, cx - half + inset + 2, bottom + 3, cx + half - inset + 2, bottom + 3, cx + half + 2, top + 3, 0x50000000);
        quad(vc, m, cx - half - 1, top - 1, cx - half + inset - 1, bottom + 1, cx + half - inset + 1, bottom + 1, cx + half + 1, top - 1, 0xFF8A5A32);
        quad(vc, m, cx - half, top, cx - half + inset, bottom, cx + half - inset, bottom, cx + half, top, 0xFFF2E6C6);
        g.flush();
        String name = naming != null ? naming : PageService.quireName(stack(), page);
        boolean caret = naming != null && (Util.getMillis() / 500) % 2 == 0;
        String shown = name + (caret ? "|" : naming != null ? " " : "");
        Component text = name.isEmpty() && naming == null ? Component.translatable("screen.witchsatelier.quire.name_hint") : Component.literal(shown);
        int tw = font.width(name.isEmpty() && naming == null ? text.getString() : name);
        float room = half * 1.8f;
        float scale = Math.max(1f, Math.min(1.6f, Math.min(room / Math.max(1, tw), (bottom - cy - r * 1.02f) * 0.8f / font.lineHeight)));
        float ty = cy + r * 1.02f + (bottom - cy - r * 1.02f - font.lineHeight * scale) / 2f;
        int color = name.isEmpty() && naming == null ? 0xB06A4A30 : 0xFF2E1E12;
        g.pose().pushPose();
        g.pose().translate(cx - tw * scale / 2f, ty, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
        if (naming != null) g.fill(Math.round(cx - half * 0.75f), Math.round(ty + font.lineHeight * scale + 1), Math.round(cx + half * 0.75f), Math.round(ty + font.lineHeight * scale + 2), 0x803B2A1E);
    }

    @Override
    public void removed() {
        if (naming != null) keepName();
        if (drawing) send();
        if (erasing) sendRub();
        erasing = false;
        rubCount = 0;
        pose(DrawingPoses.NONE);
        flushNotes();
        setCursorHidden(false);
    }

    /** Tilts the pen cursor with the hand's sideways speed, as the held pen sways while drawing on the ground. */
    private void updateLean(int mouseX) {
        long now = System.nanoTime();
        float dt = leanNanos == 0 ? 0.016f : Math.min(0.1f, (now - leanNanos) / 1e9f);
        leanNanos = now;
        if (dt <= 0) return;
        float speed = (float) ((mouseX - leanX) / dt / Math.max(1f, radius() * 4));
        leanX = mouseX;
        lean += (Mth.clamp(speed, -1, 1) - lean) * (1 - (float) Math.exp(-dt * 7));
    }

    private void renderPenCursor(GuiGraphics g, int mouseX, int mouseY) {
        ItemStack pen = pen();
        // with no pen the finger draws, where there is anything to draw on
        PageKind k = kind();
        // a book only read takes no pen: the cursor stays the plain arrow and no hand follows it
        if (k == null || k.readOnly()) return;
        float press = drawing ? 1.5f : 0f;
        // the arm goes down out of the way of the stamp's ghost and the picker's list
        DrawArms.tuck(pickerShown() && (GlyphPicker.chosen() != null || GlyphPicker.open));
        DrawArms.pen(g, pen, mouseX + press, mouseY + press, drawing, lean, shown(), width, height, inkOverlap);
    }

    /** The rag's radius in page units: the wheel sizes it (Shift, or with the rag down), kept from screen to screen. */
    static float rubRadius = 0.09f;
    private static final float RUB_SMALLEST = 0.045f;
    private long sizedAt = -10_000;
    /** The brush bounds, shown briefly when the eraser is resized. */
    private static void renderRubRadius(GuiGraphics g, int x, int y, float r, float alpha) {
        int radius = Math.max(1, Math.round(rubRadius * r));
        int color = Math.round(alpha * 180) << 24 | 0xEED8B2;
        for (int side : new int[]{-1, 1}) {
            int edgeX = x + side * radius, edgeY = y + side * radius;
            g.fill(edgeX, y - 2, edgeX + 1, y + 3, color);
            g.fill(x - 2, edgeY, x + 3, edgeY + 1, color);
        }
    }

    /** Adds a point to the rub under way, sending what it has once it holds as much as one rub may. */
    private void addRubPoint(double x, double y) {
        rubTravel += (float) Math.hypot(x - rubLastX, y - rubLastY);
        rubLastX = x;
        rubLastY = y;
        float[] p = toPage(x, y);
        if (Math.hypot(p[0], p[1]) > RUB_REACH) return;
        if (rubCount > 0 && rubPage != page) {
            sendRub();
            rubCount = 0;
        }
        if (rubCount > 0) {
            float du = p[0] - rubPath[rubCount * 2 - 2], dv = p[1] - rubPath[rubCount * 2 - 1];
            float step = rubRadius * 0.25f;
            if (du * du + dv * dv < step * step) return;
        }
        rubPage = page;
        rubPath[rubCount * 2] = p[0];
        rubPath[rubCount * 2 + 1] = p[1];
        rubCount++;
        rubFresh++;
        rubVersion++;
        if (rubCount >= PageService.MAX_RUB_POINTS) sendRub();
    }

    /**
     * Sends the rub under way and keeps it on show as rubbed until the page that comes back has it, as a stroke is
     * kept on show (see {@link Pending}); the last point stays to start the next rub, so a long rub is one unbroken
     * path.
     */
    private void sendRub() {
        lastRub = Util.getMillis();
        if (rubCount == 0 || rubFresh == 0) return;
        float[] path = Arrays.copyOf(rubPath, rubCount * 2);
        rubs.add(new Rub(rubPage, path, rubRadius, ++sent));
        Net.toServer(sheet != null ? new Payloads.SheetRub(sheet, rubRadius, path)
                : new Payloads.PageRub(hand, rubPage, rubRadius, path));
        rubPath[0] = path[path.length - 2];
        rubPath[1] = path[path.length - 1];
        rubCount = 1;
        rubFresh = 0;
        rubVersion++;
    }

    @Override
    protected void init() {
        super.init();

        if (kind() == PageKind.GRIMOIRE) {
            Net.toServer(new Payloads.PageTurn(hand, page));
        }
        if (kind() == PageKind.WITCH_GRIMOIRE) makeNoteBoxes();
        PageKind k = kind();
        setCursorHidden(k != null && !k.readOnly());
        if (k != null && !k.readOnly() && !pen().isEmpty()) pose(DrawingPoses.OPEN);
    }

    private static void setCursorHidden(boolean hidden) {
        long win = Minecraft.getInstance().getWindow().getWindow();
        GLFW.glfwSetInputMode(win, GLFW.GLFW_CURSOR, hidden ? GLFW.GLFW_CURSOR_HIDDEN : GLFW.GLFW_CURSOR_NORMAL);
    }

    private long flipStart;
    private int flipDir;

    public void debugTurn(int d) {
        turn(d);
    }

    /** The hand the page is held in, or null for a Drawing Sheet lying on a block; for the reading pose ({@link BookAnim}). */
    public InteractionHand heldHand() {
        return sheet == null ? hand : null;
    }

    /** Where the cursor is, in page units of the page drawn on (-1..1 across it); for the reading pose. */
    public float[] cursorPage() {
        return toPage(mouseX, mouseY);
    }

    /** Whether a stroke is going down now; for the reading pose. */
    public boolean strokeDown() {
        return drawing;
    }

    /** Moves the cursor as a hand would, for the visual check; with {@code down} a stroke is under way there. */
    public void debugCursor(float u, float v, boolean down) {
        PageKind k = kind();
        float r = radius(), cx = width / 2f;
        if (k != null && k.book()) {
            r = Math.min(r, width / 4.5f);
            cx = width / 2f + r;
        }
        double x = cx + u * r, y = height / 2.0 - v * r;
        if (down && !drawing) mouseClicked(x, y, 0);
        else if (down) mouseDragged(x, y, 0, 0, 0);
        else if (drawing) mouseReleased(x, y, 0);
        debugMouseX = (int) Math.round(x);
        debugMouseY = (int) Math.round(y);
    }

    private int debugMouseX = -1, debugMouseY;

    /** Puts the cursor at a screen pixel, for the visual check's films. */
    public void debugMouse(int x, int y) {
        debugMouseX = x;
        debugMouseY = y;
    }

    /** Rubs along a path given in page units, as a right-drag does, and keeps the brush down at its end, for the visual check. */
    public static void debugRubRadius(float r) {
        rubRadius = r;
    }

    public void debugRub(float[] path) {
        PageKind k = kind();
        float r = radius(), cx = width / 2f;
        if (k != null && k.book()) {
            r = Math.min(r, width / 4.5f);
            cx = width / 2f + r;
        }
        double px = 0, py = 0;
        for (int i = 0; i + 1 < path.length; i += 2) {
            double x = cx + path[i] * r, y = height / 2.0 - path[i + 1] * r;
            if (i == 0) mouseClicked(x, y, 1);
            else mouseDragged(x, y, 1, x - px, y - py);
            px = x;
            py = y;
        }
        debugMouseX = (int) Math.round(px);
        debugMouseY = (int) Math.round(py);
    }

    /** Opens one spread of the current entry's text, for the visual check; false when the entry has no such spread. */
    public boolean debugPart(int p) {
        if (p < 0 || p >= partsOf(page)) return false;
        part = p;
        flipDir = 0;
        return true;
    }

    /** Shows the contents, for the visual check. */
    public void debugContents() {
        contents = true;
        contentsChunk = -1;
    }

    public int debugPage() {
        return page;
    }

    public int debugPart() {
        return part;
    }

    public int debugParts() {
        return partsOf(page);
    }

    /**
     * One step back or forth. A grimoire entry whose text runs over several spreads is read through
     * them first: forward from its last spread opens the next entry, back from an entry's first spread
     * opens the last spread of the one before. Only the entry is the book's page (sent to the server
     * and kept on the item); the spread is the screen's own and starts at the first one on reopening.
     */
    private void turn(int d) {
        if (naming != null) keepName();
        if (Math.abs(d) != 1) {
            jump(Math.floorMod(page + d, Math.max(1, pageCount())));
            return;
        }
        boolean flowing = kind() == PageKind.GRIMOIRE && !contents;
        if (flowing && d > 0 && part + 1 < partsOf(page)) {
            part++;
            flip(d);
            return;
        }
        if (flowing && d < 0 && part > 0) {
            part--;
            flip(d);
            return;
        }
        int n = pageCount();
        if (n <= 1) return;
        flushNotes();
        page = Math.floorMod(page + d, n);
        part = flowing && d < 0 ? partsOf(page) - 1 : 0;
        contentsChunk = -1;
        flip(d);
        Net.toServer(new Payloads.PageTurn(hand, page));
        loadNotes();
    }

    /** Opens an entry at its first spread, as the contents do. */
    private void jump(int to) {
        int n = pageCount();
        if (n <= 0 || to == page) {
            part = 0;
            return;
        }
        flushNotes();
        int d = to > page ? 1 : -1;
        page = Math.floorMod(to, n);
        part = 0;
        contentsChunk = -1;
        flip(d);
        Net.toServer(new Payloads.PageTurn(hand, page));
        loadNotes();
    }

    private void flip(int d) {
        flipStart = Util.getMillis();
        flipDir = d;
        if (sheet == null) BookAnim.turned(d);
        var pl = Minecraft.getInstance().player;
        if (pl != null) pl.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.5f, 0.9f + pl.getRandom().nextFloat() * 0.25f);
    }

    private InkNotesField titleBox;
    private InkNotesField notesBox;

    private int notesPage = -1;
    private String storedTitle = "", shownTitle = "";
    private boolean notesDirty;

    private boolean writing() {
        return titleBox != null && (titleBox.isFocused() || notesBox.isFocused());
    }

    private static String shown(String stored) {
        return stored.startsWith("#") ? I18n.get(stored.substring(1)) : stored;
    }

    private static List<String> list(ItemStack st, DataComponentType<List<String>> type) {
        List<String> l = st.get(type);
        return l == null ? List.of() : l;
    }

    private void makeNoteBoxes() {
        boolean keep = titleBox != null && notesPage == page;
        String keepTitle = keep ? titleBox.getValue() : null, keepNotes = keep ? notesBox.getValue() : null;
        String keepStored = storedTitle, keepShown = shownTitle;
        flushNotes();
        float r = Math.min(radius(), width / 4.5f), lcx = width / 2f - r, cy = height / 2f;
        int x0 = Math.round(lcx - r * 0.8f), w = Math.round(r * 1.6f), y = Math.round(cy - r * 0.8f);
        titleBox = new InkNotesField(font, x0, y + 2, w, font.lineHeight + 2, Component.translatable("screen.witchsatelier.grimoire.title_hint")).singleLine(0xFF4A2414);
        titleBox.setCharacterLimit(PageService.TITLE_MAX);
        titleBox.setValueListener(t -> notesDirty = true);
        int ny = y + 24;
        notesBox = new InkNotesField(font, x0, ny, w, Math.round(cy + r * 0.82f) - ny, Component.translatable("screen.witchsatelier.grimoire.notes_hint"));
        notesBox.setCharacterLimit(PageService.NOTES_MAX);
        notesBox.setValueListener(t -> notesDirty = true);
        addWidget(titleBox);
        addWidget(notesBox);
        if (keep) {
            titleBox.setValue(keepTitle);
            notesBox.setValue(keepNotes);
            storedTitle = keepStored;
            shownTitle = keepShown;
            notesPage = page;
            notesDirty = false;
            return;
        }
        notesPage = -1;
        loadNotes();
    }

    private void loadNotes() {
        if (titleBox == null || notesPage == page) return;
        ItemStack st = stack();
        List<String> titles = list(st, ModComponents.PAGE_TITLES.get()), notes = list(st, ModComponents.PAGE_NOTES.get());
        storedTitle = page < titles.size() ? titles.get(page) : "";
        shownTitle = shown(storedTitle);
        titleBox.setValue(shownTitle);
        notesBox.setValue(page < notes.size() ? notes.get(page) : "");
        notesPage = page;
        notesDirty = false;
    }

    private void flushNotes() {
        if (titleBox == null || !notesDirty || notesPage < 0) return;
        String t = titleBox.getValue();

        String title = t.equals(shownTitle) ? storedTitle : t;
        Net.toServer(new Payloads.PageNote(hand, notesPage, title, notesBox.getValue()));
        notesDirty = false;
    }

    private void renderNotesPage(GuiGraphics g, float cx, float cy, float r) {
        if (titleBox == null) return;
        loadNotes();
        if (contents) {
            ItemStack st = stack();
            List<String> titles = list(st, ModComponents.PAGE_TITLES.get());
            GlyphPages gp = st.get(ModComponents.GLYPH_PAGES.get());
            List<Component> names = new ArrayList<>();
            for (int i = 0; i < pageCount(); i++) {
                String t = i < titles.size() ? titles.get(i) : "";
                boolean drawn = gp != null && !gp.page(i).isEmpty();
                names.add(!t.isEmpty() ? Component.literal(shown(t)) : drawn ? Component.translatable("screen.witchsatelier.grimoire.untitled", i + 1) : null);
            }
            renderContents(g, cx, cy, r, names);
            return;
        }
        int x0 = Math.round(cx - r * 0.8f), w = Math.round(r * 1.6f);
        titleBox.render(g, mouseX, mouseY, 0);
        g.fill(x0, titleBox.getY() + 13, x0 + w, titleBox.getY() + 14, 0x553A2A1A);
        notesBox.render(g, mouseX, mouseY, 0);
    }

    private void addPoint(double x, double y) {
        if (laid) return;
        float[] p = toPage(x, y);
        if (!onPage(p)) {
            if (imagining) return;
            if (plate.guided && plate.trace != null) plate.trace.up(slot);
            if (count > 0) send();
            return;
        }
        if (!plate.guided) {
            put(p, true);
            return;
        }
        if (plate.trace == null) return;
        plate.trace.move(new Pt(p[0], p[1]), slot);
        slotsFull();
    }

    private final com.fimkov.witchsatelier.glyph.SlotTrace.Ink slot = new com.fimkov.witchsatelier.glyph.SlotTrace.Ink() {
        @Override
        public void point(Pt q) {
            float[] at = {(float) q.x(), (float) q.y()};
            if (onPage(at)) put(at, false);
            else if (count > 0) send();
        }

        @Override
        public void lift() {
            if (count > 0) send();
        }
    };

    /** With ink in every slot the stencil comes off by itself. */
    private void slotsFull() {
        if (!plate.guided || plate.trace == null || !plate.trace.done()) return;
        if (count > 0) send();
        plate.finished();
        plateOff();
    }

    /** Adds a point of ink to the line; {@code free} drawn by hand, which may turn into an imagined ring. */
    private void put(float[] p, boolean free) {
        double seg = 0;
        if (count > 0) {
            float du = p[0] - cur[(count - 1) * 2], dv = p[1] - cur[(count - 1) * 2 + 1];
            float step = STEP * kind().nib();
            if (du * du + dv * dv < step * step) return;
            seg = Math.sqrt(du * du + dv * dv);
        }
        if (imagining && count >= 4000) return;
        double cost = seg * kind().scale * GlyphService.INK_PER_BLOCK;
        if (cost > budget) {
            if (!dryWarned) {
                Minecraft.getInstance().player.displayClientMessage(Component.translatable("message.witchsatelier.pen_dry"), true);
                dryWarned = true;
            }
            return;
        }
        if (!imagining) budget -= cost;
        if (count * 2 + 2 > cur.length) cur = Arrays.copyOf(cur, cur.length * 2);
        cur[count * 2] = p[0];
        cur[count * 2 + 1] = p[1];
        count++;
        if (free && !imagining && ClientDrawing.imaginedRing && count % 4 == 0) {
            double[] xy = new double[count * 2];
            for (int i = 0; i < xy.length; i++) xy[i] = cur[i];
            imagining = ImaginedRing.noticed(xy, count, 0.12, 1.3);
            if (imagining) {
                imaginedGuide = floats(ImaginedRing.guide(xy, count, 96));
                budget = penBudget();
            }
        }
        if (imagining && count % 3 == 0) {
            double[] xy = new double[count * 2];
            for (int i = 0; i < xy.length; i++) xy[i] = cur[i];
            if (ImaginedRing.circledTwice(xy, count)) layImaginedRing();
            else imaginedGuide = floats(ImaginedRing.guide(xy, count, 96));
        }

        if (Util.getMillis() - lastScratch > 120) {
            lastScratch = Util.getMillis();
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                    ModSounds.QUILL_SCRATCH.get(), 0.85f + (float) Math.random() * 0.3f, 0.35f));
        }
        if (count >= 2000 && !imagining) {
            float lu = cur[(count - 1) * 2], lv = cur[(count - 1) * 2 + 1];
            send();
            cur[0] = lu;
            cur[1] = lv;
            count = 1;
        }
    }

    /** The pen that draws here: carried anywhere, the off hand's first (see {@link com.fimkov.witchsatelier.item.InkPenItem#pagePenSlot}). */
    private static ItemStack pen() {
        return ClientDrawing.pagePen(Minecraft.getInstance().player);
    }

    /**
     * The ink the pen can still lay down, less what the strokes still on their way will cost; without a pen the
     * stroke is drawn and refused on release, as before.
     */
    private double penBudget() {
        var player = Minecraft.getInstance().player;
        ItemStack pen = pen();
        if (pen.isEmpty()) return Double.MAX_VALUE;
        double owed = 0;
        for (Pending p : pending) owed += p.cost;
        return Math.max(0, ClientDrawing.inkAvailable(player, pen) - owed);
    }

    private void send() {
        if (count > 0) {
            var player = Minecraft.getInstance().player;
            ItemStack pen = pen();
            if (pen.isEmpty()) {
                player.displayClientMessage(Component.translatable("screen.witchsatelier.page.no_pen"), true);
            } else if (ClientDrawing.inkAvailable(player, pen) <= 0) {
                player.displayClientMessage(Component.translatable("message.witchsatelier.pen_dry"), true);
            } else {
                sendStroke(Arrays.copyOf(cur, count * 2), ClientDrawing.inkOf(pen));
            }
        }
        count = 0;
        imagining = false;
        imaginedGuide = null;
    }

    private void layImaginedRing() {
        var player = Minecraft.getInstance().player;
        double[] xy = new double[count * 2];
        for (int i = 0; i < xy.length; i++) xy[i] = cur[i];
        double[] ring = ImaginedRing.trueRing(xy, count, 0.12, 1.3, 0.07, 0.02);
        count = 0;
        imagining = false;
        imaginedGuide = null;
        laid = true;
        ItemStack pen = pen();
        if (ring == null || pen.isEmpty() || ClientDrawing.inkAvailable(player, pen) <= 0) return;
        float[] pts = new float[ring.length];
        for (int i = 0; i < ring.length; i++) pts[i] = (float) ring[i];
        player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.4f, 1.7f);
        sendStroke(pts, ClientDrawing.inkOf(pen));
    }

    /**
     * A finished stroke, sent and kept on show as drawn until the page that comes back holds it, so the ink never
     * blinks out while the server takes it in. It goes when the server refuses it, when the page it was drawn on
     * was spent with it (a cast turned or burned the page) once that page arrives, or, should no answer come,
     * after a while, so no ghost ink stays.
     */
    private static final class Pending {
        final int page;
        final float[] pts;
        final InkType ink;
        final int width;
        final int key;
        final double cost;
        final int seq;
        final long sentAt;
        byte answer = -1;
        long answeredAt;
        GlyphPages answeredOn;

        Pending(int page, float[] pts, InkType ink, int width, double cost, int seq) {
            this.page = page;
            this.pts = pts;
            this.ink = ink;
            this.width = width;
            this.key = Payloads.StrokeAck.keyOf(pts);
            this.cost = cost;
            this.seq = seq;
            this.sentAt = Util.getMillis();
        }
    }

    /**
     * A rub sent from this screen, kept on show as rubbed until the page that comes back has been rubbed by the
     * server, in the same way as {@link Pending}: so the ink goes at once and does not blink back while the server
     * works. It goes when the server answers that it took nothing, once the page after its answer arrives, or, should
     * no answer come, after a while.
     */
    private static final class Rub {
        final int page;
        final float[] path;
        final float radius;
        final int key;
        final int seq;
        final long sentAt;
        byte answer = -1;
        long answeredAt;
        GlyphPages answeredOn;

        Rub(int page, float[] path, float radius, int seq) {
            this.page = page;
            this.path = path;
            this.radius = radius;
            this.key = Payloads.StrokeAck.keyOf(path);
            this.seq = seq;
            this.sentAt = Util.getMillis();
        }
    }

    private final List<Rub> rubs = new ArrayList<>();
    /** Strokes and rubs are numbered as they are sent, so a rub is shown over the strokes drawn before it only. */
    private int sent;
    /** Bumped whenever the rubs on show change, so the rubbed page is worked out again only then. */
    private int rubVersion;
    private GlyphPages.Page shownFrom, shown;
    private int shownVersion = -1, shownOn = -1;
    private boolean shownLive;
    private static final long RUB_SEND_MS = 50;
    /** How far off the page's middle a rub still counts, in page radii; the server takes points this far out. */
    private static final double RUB_REACH = 1.5;

    /** The open page as it is shown: the server's page, with the rubs not yet come back from it already done. */
    private GlyphPages.Page shownPage(GlyphPages gp) {
        GlyphPages.Page base = gp == null ? GlyphPages.Page.EMPTY : gp.page(page);
        boolean live = LiveRub.shown(erasing, rubCount, rubPage, page);
        boolean any = live;
        for (Rub r : rubs) any |= r.page == page;
        if (!any || base.isEmpty()) return base;
        if (base == shownFrom && shownVersion == rubVersion && shownOn == page && shownLive == live) return shown;
        GlyphPages.Page out = base;
        for (Rub r : rubs) {
            if (r.page != page) continue;
            GlyphPages.Page next = PageService.rubbed(out, r.path, r.radius);
            if (next != null) out = next;
        }
        if (live) {
            GlyphPages.Page next = PageService.rubbed(out, Arrays.copyOf(rubPath, rubCount * 2), rubRadius);
            if (next != null) out = next;
        }
        shownFrom = base;
        shownLive = live;
        shownVersion = rubVersion;
        shownOn = page;
        shown = out;
        return out;
    }

    /** What is shown of a stroke on its way: rubbed by the rubs sent after it, as the server will rub it. */
    private List<float[]> rubbedLater(Pending p) {
        GlyphPages.Page left = null;
        for (Rub r : rubs) {
            if (r.page != p.page || r.seq < p.seq) continue;
            GlyphPages.Page next = PageService.rubbed(left == null ? new GlyphPages.Page(List.of(new GlyphPages.PageStroke(p.pts, p.ink, p.width))) : left, r.path, r.radius);
            if (next != null) left = next;
        }
        if (LiveRub.shown(erasing, rubCount, rubPage, p.page)) {
            GlyphPages.Page next = PageService.rubbed(left == null ? new GlyphPages.Page(List.of(new GlyphPages.PageStroke(p.pts, p.ink, p.width))) : left,
                    Arrays.copyOf(rubPath, rubCount * 2), rubRadius);
            if (next != null) left = next;
        }
        if (left == null) return List.of(p.pts);
        List<float[]> parts = new ArrayList<>();
        for (GlyphPages.PageStroke s : left.strokes()) parts.add(s.pts());
        return parts;
    }

    private final List<Pending> pending = new ArrayList<>();
    /** How long an unanswered stroke stays: long with a server that answers (a lost answer only), short with one that does not. */
    private static final long ANSWER_WAIT_MS = 8000, NO_ANSWER_MS = 2500;
    /** How long a stroke the server kept, or spent with its page, waits for the page to come back. */
    private static final long KEPT_WAIT_MS = 2500, TAKEN_WAIT_MS = 600;

    private void sendStroke(float[] pts, InkType ink) {
        PageKind k = kind();
        double len = 0;
        for (int i = 2; i + 1 < pts.length; i += 2) len += Math.hypot(pts[i] - pts[i - 2], pts[i + 1] - pts[i - 1]);
        double cost = Math.max(1, Math.ceil(len * (k == null ? 1 : k.scale) * GlyphService.INK_PER_BLOCK));
        pending.add(new Pending(page, pts, ink, strokeWidth, cost, ++sent));
        Net.toServer(sheet != null ? new Payloads.SheetStroke(sheet, pts, strokeWidth)
                : new Payloads.PageStroke(hand, page, pts, strokeWidth));
    }

    /** The server answered for a stroke sent from this screen. */
    public void acked(int key, byte result) {
        GlyphPages gp = stack().get(ModComponents.GLYPH_PAGES.get());
        for (Pending p : pending) {
            if (p.key != key || p.answer >= 0) continue;
            p.answer = result;
            p.answeredAt = Util.getMillis();
            p.answeredOn = gp;
            settle(gp);
            return;
        }
        for (Rub r : rubs) {
            if (r.key != key || r.answer >= 0) continue;
            r.answer = result;
            r.answeredAt = Util.getMillis();
            r.answeredOn = gp;
            break;
        }
        settle(gp);
    }

    /** Drops the strokes on show that the page now holds, or that will not come. */
    private void settle(GlyphPages gp) {
        settleRubs(gp);
        if (pending.isEmpty()) return;
        // the server takes strokes in the order they were sent: once it holds one, every earlier one has been answered
        int last = -1;
        for (int i = 0; i < pending.size(); i++) if (holds(gp, pending.get(i))) last = i;
        if (last >= 0) pending.subList(0, last + 1).clear();
        long now = Util.getMillis();
        var conn = Minecraft.getInstance().getConnection();
        long unanswered = conn != null && conn.hasChannel(Payloads.StrokeAck.TYPE) ? ANSWER_WAIT_MS : NO_ANSWER_MS;
        pending.removeIf(p -> switch (p.answer) {
            case Payloads.StrokeAck.REFUSED -> true;
            // the page that came back after the answer no longer holds it (rubbed out, torn out), or never came
            case Payloads.StrokeAck.KEPT -> gp != p.answeredOn || now - p.answeredAt > KEPT_WAIT_MS;
            // spent with its page: it goes together with the rest of the page, when that page arrives
            case Payloads.StrokeAck.TAKEN -> gp != p.answeredOn || now - p.answeredAt > TAKEN_WAIT_MS;
            default -> now - p.sentAt > unanswered;
        });
    }

    /** Drops the rubs on show that the page has now been rubbed by, or that will not come. */
    private void settleRubs(GlyphPages gp) {
        if (rubs.isEmpty()) return;
        long now = Util.getMillis();
        var conn = Minecraft.getInstance().getConnection();
        long unanswered = conn != null && conn.hasChannel(Payloads.StrokeAck.TYPE) ? ANSWER_WAIT_MS : NO_ANSWER_MS;
        boolean gone = rubs.removeIf(r -> switch (r.answer) {
            // it took nothing: nothing of it is to come
            case Payloads.StrokeAck.REFUSED -> true;
            // the page sent after the answer has been rubbed by it
            case Payloads.StrokeAck.KEPT -> gp != r.answeredOn || now - r.answeredAt > KEPT_WAIT_MS;
            default -> now - r.sentAt > unanswered;
        });
        if (gone) rubVersion++;
    }

    private static boolean holds(GlyphPages gp, Pending p) {
        if (gp == null || p.page >= gp.pages().size()) return false;
        for (GlyphPages.PageStroke s : gp.page(p.page).strokes()) if (s.width() == p.width && Arrays.equals(s.pts(), p.pts)) return true;
        return false;
    }

    /** How ink of that kind shows on this page, as drawn and as kept alike, so a line does not change as it is taken in. */
    private int inkColor(InkType ink) {
        return soleWorn(faded(ink.invisible ? 0x70503A90 : ink.color | 0xFF000000));
    }

    private boolean laid;

    private boolean imagining;

    /** The whole circle the ring being imagined is heading for, shown faintly to trace as on the ground; null when none. */
    private float[] imaginedGuide;

    private static float[] floats(double[] d) {
        if (d == null) return null;
        float[] f = new float[d.length];
        for (int i = 0; i < d.length; i++) f[i] = (float) d[i];
        return f;
    }

    /**
     * The guide's glow and line widths in pen widths. A wide glow smeared a sign's small spiral and strokes into one
     * blob, which could only be traced as a blob that reads as no sign at all.
     */
    private static final float GUIDE_GLOW = 1.7f, GUIDE_LINE = 0.6f;

    /** Draws the guide glyph; {@code soles} is the share of the page it spans when spread over a pair of soles, or 0 on a page. */
    private static void renderGuide(VertexConsumer vc, Matrix4f m, GlyphLibrary.Recipe guide, float cx, float cy, float r, float soles) {
        float w = (float) (PageService.PAGE_INK * r);
        double t = Util.getMillis() / 1000.0;
        int a = (int) (60 + 30 * Math.sin(t * 2.2));
        for (var s : GlyphLibrary.fresh(guide).strokes()) {
            for (float[] part : soles > 0 ? PageKind.splitForSoles(s.pts(), soles) : List.of(s.pts())) {
                line(vc, m, part, part.length / 2, cx, cy, r, w * GUIDE_GLOW, (a / 4) << 24 | 0xE8C46A);
                line(vc, m, part, part.length / 2, cx, cy, r, w * GUIDE_LINE, a << 24 | 0xB8862E);
            }
        }
    }

    /** A guide glyph on the soles, its ring {@code radius} round ({@code y}, 0) of the joined soles, split over the two. */
    private static void renderSoleGuide(VertexConsumer vc, Matrix4f m, GlyphLibrary.Recipe guide, float cx, float cy, float r,
                                        float radius, float y, float strength) {
        float w = (float) (PageService.PAGE_INK * r) * (strength > 1 ? 0.8f : 1f);
        double t = Util.getMillis() / 1000.0;
        int a = Math.min(255, (int) ((60 + 30 * Math.sin(t * 2.2)) * strength));
        float k = (float) (radius / GlyphLibrary.OUTER_RADIUS);
        for (var s : GlyphLibrary.fresh(guide).strokes()) {
            float[] p = s.pts().clone();
            for (int i = 0; i + 1 < p.length; i += 2) { p[i] *= k; p[i + 1] = p[i + 1] * k + y; }
            for (float[] part : PageKind.splitForSoles(p, 1)) {
                line(vc, m, part, part.length / 2, cx, cy, r, w * GUIDE_GLOW, (a / 4) << 24 | 0xE8C46A);
                line(vc, m, part, part.length / 2, cx, cy, r, w * GUIDE_LINE, a << 24 | 0xB8862E);
            }
        }
    }

    static void line(VertexConsumer vc, Matrix4f m, float[] pts, int n, float cx, float cy, float r, float w, int argb) {
        line(vc, m, pts, n, cx, cy, r, w, argb, 2f);
    }

    static void line(VertexConsumer vc, Matrix4f m, float[] pts, int n, float cx, float cy, float r, float w, int argb, float minimumWidth) {
        float hw = Math.max(minimumWidth, w) * 0.5f;

        for (int i = 0; i < n; i++) disc(vc, m, cx + pts[i * 2] * r, cy - pts[i * 2 + 1] * r, hw, argb, 10);
        if (n == 1) return;
        for (int i = 1; i < n; i++) {
            float x0 = cx + pts[(i - 1) * 2] * r, y0 = cy - pts[(i - 1) * 2 + 1] * r;
            float x1 = cx + pts[i * 2] * r, y1 = cy - pts[i * 2 + 1] * r;
            float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1e-3f) continue;
            dx /= len; dy /= len;
            x0 -= dx * hw; y0 -= dy * hw; x1 += dx * hw; y1 += dy * hw;
            float nx = -dy * hw, ny = dx * hw;

            quad(vc, m, x0 - nx, y0 - ny, x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, argb);
        }
    }

    private static void disc(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, int argb) {
        disc(vc, m, cx, cy, r, argb, 64);
    }

    static void disc(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, int argb, int seg) {
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            quad(vc, m, cx, cy, cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r,
                    cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, cx, cy, argb);
        }
    }

    /** A circle's outline {@code w} wide. */
    private static void ring(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, float w, int argb, int seg) {
        float r0 = Math.max(0, r - w / 2), r1 = r + w / 2;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            quad(vc, m, cx + c1 * r1, cy + s1 * r1, cx + c0 * r1, cy + s0 * r1, cx + c0 * r0, cy + s0 * r0, cx + c1 * r0, cy + s1 * r0, argb);
        }
    }

    private static void rect(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, int argb) {
        quad(vc, m, x0, y0, x0, y1, x1, y1, x1, y0, argb);
    }

    static void quad(VertexConsumer vc, Matrix4f m, float ax, float ay, float bx, float by, float cx, float cy,
                             float dx, float dy, int argb) {
        vc.addVertex(m, ax, ay, 0).setColor(argb);
        vc.addVertex(m, bx, by, 0).setColor(argb);
        vc.addVertex(m, cx, cy, 0).setColor(argb);
        vc.addVertex(m, dx, dy, 0).setColor(argb);
    }
}
