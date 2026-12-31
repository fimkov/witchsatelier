package com.fimkov.witchsatelier.client.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.fimkov.witchsatelier.platform.Platform;
import net.minecraft.client.Minecraft;

/**
 * What a shader pack is given in the labyrinth for the depth of the land Distant Horizons draws. It draws none in there, and
 * the pack then found an empty picture, which reads as land right before the eyes: no sky was drawn beyond the last chunk and
 * whatever had been there before stayed on the screen. This one says that there is nothing, as far as one sees.
 */
public final class NothingFar {
    private NothingFar() {}

    private static RenderTarget far;
    private static boolean asked;

    /** The picture to give instead, or 0 for the pack's own. */
    public static int depth() {
        if (!LabyrinthAir.here()) return 0;
        asked = true;
        return far == null ? 0 : far.getDepthTextureId();
    }

    /** Between two frames: made here, where nothing is being drawn yet. */
    public static void frame() {
        if (!LabyrinthAir.here()) com.fimkov.witchsatelier.client.portal.PackDay.release();
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        boolean wanted = asked && LabyrinthAir.here() && Platform.INSTANCE.loaded("distanthorizons");
        if (far != null && (!wanted || far.width != main.width || far.height != main.height)) {
            far.destroyBuffers();
            far = null;
        }
        if (!wanted) {
            asked = false;
            return;
        }
        if (far != null) return;
        far = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        far.clear(Minecraft.ON_OSX);
        main.bindWrite(true);
    }
}
