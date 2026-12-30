package com.fimkov.witchsatelier.mixin.client;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelRenderer.class)
public interface LevelRendererGraphAccess {
    @Accessor("sectionOcclusionGraph")
    SectionOcclusionGraph witchsatelier$sectionOcclusionGraph();

    @Mutable
    @Accessor("sectionOcclusionGraph")
    void witchsatelier$sectionOcclusionGraph(SectionOcclusionGraph to);

    @Accessor("visibleSections")
    ObjectArrayList<SectionRenderDispatcher.RenderSection> witchsatelier$visibleSections();

    @Mutable
    @Accessor("visibleSections")
    void witchsatelier$visibleSections(ObjectArrayList<SectionRenderDispatcher.RenderSection> to);

    @Accessor("viewArea")
    ViewArea witchsatelier$viewArea();

    @Accessor("prevCamX")
    double witchsatelier$prevCamX();

    @Accessor("prevCamX")
    void witchsatelier$prevCamX(double to);

    @Accessor("prevCamY")
    double witchsatelier$prevCamY();

    @Accessor("prevCamY")
    void witchsatelier$prevCamY(double to);

    @Accessor("prevCamZ")
    double witchsatelier$prevCamZ();

    @Accessor("prevCamZ")
    void witchsatelier$prevCamZ(double to);

    @Accessor("prevCamRotX")
    double witchsatelier$prevCamRotX();

    @Accessor("prevCamRotX")
    void witchsatelier$prevCamRotX(double to);

    @Accessor("prevCamRotY")
    double witchsatelier$prevCamRotY();

    @Accessor("prevCamRotY")
    void witchsatelier$prevCamRotY(double to);

    @Accessor("xTransparentOld")
    double witchsatelier$xTransparentOld();

    @Accessor("xTransparentOld")
    void witchsatelier$xTransparentOld(double to);

    @Accessor("yTransparentOld")
    double witchsatelier$yTransparentOld();

    @Accessor("yTransparentOld")
    void witchsatelier$yTransparentOld(double to);

    @Accessor("zTransparentOld")
    double witchsatelier$zTransparentOld();

    @Accessor("zTransparentOld")
    void witchsatelier$zTransparentOld(double to);
}
