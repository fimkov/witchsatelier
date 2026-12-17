package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.block.PenBenchBlockEntity;
import com.fimkov.witchsatelier.item.PenLook;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The pen-maker's table, worked: the blank lies large in its vise and is whittled with the knife, dragged along it, each
 * stroke taking the wood down to where the blade runs and curling shavings off it; beside it the parts are chosen (the
 * wood, the nib, the band, the end), each made from an item carried, and the pen is put together.
 * <p>
 * The knife is on springs: it trails the hand a little, draws back before a stroke (the wind-up) and swings on past
 * when the stroke ends (the follow-through). Shavings curl as they leave the blade, spring away and fall to the pile.
 */
public final class PenBenchScreen extends Screen {
    static final int PARCHMENT = 0xFFEDE3C8, PARCHMENT_DARK = 0xFFDCCDA8, EDGE = 0xFF6B4E2E, INK = 0xFF3B2A1E, FADED = 0xFF8C7457,
            TABLE = 0xFF7A5634, TABLE_DARK = 0xFF5B3E24, IRON = 0xFF8E949C, IRON_DARK = 0xFF5C6168, GOLD = 0xFFD8A93A;
    private int swatch = 24, rowH = 42;
    static final String[] ROWS = {"wood", "nib", "band", "end"};

    private final BlockPos pos;
    /** The blank as whittled here, 0..1 of the full blank at each sample, nib end first. */
    private final float[] profile = new float[PenLook.SAMPLES];
    private String wood = "";
    private boolean dirty;
    private long lastSent;
    private String nib = "iron", band = "none", end = "plain";

    // layout, set each frame
    private int px, py, pw, ph, bx0, bx1, axisY, bR, sideX;

    // the knife, on springs
    private float kx = -1, ky, kvx, kvy, angle = REST, angleV;
    private static final float REST = -18, CUT = -34, WIND = 6;
    private boolean cutting, wound;
    private long pressAt;
    private float lastCutX = Float.NaN;

    // shavings in the air and the pile they make
    private final List<Shaving> shavings = new ArrayList<>();
    private int pile;
    private final RandomSource rnd = RandomSource.create();

    // the swatches lift on springs when picked; the assembly plays out
    private final float[] lift = new float[32], liftV = new float[32];
    private float assembling = -1;
    private PenLook assembled;
    private long lastFrame;
    private int debugX = -1, debugY;

    public PenBenchScreen(BlockPos pos) {
        super(Component.translatable("block.witchsatelier.pen_bench"));
        this.pos = pos;
        syncFromTable(true);
    }

    private PenBenchBlockEntity table() {
        return Minecraft.getInstance().level != null && Minecraft.getInstance().level.getBlockEntity(pos) instanceof PenBenchBlockEntity be ? be : null;
    }

    /** Takes the blank as the table holds it, unless the hand here is ahead of it. */
    private void syncFromTable(boolean force) {
        PenBenchBlockEntity be = table();
        if (be == null) return;
        boolean newWood = !be.wood().equals(wood);
        if (!force && !newWood && (cutting || dirty)) return;
        wood = be.wood();
        byte[] p = be.profile();
        for (int i = 0; i < profile.length; i++) {
            float server = Byte.toUnsignedInt(p[i]) / 255f;
            profile[i] = newWood || force ? server : Math.min(profile[i], server);
        }
        if (newWood) pile = 0;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        PenBenchBlockEntity be = table();
        if (be == null || minecraft.player == null || minecraft.player.distanceToSqr(pos.getCenter()) > 64) {
            onClose();
            return;
        }
        syncFromTable(false);
        long now = Util.getMillis();
        if (dirty && (!cutting || now - lastSent > 150)) send();
    }

    private void send() {
        if (!dirty || wood.isEmpty()) return;
        PacketDistributor.sendToServer(new Payloads.PenWhittle(pos, bytes()));
        dirty = false;
        lastSent = Util.getMillis();
    }

    private byte[] bytes() {
        byte[] b = new byte[PenLook.SAMPLES];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Math.round(Math.max(PenLook.MIN_RADIUS / 255f, profile[i]) * 255);
        return b;
    }

    @Override
    public void removed() {
        send();
        super.removed();
    }

    // ---- layout

