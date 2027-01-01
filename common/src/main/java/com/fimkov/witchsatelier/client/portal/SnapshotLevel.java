package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.windowway.FarSnapshotCodec;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

import net.minecraft.world.phys.Vec3;

import java.util.Collection;

/**
 * The blocks round the far end of a Windowway as a far-view snapshot told them: a small stand-in for a level that this
 * client does not have, which the far side is meshed from as it would be from the level itself (shading, light, biome
 * tint, culled faces). There are no block entities and no creatures in it.
 */
final class SnapshotLevel implements BlockAndTintGetter {
    /** One section, as received: block states through a palette, light as one byte a block (sky high, block low). */
    record Sec(BlockState[] palette, short[] index, byte[] light, byte uniformLight, Holder<Biome>[] biomes) {
        BlockState state(int i) {
            return index == null ? palette[0] : palette[index[i] & 0xFFFF];
        }

        int light(int i) {
            return (light == null ? uniformLight : light[i]) & 0xFF;
        }
    }

    final long window;
    long farFrame;
    int generation;
    /**
     * Replaced whole, never changed in place, when parts come in: the far side is meshed from it on a thread of its own,
     * which may be reading it the moment a part is added.
     */
    private volatile Long2ObjectOpenHashMap<Sec> sections = new Long2ObjectOpenHashMap<>();
    private int minY, height = 384;
    private boolean sky = true, flat;
    private final LevelLightEngine noLight;
    /** Client time the last part came in, and how many bytes have come for this generation. */
    long receivedAt;
    int bytes;
    /** The dimension type of the place, as the server named it. */
    String dimType;

    SnapshotLevel(long window, long farFrame, int generation) {
        this.window = window;
        this.farFrame = farFrame;
        this.generation = generation;
        this.noLight = new LevelLightEngine(new LightChunkGetter() {
            @Override
            public LightChunk getChunkForLighting(int x, int z) {
                return null;
            }

            @Override
            public BlockGetter getLevel() {
                return SnapshotLevel.this;
            }
        }, false, false);
    }

    /** Takes in one decoded part; returns the keys of the sections it brought. */
    long[] accept(FarSnapshotCodec.Snapshot part) {
        minY = part.minY();
        height = part.height();
        sky = part.sky();
        flat = constantAmbient(part.dimType());
        dimType = part.dimType();
        var mc = Minecraft.getInstance();
        var biomeRegistry = mc.level == null ? null : mc.level.registryAccess().registry(Registries.BIOME).orElse(null);
        @SuppressWarnings("unchecked")
        Holder<Biome>[] names = new Holder[part.biomes().size()];
        for (int i = 0; i < names.length; i++) {
            ResourceLocation id = ResourceLocation.tryParse(part.biomes().get(i));
            Holder<Biome> h = null;
            if (biomeRegistry != null && id != null) h = biomeRegistry.getHolder(ResourceKey.create(Registries.BIOME, id)).orElse(null);
            if (h == null && biomeRegistry != null) h = biomeRegistry.getHolder(Biomes.PLAINS).orElse(null);
            names[i] = h;
        }
        long[] keys = new long[part.sections().size()];
        int k = 0;
        Long2ObjectOpenHashMap<Sec> next = new Long2ObjectOpenHashMap<>(sections);
        for (FarSnapshotCodec.Section s : part.sections()) {
            BlockState[] palette = new BlockState[s.palette().length];
            for (int i = 0; i < palette.length; i++) palette[i] = Block.stateById(s.palette()[i]);
            @SuppressWarnings("unchecked")
            Holder<Biome>[] cells = new Holder[s.biomes().length];
            for (int i = 0; i < cells.length; i++) cells[i] = names.length == 0 ? null : names[s.biomes()[i]];
            next.put(s.key(), new Sec(palette, s.index(), s.light(), s.uniformLight(), cells));
            keys[k++] = s.key();
        }
        sections = next;
        return keys;
    }

