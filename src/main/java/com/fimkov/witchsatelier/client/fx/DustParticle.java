package com.fimkov.witchsatelier.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Stone dust in the air: a broad soft puff in the colour of the block it came from. It is thrown out fast, soon hangs, swells
 * and drifts, and thins out slowly. Only the client knows of it, and it is seen from as far off as it is large.
 */
public final class DustParticle extends TextureSheetParticle {
    /** Never more of them than this at one time. */
    private static final int MOST = 320;
    private static int alive;
    /** The world they are counted in: with another all of them are gone without a word. */
    private static ClientLevel counted;

    private final float full, size, spin, driftX, driftZ;
    private boolean gone;

    private DustParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, int color, float size, float thick, int ticks) {
        super(level, x, y, z, 0, 0, 0);
        xd = vx;
        yd = vy;
        zd = vz;
        // more dust than stone: paler than the block
        rCol = Mth.lerp(0.35f, (color >> 16 & 255) / 255f, 0.72f);
        gCol = Mth.lerp(0.35f, (color >> 8 & 255) / 255f, 0.70f);
        bCol = Mth.lerp(0.35f, (color & 255) / 255f, 0.66f);
        full = thick;
        alpha = 0;
        hasPhysics = false;
        friction = 0.88f;
        lifetime = Math.max(12, (int) (ticks * (0.75f + 0.5f * random.nextFloat())));
        this.size = size;
        quadSize = size * 0.4f;
        roll = oRoll = random.nextFloat() * Mth.TWO_PI;
        spin = (random.nextFloat() - 0.5f) * 0.012f;
        driftX = 0.0016f * (random.nextFloat() - 0.2f);
        driftZ = 0.0016f * (random.nextFloat() - 0.2f);
        if (HazeParticle.sprites != null) pickSprite(HazeParticle.sprites);
        alive++;
    }

    /** One puff; {@code size} in blocks, {@code thick} how much it hides at the most. */
    public static void puff(ClientLevel level, BlockState of, double x, double y, double z, double vx, double vy, double vz, float size, float thick, int ticks) {
        if (counted != level) { counted = level; alive = 0; }
        if (alive >= MOST || HazeParticle.sprites == null) return;
        Minecraft.getInstance().particleEngine.add(new DustParticle(level, x, y, z, vx, vy, vz, of.getMapColor(level, BlockPos.containing(x, y, z)).col, size, thick, ticks));
    }

    @Override
    public void tick() {
        super.tick();
        float t = Math.min(1, (float) age / lifetime);
        xd += driftX;
        zd += driftZ;
        yd *= 0.96;
        oRoll = roll;
        roll += spin;
        // out at once, then ever slower
        quadSize = size * (1 - 0.6f * (float) Math.exp(-5 * t) + 0.25f * t);
        alpha = full * Math.min(1, age / 3f) * (1 - t) * (1 - t * 0.4f);
    }

    @Override
    public void remove() {
        if (!gone && counted == level) alive--;
        gone = true;
        super.remove();
    }

    @Override
    public ParticleRenderType getRenderType() {
        return WitchRenderTypes.HAZE_PARTICLES;
    }
}
