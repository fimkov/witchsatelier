package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.block.CloudBlock;
import com.fimkov.witchsatelier.block.CloudBlockEntity;
import com.fimkov.witchsatelier.item.RagItem;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.fimkov.witchsatelier.spell.CloudBed;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * What one cloud looks like: plump lobes laid over the columns it fills, a rim of rounder ones that rises about whoever
 * lies in the middle, the dents bodies press into it, each on a soft spring, and its light. Shaped anew when the server
 * says the cloud changed; drawn by {@link CloudRenderer}.
 */
public final class CloudLook implements CloudBlockEntity.Look {
    /** How far the drawn cloud stands over what holds bodies up: they sink in by as much. */
    static final float OVER = 0.21f;
    private static final int GLOW = 6;
    /** The faces without a curl, for the broad lobes it would stretch over. */
    private static final int[] PLAIN = {0, 2, 3};

    /** One lobe, from the heart's corner: an ellipsoid {@code r} wide and {@code h} high. */
    static final class Lobe {
        final float x, y, z, r, h, turn, phase, away;
        final int face;
        /** How uneven it is, so no lobe is a plain ball. */
        final float lump;
        int light;
        /** For each fineness, which of its patches can be seen at rest. */
        final long[][] seen = new long[CloudRenderer.FINE.length][];
        /** For each fineness, its corners from its middle, at unit size, turned and uneven. */
        final float[][] skin = new float[CloudRenderer.FINE.length][];

        Lobe(float x, float y, float z, float r, float h, float turn, float phase, float away, int face) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.r = r;
            this.h = h;
            this.turn = turn;
            this.phase = phase;
            this.away = away;
            this.face = face;
            this.lump = 0.05f + 0.03f * phase;
        }

        /** The unevenness at a corner of the unit ball. */
        float uneven(float ux, float uy, float uz) {
            float p = phase * 40;
            return 1 + lump * (Mth.sin(ux * 3.1f + p) + Mth.sin(uy * 2.7f + p * 1.7f) + Mth.sin(uz * 3.4f + p * 2.3f)) * 0.6f;
        }