    private static boolean constantAmbient(String dimType) {
        var mc = Minecraft.getInstance();
        ResourceLocation id = ResourceLocation.tryParse(dimType);
        if (mc.level == null || id == null) return false;
        return mc.level.registryAccess().registry(Registries.DIMENSION_TYPE)
                .flatMap(r -> r.getOptional(id))
                .map(t -> DimensionSpecialEffects.forType(t).constantAmbientLight())
                .orElse(false);
    }

    /** A ship went on to {@code to}: what lies farther than {@code reach} from there is let go of, but not the ship, which is kept worlds away. */
    void leave(Vec3 to, double reach) {
        Long2ObjectOpenHashMap<Sec> next = new Long2ObjectOpenHashMap<>(sections);
        next.keySet().removeIf((long k) -> {
            double d = new Vec3(SectionPos.x(k) * 16 + 8, SectionPos.y(k) * 16 + 8, SectionPos.z(k) * 16 + 8).distanceTo(to);
            return d > reach && d < 1_000_000;
        });
        if (next.size() < sections.size()) sections = next;
    }

    boolean has(int sx, int sy, int sz) {
        return sections.containsKey(SectionPos.asLong(sx, sy, sz));
    }

    int sectionCount() {
        return sections.size();
    }

    Collection<Long> keys() {
        return sections.keySet();
    }

    private Sec at(BlockPos pos) {
        return sections.get(SectionPos.asLong(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4));
    }

    private static int index(BlockPos pos) {
        return FarSnapshotCodec.Section.at(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        Sec s = at(pos);
        return s == null ? Blocks.AIR.defaultBlockState() : s.state(index(pos));
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return null;
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public int getMinBuildHeight() {
        return minY;
    }

    @Override
    public float getShade(Direction direction, boolean shade) {
        if (!shade) return flat ? 0.9F : 1.0F;
        return switch (direction) {
            case DOWN -> flat ? 0.9F : 0.5F;
            case UP -> flat ? 0.9F : 1.0F;
            case NORTH, SOUTH -> 0.8F;
            case WEST, EAST -> 0.6F;
        };
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return noLight;
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
        Sec s = at(pos);
        if (s == null) return layer == LightLayer.SKY && sky ? 15 : 0;
        int l = s.light(index(pos));
        return layer == LightLayer.SKY ? l >> 4 : l & 15;
    }

    @Override
    public int getRawBrightness(BlockPos pos, int amount) {
        return Math.max(getBrightness(LightLayer.SKY, pos) - amount, getBrightness(LightLayer.BLOCK, pos));
    }

    @Override
    public boolean canSeeSky(BlockPos pos) {
        return getBrightness(LightLayer.SKY, pos) >= 15;
    }

    /** The biome at a block of the place, if the snapshot holds it. */
    Holder<Biome> biomeAt(BlockPos p) {
        return biome(p.getX(), p.getY(), p.getZ());
    }

    private Holder<Biome> biome(int x, int y, int z) {
        Sec s = sections.get(SectionPos.asLong(x >> 4, y >> 4, z >> 4));
        if (s == null || s.biomes().length == 0) return null;
        if (s.biomes().length == 1) return s.biomes()[0];
        return s.biomes()[(((y & 15) >> 2) << 4) | (((z & 15) >> 2) << 2) | ((x & 15) >> 2)];
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        int r = Math.min(2, Minecraft.getInstance().options.biomeBlendRadius().get());
        int red = 0, green = 0, blue = 0, n = 0;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            Holder<Biome> b = biome(pos.getX() + dx, pos.getY(), pos.getZ() + dz);
            if (b == null) b = biome(pos.getX(), pos.getY(), pos.getZ());
            if (b == null) continue;
            int c = resolver.getColor(b.value(), pos.getX() + dx, pos.getZ() + dz);
            red += (c >> 16) & 255;
            green += (c >> 8) & 255;
            blue += c & 255;
            n++;
        }
        if (n == 0) return 0xFFFFFF;
        return (red / n) << 16 | (green / n) << 8 | (blue / n);
    }
}