    private void layout() {
        pw = Math.min(width - 16, 470);
        ph = Math.min(height - 16, 268);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        sideX = px + (int) (pw * 0.53f);
        rowH = Math.max(swatch + 15, Math.min(swatch + 18, (ph - 28 - 64) / 4));
        bx0 = px + 46;
        bx1 = sideX - 52;
        swatch = Math.max(16, Math.min(24, (px + pw - 16 - sideX) / PenLook.WOODS.size() - 4));
        axisY = py + 34 + (ph - 34) * 2 / 5;
        bR = Math.max(12, Math.min(22, (ph - 40) / 9));
    }

    /** The blank's half height on screen at a sample's worth of profile. */
    private float halfAt(float r) {
        return bR * (PenGeometry.THIN + (PenGeometry.FULL - PenGeometry.THIN) * r) / PenGeometry.FULL;
    }

    /** The profile at a point along the blank on screen, smoothly between the samples (as the pen's model). */
    private float profileAtX(float x) {
        float t = (bx1 - x) / (float) (bx1 - bx0);
        float f = Mth.clamp(t, 0, 1) * (PenLook.SAMPLES - 1);
        int i = (int) Math.floor(f);
        float a = profile[Math.min(i, PenLook.SAMPLES - 1)], b = profile[Math.min(i + 1, PenLook.SAMPLES - 1)], k = f - i;
        k = k * k * (3 - 2 * k);
        return a + (b - a) * k;
    }

    private float sampleX(int i) {
        return bx1 - i / (float) (PenLook.SAMPLES - 1) * (bx1 - bx0);
    }