        /** How deep (x, y, z) lies in this lobe: under 1 inside, 1 on its skin. */
        float depth(float px, float py, float pz) {
            float a = (px - x) / r, b = (py - y) / h, c = (pz - z) / r;
            return a * a + b * b + c * c;
        }
    }

    /** A hollow pressed by one body: round, or long for one lying down. Depth and speed run on a damped spring. */
    static final class Dent {
        final int who;
        float x, z, dirX = 1, dirZ, wide = 0.6f, along = 0.6f;
        float depth, was, speed, target;
        float lastY, fall;
        boolean on;

        Dent(int who) { this.who = who; }

        void spring() {
            was = depth;
            speed += (target - depth) * 0.13f - speed * 0.27f;
            depth += speed;
        }
    }

    private static final int MOST_DENTS = 10;

    final List<Lobe> lobes = new ArrayList<>();
    final List<Dent> dents = new ArrayList<>();
    /** The cloud's middle, its reach and its top, from the heart's corner. */
    float midX, midY, midZ, reach, top;
    /** Where a rag brushes it aside, and how far that has gone. */
    float brushX, brushZ, brush, brushWas;
    private int revision = -1, ticks;
    /** Changes with its shape or its light, so a mesh kept of it is made anew. */
    int stamp;

    static void init() {
        CloudBlockEntity.looks = be -> new CloudLook();
        CloudBlock.patted = CloudLook::pat;
        CloudMesh.init();
    }

    private static final List<Vec3> PATS = new ArrayList<>();

    private static void pat(Vec3 at) {
        PATS.add(at);
    }

    // ---- its shape -----------------------------------------------------------------------------------------------------

    /** How far (x, z) is from the nearest column the cloud does not fill, looking two blocks round. */
    private static float inside(CloudBlockEntity be, float x, float z) {
        int cx = Mth.floor(x), cz = Mth.floor(z);
        if (be.top(cx, cz) <= 0) return 0;
        float best = 2;
        for (int i = cx - 2; i <= cx + 2; i++) for (int k = cz - 2; k <= cz + 2; k++) {
            if (be.top(i, k) > 0) continue;
            float dx = Math.max(0, Math.max(i - x, x - i - 1)), dz = Math.max(0, Math.max(k - z, z - k - 1));
            best = Math.min(best, Mth.sqrt(dx * dx + dz * dz));
        }
        return best;
    }

    private void shape(CloudBlockEntity be) {
        lobes.clear();
        stamp++;
        RandomSource rnd = RandomSource.create(be.seed() ^ 0x7E71A);
        midX = (float) be.centre().x;
        midY = (float) be.centre().y;
        midZ = (float) be.centre().z;
        reach = be.radius();
        top = 0;
        float base = be.floor(), pillow = rnd.nextFloat() * Mth.TWO_PI;
        // the mattress: broad low lobes on a loose honeycomb
        float step = 0.86f + 0.045f * reach, loose = reach < 3 ? 0.28f : 0.4f, row = step * 0.866f;
        int n = Mth.ceil(reach / row) + 1;
        float ox = (rnd.nextFloat() - 0.5f) * step, oz = (rnd.nextFloat() - 0.5f) * row;
        for (int i = -n; i <= n; i++) for (int k = -n; k <= n; k++) {
            float x = midX + ox + (k + (i & 1) * 0.5f) * step + (rnd.nextFloat() - 0.5f) * step * loose;
            float z = midZ + oz + i * row + (rnd.nextFloat() - 0.5f) * step * loose;
            float turn = rnd.nextFloat(), size = 0.94f + rnd.nextFloat() * (0.2f + loose * 0.5f), lift = rnd.nextFloat() * 0.05f, phase = rnd.nextFloat();
            int face = PLAIN[rnd.nextInt(3)];
            float d = Mth.sqrt((x - midX) * (x - midX) + (z - midZ) * (z - midZ));
            float t = be.top(Mth.floor(x), Mth.floor(z));
            if (t <= 0 || d > reach - 0.25f) continue;
            // no column stands over its neighbour's lobe: near a step up, a lobe belongs to the lower one
            float r = step * 0.7f * size, h = 0.4f + 0.06f * size;
            // over grass and flowers it lies thicker, so no blade shows through
            if (be.getLevel() != null && grows(be, Mth.floor(x), Mth.floor(z))) { lift += 0.16f; h += 0.08f; }
            add(new Lobe(x, base + t + OVER - h + lift, z, r, h, turn, phase, d / reach, face));
        }
        // terraces of a tall cloud: rounder lobes along each step, so it heaps up rather than stands in stairs
        for (int s = 1; s <= 2; s++) {
            float at = reach - (s == 1 ? 1.15f : 2.05f), up = s == 1 ? 18 / 16f : 25 / 16f;
            if (reach < 3 || at < 0.7f) continue;
            int m = Math.max(5, Math.round(Mth.TWO_PI * at / 1.0f));
            for (int i = 0; i < m; i++) {
                float a = (i + (rnd.nextFloat() - 0.5f) * 0.45f) / m * Mth.TWO_PI + s, r = 0.5f + rnd.nextFloat() * 0.16f;
                float x = midX + Mth.cos(a) * at, z = midZ + Mth.sin(a) * at;
                int face = PLAIN[rnd.nextInt(3)];
                float phase = rnd.nextFloat(), turn = rnd.nextFloat();
                if (be.top(Mth.floor(x), Mth.floor(z)) < up - 0.6f) continue;
                add(new Lobe(x, base + up - 0.36f + rnd.nextFloat() * 0.08f, z, r, r * 0.88f, turn, phase, at / reach, face));
            }
        }
        // the rim: plump ones that rise about the middle, highest on the pillow's side
        int m = Math.max(7, Math.round(Mth.TWO_PI * (reach - 0.1f) / 0.74f));
        for (int i = 0; i < m; i++) {
            float a = (i + (rnd.nextFloat() - 0.5f) * 0.4f) / m * Mth.TWO_PI, soft = Math.max(0, Mth.cos(a - pillow));
            float r = 0.41f + rnd.nextFloat() * 0.13f + 0.1f * soft * soft, at = reach - 0.2f + (rnd.nextFloat() - 0.5f) * 0.14f;
            float h = r * (0.86f + rnd.nextFloat() * 0.1f), phase = rnd.nextFloat(), turn = rnd.nextFloat();
            int face = rnd.nextInt(4);
            rim(be, base, a, at, 0.05f + h + 0.03f * rnd.nextFloat(), r, h, turn, phase, face);
            // smaller ones heaped on it, outwards and up, so the edge is a cluster of curls
            for (int j = 0, k = 1 + rnd.nextInt(2); j < k; j++) {
                float side = (j == 0 ? 1 : -1) * (0.35f + 0.5f * rnd.nextFloat()) * r / reach, q = r * (0.42f + 0.22f * rnd.nextFloat());
                float rise = rnd.nextFloat();
                rim(be, base, a + side, at + r * (0.62f - 0.5f * rise), 0.05f + h * (0.75f + 1.0f * rise), q, q * 0.92f, rnd.nextFloat(), rnd.nextFloat(), rnd.nextInt(4));
            }
        }
        // and small puffs between them, low down
        int small = m * 2 / 3;
        for (int i = 0; i < small; i++) {
            float a = (i + rnd.nextFloat() * 0.8f) / small * Mth.TWO_PI, r = 0.2f + rnd.nextFloat() * 0.12f, h = r * 0.9f;
            float at = reach + 0.12f + rnd.nextFloat() * 0.08f, phase = rnd.nextFloat(), turn = rnd.nextFloat();
            int face = rnd.nextInt(4);
            rim(be, base, a, at, 0.03f + h, r, h, turn, phase, face);
        }
        light(be);
    }

    /** Whether a plant or the like stands under the cloud there. */
    private static boolean grows(CloudBlockEntity be, int x, int z) {
        var s = be.getLevel().getBlockState(be.getBlockPos().offset(x, be.floor(), z));
        return !s.isAir() && !(s.getBlock() instanceof CloudBlock);
    }

    private void rim(CloudBlockEntity be, float base, float a, float at, float y, float r, float h, float turn, float phase, int face) {
        float cos = Mth.cos(a), sin = Mth.sin(a);
        // beside a wall the rim gives way: it is kept only where the cloud goes on under it
        float ix = midX + cos * (reach - 0.55f), iz = midZ + sin * (reach - 0.55f);
        if (inside(be, ix, iz) <= 0) return;
        float x = midX + cos * at, z = midZ + sin * at;
        if (be.getLevel() != null && be.getLevel().getBlockState(be.getBlockPos().offset(Mth.floor(x), be.floor(), Mth.floor(z))).canOcclude()) return;
        add(new Lobe(x, base + y, z, r, h, turn, phase, 1, face));
    }

    private void add(Lobe l) {
        lobes.add(l);
        top = Math.max(top, l.y + l.h);
    }

    /**
     * Works out a lobe for one fineness, when it is first drawn so: where its corners are, and which patches lie deep in a
     * neighbour. Those are never drawn while the cloud rests.
     */
    void work(Lobe l, int f) {
        CloudRenderer.Ball b = CloudRenderer.FINE[f];
        int n = b.x.length;
        float[] skin = new float[n * 3];
        float cos = Mth.cos(l.turn * Mth.TWO_PI), sin = Mth.sin(l.turn * Mth.TWO_PI);
        for (int v = 0; v < n; v++) {
            float k = l.uneven(b.x[v], b.y[v], b.z[v]);
            skin[v * 3] = (b.x[v] * cos - b.z[v] * sin) * k;
            skin[v * 3 + 1] = b.y[v] * k;
            skin[v * 3 + 2] = (b.x[v] * sin + b.z[v] * cos) * k;
        }
        long[] hidden = new long[(b.quads() + 63) / 64];
        boolean[] in = new boolean[n];
        for (Lobe o : lobes) {
            if (o == l || Math.abs(o.y - l.y) > o.h + l.h || Math.abs(o.x - l.x) > o.r + l.r || Math.abs(o.z - l.z) > o.r + l.r) continue;
            boolean any = false;
            for (int v = 0; v < n; v++)
                any |= in[v] = o.depth(l.x + skin[v * 3] * l.r, l.y + skin[v * 3 + 1] * l.h, l.z + skin[v * 3 + 2] * l.r) < 0.7f;
            if (!any) continue;
            // each corner of a hidden patch lies well inside one and the same neighbour
            for (int q = 0; q < b.quads(); q++)
                if (in[b.corner(q, 0)] && in[b.corner(q, 1)] && in[b.corner(q, 2)] && in[b.corner(q, 3)]) hidden[q >> 6] |= 1L << (q & 63);
        }
        for (int i = 0; i < hidden.length; i++) hidden[i] = ~hidden[i];
        l.skin[f] = skin;
        l.seen[f] = hidden;
    }

    private void light(CloudBlockEntity be) {
        Level level = be.getLevel();
        if (level == null) return;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (Lobe l : lobes) {
            p.set(be.getBlockPos().getX() + Mth.floor(l.x), be.getBlockPos().getY() + Mth.floor(l.y + l.h * 0.8f), be.getBlockPos().getZ() + Mth.floor(l.z));
            int at = LevelRenderer.getLightColor(level, p);
            if (level.getBlockState(p).canOcclude()) at = LevelRenderer.getLightColor(level, be.getBlockPos());
            // it glows a little by itself, warmly, everywhere alike
            int was = l.light;
            l.light = LightTexture.pack(Math.max(GLOW, LightTexture.block(at)), LightTexture.sky(at));
            if (l.light != was) stamp++;
        }
    }

    // ---- its life ------------------------------------------------------------------------------------------------------

    @Override
    public void tick(CloudBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        Level level = be.getLevel();
        if (level == null || mc.player == null) return;
        if (revision != be.revision()) {
            revision = be.revision();
            shape(be);
        }
        ticks++;
        BlockPos o = be.getBlockPos();
        double away = mc.gameRenderer.getMainCamera().getPosition().distanceTo(new Vec3(o.getX() + midX, o.getY() + midY, o.getZ() + midZ)) - reach;
        if (away > 64) return;
        if ((ticks + (be.seed() & 7)) % 10 == 0) light(be);
        dent(be, level, o);
        brush(mc, o);
        if (away < 32) dust(be, level, o);
    }

    private void dent(CloudBlockEntity be, Level level, BlockPos o) {
        AABB box = new AABB(o.getX() + midX - reach - 0.3, o.getY() + midY - 0.2, o.getZ() + midZ - reach - 0.3,
                o.getX() + midX + reach + 0.3, o.getY() + top + 1.2, o.getZ() + midZ + reach + 0.3);
        for (Dent d : dents) { d.on = false; d.target = 0; }
        boolean whole = be.phase() == CloudBlockEntity.SWELLING;
        if (whole) for (Entity e : level.getEntities((Entity) null, box, e -> !e.isSpectator() && !e.noPhysics)) {
            Dent d = null;
            for (Dent k : dents) if (k.who == e.getId()) d = k;
            if (d == null) {
                if (dents.size() >= MOST_DENTS) continue;
                d = new Dent(e.getId());
                d.lastY = (float) e.getY();
                d.fall = (float) Math.max(0, -e.getDeltaMovement().y);
                dents.add(d);
            }
            boolean lying = e instanceof LivingEntity le && le.isSleeping();
            float x = (float) (e.getX() - o.getX()), y = (float) (e.getY() - o.getY()), z = (float) (e.getZ() - o.getZ());
            float held = midY + be.top(Mth.floor(x), Mth.floor(z));
            boolean touches = lying || y - held < 0.09f && y - held > -0.6f;
            float size = e.getBbWidth();
            if (touches) {
                d.on = true;
                d.x = x;
                d.z = z;
                d.dirX = 1;
                d.dirZ = 0;
                d.wide = d.along = 0.22f + size * 0.5f;
                d.target = Math.min(0.26f, 0.12f + 0.055f * size);
                if (lying) {
                    Direction to = ((LivingEntity) e).getBedOrientation();
                    if (to != null) {
                        // the head lies at the place slept in, the feet a body's length behind it
                        float len = Math.max(1.5f, e.getType().getHeight() * 0.85f) / 2;
                        d.dirX = to.getStepX();
                        d.dirZ = to.getStepZ();
                        d.x = x - d.dirX * (len - 0.35f);
                        d.z = z - d.dirZ * (len - 0.35f);
                        d.along = len + 0.12f;
                        d.wide = 0.16f + e.getType().getWidth() * 0.4f;
                        d.target = 0.1f;
                    }
                }
                if (d.fall > 0.16f) land(level, e, d, o);
                d.fall = 0;
            } else {
                d.fall = Math.max(0, d.lastY - (float) e.getY());
            }
            d.lastY = (float) e.getY();
        }
        for (Vec3 at : PATS) {
            if (!box.contains(at)) continue;
            Dent d = new Dent(-1 - ticks);
            d.x = (float) (at.x - o.getX());
            d.z = (float) (at.z - o.getZ());
            d.wide = d.along = 0.42f;
            d.speed = 0.07f;
            if (dents.size() < MOST_DENTS + 4) dents.add(d);
            level.addParticle(CloudBlock.puff(0.35f), at.x, at.y + 0.1, at.z, 0, 0.02, 0);
        }
        PATS.removeIf(box::contains);
        if (PATS.size() > 16) PATS.clear();
        for (Dent d : dents) d.spring();
        dents.removeIf(d -> !d.on && Math.abs(d.depth) < 0.003f && Math.abs(d.speed) < 0.003f && level.getEntity(d.who) == null
                || !d.on && Math.abs(d.depth) < 0.003f && Math.abs(d.speed) < 0.003f && d.fall == 0 && outside(level.getEntity(d.who), box));
    }

    private static boolean outside(Entity e, AABB box) {
        return e == null || !e.getBoundingBox().intersects(box);
    }

    /** Someone came down on it: the hollow takes the fall, and what lies loose puffs out round them. */
    private void land(Level level, Entity e, Dent d, BlockPos o) {
        float hard = Math.min(1, (d.fall - 0.1f) / 1.1f), size = Mth.clamp(e.getBbWidth(), 0.4f, 3);
        d.speed += 0.04f + 0.16f * hard;
        RandomSource rnd = level.random;
        int n = Math.round(2 + 9 * hard * Math.min(2, size));
        for (int i = 0; i < n; i++) {
            float a = (i + rnd.nextFloat() * 0.7f) / n * Mth.TWO_PI, r = size * 0.6f + 0.25f;
            double out = 0.03 + 0.07 * hard;
            level.addParticle(CloudBlock.puff(0.35f + 0.45f * hard * rnd.nextFloat()), o.getX() + d.x + Mth.cos(a) * r, e.getY() + 0.22, o.getZ() + d.z + Mth.sin(a) * r,
                    Mth.cos(a) * out, 0.02 + 0.05 * hard * rnd.nextFloat(), Mth.sin(a) * out);
        }
    }

    private void brush(Minecraft mc, BlockPos o) {
        brushWas = brush;
        float want = 0;
        if (mc.player.getMainHandItem().getItem() instanceof RagItem || mc.player.getOffhandItem().getItem() instanceof RagItem) {
            Vec3 eye = mc.player.getEyePosition(), look = mc.player.getLookAngle();
            double down = o.getY() + midY + 0.1 - eye.y;
            if (look.y < -0.05 && down < 0) {
                Vec3 at = eye.add(look.scale(down / look.y));
                float x = (float) (at.x - o.getX()), z = (float) (at.z - o.getZ());
                if (at.distanceTo(eye) < 7 && Math.hypot(x - midX, z - midZ) < reach + 0.6) {
                    want = 1;
                    float k = brush < 0.05f ? 1 : 0.35f;
                    brushX += (x - brushX) * k;
                    brushZ += (z - brushZ) * k;
                }
            }
        }
        brush += (want - brush) * 0.25f;
        if (brush < 0.004f) brush = 0;
    }

    private void dust(CloudBlockEntity be, Level level, BlockPos o) {
        RandomSource rnd = level.random;
        long age = level.getGameTime() - be.since();
        if (lobes.isEmpty()) return;
        boolean thin = be.phase() == CloudBlockEntity.THINNING;
        if (thin ? age < CloudBed.THIN_TICKS - 6 : age < 26) {
            // air gathers in while it swells, wisps go up while it thins
            int n = 1 + Math.round(reach * 0.4f);
            for (int i = 0; i < n; i++) {
                float a = rnd.nextFloat() * Mth.TWO_PI;
                if (thin) {
                    Lobe l = lobes.get(rnd.nextInt(lobes.size()));
                    level.addParticle(rnd.nextInt(3) == 0 ? CloudBlock.puff(0.4f + 0.4f * rnd.nextFloat()) : ModParticles.mote(CloudBlock.CREAM), o.getX() + l.x, o.getY() + l.y + l.h * 0.6f, o.getZ() + l.z,
                            (l.x - midX) * 0.008, 0.02 + 0.03 * rnd.nextFloat(), (l.z - midZ) * 0.008);
                } else {
                    float r = reach + 0.5f + rnd.nextFloat() * 0.7f;
                    level.addParticle(ModParticles.mote(CloudBlock.CREAM), o.getX() + midX + Mth.cos(a) * r, o.getY() + midY + 0.15 + rnd.nextFloat() * 0.7, o.getZ() + midZ + Mth.sin(a) * r,
                            -Mth.cos(a) * 0.07, 0.01, -Mth.sin(a) * 0.07);
                }
            }
            return;
        }
        if (rnd.nextFloat() < 0.012f * reach * reach / 4 + 0.02f) {
            Lobe l = lobes.get(rnd.nextInt(lobes.size()));
            level.addParticle(ModParticles.mote(CloudBlock.CREAM), o.getX() + l.x + (rnd.nextFloat() - 0.5) * l.r, o.getY() + l.y + l.h + 0.03, o.getZ() + l.z + (rnd.nextFloat() - 0.5) * l.r,
                    (rnd.nextFloat() - 0.5) * 0.01, 0.008 + rnd.nextFloat() * 0.01, (rnd.nextFloat() - 0.5) * 0.01);
        }
    }
}
