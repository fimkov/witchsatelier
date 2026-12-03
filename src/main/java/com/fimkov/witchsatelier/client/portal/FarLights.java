package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.windowway.PortalFrame;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;

/**
 * Light carried in hand shining through a Windowway. With a dynamic lights mod installed (LambDynamicLights in the pack)
 * a held torch lights the blocks round its holder; the far side is meshed once and kept, so that light would never reach
 * it. Instead the light of whoever stands before the near disc with something bright in hand is laid on the far side's
 * faces as they are drawn, falling off as LambDynamicLights' own does: no meshing again, nothing asked of the other mod.
 */
final class FarLights {
    private FarLights() {}

    /** How far a held light reaches, in blocks, as in LambDynamicLights. */
    static final double RANGE = 7.75;
    private static final int MAX = 8;
    private static final List<String> MODS = List.of("lambdynlights", "ryoamiclights", "sodiumdynamiclights", "dynamiclights");
    private static Boolean on;

    private static boolean on() {
        if (on == null) {
            var mods = net.neoforged.fml.ModList.get();
            on = mods != null && MODS.stream().anyMatch(mods::isLoaded);
        }
        return on;
    }

    /**
     * The held lights in front of {@code near} that reach through it: four floats each, where it is relative to the
     * disc's centre and how bright; null when there are none.
     */
    static float[] around(ClientLevel level, PortalFrame near, float pt) {
        if (!on()) return null;
        double reach = RANGE + near.discRadius();
        Vec3 c = near.center();
        float[] out = null;
        int n = 0;
        for (Entity e : level.getEntities((Entity) null, new AABB(c, c).inflate(reach), x -> !x.isRemoved())) {
            int lum = luminance(e);
            if (lum <= 0) continue;
            Vec3 at = e instanceof ItemEntity ? e.getPosition(pt) : e.getEyePosition(pt);
            if (near.side(at) <= 0 || at.distanceToSqr(c) > reach * reach) continue;
            if (out == null) out = new float[MAX * 4];
            out[n * 4] = (float) (at.x - c.x);
            out[n * 4 + 1] = (float) (at.y - c.y);
            out[n * 4 + 2] = (float) (at.z - c.z);
            out[n * 4 + 3] = lum;
            if (++n == MAX) break;
        }
        return out == null ? null : Arrays.copyOf(out, n * 4);
    }

    /** How bright a creature or a dropped item shines: what it holds, or 15 while it burns. */
    static int luminance(Entity e) {
        int l = e.isOnFire() ? 15 : 0;
        if (e instanceof LivingEntity le) l = Math.max(l, Math.max(of(le.getMainHandItem()), of(le.getOffhandItem())));
        else if (e instanceof ItemEntity ie) l = Math.max(l, of(ie.getItem()));
        return l;
    }

    private static int of(ItemStack s) {
        if (s.isEmpty()) return 0;
        Block b = Block.byItem(s.getItem());
        return b == Blocks.AIR ? 0 : b.defaultBlockState().getLightEmission();
    }

    /**
     * The packed light of a vertex at {@code x, y, z} (relative to the near disc), its block light raised by the
     * sources: each gives its brightness less a part for every block away, nothing at {@link #RANGE}.
     */
    static int lit(int packed, float[] sources, float x, float y, float z) {
        double best = 0;
        for (int i = 0; i + 3 < sources.length; i += 4) {
            double dx = x - sources[i], dy = y - sources[i + 1], dz = z - sources[i + 2];
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d >= RANGE) continue;
            best = Math.max(best, sources[i + 3] * (1 - d / RANGE));
        }
        int want = Math.min(240, (int) (best * 16));
        return want > (packed & 0xFFFF) ? (packed & 0xFFFF0000) | want : packed;
    }
}
