package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Armour and weapons as their drawing screen shows them, held close with the face the glyph goes on turned to the eye:
 * a helmet's front with the forehead where the page's ring lies, a chestplate from behind with its back, the leggings
 * from the side with the outer thigh, a sword or axe laid flat with the small ring slots along its blade. The armour is
 * painted from the piece's own armour texture (its worn look, dyed as it is worn), the weapon from the colours of its own
 * item picture, so every piece, a mod's too, looks like itself.
 * <p>
 * As {@link ArtifactFaces}: painted once per piece into a picture in Minecraft-sized pixels ({@link #K} to a page radius)
 * and drawn over the page's area each frame. Page units: u to the right, v up, the page's ring of radius 1 round the
 * middle.
 */
final class GearFaces {
    private GearFaces() {}

    static final int K = 30;

    /** A piece's picture: its texture, the part of the page it spans, and where on its left the hand holds it. */
    record Face(ResourceLocation tex, float u0, float u1, float v0, float v1, int w, int h, float holdU, float holdV) {}

    private static final Map<String, Face> FACES = new HashMap<>();

    private interface Painter {
        int paint(double u, double v);
    }

    static Face face(ItemStack stack, PageKind kind) {
        String key = BuiltInRegistries.ITEM.getKey(stack.getItem()) + "/" + tintOf(stack, kind);
        Face f = FACES.get(key);
        if (f != null) return f;
        float u0, u1, v0, v1, hu, hv;
        Painter p;
        switch (kind) {
            case HELMET -> {
                Skin s = skin(stack, EquipmentSlot.HEAD);
                u0 = -2.4f; u1 = 2.4f; v0 = -3.4f; v1 = 1.9f; hu = -2.3f; hv = -1.4f;
                p = (u, v) -> helmet(s, u, v);
            }
            case CHESTPLATE -> {
                Skin s = skin(stack, EquipmentSlot.CHEST);
                u0 = -2.75f; u1 = 2.75f; v0 = -3.8f; v1 = 2.0f; hu = -2.6f; hv = -2.2f;
                p = (u, v) -> chest(s, u, v);
            }
            case LEGGINGS -> {
                Skin s = skin(stack, EquipmentSlot.LEGS);
                u0 = -1.6f; u1 = 1.6f; v0 = -5.6f; v1 = 3.0f; hu = -1.25f; hv = -1.6f;
                p = (u, v) -> legs(s, u, v);
            }
            default -> {
                Palette pal = palette(stack);
                boolean axe = stack.is(net.minecraft.tags.ItemTags.AXES) || stack.getItem() instanceof net.minecraft.world.item.AxeItem;
                u0 = -2.45f; u1 = 2.45f; v0 = -1.6f; v1 = 1.6f;
                if (axe) { hu = -1.55f; hv = -1.45f; p = (u, v) -> slots(axe(pal, u, v), u, v); }
                else { hu = -2.1f; hv = -0.05f; p = (u, v) -> slots(sword(pal, u, v), u, v); }
            }
        }
        int w = Math.round((u1 - u0) * K), h = Math.round((v1 - v0) * K);
        ResourceLocation loc = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID,
                "dynamic/gear_face_" + Integer.toHexString(key.hashCode()));
        Minecraft.getInstance().getTextureManager().register(loc, new DynamicTexture(paint(p, u0, v1, w, h)));
        f = new Face(loc, u0, u1, v0, v1, w, h, hu, hv);
        FACES.put(key, f);
        return f;
    }

    /** Draws the piece, its ring's middle at (cx, cy), r to a page radius. */
    static Face render(GuiGraphics g, ItemStack stack, PageKind kind, float cx, float cy, float r) {
        Face f = face(stack, kind);
        RenderSystem.enableBlend();
        int x0 = Math.round(cx + f.u0() * r), y0 = Math.round(cy - f.v1() * r);
        int x1 = Math.round(cx + f.u1() * r), y1 = Math.round(cy - f.v0() * r);
        DrawSurface.shadowBox(g, x0 + (x1 - x0) * 0.08f, y0 + (y1 - y0) * 0.05f, x1 - (x1 - x0) * 0.08f, y1, r, false);
        g.blit(f.tex(), x0, y0, x1 - x0, y1 - y0, 0, 0, f.w(), f.h(), f.w(), f.h());
        return f;
    }

    private static NativeImage paint(Painter p, float u0, float v1, int w, int h) {
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double u = u0 + (x + 0.5) / K, v = v1 - (y + 0.5) / K;
            px[y * w + x] = p.paint(u, v);
        }
        NativeImage img = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = px[y * w + x];
            if ((c >>> 24) != 0) {
                boolean rim = x == 0 || y == 0 || x == w - 1 || y == h - 1
                        || (px[y * w + x - 1] >>> 24) == 0 || (px[y * w + x + 1] >>> 24) == 0
                        || (px[(y - 1) * w + x] >>> 24) == 0 || (px[(y + 1) * w + x] >>> 24) == 0;
                if (rim && x > 0 && y > 0 && x < w - 1 && y < h - 1) c = ArtifactFaces.mul(c, 0.45);
            }
            img.setPixelRGBA(x, y, abgr(c));
        }
        return img;
    }

    private static int abgr(int argb) {
        return argb & 0xFF00FF00 | (argb >> 16 & 255) | (argb & 255) << 16;
    }

    // ---- the armour's own texture ----------------------------------------------------------------------------------

    /** A piece's worn texture, its layers composed and tinted as it is worn, as 64x32-sized ARGB pixels (scaled down). */
    private record Skin(int w, int h, int[] px) {
        /** The pixel at (x, y) of a 64x32 armour texture, transparent off it. */
        int at(double x, double y) {
            int ix = (int) Math.floor(x * w / 64.0), iy = (int) Math.floor(y * h / 32.0);
            if (ix < 0 || iy < 0 || ix >= w || iy >= h) return 0;
            return px[iy * w + ix];
        }
    }

    private static int tintOf(ItemStack stack, PageKind kind) {
        if (kind == PageKind.BLADE || !(stack.getItem() instanceof ArmorItem)) return 0;
        var ext = IClientItemExtensions.of(stack);
        return ext.getDefaultDyeColor(stack) ^ (stack.has(net.minecraft.core.component.DataComponents.DYED_COLOR)
                ? stack.get(net.minecraft.core.component.DataComponents.DYED_COLOR).rgb() : 0);
    }

    private static Skin skin(ItemStack stack, EquipmentSlot slot) {
        List<int[]> layers = new ArrayList<>();
        List<Integer> tints = new ArrayList<>();
        int w = 64, h = 32;
        var player = Minecraft.getInstance().player;
        if (stack.getItem() instanceof ArmorItem armor && player != null) {
            ArmorMaterial m = armor.getMaterial().value();
            var ext = IClientItemExtensions.of(stack);
            int fallback = ext.getDefaultDyeColor(stack);
            boolean inner = slot == EquipmentSlot.LEGS;
            for (int i = 0; i < m.layers().size(); i++) {
                ArmorMaterial.Layer layer = m.layers().get(i);
                int tint = ext.getArmorLayerTintColor(stack, player, layer, i, fallback);
                if (tint == 0) continue;
                ResourceLocation tex = net.neoforged.neoforge.client.ClientHooks.getArmorTexture(player, stack, layer, inner, slot);
                try (InputStream in = Minecraft.getInstance().getResourceManager().open(tex); NativeImage im = NativeImage.read(in)) {
                    if (layers.isEmpty()) { w = im.getWidth(); h = im.getHeight(); }
                    if (im.getWidth() != w || im.getHeight() != h) continue;
                    int[] px = new int[w * h];
                    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = abgr(im.getPixelRGBA(x, y));
                    layers.add(px);
                    tints.add(tint);
                } catch (Exception ignored) {
                }
            }
        }
        int[] out = new int[w * h];
        if (layers.isEmpty()) {
            // no texture to be had: plain iron-grey plates
            for (int i = 0; i < out.length; i++) out[i] = 0xFFA8ACB4;
            return new Skin(w, h, out);
        }
        for (int l = 0; l < layers.size(); l++) {
            int[] px = layers.get(l);
            int t = tints.get(l);
            for (int i = 0; i < out.length; i++) {
                int c = px[i];
                if ((c >>> 24) < 16) continue;
                out[i] = 0xFF000000 | (int) ((c >> 16 & 255) * (t >> 16 & 255) / 255f) << 16
                        | (int) ((c >> 8 & 255) * (t >> 8 & 255) / 255f) << 8 | (int) ((c & 255) * (t & 255) / 255f);
            }
        }
        return new Skin(w, h, out);
    }

    /** Light from the upper left on a flat face. */
    private static double lit(double u, double v, double span) {
        return 1 + 0.07 * (-u + v) / span;
    }

    /**
     * A helmet seen from the front, the eye a little above it: its forehead plate where the ring goes, the top of the
     * helmet as a sliver above, and inside the opening the dark inside of the helmet's back.
     */
    private static int helmet(Skin s, double u, double v) {
        double px = 0.6, top = 1.3, half = 4 * px;
        if (Math.abs(u) <= half && v <= top && v >= top - 8 * px) {
            double tx = (u + half) / px, ty = (top - v) / px;
            int c = s.at(40 + tx, 8 + ty);
            if ((c >>> 24) == 0) c = s.at(8 + tx, 8 + ty);
            if ((c >>> 24) != 0) return ArtifactFaces.mul(c, lit(u, v, 3));
            // the inside: the back of the helmet seen through its opening, in shadow
            int back = s.at(24 + 7.99 - tx, 8 + ty);
            return (back >>> 24) != 0 ? ArtifactFaces.mul(back, 0.32) : 0xFF1E1610;
        }
        // the top of the helmet, foreshortened above the front
        double t = (v - top) / 0.55;
        if (t > 0 && t <= 1) {
            double w = half * (1 - 0.1 * t);
            if (Math.abs(u) > w) return 0;
            double tx = (u + w) / (2 * w) * 8, ty = 7.99 - t * 8;
            int c = s.at(40 + tx, ty);
            if ((c >>> 24) == 0) c = s.at(8 + tx, ty);
            return (c >>> 24) == 0 ? 0 : ArtifactFaces.mul(c, 1.12 - 0.15 * t);
        }
        return 0;
    }

    /** A chestplate from behind: the back plate where the ring goes, the arm pieces either side seen a little edgewise. */
    private static int chest(Skin s, double u, double v) {
        double px = 0.45, top = 1.85, half = 4 * px;
        if (v > top || v < top - 12 * px) return 0;
        double ty = (top - v) / px;
        if (Math.abs(u) <= half) {
            double tx = (u + half) / px;
            int c = s.at(32 + tx, 20 + ty);
            return (c >>> 24) == 0 ? 0xFF2A2018 : ArtifactFaces.mul(c, lit(u, v, 4));
        }
        // the arm pieces, turned a little away: their backs drawn narrower and a shade darker
        double a = Math.abs(u) - half, aw = 4 * px * 0.55;
        if (a <= aw) {
            double tx = a / aw * 4;
            if (u < 0) tx = 3.99 - tx;
            int c = s.at(52 + tx, 20 + ty);
            return (c >>> 24) == 0 ? 0 : ArtifactFaces.mul(c, 0.78 - 0.1 * a / aw);
        }
        return 0;
    }

    /** Leggings from the side: the outer face of the leg where the ring goes on the thigh, the belt above it. */
    private static int legs(Skin s, double u, double v) {
        double px = 0.6, top = 1.4, half = 2 * px;
        if (Math.abs(u) > half) return 0;
        double tx = (u + half) / px;
        if (v <= top && v >= top - 12 * px) {
            double ty = (top - v) / px;
            int c = s.at(tx, 20 + ty);
            return (c >>> 24) == 0 ? 0 : ArtifactFaces.mul(c, lit(u, v, 3));
        }
        // the belt: the lower rows of the leggings' hip, seen from the side
        double t = (v - top) / px;
        if (t > 0 && t <= 2.6) {
            int c = s.at(16 + tx, 20 + 11.99 - t);
            return (c >>> 24) == 0 ? 0 : ArtifactFaces.mul(c, 0.92 + 0.04 * t);
        }
        return 0;
    }

    // ---- weapons, coloured from their own item picture -----------------------------------------------------------

    /** A weapon's colours: its head (blade) light, mid and dark, its guard, and its grip. */
    private record Palette(int light, int mid, int dark, int guard, int grip) {}

    private static Palette palette(ItemStack stack) {
        List<Integer> head = new ArrayList<>(), wood = new ArrayList<>();
        try {
            var sprite = Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0).getParticleIcon();
            ResourceLocation name = sprite.contents().name();
            ResourceLocation file = ResourceLocation.fromNamespaceAndPath(name.getNamespace(), "textures/" + name.getPath() + ".png");
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(file); NativeImage im = NativeImage.read(in)) {
                int n = Math.min(im.getWidth(), im.getHeight());
                for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
                    int c = abgr(im.getPixelRGBA(x, y));
                    if ((c >>> 24) < 128) continue;
                    if (woody(c)) wood.add(c); else head.add(c);
                }
            }
        } catch (Exception ignored) {
        }
        if (head.isEmpty()) head = wood;
        if (head.isEmpty()) head = List.of(0xFFB8BCC4, 0xFF8A8E96, 0xFF5E626A);
        head.sort((a, b) -> Integer.compare(lum(a), lum(b)));
        int dark = head.get(head.size() / 6), mid = head.get(head.size() / 2), light = head.get(Math.min(head.size() - 1, head.size() * 9 / 10));
        int grip = wood.isEmpty() ? 0xFF5A3A22 : wood.get(wood.size() / 2);
        return new Palette(light, mid, dark, ArtifactFaces.mul(mid, 0.8), grip);
    }

    /** Whether a pixel is wood: brown, warm and not bright (gold is warm but bright). */
    private static boolean woody(int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        return r > g && g > b && r - b > 30 && lum(c) < 150 && r < 200;
    }

    private static int lum(int c) {
        return ((c >> 16 & 255) * 3 + (c >> 8 & 255) * 6 + (c & 255)) / 10;
    }

    private static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return ArtifactFaces.rgb(r, g, bl);
    }

    /** A sword laid flat, tip to the right: the grip in the hand at the left, the guard, the broad flat of the blade. */
    private static int sword(Palette p, double u, double v) {
        double a = Math.abs(v), half = 0.58, tipFrom = 1.62, tip = 2.38;
        if (u >= -1.62 && u <= tip) {
            double w = u <= tipFrom ? half : half * (tip - u) / (tip - tipFrom);
            if (a > w) return 0;
            int c;
            if (a < 0.05) c = p.dark();
            else if (a > w - 0.1) c = p.light();
            else c = mix(p.mid(), p.light(), 0.25 + 0.35 * (a / w));
            return ArtifactFaces.mul(c, lit(u, v, 2.4));
        }
        if (u >= -1.82 && u < -1.62) return a > 0.9 ? 0 : ArtifactFaces.mul(p.guard(), 0.95 - 0.2 * a);
        if (u >= -2.45 && u < -1.82) {
            if (a > 0.17) return 0;
            int c = ((int) Math.floor((u + v * 0.6) * K / 3)) % 2 == 0 ? p.grip() : ArtifactFaces.mul(p.grip(), 0.82);
            return ArtifactFaces.mul(c, 0.85 + 0.15 * Math.cos(a / 0.17 * Math.PI / 2));
        }
        return 0;
    }

    /** An axe's head seen on its cheek: the haft upright through its eye at the left, the bearded edge to the right. */
    private static int axe(Palette p, double u, double v) {
        double eye = -1.55;
        if (u >= -1.5 && u <= 1.62) {
            double t = (u + 1.5) / 3.12;
            double h = 0.6 + 0.55 * t * t;
            double up = h + 0.02, down = -h - 0.1 * t;
            if (v > up || v < down) return 0;
            int c = u > 1.62 - 0.12 ? p.light() : mix(p.mid(), p.light(), 0.15 + 0.3 * t);
            return ArtifactFaces.mul(c, lit(u, v, 2.4));
        }
        if (Math.abs(u - eye) <= 0.22 && v >= -1.6 && v <= 0.95) {
            int c = ((int) Math.floor((v + u * 0.4) * K / 3)) % 2 == 0 ? p.grip() : ArtifactFaces.mul(p.grip(), 0.85);
            return ArtifactFaces.mul(c, 0.8 + 0.2 * Math.cos((u - eye) / 0.22 * Math.PI / 2));
        }
        return 0;
    }

    /** The small ring slots along the blade, scratched lightly into it where each little glyph goes. */
    private static int slots(int c, double u, double v) {
        if ((c >>> 24) == 0) return c;
        for (float x : PageKind.BLADE_SLOTS) {
            double d = Math.hypot(u - x, v);
            if (Math.abs(d - PageKind.BLADE_SLOT_R) < 0.6 / K) return ArtifactFaces.mul(c, 0.8);
        }
        return c;
    }
}
