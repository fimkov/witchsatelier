package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.ClientPlatform;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A lump of a broken wall, in the stone it was of: it tumbles, strikes the ground, rolls over once more and lies, and after a
 * while it is gone. Nothing of it is in the world, and there are never more than {@link #MOST}.
 */
public final class RubbleParticle extends Particle {
    private static final int MOST = 260;
    private static int alive;
    private static ClientLevel counted;

    private final TextureAtlasSprite sprite;
    private final float size, u, v, part, yaw;
    private float turn, turnO, spin;
    private boolean lies, gone;

    private RubbleParticle(ClientLevel level, BlockState of, BlockPos from, double x, double y, double z, Vec3 speed, float size) {
        super(level, x, y, z);
        this.size = size;
        setSize(size * 0.92f, size * 0.92f);
        setPos(x, y, z);
        xo = x;
        yo = y;
        zo = z;
        xd = speed.x;
        yd = speed.y;
        zd = speed.z;
        sprite = ClientPlatform.INSTANCE.dust(of, level, from);
        part = Math.min(1, size);
        u = random.nextFloat() * (1 - part);
        v = random.nextFloat() * (1 - part);
        yaw = random.nextFloat() * Mth.TWO_PI;
        turn = turnO = random.nextFloat() * Mth.TWO_PI;
        // the larger, the slower it rolls
        spin = (random.nextBoolean() ? 1 : -1) * (0.08f + 0.22f * random.nextFloat()) / (0.5f + size);
        lifetime = 110 + random.nextInt(90);
        alive++;
    }

    private static void add(ClientLevel level, BlockState of, BlockPos from, Vec3 at, Vec3 speed, float size) {
        if (alive < MOST) Minecraft.getInstance().particleEngine.add(new RubbleParticle(level, of, from, at.x, at.y, at.z, speed, size));
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        turnO = turn;
        if (age++ >= lifetime) { remove(); return; }
        // while it falls it is looked after every tick, lying it only settles
        if (lies) {
            float flat = Math.round(turn / Mth.HALF_PI) * Mth.HALF_PI;
            turn += (flat - turn) * 0.3f;
            if (age % 10 == 0 && level.noCollision(getBoundingBox().move(0, -0.1, 0))) lies = false;
            return;
        }
        yd -= 0.045;
        turn += spin;
        Vec3 want = new Vec3(xd, yd, zd), by = Entity.collideBoundingBox(null, want, getBoundingBox(), level, List.of());
        setBoundingBox(getBoundingBox().move(by));
        setLocationFromBoundingbox();
        xd *= 0.985;
        zd *= 0.985;
        if (Math.abs(by.x - want.x) > 1e-6) xd *= -0.25;
        if (Math.abs(by.z - want.z) > 1e-6) zd *= -0.25;
        if (Math.abs(by.y - want.y) > 1e-6) {
            boolean down = yd < 0;
            spin *= 0.6f;
            xd *= 0.6;
            zd *= 0.6;
            if (down && yd > -0.17) {
                yd = 0;
                lies = xd * xd + zd * zd < 0.0016;
            } else yd *= -0.26;
        }
    }

    @Override
    public void remove() {
        if (!gone && counted == level) alive--;
        gone = true;
        super.remove();
    }

    @Override
    public void render(VertexConsumer to, Camera camera, float partial) {
        Vec3 eye = camera.getPosition();
        // at the end it sinks into itself
        float half = size / 2 * Math.min(1, (lifetime - age - partial + 1) / 14f);
        if (half <= 0) return;
        float px = (float) (Mth.lerp(partial, xo, x) - eye.x), py = (float) (Mth.lerp(partial, yo, y) + half - eye.y), pz = (float) (Mth.lerp(partial, zo, z) - eye.z);
        Quaternionf q = new Quaternionf().rotateY(yaw).rotateX(Mth.lerp(partial, turnO, turn));
        int light = getLightColor(partial);
        float u0 = sprite.getU(u), u1 = sprite.getU(u + part), v0 = sprite.getV(v), v1 = sprite.getV(v + part);
        Vector3f n = new Vector3f(), a = new Vector3f(), b = new Vector3f(), c = new Vector3f();
        for (int f = 0; f < 6; f++) {
            float s = f < 3 ? 1 : -1;
            n.set(f % 3 == 0 ? s : 0, f % 3 == 1 ? s : 0, f % 3 == 2 ? s : 0);
            a.set(f % 3 == 1 ? 1 : 0, f % 3 == 2 ? 1 : 0, f % 3 == 0 ? 1 : 0);
            n.cross(a, b);
            q.transform(n);
            q.transform(a);
            q.transform(b);
            // lit as the blocks are: from above, and less from the sides
            float lit = 0.6f * n.x * n.x + 0.8f * n.z * n.z + (n.y > 0 ? 1 : 0.5f) * n.y * n.y;
            for (int k = 0; k < 4; k++) {
                float i = k == 0 || k == 3 ? -1 : 1, j = k < 2 ? -1 : 1;
                c.set(n).fma(i, a).fma(j, b).mul(half);
                to.addVertex(px + c.x, py + c.y, pz + c.z).setUv(i < 0 ? u0 : u1, j < 0 ? v1 : v0).setColor(lit, lit, lit, 1).setLight(light);
            }
        }
    }

    @Override
    protected int getLightColor(float partial) {
        BlockPos p = BlockPos.containing(x, y + size * 0.6, z);
        return level.hasChunkAt(p) ? LevelRenderer.getLightColor(level, p) : 0;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.TERRAIN_SHEET;
    }

    // ------------------------------------------------------------------------------------------------ a wall that comes down

    /** Lumps thrown the way it was struck, dust that hangs after, and crumbs that go on falling. */
    public static void show(LabyrinthPayloads.Rubble r) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || r.blocks().isEmpty()) return;
        if (counted != level) { counted = level; alive = 0; }
        RandomSource rand = level.random;
        int n = r.blocks().size();
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean far = eye.distanceToSqr(r.at()) > 90 * 90;
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < n; i++) order.add(i);
        for (int k = n - 1; k > 0; k--) java.util.Collections.swap(order, k, rand.nextInt(k + 1));
        int lumps = Math.min(n, far ? 12 : 40), chips = far ? 0 : Math.min(n * 2, 46);
        for (int k = 0; k < lumps + chips; k++) {
            int i = order.get(k % n);
            BlockPos p = r.blocks().get(i);
            BlockState s = Block.stateById(r.states().get(i));
            Vec3 at = Vec3.atCenterOf(p).add((rand.nextFloat() - 0.5) * 0.4, -0.4, (rand.nextFloat() - 0.5) * 0.4);
            Vec3 out = Vec3.atCenterOf(p).subtract(r.at());
            out = out.lengthSqr() < 0.01 ? Vec3.ZERO : out.normalize();
            boolean chip = k >= lumps;
            // light ones fly, heavy ones mostly fall
            double force = chip ? 1.3 : 0.75;
            Vec3 speed = r.push().scale(force * (0.4 + 0.9 * rand.nextFloat())).add(out.scale(0.13 * force * rand.nextFloat()))
                    .add((rand.nextFloat() - 0.5) * 0.1, (chip ? 0.24 : 0.13) * rand.nextFloat() + 0.02, (rand.nextFloat() - 0.5) * 0.1);
            add(level, s, p, at, speed, chip ? 0.12f + 0.16f * rand.nextFloat() : 0.4f + 0.45f * rand.nextFloat());
        }
        int puffs = Math.clamp(3 + n / 2, 4, 20);
        for (int k = 0; k < puffs; k++) {
            int i = order.get(k % n);
            Vec3 at = Vec3.atCenterOf(r.blocks().get(i)), out = at.subtract(r.at()).multiply(1, 0.3, 1);
            out = out.lengthSqr() < 0.01 ? Vec3.ZERO : out.normalize().scale(0.05 + 0.16 * rand.nextFloat());
            Vec3 v = r.push().scale(0.2 + 0.5 * rand.nextFloat()).add(out).add(0, 0.015 + 0.05 * rand.nextFloat(), 0);
            float size = 1.5f + 1.3f * rand.nextFloat() + Math.min(1.4f, n * 0.04f);
            DustParticle.puff(level, Block.stateById(r.states().get(i)), at.x, at.y, at.z, v.x, v.y, v.z, size, 0.34f + 0.16f * rand.nextFloat(), 110 + Math.min(70, n * 3));
        }
        if (n >= 5 && !far) Minecraft.getInstance().particleEngine.add(new Crumbs(level, r));
    }

    /** What still comes loose from the edges of the hole for a few breaths. */
    private static final class Crumbs extends NoRenderParticle {
        private final List<BlockPos> edge;
        private final BlockState of;

        Crumbs(ClientLevel level, LabyrinthPayloads.Rubble r) {
            super(level, r.at().x, r.at().y, r.at().z);
            edge = r.blocks().stream().sorted(Comparator.comparingInt((BlockPos p) -> -p.getY())).limit(Math.max(3, r.blocks().size() / 3)).toList();
            of = Block.stateById(r.states().getFirst());
            lifetime = 50 + Math.min(50, r.blocks().size() * 2);
        }

        @Override
        public void tick() {
            if (age++ >= lifetime) { remove(); return; }
            // ever fewer
            if (random.nextFloat() > 0.34f * (1 - (float) age / lifetime)) return;
            BlockPos p = edge.get(random.nextInt(edge.size()));
            Vec3 at = new Vec3(p.getX() + random.nextFloat(), p.getY() + 0.6, p.getZ() + random.nextFloat());
            add(level, of, p, at, Vec3.ZERO, 0.08f + 0.16f * random.nextFloat());
            if (random.nextInt(3) == 0) DustParticle.puff(level, of, at.x, at.y, at.z, 0, -0.03, 0, 0.8f, 0.2f, 50);
        }
    }
}