    // ---- drawing

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0x66100A06);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (debugX >= 0) {
            mouseX = debugX;
            mouseY = debugY;
        }
        layout();
        step(mouseX, mouseY);
        super.render(g, mouseX, mouseY, partialTick);
        sheet(g);
        workArea(g);
        sidePanel(g, mouseX, mouseY);
        for (Shaving s : shavings) s.draw(g);
        if (!wood.isEmpty() && assembling < 0) knife(g);
    }

    private void sheet(GuiGraphics g) {
        // a sheet of heavy paper pinned over the table: a shadow, a ruled edge and corner marks as in a grimoire
        g.fill(px + 4, py + 5, px + pw + 4, py + ph + 5, 0x55000000);
        g.fill(px - 2, py - 2, px + pw + 2, py + ph + 2, EDGE);
        g.fill(px, py, px + pw, py + ph, PARCHMENT);
        for (int i = 0; i < 6; i++) {
            int a = (int) (26 * (1 - i / 6f));
            int c = a << 24 | 0x6B4E2E;
            g.fill(px + i, py + i, px + pw - i, py + i + 1, c);
            g.fill(px + i, py + ph - i - 1, px + pw - i, py + ph - i, c);
            g.fill(px + i, py + i, px + i + 1, py + ph - i, c);
            g.fill(px + pw - i - 1, py + i, px + pw - i, py + ph - i, c);
        }
        g.fill(px + 8, py + 8, px + pw - 8, py + 9, 0x806B4E2E);
        g.fill(px + 8, py + ph - 9, px + pw - 8, py + ph - 8, 0x806B4E2E);
        g.fill(px + 8, py + 8, px + 9, py + ph - 8, 0x806B4E2E);
        g.fill(px + pw - 9, py + 8, px + pw - 8, py + ph - 8, 0x806B4E2E);
        for (int[] c : new int[][]{{px + 8, py + 8}, {px + pw - 9, py + 8}, {px + 8, py + ph - 9}, {px + pw - 9, py + ph - 9}}) {
            g.fill(c[0] - 2, c[1] - 2, c[0] + 3, c[1] + 3, EDGE);
            g.fill(c[0] - 1, c[1] - 1, c[0] + 2, c[1] + 2, PARCHMENT);
        }
        g.drawString(font, title, px + 16, py + 14, INK, false);
        g.fill(sideX - 8, py + 14, sideX - 7, py + ph - 14, 0x606B4E2E);
    }

    private void workArea(GuiGraphics g) {
        // the bench's boards under the blank
        int top = axisY + bR + 18, bottom = py + ph - 22;
        g.fill(px + 14, axisY - bR - 22, sideX - 14, top, 0x22000000);
        g.fill(px + 14, top, sideX - 14, bottom, TABLE);
        for (int y = top + 6; y < bottom; y += 9) g.fill(px + 14, y, sideX - 14, y + 1, TABLE_DARK);
        g.fill(px + 14, top, sideX - 14, top + 2, 0xFF94703F);
        pileOf(g, top);
        if (wood.isEmpty() && assembling < 0) {
            vise(g, 0, 0, 0);
            hint(g, "empty");
            return;
        }
        float open = assembling < 0 ? 0 : Mth.clamp(assembling / 0.35f, 0, 1);
        if (assembling >= 0 && assembled != null) {
            // the parts come in from the edges of the work area, not over the rest of the sheet
            g.enableScissor(px + 14, py + 20, sideX - 10, py + ph - 14);
            assembly(g, open);
            g.disableScissor();
            return;
        }
        blank(g, 0, 0, null);
        vise(g, 0, halfAt(profileAtX(bx0 + 4)), 0);
        hint(g, "whittle");
    }

    /** A line of help under the title, wrapped to the work area. */
    private void hint(GuiGraphics g, String key) {
        int y = py + 26;
        for (var line : font.split(Component.translatable("screen.witchsatelier.pen_bench." + key), sideX - px - 34)) {
            g.drawString(font, line, px + 16, y, FADED, false);
            y += 10;
        }
    }

    /** The blank, column by column: its wood's grain, a lit top, a shaded underside and its carved outline. */
    private void blank(GuiGraphics g, float dx, float dy, PenLook look) {
        String w = look != null ? look.wood() : wood;
        TextureAtlasSprite s = PenGeometry.sprite(PenGeometry.woodTexture(w));
        int colour = PenLook.find(PenLook.WOODS, w).colour();
        g.pose().pushPose();
        g.pose().translate(dx, dy, 0);
        for (int x = bx0; x < bx1; x += 2) {
            float r = look != null ? profileOf(look, x) : profileAtX(x + 1);
            int h = Math.max(1, Math.round(halfAt(r)));
            int y0 = axisY - h, y1 = axisY + h;
            g.fill(x, y0 - 1, x + 2, y1 + 1, 0xFF2E1E12);
            g.blit(x, y0, 0, 2, y1 - y0, s);
            g.fill(x, y0, x + 2, y0 + Math.max(1, h / 3), 0x30FFFFFF);
            g.fill(x, y1 - Math.max(1, h / 2), x + 2, y1, 0x38000000);
            // fresh-cut wood is paler than the bark-side face of the blank
            if (r < 0.999f) g.fill(x, y0, x + 2, y1, (int) (0x40 * (1 - r)) << 24 | (colour & 0xFFFFFF));
        }
        // the cut end of the nib side: the heart of the log
        g.fill(bx1, axisY - 2, bx1 + 1, axisY + 2, 0xFF2E1E12);
        g.pose().popPose();
    }

    private float profileOf(PenLook look, float x) {
        float t = (bx1 - x) / (float) (bx1 - bx0);
        float f = Mth.clamp(t, 0, 1) * (PenLook.SAMPLES - 1);
        int i = (int) Math.floor(f);
        float a = look.radius(i), b = look.radius(i + 1), k = f - i;
        return a + (b - a) * k * k * (3 - 2 * k);
    }

    /**
     * The vise holding the top of the blank: a C-frame of iron whose two jaws close on it, turned shut by a screw with a
     * bar through its head. {@code open} 0..1 springs the jaws apart; {@code held} is the blank's half height there.
     */
    private void vise(GuiGraphics g, float open, float held, float unused) {
        int jawL = bx0 - 20, jawR = bx0 + 12, frame = bx0 - 26;
        int gap = Math.round(Math.max(held, bR * 0.6f) + 1 + open * 12);
        int topJaw = axisY - gap, botJaw = axisY + gap;
        // the frame: down the left from the upper jaw to the lower, and out under the lower one to the bench
        g.fill(frame, topJaw - 9, frame + 6, botJaw + 9, IRON_DARK);
        g.fill(frame + 1, topJaw - 8, frame + 5, botJaw + 8, IRON);
        // the jaws, each with a lit gripping face
        g.fill(jawL, topJaw - 9, jawR, topJaw, IRON_DARK);
        g.fill(jawL + 1, topJaw - 8, jawR - 1, topJaw - 1, IRON);
        g.fill(jawL + 1, topJaw - 2, jawR - 1, topJaw - 1, 0xFFB8BEC6);
        g.fill(jawL, botJaw, jawR, botJaw + 9, IRON_DARK);
        g.fill(jawL + 1, botJaw + 1, jawR - 1, botJaw + 8, IRON);
        g.fill(jawL + 1, botJaw + 1, jawR - 1, botJaw + 2, 0xFFB8BEC6);
        // the screw out of the frame's back and the bar through its head
        g.fill(frame - 12, axisY - 1, frame, axisY + 2, IRON_DARK);
        int bar = Math.round(9 + open * 3);
        g.fill(frame - 15, axisY - bar, frame - 12, axisY + bar, 0xFF4A3424);
        g.fill(frame - 15, axisY - bar, frame - 14, axisY + bar, 0xFF6B4E34);
        // its foot on the bench
        g.fill(frame - 2, botJaw + 9, jawR, axisY + bR + 18, IRON_DARK);
    }

    private void pileOf(GuiGraphics g, int top) {
        PenBenchBlockEntity be = table();
        int n = Math.min(60, pile + (be == null ? 0 : be.shavings()));
        if (n == 0) return;
        int colour = wood.isEmpty() ? 0xFFC9A877 : PenLook.find(PenLook.WOODS, wood).colour() | 0xFF000000;
        RandomSource r = RandomSource.create(pos.asLong());
        for (int i = 0; i < n; i++) {
            int x = bx0 + 6 + r.nextInt(Math.max(1, bx1 - bx0 - 12));
            int y = top + 4 + r.nextInt(10);
            Shaving.curl(g, x, y, 3 + r.nextInt(3), r.nextFloat() * 6.28f, colour, 1);
        }
    }

    private void knife(GuiGraphics g) {
        if (kx < 0) return;
        g.pose().pushPose();
        g.pose().translate(kx, ky, 50);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        // the blade runs left from the edge point, the handle on past it
        g.fill(-2, -3, 30, 1, 0xFF2E2E34);
        g.fill(-1, -2, 30, 0, 0xFFD9DEE4);
        g.fill(-1, 0, 30, 1, 0xFFF4F6F8);
        g.fill(28, -4, 32, 2, 0xFF3A3A40);
        g.fill(32, -5, 62, 3, 0xFF2E1E12);
        g.fill(33, -4, 61, 2, 0xFF6B4528);
        g.fill(33, -4, 61, -2, 0xFF8A5E38);
        g.fill(46, -4, 47, 2, 0xFF4A3020);
        g.pose().popPose();
    }

    private void sidePanel(GuiGraphics g, int mx, int my) {
        int x = sideX, y = py + 28;
        for (int row = 0; row < ROWS.length; row++) {
            List<PenLook.Part> parts = parts(row);
            g.drawString(font, Component.translatable("screen.witchsatelier.pen_bench." + ROWS[row]), x, y, INK, false);
            g.fill(x, y + 10, px + pw - 16, y + 11, 0x406B4E2E);
            for (int i = 0; i < parts.size(); i++) {
                int[] c = swatch(row, i);
                PenLook.Part p = parts.get(i);
                boolean chosen = chosen(row).equals(p.id()), have = have(p), hover = over(mx, my, c);
                int li = row * 8 + i;
                g.pose().pushPose();
                g.pose().translate(0, -lift[li] * 3, 0);
                int bg = chosen ? 0xFFF8F0DA : hover ? 0xFFF2E8CE : PARCHMENT_DARK;
                g.fill(c[0] - 1, c[1] - 1, c[0] + swatch + 1, c[1] + swatch + 1, chosen ? EDGE : 0x806B4E2E);
                g.fill(c[0], c[1], c[0] + swatch, c[1] + swatch, bg);
                if (chosen) g.fill(c[0], c[1] + swatch - 2, c[0] + swatch, c[1] + swatch, GOLD);
                Item item = p.item();
                if (item != null) {
                    g.renderItem(new ItemStack(item), c[0] + (swatch - 16) / 2, c[1] + (swatch - 16) / 2);
                } else {
                    // nothing: a small ring, a plain end
                    g.fill(c[0] + swatch / 2 - 4, c[1] + swatch / 2 - 1, c[0] + swatch / 2 + 4, c[1] + swatch / 2 + 1, FADED);
                }
                if (!have) g.fill(c[0], c[1], c[0] + swatch, c[1] + swatch, 0xA0EDE3C8);
                g.pose().popPose();
                if (hover) {
                    List<Component> tip = new ArrayList<>();
                    tip.add(Component.translatable(p.key()));
                    if (!have) tip.add(Component.translatable("screen.witchsatelier.pen_bench.needs", new ItemStack(item).getHoverName()).withColor(0xC04040));
                    g.renderComponentTooltip(font, tip, mx, my);
                }
            }
            y += rowH;
        }
        // the pen as it will be, and the button that puts it together
        PenLook look = look();
        int prevX = sideX + 4, prevY = py + ph - 58;
        if (look != null) {
            ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
            pen.set(ModComponents.PEN_LOOK.get(), look);
            g.pose().pushPose();
            g.pose().translate(prevX, prevY, 0);
            g.pose().scale(2.4f, 2.4f, 1);
            g.renderItem(pen, 0, 0);
            g.pose().popPose();
        }
        int[] b = button();
        boolean ok = canAssemble(), hover = over(mx, my, b, b[2], b[3]);
        g.fill(b[0] - 1, b[1] - 1, b[0] + b[2] + 1, b[1] + b[3] + 1, ok ? EDGE : 0x806B4E2E);
        g.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], ok ? (hover ? 0xFF4E7A4A : 0xFF3F6A3C) : PARCHMENT_DARK);
        // a wax seal at its left
        g.fill(b[0] + 5, b[1] + 4, b[0] + 15, b[1] + b[3] - 4, ok ? 0xFF9C2A2A : 0x60000000);
        g.fill(b[0] + 7, b[1] + 6, b[0] + 13, b[1] + b[3] - 6, ok ? 0xFFC04A3A : 0x30000000);
        Component label = Component.translatable("screen.witchsatelier.pen_bench.assemble");
        g.drawString(font, label, b[0] + 20, b[1] + (b[3] - 8) / 2, ok ? 0xFFF4ECD8 : FADED, false);
    }

    private int[] button() {
        int w = Math.min(120, px + pw - 16 - (sideX + 52));
        return new int[]{px + pw - 16 - w, py + ph - 38, w, 20};
    }

    private int[] swatch(int row, int i) {
        return new int[]{sideX + i * (swatch + 4), py + 28 + row * rowH + 13};
    }

    private boolean over(double mx, double my, int[] c) {
        return over(mx, my, c, swatch, swatch);
    }

    private static boolean over(double mx, double my, int[] c, int w, int h) {
        return mx >= c[0] && mx < c[0] + w && my >= c[1] && my < c[1] + h;
    }

    static List<PenLook.Part> parts(int row) {
        return switch (row) {
            case 0 -> PenLook.WOODS;
            case 1 -> PenLook.NIBS;
            case 2 -> PenLook.BANDS;
            default -> PenLook.ENDS;
        };
    }

    private String chosen(int row) {
        return switch (row) {
            case 0 -> wood;
            case 1 -> nib;
            case 2 -> band;
            default -> end;
        };
    }

    private boolean have(PenLook.Part p) {
        var player = Minecraft.getInstance().player;
        Item item = p.item();
        return item == null || player == null || player.getAbilities().instabuild || player.getInventory().countItem(item) > 0;
    }

    private PenLook look() {
        if (wood.isEmpty()) return null;
        return new PenLook(wood, bytes(), nib, band, end);
    }

    private boolean canAssemble() {
        return !wood.isEmpty() && assembling < 0 && have(PenLook.find(PenLook.NIBS, nib)) && have(PenLook.find(PenLook.BANDS, band))
                && have(PenLook.find(PenLook.ENDS, end));
    }

    /**
     * Putting it together: the vise springs open, the nib slides onto the point, the band onto the grip, the end onto
     * the top, and the pen rises out of the frame.
     */
    private void assembly(GuiGraphics g, float open) {
        float t = assembling;
        // the jaws open, the blank is lifted out and laid along the bench, clear of them
        float lift = spring(Mth.clamp((t - 0.15f) / 0.35f, 0, 1));
        float rise = t < 1.35f ? 0 : ease((t - 1.35f) / 0.3f);
        float dx = lift * 24, dy = -lift * 6 - rise * 40;
        vise(g, open, halfAt(profileOf(assembled, bx0 + 4)), 0);
        g.pose().pushPose();
        g.pose().translate(dx, 0, 0);
        blank(g, 0, dy, assembled);
        g.pose().popPose();
        int nibColour = assembled.nibPart().colour() | 0xFF000000;
        // the nib, from the right
        float n = ease(Mth.clamp((t - 0.45f) / 0.3f, 0, 1));
        int nx = Math.round(bx1 + dx + (1 - n) * 70), ny = Math.round(axisY + dy);
        g.fill(nx - 4, ny - 5, nx + 8, ny + 5, nibColour);
        g.fill(nx + 8, ny - 3, nx + 18, ny + 3, nibColour);
        g.fill(nx + 18, ny - 1, nx + 24, ny + 1, 0xFF2A1858);
        g.fill(nx - 4, ny - 5, nx + 18, ny - 4, 0x60FFFFFF);
        g.fill(nx + 6, ny - 1, nx + 16, ny, 0xFF3A3A44);
        // the band, dropping onto the grip
        if (assembled.bandPart().item() != null) {
            float b = spring(Mth.clamp((t - 0.65f) / 0.35f, 0, 1));
            int bc = assembled.bandPart().colour() | 0xFF000000;
            float r = halfAt(profileOf(assembled, bx1 - 12)) + 2;
            int x = Math.round(bx1 + dx - 18), y = Math.round(axisY + dy - (1 - b) * 50);
            g.fill(x, Math.round(y - r), x + 12, Math.round(y + r), bc);
            g.fill(x, Math.round(y - r), x + 12, Math.round(y - r) + 2, 0x60FFFFFF);
            g.fill(x + 15, Math.round(y - r + 1), x + 17, Math.round(y + r - 1), bc);
        }
        // the end, onto the top
        float e = spring(Mth.clamp((t - 0.9f) / 0.35f, 0, 1));
        float ex = bx0 + dx - (1 - e) * 40, ey = axisY + dy;
        float top = halfAt(profileOf(assembled, bx0 + 2));
        switch (assembled.end()) {
            case "tassel" -> {
                // a gold knob, and the tassel hanging from its cord
                g.fill(Math.round(ex - 7), Math.round(ey - top), Math.round(ex), Math.round(ey + top), GOLD);
                g.fill(Math.round(ex - 7), Math.round(ey - top), Math.round(ex), Math.round(ey - top) + 2, 0x60FFFFFF);
                g.fill(Math.round(ex - 10), Math.round(ey - 2), Math.round(ex - 7), Math.round(ey + 3), GOLD);
                g.fill(Math.round(ex - 4), Math.round(ey + top), Math.round(ex - 3), Math.round(ey + top + 8), 0xFF9C3A3A);
                g.fill(Math.round(ex - 6), Math.round(ey + top + 8), Math.round(ex - 1), Math.round(ey + top + 18), 0xFF9C3A3A);
                g.fill(Math.round(ex - 6), Math.round(ey + top + 8), Math.round(ex - 1), Math.round(ey + top + 10), GOLD);
            }
            case "plain" -> {
                g.fill(Math.round(ex - 3), Math.round(ey - top * 0.7f), Math.round(ex), Math.round(ey + top * 0.7f), PenLook.find(PenLook.WOODS, assembled.wood()).colour() | 0xFF000000);
            }
            default -> {
                g.pose().pushPose();
                g.pose().translate(ex - 22, ey - 10, 60);
                g.pose().scale(1.3f, 1.3f, 1);
                if (assembled.end().equals("feather")) {
                    g.pose().translate(8, 8, 0);
                    g.pose().mulPose(Axis.ZP.rotationDegrees(-135));
                    g.pose().translate(-8, -8, 0);
                }
                g.renderItem(new ItemStack(assembled.endPart().item()), 0, 0);
                g.pose().popPose();
            }
        }
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    /** A damped spring's step response at {@code t} 0..1: overshoots a little and settles. */
    private static float spring(float t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        return (float) (1 - Math.exp(-6 * t) * Math.cos(9 * t));
    }

    // ---- motion

    private void step(int mx, int my) {
        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (kx < 0) {
            kx = mx;
            ky = my;
        }
        for (float left = dt; left > 0; left -= 0.008f) {
            float h = Math.min(0.008f, left);
            // the knife trails the hand on a stiff, nearly critically damped spring
            float k = 900, c = 2 * (float) Math.sqrt(k) * 0.85f;
            kvx += (k * (mx - kx) - c * kvx) * h;
            kvy += (k * (my - ky) - c * kvy) * h;
            kx += kvx * h;
            ky += kvy * h;
            float target = cutting ? (wound ? CUT : WIND) : REST;
            float ka = 260, ca = 2 * (float) Math.sqrt(ka) * 0.55f;
            angleV += (ka * (target - angle) - ca * angleV) * h;
            angle += angleV * h;
            for (int i = 0; i < lift.length; i++) {
                liftV[i] += (-220 * lift[i] - 2 * (float) Math.sqrt(220) * 0.5f * liftV[i]) * h;
                lift[i] += liftV[i] * h;
            }
        }
        // the wind-up lasts a moment, then the blade comes down into the stroke
        if (cutting && !wound && now - pressAt > 90) wound = true;
        if (cutting && wound) cut(kx, ky);
        shavings.removeIf(s -> {
            if (s.step(dt, axisY + bR + 22)) {
                pile++;
                return true;
            }
            return false;
        });
        if (assembling >= 0) {
            assembling += dt;
            if (assembling > 1.65f) finishAssembly();
        }
    }

    /** The blade taken from where it last was to here along the blank: the wood above its edge comes off. */
    private void cut(float x, float y) {
        if (Float.isNaN(lastCutX)) {
            lastCutX = x;
            return;
        }
        float from = Math.min(lastCutX, x), to = Math.max(lastCutX, x);
        lastCutX = x;
        if (to - from < 0.5f) return;
        float d = Math.abs(y - axisY);
        float target = Mth.clamp((d / bR * PenGeometry.FULL - PenGeometry.THIN) / (PenGeometry.FULL - PenGeometry.THIN), 0, 1);
        target = Math.max(PenLook.MIN_RADIUS / 255f, target);
        float half = (bx1 - bx0) / (float) (PenLook.SAMPLES - 1) / 2;
        float removed = 0;
        for (int i = 0; i < PenLook.SAMPLES; i++) {
            float sx = sampleX(i);
            if (sx < from - half || sx > to + half) continue;
            float was = profile[i];
            if (target >= was) continue;
            // one pass takes a sliver, so a shape is worked down stroke by stroke
            float now = Math.max(target, was - 0.16f);
            profile[i] = now;
            removed += was - now;
        }
        if (removed <= 0) return;
        dirty = true;
        int colour = PenLook.find(PenLook.WOODS, wood).colour() | 0xFF000000;
        int n = Math.min(4, 1 + (int) (removed * 6));
        float dir = Math.signum(x - (from + to) / 2 + 0.001f);
        for (int i = 0; i < n; i++) {
            float side = y < axisY ? -1 : 1;
            shavings.add(new Shaving(x, axisY + side * halfAt(profileAtX(x)), dir * (40 + rnd.nextFloat() * 80),
                    side * (30 + rnd.nextFloat() * 50) - 60, colour, rnd.nextFloat() * 6.28f));
        }
        if (rnd.nextFloat() < 0.35f) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BAMBOO_WOOD_HIT, 1.4f + rnd.nextFloat() * 0.3f, 0.25f));
        }
    }

    private void finishAssembly() {
        assembling = -1;
        PacketDistributor.sendToServer(new Payloads.PenAssemble(pos, nib, band, end));
        assembled = null;
        wood = "";
        for (int i = 0; i < profile.length; i++) profile[i] = 1;
        pile = 0;
    }

    // ---- input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0 || assembling >= 0) return super.mouseClicked(mx, my, button);
        for (int row = 0; row < ROWS.length; row++) {
            List<PenLook.Part> parts = parts(row);
            for (int i = 0; i < parts.size(); i++) {
                if (!over(mx, my, swatch(row, i))) continue;
                pick(row, parts.get(i));
                liftV[row * 8 + i] += 9;
                return true;
            }
        }
        int[] b = button();
        if (over(mx, my, b, b[2], b[3]) && canAssemble()) {
            send();
            assembled = look();
            assembling = 0;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.VILLAGER_WORK_TOOLSMITH, 1.3f, 0.5f));
            return true;
        }
        if (!wood.isEmpty() && mx > bx0 - 10 && mx < bx1 + 30 && Math.abs(my - axisY) < bR * 3) {
            cutting = true;
            wound = false;
            pressAt = Util.getMillis();
            lastCutX = Float.NaN;
            // the wind-up: a kick back before the blade comes down
            angleV += 120;
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private void pick(int row, PenLook.Part p) {
        if (!have(p)) return;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.2f, 0.6f));
        switch (row) {
            case 0 -> {
                if (!p.id().equals(wood) || table() == null || !table().hasBlank()) PacketDistributor.sendToServer(new Payloads.PenBlank(pos, p.id()));
            }
            case 1 -> nib = p.id();
            case 2 -> band = p.id();
            default -> end = p.id();
        }
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == 0 && cutting) {
            cutting = false;
            // the follow-through: the blade swings on past its rest before it settles
            angleV -= 160;
            send();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    // ---- for the visual check's films

    /** Puts the cursor at a screen pixel. */
    public void debugMouse(float x, float y) {
        debugX = Math.round(x);
        debugY = Math.round(y);
    }

    /** The blank's place: its left (top) and right (nib) ends, its axis and full half height. */
    public float[] debugBlank() {
        layout();
        return new float[]{bx0, bx1, axisY, bR};
    }

    /** The middle of a part's swatch. */
    public float[] debugSwatch(int row, String id) {
        layout();
        List<PenLook.Part> parts = parts(row);
        for (int i = 0; i < parts.size(); i++) if (parts.get(i).id().equals(id)) {
            int[] c = swatch(row, i);
            return new float[]{c[0] + swatch / 2f, c[1] + swatch / 2f};
        }
        return new float[]{0, 0};
    }

    public float[] debugButton() {
        layout();
        int[] b = button();
        return new float[]{b[0] + b[2] / 2f, b[1] + b[3] / 2f};
    }

    /** A shaving: a thin strip of wood curling up as it leaves the blade, then falling to the pile. */
    static final class Shaving {
        float x, y, vx, vy, spin, rot, curl, curlV;
        final int colour;
        float settled = -1;

        Shaving(float x, float y, float vx, float vy, int colour, float rot) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.colour = colour;
            this.rot = rot;
            this.spin = (vx > 0 ? 1 : -1) * 4;
        }

        /** True once it has lain on the pile long enough to become part of it. */
        boolean step(float dt, float floor) {
            for (float left = dt; left > 0; left -= 0.008f) {
                float h = Math.min(0.008f, left);
                // the curl rolls up on a spring, overshooting a little as a real shaving does
                curlV += (90 * (1 - curl) - 7 * curlV) * h;
                curl += curlV * h;
                if (settled < 0) {
                    vy += 520 * h;
                    vx *= 1 - 1.5f * h;
                    x += vx * h;
                    y += vy * h;
                    rot += spin * h;
                    if (y >= floor) {
                        y = floor;
                        if (vy > 60) {
                            vy = -vy * 0.3f;
                            vx *= 0.5f;
                            spin *= 0.5f;
                        } else {
                            settled = 0;
                        }
                    }
                } else {
                    settled += h;
                }
            }
            return settled > 0.6f;
        }

        void draw(GuiGraphics g) {
            curl(g, x, y, 3 + 2 * curl, rot, colour, Mth.clamp(curl, 0, 1.2f));
        }

        /** A curl of shaving: a short strip wound round on itself, lit along its outer edge. */
        static void curl(GuiGraphics g, float x, float y, float r, float rot, int colour, float wound) {
            g.pose().pushPose();
            g.pose().translate(x, y, 40);
            int seg = 7;
            for (int i = 0; i < seg; i++) {
                float a = rot + i * (5.2f * wound + 0.6f) / seg;
                float rr = r * (1 - i * 0.08f);
                int sx = Math.round(Mth.cos(a) * rr), sy = Math.round(Mth.sin(a) * rr * 0.7f);
                g.fill(sx, sy, sx + 2, sy + 1, colour);
                g.fill(sx, sy + 1, sx + 2, sy + 2, darker(colour));
            }
            g.pose().popPose();
        }

        static int darker(int c) {
            int r = (c >> 16 & 255) * 3 / 4, gg = (c >> 8 & 255) * 3 / 4, b = (c & 255) * 3 / 4;
            return 0xFF000000 | r << 16 | gg << 8 | b;
        }
    }
}
