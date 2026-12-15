package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import org.joml.Matrix4f;

/**
 * How the thing drawn on is shown on the page screen: the object itself, solid, with its edge, its thickness and its
 * shadow, the world behind it softened, the hand that holds it and the hand with the pen. Only the look: where the page
 * lies on screen and how the cursor maps onto it is the screen's own and stays as it is.
 */
public final class DrawSurface {
    private DrawSurface() {}

    private static final ResourceLocation FIBRE_SQUARE = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "dynamic/page_fibre_square");
    private static final ResourceLocation FIBRE_ROUND = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "dynamic/page_fibre_round");
    private static boolean made;

    // ---- textures, drawn here pixel by pixel ---------------------------------------------------------------------

    private static int abgr(int a, int r, int g, int b) {
        return a << 24 | b << 16 | g << 8 | r;
    }

    private static void make() {
        if (made) return;
        made = true;
        var tm = Minecraft.getInstance().getTextureManager();
        tm.register(FIBRE_SQUARE, new DynamicTexture(fibres(false)));
        tm.register(FIBRE_ROUND, new DynamicTexture(fibres(true)));
    }

    /** Paper fibres: a light mottle and short fibres, darker and lighter, mostly clear so the page shows through. */
    private static NativeImage fibres(boolean round) {
        int n = 128;
        NativeImage img = new NativeImage(n, n, true);
        RandomSource rnd = RandomSource.create(41);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) img.setPixelRGBA(x, y, 0);
        // the mottle: 4x4 patches a shade lighter or darker
        for (int by = 0; by < n; by += 2) for (int bx = 0; bx < n; bx += 2) {
            int k = rnd.nextInt(5);
            int c = k == 0 ? abgr(9, 120, 90, 50) : k == 1 ? abgr(12, 255, 250, 235) : 0;
            for (int y = by; y < by + 2; y++) for (int x = bx; x < bx + 2; x++) img.setPixelRGBA(x, y, c);
        }
        for (int i = 0; i < 260; i++) {
            int x = rnd.nextInt(n), y = rnd.nextInt(n), len = 2 + rnd.nextInt(4);
            int dx = rnd.nextInt(3) - 1, dy = rnd.nextBoolean() ? 1 : 0;
            if (dx == 0 && dy == 0) dx = 1;
            boolean dark = rnd.nextInt(3) > 0;
            int c = dark ? abgr(30, 110, 82, 50) : abgr(48, 255, 252, 240);
            for (int j = 0; j < len; j++) img.setPixelRGBA(Math.floorMod(x + dx * j, n), Math.floorMod(y + dy * j, n), c);
        }
        if (round) {
            for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
                float u = (x + 0.5f) / n - 0.5f, v = (y + 0.5f) / n - 0.5f;
                if (u * u + v * v > 0.47f * 0.47f) img.setPixelRGBA(x, y, 0);
            }
        }
        return img;
    }

    // ---- the world behind ----------------------------------------------------------------------------------------

    /** Behind the object: the world softened (the screen blurs it before this) and dimmed towards the corners. */
    static void background(GuiGraphics g, int w, int h, float shown) {
        make();
        RenderSystem.enableBlend();
        g.fill(0, 0, w, h, Math.round(0x40 * shown) << 24 | 0x140C08);
        vignette(g, w / 2f, h / 2f, w * 0.7f, h * 0.8f, 0x00000000, Math.round(0x9A * shown) << 24 | 0x0A0604);
    }

    private static java.lang.reflect.Field blurField;
    private static boolean blurLooked;

    /**
     * The world behind softened by {@code amount} of the player's menu blur, so it blurs in as the screen comes up rather
     * than all at once: the game's own blur pass, its radius scaled.
     */
    static void blur(float amount, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        float radius = mc.options.getMenuBackgroundBlurriness() * amount;
        if (radius < 1) return;
        if (!blurLooked) {
            blurLooked = true;
            try {
                blurField = net.minecraft.client.renderer.GameRenderer.class.getDeclaredField("blurEffect");
                blurField.setAccessible(true);
            } catch (Exception e) {
                blurField = null;
            }
        }
        RenderSystem.disableDepthTest();
        net.minecraft.client.renderer.PostChain chain = null;
        try {
            if (blurField != null) chain = (net.minecraft.client.renderer.PostChain) blurField.get(mc.gameRenderer);
        } catch (Exception ignored) {
        }
        if (chain != null) {
            chain.setUniform("Radius", radius);
            chain.process(partialTick);
        } else if (amount >= 1) {
            mc.gameRenderer.processBlurEffect(partialTick);
        }
        mc.getMainRenderTarget().bindWrite(false);
    }

    /** A soft ellipse shading from {@code inner} at its middle to {@code outer} at its rim and beyond, to the corners. */
    static void vignette(GuiGraphics g, float cx, float cy, float rx, float ry, int inner, int outer) {
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        int w = g.guiWidth(), h = g.guiHeight(), nx = 32, ny = 20;
        for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) {
            float x0 = w * i / (float) nx, x1 = w * (i + 1) / (float) nx, y0 = h * j / (float) ny, y1 = h * (j + 1) / (float) ny;
            vc.addVertex(m, x0, y0, 0).setColor(shadeAt(x0, y0, cx, cy, rx, ry, inner, outer));
            vc.addVertex(m, x0, y1, 0).setColor(shadeAt(x0, y1, cx, cy, rx, ry, inner, outer));
            vc.addVertex(m, x1, y1, 0).setColor(shadeAt(x1, y1, cx, cy, rx, ry, inner, outer));
            vc.addVertex(m, x1, y0, 0).setColor(shadeAt(x1, y0, cx, cy, rx, ry, inner, outer));
        }
        g.flush();
    }

    private static int shadeAt(float x, float y, float cx, float cy, float rx, float ry, int inner, int outer) {
        float dx = (x - cx) / rx, dy = (y - cy) / ry;
        return lerp(inner, outer, ease(Math.min(1, (float) Math.sqrt(dx * dx + dy * dy))));
    }

    private static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    static int lerp(int a, int b, float t) {
        int out = 0;
        for (int s = 0; s < 32; s += 8) {
            int ca = a >>> s & 255, cb = b >>> s & 255;
            out |= Math.round(ca + (cb - ca) * t) << s;
        }
        return out;
    }

    // ---- under the page: shadow and thickness ---------------------------------------------------------------------

    /** Where the shadow falls and how soft it is: x and y offset and spread in page radii, and darkness. */
    private static float[] shadow() {
        return new float[]{0.06f, 0.09f, 0.05f, 0.13f};
    }

    /** The page's shadow and the edge of its thickness, both cut from the page's own picture so they follow its outline. */
    static void underPage(GuiGraphics g, ResourceLocation tex, float cx, float cy, float r, int extra) {
        RenderSystem.enableBlend();
        float[] s = shadow();
        for (int i = 4; i >= 0; i--) {
            float grow = 1 + s[2] * i / 4f;
            float rr = r * grow;
            RenderSystem.setShaderColor(0.05f, 0.03f, 0.02f, s[3] * (i == 0 ? 1.2f : 0.7f));
            blitAt(g, tex, cx + r * s[0], cy + r * s[1], rr);
        }
        // the thickness: the paper's edge seen below and to the right, as when tipped a little towards the eye
        int layers = Math.max(2, Math.round(r * 0.028f)) + extra;
        for (int i = layers; i >= 1; i--) {
            float k = 0.5f + 0.18f * (i % 2);
            RenderSystem.setShaderColor(k, k * 0.9f, k * 0.76f, 1);
            blitAt(g, tex, cx + i * 0.4f, cy + i, r);
        }
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    private static void blitAt(GuiGraphics g, ResourceLocation tex, float cx, float cy, float r) {
        int texSize = tex == FIBRE_ROUND || tex == FIBRE_SQUARE ? 128 : 256;
        int size = Math.round(r * 2);
        g.blit(tex, Math.round(cx - r), Math.round(cy - r), size, size, 0, 0, texSize, texSize, texSize, texSize);
    }

    /** A soft dark patch under something that is not a page picture: an object, a book, a pair of soles. */
    static void shadowBox(GuiGraphics g, float x0, float y0, float x1, float y1, float r, boolean round) {
        float[] s = shadow();
        float ox = r * s[0], oy = r * s[1];
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        int a = Math.round(255 * s[3] * 0.2f);
        for (int i = 0; i < 6; i++) {
            float grow = r * s[2] * i / 2.5f;
            int c = a << 24 | 0x0C0806;
            if (round) {
                float rx = (x1 - x0) / 2 + grow, ry = (y1 - y0) / 2 + grow;
                ellipse(vc, m, (x0 + x1) / 2 + ox, (y0 + y1) / 2 + oy, rx, ry, c);
            } else {
                PageScreen.quad(vc, m, x0 - grow + ox, y0 - grow + oy, x0 - grow + ox, y1 + grow + oy, x1 + grow + ox, y1 + grow + oy, x1 + grow + ox, y0 - grow + oy, c);
            }
        }
        g.flush();
    }

    private static void ellipse(VertexConsumer vc, Matrix4f m, float cx, float cy, float rx, float ry, int argb) {
        int seg = 40;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            PageScreen.quad(vc, m, cx, cy, cx + (float) Math.cos(a1) * rx, cy + (float) Math.sin(a1) * ry,
                    cx + (float) Math.cos(a0) * rx, cy + (float) Math.sin(a0) * ry, cx, cy, argb);
        }
    }

    // ---- on the page: fibre and the bend of the sheet --------------------------------------------------------------

    /** Paper fibre over a page and the light across its bend: a held sheet sags, a round page dishes a little. */
    static void paperOver(GuiGraphics g, float cx, float cy, float r, boolean round) {
        make();
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1, 1, 1, 0.85f);
        blitAt(g, round ? FIBRE_ROUND : FIBRE_SQUARE, cx, cy, r);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        if (round) {
            int seg = 48;
            float r0 = r * 0.55f;
            for (int i = 0; i < seg; i++) {
                double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
                // lit from the upper left: the far rim brighter, the near rim in its own shade
                int c0 = rimShade(a0), c1 = rimShade(a1);
                float x00 = cx + (float) Math.cos(a0) * r0, y00 = cy + (float) Math.sin(a0) * r0;
                float x01 = cx + (float) Math.cos(a1) * r0, y01 = cy + (float) Math.sin(a1) * r0;
                float x10 = cx + (float) Math.cos(a0) * r * 0.985f, y10 = cy + (float) Math.sin(a0) * r * 0.985f;
                float x11 = cx + (float) Math.cos(a1) * r * 0.985f, y11 = cy + (float) Math.sin(a1) * r * 0.985f;
                vc.addVertex(m, x00, y00, 0).setColor(0);
                vc.addVertex(m, x01, y01, 0).setColor(0);
                vc.addVertex(m, x11, y11, 0).setColor(c1);
                vc.addVertex(m, x10, y10, 0).setColor(c0);
            }
        } else {
            // a held sheet bows: light along the top, a soft shade low down and along the right edge
            float x0 = cx - r, x1 = cx + r, y0 = cy - r, y1 = cy + r;
            band(vc, m, x0, y0, x1, y0 + r * 0.3f, 0x20FFFFFF, 0x00FFFFFF, true);
            band(vc, m, x0, y1 - r * 0.45f, x1, y1, 0x00000000, 0x26301808, true);
            band(vc, m, x1 - r * 0.25f, y0, x1, y1, 0x00000000, 0x1C301808, false);
        }
        g.flush();
    }

    private static int rimShade(double a) {
        // a = 0 points right, pi/2 down (screen y)
        double light = Math.cos(a - Math.PI * 1.25);
        return light > 0 ? ((int) (0x24 * light)) << 24 | 0xFFFFFF : ((int) (0x30 * -light)) << 24 | 0x301808;
    }

    private static void band(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, int from, int to, boolean vertical) {
        if (vertical) {
            vc.addVertex(m, x0, y0, 0).setColor(from);
            vc.addVertex(m, x0, y1, 0).setColor(to);
            vc.addVertex(m, x1, y1, 0).setColor(to);
            vc.addVertex(m, x1, y0, 0).setColor(from);
        } else {
            vc.addVertex(m, x0, y0, 0).setColor(from);
            vc.addVertex(m, x0, y1, 0).setColor(from);
            vc.addVertex(m, x1, y1, 0).setColor(to);
            vc.addVertex(m, x1, y0, 0).setColor(to);
        }
    }

    // ---- the soles -------------------------------------------------------------------------------------------------

    /**
     * The pair of soles turned up: the boot's leather showing round them, the sole's thickness below, and the sole's
     * face in square leather pixels, a stitch line round its rim and the heel a darker block with its nails.
     */
    static void soles(GuiGraphics g, float cx, float cy, float r) {
        PageKind.Soles s = PageKind.Soles.PLAIN;
        float blk = Math.max(1, Math.round(r / 34f));
        int top = Math.round(cy - r * s.reach() - r * 0.08f), bottom = Math.round(cy + r * s.reach() + r * 0.08f);
        float[] sh = shadow();
        // the shadow, then the boot's upper peeking out round the sole, then the sole's thick edge
        for (int pass = 0; pass < 3; pass++) {
            for (int py = top; py <= bottom; py++) {
                for (int side = -1; side <= 1; side += 2) {
                    float mid = cx + side * s.centre() * r;
                    float y, hw;
                    int colour;
                    float ox = 0;
                    if (pass == 0) {
                        y = -(py - cy - r * sh[1]) / r;
                        hw = s.halfWidth(y) * (1 + sh[2] * 2);
                        ox = r * sh[0];
                        colour = Math.round(255 * sh[3] * 1.4f) << 24 | 0x0C0806;
                    } else if (pass == 1) {
                        y = -(py - cy + r * 0.035f) / r;
                        hw = s.halfWidth(y / 1.03f) * 1.1f;
                        colour = 0xFF6A4128;
                    } else {
                        y = -(py - cy - r * 0.035f) / r;
                        hw = s.halfWidth(y);
                        colour = y < s.heelTop() ? 0xFF2C1E16 : 0xFF3A281C;
                    }
                    if (hw <= 0) continue;
                    g.fill(Math.round(mid + ox - hw * r), py, Math.round(mid + ox + hw * r), py + 1, colour);
                }
            }
        }
        // the face: leather in blocks, the heel darker, a stitch line just inside the rim
        for (float py = cy - r * s.reach(); py <= cy + r * s.reach(); py += blk) {
            float y = -(py + blk / 2 - cy) / r;
            float hw = s.halfWidth(y);
            if (hw <= 0) continue;
            boolean heel = y < s.heelTop();
            for (int side = -1; side <= 1; side += 2) {
                float mid = cx + side * s.centre() * r;
                float x0 = mid - hw * r, x1 = mid + hw * r;
                int col0 = (int) Math.floor((x0 - cx) / blk), col1 = (int) Math.ceil((x1 - cx) / blk);
                int row = (int) Math.floor((py - cy) / blk);
                for (int col = col0; col < col1; col++) {
                    float bx0 = Math.max(x0, cx + col * blk), bx1 = Math.min(x1, cx + (col + 1) * blk);
                    if (bx1 <= bx0) continue;
                    float edge = Math.min(bx0 - x0, x1 - bx1) / r;
                    int h = hash(col * side, row);
                    int c;
                    if (heel) c = (h % 7 == 0) ? 0xFF8E6C52 : (h % 5 == 0) ? 0xFFA88468 : 0xFF9C7A5E;
                    else c = (h % 9 == 0) ? 0xFFB8946E : (h % 6 == 0) ? 0xFFD4B590 : 0xFFC9A882;
                    // worn through at the ball of the foot and the heel's back: a little darker
                    if (!heel && Math.abs(y - s.toeCentre()) < 0.12f && h % 3 == 0) c = 0xFFBC9A74;
                    if (edge < 0.035f) c = heel ? 0xFF7E5E46 : 0xFFAA8762;
                    else if (edge < 0.06f && row % 2 == 0) c = 0xFF7A5638;
                    g.fill(Math.round(bx0), Math.round(py), Math.round(bx1), Math.round(py + blk), c);
                }
            }
            // the line where the heel block meets the sole
            if (Math.abs(y - s.heelTop()) < blk / r) {
                for (int side = -1; side <= 1; side += 2) {
                    float mid = cx + side * s.centre() * r;
                    g.fill(Math.round(mid - hw * r), Math.round(py), Math.round(mid + hw * r), Math.round(py + blk), 0xFF5A3E2A);
                }
            }
        }
        // the heel's nails
        for (int side = -1; side <= 1; side += 2) {
            float mid = cx + side * s.centre() * r;
            float hy = cy - s.heelCentre() * r;
            for (int i = 0; i < 7; i++) {
                double a = Math.PI * (0.15 + 0.7 * i / 6.0);
                float nx = mid + (float) Math.cos(a) * s.heelRadius() * r * 0.9f * (side < 0 ? 1 : 1);
                float ny = hy + (float) Math.sin(a) * s.heelRadius() * r * 0.75f;
                g.fill(Math.round(nx - blk / 2), Math.round(ny - blk / 2), Math.round(nx + blk / 2), Math.round(ny + blk / 2), 0xFF6E6A66);
            }
        }
    }

    private static int hash(int x, int y) {
        int h = x * 73856093 ^ y * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        return (h ^ h >>> 15) & 0x7FFFFFFF;
    }

    // ---- hands ----------------------------------------------------------------------------------------------------

    /**
     * The hand that holds the thing at its left edge: the player's own arm from below at the left, the thumb laid over the
     * face and the tips of the curled fingers showing round the edge under it, all in the skin's own hand pixels.
     */
    static void holdingHand(GuiGraphics g, float edgeX, float edgeY, float r, int w, int h) {
        float dx = 0.5f, dy = -1, len = (float) Math.hypot(dx, dy);
        arm(g, false, edgeX - r * 0.1f, edgeY + r * 0.16f, dx / len, dy / len, r * 0.95f, 420, -25, w, h);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        PlayerSkin skin = mc.player.getSkin();
        boolean slim = skin.model() == PlayerSkin.Model.SLIM;
        // the left hand's front face, its lowest four rows: the hand itself
        int hu = 36, hv = 60, hw = slim ? 3 : 4;
        float fw = r * 0.085f;
        for (int i = 0; i < 3; i++) {
            // fingertips curled round the edge, one under another below the thumb
            finger(g, skin.texture(), hu, hv, hw, edgeX - fw * 0.4f, edgeY + fw * (1.1f + i * 1.05f), fw * 1.5f, fw, -4 + i * 6);
        }
        finger(g, skin.texture(), hu, hv, hw, edgeX - fw * 0.6f, edgeY - fw * 0.1f, r * 0.21f, fw * 1.15f, -28);
    }

    /** One finger or the thumb: a block of the skin's hand pixels with a dark outline, from (x, y) along {@code deg}. */
    private static void finger(GuiGraphics g, ResourceLocation skin, int u, int v, int uw, float x, float y, float len, float wide, float deg) {
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(x, y, 440);
        ps.mulPose(Axis.ZP.rotationDegrees(deg));
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        int l = Math.round(len), half = Math.max(1, Math.round(wide / 2));
        g.fill(-1, -half - 1, l + 1, half + 1, 0xFF2A1C14);
        g.blit(skin, 0, -half, l, half * 2, u, v, uw, 4, 64, 64);
        // the nail: a lighter block at the tip
        int nail = Math.max(1, Math.round(wide * 0.35f));
        g.fill(l - nail - 1, -half + 1, l - 1, half - 1, 0x40FFFFFF);
        ps.popPose();
        RenderSystem.enableDepthTest();
    }

    /** The pen hand: the player's right arm coming in from the lower right, its hand on the pen at the cursor. */
    static void penHand(GuiGraphics g, float tipX, float tipY, float penScale, float r, int w, int h) {
        // the pen lies from its nib at the cursor down to the right; the fist closes on it just behind the nib
        float gx = tipX + 16 * penScale * 0.3f, gy = tipY + 16 * penScale * 0.3f;
        float sx = w * 1.02f + (tipX - w / 2f) * 0.3f, sy = h * 1.3f;
        float dx = gx - sx, dy = gy - sy, len = (float) Math.hypot(dx, dy);
        arm(g, true, gx, gy, dx / len, dy / len, r * 0.95f, 420, 35, w, h);
    }

    private static void arm(GuiGraphics g, boolean right, float hx, float hy, float dirX, float dirY, float scale, float z, float twist, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        AbstractClientPlayer p = mc.player;
        PlayerRenderer pr = (PlayerRenderer) mc.getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(p);
        PlayerModel<AbstractClientPlayer> model = pr.getModel();
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        ModelPart armPart = right ? model.rightArm : model.leftArm, sleeve = right ? model.rightSleeve : model.leftSleeve;
        float ex = right ? (slim ? -0.5f : -1f) : (slim ? 0.5f : 1f);
        PartPose armPose = armPart.storePose(), sleevePose = sleeve.storePose();
        boolean armVis = armPart.visible, sleeveVis = sleeve.visible;
        armPart.loadPose(PartPose.ZERO);
        sleeve.loadPose(PartPose.ZERO);
        armPart.visible = true;

        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(hx, hy, z);
        ps.mulPose(Axis.ZP.rotation((float) Math.atan2(-dirX, dirY)));
        ps.mulPose(Axis.YP.rotationDegrees(twist));
        ps.scale(scale, scale, scale);
        ps.translate(-ex / 16f, -10 / 16f, 0);
        RenderSystem.enableDepthTest();
        Lighting.setupForEntityInInventory();
        ResourceLocation skin = p.getSkin().texture();
        var buf = g.bufferSource();
        armPart.render(ps, buf.getBuffer(RenderType.entitySolid(skin)), 0xF000F0, OverlayTexture.NO_OVERLAY);
        if (sleeveVis) sleeve.render(ps, buf.getBuffer(RenderType.entityTranslucent(skin)), 0xF000F0, OverlayTexture.NO_OVERLAY);
        g.flush();
        // the rest of the arm runs on out of sight: the same arm again behind it, drawn out long so only its upper
        // part, the sleeve, shows past the first
        float need = (float) Math.hypot(Math.max(hx, w - hx), h - hy) + scale;
        float stretch = need / (scale * 0.75f);
        if (stretch > 1) {
            ps.translate(0, -6 / 16f, -0.4f / 16f);
            ps.translate(0, 10 / 16f, 0);
            ps.scale(0.97f, stretch, 0.97f);
            ps.translate(0, -10 / 16f, 0);
            armPart.render(ps, buf.getBuffer(RenderType.entitySolid(skin)), 0xF000F0, OverlayTexture.NO_OVERLAY);
            if (sleeveVis) sleeve.render(ps, buf.getBuffer(RenderType.entityTranslucent(skin)), 0xF000F0, OverlayTexture.NO_OVERLAY);
        }
        g.flush();
        Lighting.setupFor3DItems();
        ps.popPose();
        armPart.loadPose(armPose);
        sleeve.loadPose(sleevePose);
        armPart.visible = armVis;
    }

    // ---- ink ------------------------------------------------------------------------------------------------------

    /**
     * Ink as it lies on the surface: on paper it soaks a little into the fibre round the line; on leather, metal or
     * wood it sits on top with a faint sheen along it.
     */
    static void inkLine(VertexConsumer vc, Matrix4f m, float[] pts, int n, float cx, float cy, float r, float w, int argb, boolean paper) {
        if (paper) PageScreen.line(vc, m, pts, n, cx, cy, r, w * 1.7f, (Math.max(0, (argb >>> 24) / 7)) << 24 | (argb & 0xFFFFFF));
        PageScreen.line(vc, m, pts, n, cx, cy, r, w, argb);
        if (!paper) PageScreen.line(vc, m, pts, n, cx - w * 0.18f, cy - w * 0.22f, r, w * 0.28f, 0x38FFFFFF);
    }
}
