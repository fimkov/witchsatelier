package com.fimkov.witchsatelier.client.fx;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * The light on the city while it falls: a table like the game's own of block and sky light, but with a third light beside them, that
 * of the open sky, which comes in as the vault goes. Made anew every frame.
 */
final class FallLight {
    private DynamicTexture table;

    /** @param dark how far the old light has gone, 0 to 1; @param open how much of the new is there */
    int make(float dark, float open) {
        if (table == null) table = new DynamicTexture(256, 16, false);
        NativeImage img = table.getPixels();
        float gamma = Minecraft.getInstance().options.gamma().get().floatValue();
        Vector3f c = new Vector3f(), g = new Vector3f();
        for (int block = 0; block < 15; block++) for (int sky = 0; sky < 16; sky++) {
            LabyrinthAir.lit(sky / 15f, block / 15f, 1.5f, c);
            fade(c, dark);
            for (int o = 0; o < 16; o++) {
                g.set(c);
                add(g, o / 15f, open);
                img.setPixelRGBA(8 + block * 16 + sky, o, 0xFF000000 | tone(g.z, gamma) << 16 | tone(g.y, gamma) << 8 | tone(g.x, gamma));
            }
        }
        table.upload();
        return table.getId();
    }

    static void fade(Vector3f c, float dark) {
        c.mul(1 - 0.80f * dark, 1 - 0.78f * dark, 1 - 0.70f * dark);
    }

    /** White gold where it falls straight in, a faint warm grey in what lies in the shade. */
    static void add(Vector3f c, float open, float how) {
        float o = open * open * (0.35f + 0.65f * open) * how, shade = how * (0.10f + 0.16f * open);
        c.add(1.08f * o + shade * 0.95f, 0.94f * o + shade * 0.86f, 0.70f * o + shade * 0.88f);
    }

    /** As the game does it at the end of its own. */
    private static int tone(float v, float gamma) {
        v = Mth.clamp(v, 0, 1);
        float w = 1 - v;
        v = Mth.lerp(gamma, v, 1 - w * w * w * w);
        return (int) (255 * Mth.clamp(Mth.lerp(0.04f, v, 0.75f), 0, 1));
    }

    void close() {
        if (table != null) table.close();
        table = null;
    }
}
