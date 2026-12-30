package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.mixin.client.LevelRendererGraphAccess;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;

final class Graph {
    private SectionOcclusionGraph graph = new SectionOcclusionGraph();
    private ObjectArrayList<SectionRenderDispatcher.RenderSection> visible = new ObjectArrayList<>(10000);
    private final double[] doubles = {Double.MIN_VALUE, Double.MIN_VALUE, Double.MIN_VALUE, Double.MIN_VALUE, Double.MIN_VALUE, 0, 0, 0};
    private ViewArea area;
    private int frames;

    private SectionOcclusionGraph savedGraph;
    static volatile SectionOcclusionGraph mainDuringPass;
    private ObjectArrayList<SectionRenderDispatcher.RenderSection> savedVisible;
    private final double[] savedDoubles = new double[doubles.length];

    private static void read(LevelRendererGraphAccess lr, double[] to) {
        to[0] = lr.witchsatelier$prevCamX();
        to[1] = lr.witchsatelier$prevCamY();
        to[2] = lr.witchsatelier$prevCamZ();
        to[3] = lr.witchsatelier$prevCamRotX();
        to[4] = lr.witchsatelier$prevCamRotY();
        to[5] = lr.witchsatelier$xTransparentOld();
        to[6] = lr.witchsatelier$yTransparentOld();
        to[7] = lr.witchsatelier$zTransparentOld();
    }

    private static void write(LevelRendererGraphAccess lr, double[] from) {
        lr.witchsatelier$prevCamX(from[0]);
        lr.witchsatelier$prevCamY(from[1]);
        lr.witchsatelier$prevCamZ(from[2]);
        lr.witchsatelier$prevCamRotX(from[3]);
        lr.witchsatelier$prevCamRotY(from[4]);
        lr.witchsatelier$xTransparentOld(from[5]);
        lr.witchsatelier$yTransparentOld(from[6]);
        lr.witchsatelier$zTransparentOld(from[7]);
    }

    /** The slot now shows another place: forget what was seen from the last one and look afresh. */
    void reset() {
        graph.invalidate();
        for (int i = 0; i < 5; i++) doubles[i] = Double.MIN_VALUE;
    }

    void swapIn(LevelRenderer renderer) {
        LevelRendererGraphAccess lr = (LevelRendererGraphAccess) renderer;
        ViewArea now = lr.witchsatelier$viewArea();
        if (now != area) {
            area = now;
            graph.waitAndReset(now);
            for (int i = 0; i < 5; i++) doubles[i] = Double.MIN_VALUE;
        }

        if (++frames % 30 == 0) graph.invalidate();
        savedGraph = lr.witchsatelier$sectionOcclusionGraph();
        mainDuringPass = savedGraph;
        savedVisible = lr.witchsatelier$visibleSections();
        read(lr, savedDoubles);
        lr.witchsatelier$sectionOcclusionGraph(graph);
        lr.witchsatelier$visibleSections(visible);
        write(lr, doubles);
    }

    void swapOut(LevelRenderer renderer) {
        if (savedGraph == null) return;
        LevelRendererGraphAccess lr = (LevelRendererGraphAccess) renderer;
        try {
            read(lr, doubles);
            lr.witchsatelier$sectionOcclusionGraph(savedGraph);
            lr.witchsatelier$visibleSections(savedVisible);
            write(lr, savedDoubles);
            ViewArea after = lr.witchsatelier$viewArea();
            if (after != area) {
                savedGraph.waitAndReset(after);
                area = after;
            }
        } finally {
            savedGraph = null;
            mainDuringPass = null;
        }
    }
}
