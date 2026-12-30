package com.fimkov.witchsatelier.mixin;

import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(StructureTemplatePool.class)
public interface TemplatePoolAccess {
    @Accessor("templates")
    ObjectArrayList<StructurePoolElement> witchsatelier$templates();

    @Accessor("rawTemplates")
    List<Pair<StructurePoolElement, Integer>> witchsatelier$rawTemplates();

    @Mutable
    @Accessor("rawTemplates")
    void witchsatelier$rawTemplates(List<Pair<StructurePoolElement, Integer>> to);
}
