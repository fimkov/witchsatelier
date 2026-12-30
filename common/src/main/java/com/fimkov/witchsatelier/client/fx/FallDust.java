package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.fx.FallCity.Group;
import com.fimkov.witchsatelier.client.fx.FallCity.Kind;
import com.fimkov.witchsatelier.client.fx.FallCity.Piece;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * What flies about while the city falls, and what is heard of it: dust where the wave passes and where something strikes, crumbs of
 * stone from every break, and light standing in the holes of the vault. Known beforehand from how the pieces go, and no more of it
 * than the particle setting allows.
 */
final class FallDust {
    private static final ResourceLocation CLOUD = ResourceLocation.fromNamespaceAndPath(com.fimkov.witchsatelier.WitchsAtelier.MODID, "textures/fx/lift_cloud.png");

    private record Puff(float at, float life, float x, float y, float z, float vx, float vy, float vz, float size, float grow, float turn, float thick) {}

    private record Crumb(float at, float x, float y, float z, float vx, float vy, float vz, float size, float ax, float ay, float az, float spin, int look, boolean up) {}

    private record Beam(float at, float x, float y, float z, float wide, float strong) {}

    private record Heard(float at, SoundEvent what, float x, float y, float z, float volume, float pitch) {}

    private final FallCity city;
    private final List<Puff> puffs = new ArrayList<>();
    private final List<Crumb> crumbs = new ArrayList<>();
    private final List<Beam> beams = new ArrayList<>();
    private final List<Heard> heard = new ArrayList<>();
    private int told;
    private static final Block[] LOOKS = {Blocks.STONE, Blocks.CALCITE, Blocks.TUFF, Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.DEEPSLATE};

    FallDust(FallCity city) {
        this.city = city;
        RandomSource r = RandomSource.create(city.corner.asLong());
        float much = switch (Minecraft.getInstance().options.particles().get()) { case ALL -> 1; case DECREASED -> 0.45f; default -> 0.15f; };
        for (Group g : city.groups) if (g.lean != null) {
            float x = (g.x0 + g.x1 + 1) / 2f, z = (g.z0 + g.z1 + 1) / 2f, high = g.top - g.floor, wide = Math.max(g.x1 - g.x0, g.z1 - g.z0) + 1, strikes = FallMotion.when(g.lean, 0.62f);
            int n = Math.round((g.tower ? 5 + high / 6 : 2) * much + r.nextFloat() * 0.9f);
            for (int i = 0; i < n; i++) {
                // along where it comes down, and at its foot as it breaks loose
                float along = r.nextFloat() * high * 0.9f, out = 1.5f + 2.5f * r.nextFloat(), a = r.nextFloat() * Mth.TWO_PI;
                puffs.add(new Puff(strikes - 0.25f + 0.004f * along + 0.3f * r.nextFloat(), 3 + 2.5f * r.nextFloat(), x + g.lean.dx * along, g.floor + 0.5f, z + g.lean.dz * along,
                        Mth.cos(a) * out, 0.9f + 1.6f * r.nextFloat(), Mth.sin(a) * out, wide * (0.22f + 0.16f * r.nextFloat()), 1.5f + 1.5f * r.nextFloat(), r.nextFloat() * 6, 0.42f));
            }
            for (int i = 0; i < Math.round(2 * much + r.nextFloat() * 0.7f); i++)
                puffs.add(new Puff(g.lean.start + 0.4f * r.nextFloat(), 2.2f + r.nextFloat(), g.x0 + r.nextFloat() * (g.x1 - g.x0 + 1), g.floor + 0.4f, g.z0 + r.nextFloat() * (g.z1 - g.z0 + 1),
                        -g.lean.dx * 1.4f, 0.8f, -g.lean.dz * 1.4f, 1.2f + r.nextFloat(), 1.2f, r.nextFloat() * 6, 0.35f));
            for (int i = 0; i < Math.round((g.tower ? 14 : 2.6f) * much * r.nextFloat() * 1.6f); i++) {
                float y = g.floor + r.nextFloat() * high, at = g.lean.start + 0.4f + 1.8f * r.nextFloat();
                crumb(r, at, r.nextBoolean() ? g.x0 : g.x1, y, g.z0 + r.nextFloat() * (g.z1 - g.z0), g.lean.dx * 2, 1.5f, g.lean.dz * 2, r.nextFloat() < 0.35f);
            }
            if (g.tower) heard.add(new Heard(strikes, SoundEvents.GENERIC_EXPLODE.value(), x, g.floor, z, 5, 0.5f + 0.12f * r.nextFloat()));
            if (g.tower) heard.add(new Heard(g.lean.start + 0.2f, ModSounds.DRAGON_BREAKS.get(), x, g.floor, z, 3, 0.6f));
            else if (r.nextFloat() < 0.25f) heard.add(new Heard(strikes, ModSounds.DRAGON_BREAKS.get(), x, g.floor, z, 2.2f, 0.65f + 0.3f * r.nextFloat()));
        }
        for (Piece p : city.pieces) {
            if (p.kind == Kind.GROUND) for (int i = 0; i < Math.round(1.6f * much + r.nextFloat() * 0.6f); i++)
                puffs.add(new Puff(p.state.comes + 0.1f + 0.3f * r.nextFloat(), 1.8f + 1.5f * r.nextFloat(), Mth.lerp(r.nextFloat(), p.x0, p.x1), p.y1 + 0.3f, Mth.lerp(r.nextFloat(), p.z0, p.z1),
                        p.state.dx * 2.4f, 1.0f, p.state.dz * 2.4f, 1.1f + 1.3f * r.nextFloat(), 1.5f, r.nextFloat() * 6, 0.30f));
            if (p.kind == Kind.VAULT) {
                for (int i = 0; i < Math.round(3 * much * r.nextFloat() + 0.3f); i++) {
                    float x = Mth.lerp(r.nextFloat(), p.x0, p.x1), z = Mth.lerp(r.nextFloat(), p.z0, p.z1);
                    puffs.add(new Puff(p.state.comes + 0.3f + 0.6f * r.nextFloat(), 3.5f + 2 * r.nextFloat(), x, p.y0 + 1, z, 0, -2.4f, 0, 1.4f + 2 * r.nextFloat(), 1.4f, r.nextFloat() * 6, 0.26f));
                    crumb(r, p.state.comes + 0.35f + 1.2f * r.nextFloat(), x, p.y0, z, 0, 0, 0, r.nextFloat() < 0.25f);
                }
                if (p.a < 0.55f) beams.add(new Beam(p.state.breaks - 0.4f, p.x, p.y0 + 6, p.z, Math.min(11, p.reach * 0.55f), 0.5f + 0.5f * p.b));
            }
            if (p.kind == Kind.LOOSE && r.nextFloat() < much) crumb(r, p.state.breaks, p.x, p.y, p.z, p.state.dx * 2, 2, p.state.dz * 2, p.state.rises);
            if (p.kind == Kind.POST && p.part % 2 == 0) {
                float at = FallMotion.when(p.state.lean, 0.3f);
                for (int i = 0; i < 6 * much; i++) crumb(r, at + r.nextFloat(), p.x, p.y, p.z, (r.nextFloat() - 0.5f) * 5, 1, (r.nextFloat() - 0.5f) * 5, r.nextFloat() < 0.4f);
                heard.add(new Heard(at, SoundEvents.GENERIC_EXPLODE.value(), p.x, p.y, p.z, 5, 0.5f));
            }
        }
        Vec3 s = new Vec3(city.face.x(), city.face.y(), city.face.z());
        hear(0.02f, ModSounds.PAGE_TEAR.get(), s, 6, 0.5f);
        hear(0.1f, ModSounds.RING_IGNITE.get(), s, 6, 0.55f);
        hear(0.62f, SoundEvents.GLASS_BREAK, s, 6, 0.5f);
        hear(0.68f, SoundEvents.AMETHYST_CLUSTER_BREAK, s, 6, 0.5f);
        hear(FallMotion.FALL - 0.75f, ModSounds.DRAGON_BREAKS.get(), s, 6, 0.5f);
        hear(FallMotion.FALL, SoundEvents.LIGHTNING_BOLT_THUNDER, s, 8, 0.5f);
        hear(FallMotion.FALL + 0.1f, SoundEvents.GENERIC_EXPLODE.value(), s, 8, 0.5f);
        for (int i = 0; i < 9; i++) {
            float a = r.nextFloat() * Mth.TWO_PI, d = 30 + 110 * i / 9f;
            hear(FallMotion.comes(d), i % 3 == 1 ? SoundEvents.LIGHTNING_BOLT_THUNDER : SoundEvents.GENERIC_EXPLODE.value(), s.add(Mth.cos(a) * d, 20, Mth.sin(a) * d), 5, 0.5f + 0.1f * r.nextFloat());
        }
        heard.sort(Comparator.comparingDouble(Heard::at));
        puffs.sort(Comparator.comparingDouble(Puff::at));
    }

    private void hear(float at, SoundEvent what, Vec3 where, float volume, float pitch) {
        heard.add(new Heard(at, what, (float) where.x, (float) where.y, (float) where.z, volume, pitch));
    }

    private void crumb(RandomSource r, float at, float x, float y, float z, float vx, float vy, float vz, boolean up) {
        crumbs.add(new Crumb(at, x, y, z, vx + (r.nextFloat() - 0.5f) * 3, vy + r.nextFloat() * 2.5f, vz + (r.nextFloat() - 0.5f) * 3, 0.10f + 0.5f * r.nextFloat() * r.nextFloat(),
                r.nextFloat() - 0.5f, r.nextFloat() - 0.5f, r.nextFloat() - 0.5f, 0.6f + 2.2f * r.nextFloat(), r.nextInt(LOOKS.length), up));
    }

    void tick(float t, Player p) {
        for (; told < heard.size() && heard.get(told).at <= t; told++) {
            Heard h = heard.get(told);
            Vec3 at = new Vec3(city.corner.getX() + h.x, h.y, city.corner.getZ() + h.z);
            // what is far off comes to her from nearer by and duller: the whole city is one roar
            Vec3 off = at.subtract(p.getEyePosition());
            double far = off.length();
            if (far > 170 || t - h.at > 1) continue;
            if (far > 24) at = p.getEyePosition().add(off.scale(24 / far));
            LabyrinthFall.sound(h.what, at, h.volume * (float) Mth.clamp(1.1 - far / 190, 0.15, 1), h.pitch);
        }
    }

    // ------------------------------------------------------------------------------------------------ drawing

    void draw(RenderLevelStageEvent e, float t) {
        Vec3 eye = e.getCamera().getPosition();
        float ox = (float) (city.corner.getX() - eye.x), oy = (float) -eye.y, oz = (float) (city.corner.getZ() - eye.z);
        Matrix4f m = e.getModelViewMatrix();
        float open = LabyrinthFall.open(t), dark = LabyrinthFall.dark(t);
        crumbs(m, t, ox, oy, oz, open, dark);
        light(m, t, ox, oy, oz);
        Vector3f right = new Vector3f(1, 0, 0).rotate(e.getCamera().rotation()), up = new Vector3f(0, 1, 0).rotate(e.getCamera().rotation());
        FxGlState.depthTested(false);
        FxGlState.translucent();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShaderTexture(0, CLOUD);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Puff p : puffs) {
            float u = t - p.at;
            if (u < 0) break;
            if (u > p.life) continue;
            // thrown out fast, and soon only hanging
            float go = (1 - (float) Math.exp(-1.5f * u)) / 1.5f, k = u / p.life, size = p.size * (0.5f + p.grow * (1 - (float) Math.exp(-2.2f * u)));
            float x = p.x + ox + p.vx * go, y = p.y + oy + p.vy * go + size * 0.3f, z = p.z + oz + p.vz * go, far = Mth.sqrt(x * x + y * y + z * z);
            if (far > 210) continue;
            float a = p.thick * Math.min(1, u * 5) * (1 - k) * (1 - k * 0.4f) * Mth.clamp((far - 2) / (3 + size), 0, 1), haze = Mth.clamp((far - 40) / 190, 0, 1) * open;
            if (a < 0.01f) continue;
            float s = Mth.sin(p.turn + 0.12f * u), c = Mth.cos(p.turn + 0.12f * u);
            float red = Mth.lerp(haze, Mth.lerp(open, 0.20f, 0.93f), FallSky.HAZE[0]), green = Mth.lerp(haze, Mth.lerp(open, 0.21f, 0.83f), FallSky.HAZE[1]), blue = Mth.lerp(haze, Mth.lerp(open, 0.25f, 0.66f), FallSky.HAZE[2]);
            Vec3 side = new Vec3((right.x * c + up.x * s) * size, (right.y * c + up.y * s) * size, (right.z * c + up.z * s) * size), over = new Vec3((up.x * c - right.x * s) * size, (up.y * c - right.y * s) * size, (up.z * c - right.z * s) * size);
            FallSky.quad(b, m, new Vec3(x, y, z), side, over, red, green, blue, a);
        }
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        FxGlState.settle();
    }

    private static final float[][] FACES = {{0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};

    private void crumbs(Matrix4f m, float t, float ox, float oy, float oz, float open, float dark) {
        if (crumbs.isEmpty()) return;
        TextureAtlasSprite[] looks = new TextureAtlasSprite[LOOKS.length];
        for (int i = 0; i < looks.length; i++) looks[i] = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(LOOKS[i].defaultBlockState());
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Matrix4f turn = new Matrix4f();
        Vector3f q = new Vector3f(), n = new Vector3f();
        for (Crumb c : crumbs) {
            float u = t - c.at;
            if (u < 0 || u > 11) continue;
            float drag = (1 - (float) Math.exp(-0.5f * u)) / 0.5f, y = c.y + c.vy * drag + (c.up ? 0.9f * u * Math.min(u, 3.5f) : -4.6f * u * u);
            float x = c.x + ox + c.vx * drag, z = c.z + oz + c.vz * drag;
            y += oy;
            float far = Mth.sqrt(x * x + y * y + z * z);
            if (far > 150 || y + c.y < -260) continue;
            float size = c.size * Math.min(1, u * 8) * (1 - LabyrinthFall.up(u, 9, 11)), haze = Mth.clamp((far - 50) / 100, 0, 1) * open;
            turn.identity().rotate(c.spin * u, Math.max(Math.abs(c.ax), 0.1f), c.ay, c.az);
            TextureAtlasSprite s = looks[c.look];
            for (float[] f : FACES) {
                turn.transformDirection(n.set(f[0], f[1], f[2]));
                if (n.x * x + n.y * y + n.z * z > 0) continue;
                float lit = Mth.lerp(open, 0.30f * (1 - 0.6f * dark), 0.30f + 0.78f * Math.max(0, n.y) + 0.1f * Math.abs(n.x));
                float red = Mth.lerp(haze, lit, FallSky.HAZE[0]), green = Mth.lerp(haze, lit * 0.94f, FallSky.HAZE[1]), blue = Mth.lerp(haze, lit * Mth.lerp(open, 1.1f, 0.80f), FallSky.HAZE[2]);
                for (int k = 0; k < 4; k++) {
                    float p = k == 0 || k == 3 ? -1 : 1, r = k < 2 ? -1 : 1;
                    if (f[0] != 0) q.set(f[0], p, r); else if (f[1] != 0) q.set(p, f[1], r); else q.set(p, r, f[2]);
                    turn.transformPosition(q.mul(size / 2));
                    b.addVertex(m, x + q.x, y + q.y, z + q.z).setUv(s.getU(0.2f + 0.15f * (p + 1)), s.getV(0.2f + 0.15f * (r + 1))).setColor(Mth.clamp(red, 0, 1), Mth.clamp(green, 0, 1), Mth.clamp(blue, 0, 1), 1);
                }
            }
        }
        MeshData mesh = b.build();
        if (mesh == null) return;
        FxGlState.settle();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        BufferUploader.drawWithShader(mesh);
        FxGlState.settle();
    }

    /** Where a slab of the vault gives way the light stands in the hole like a pillar, and grows broader until it is everywhere. */
    private void light(Matrix4f m, float t, float ox, float oy, float oz) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < beams.size(); i++) {
            Beam s = beams.get(i);
            float u = t - s.at, a = LabyrinthFall.up(u, 0, 1.6f) * (1 - LabyrinthFall.up(t, 11.5f, 16)) * s.strong;
            if (a < 0.01f) continue;
            Vec3 top = new Vec3(s.x + ox + 14, s.y + oy + 34, s.z + oz + 9), foot = new Vec3(s.x + ox - 21, s.y + oy - 78, s.z + oz - 14);
            float wide = s.wide * (0.35f + 0.65f * LabyrinthFall.up(u, 0, 3));
            LabyrinthAir.beam(b, m, foot, top, wide * 1.25f, wide, 0.17f * a, 0);
        }
        MeshData mesh = b.build();
        if (mesh == null) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR);
        FxGlState.depthTested(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        BufferUploader.drawWithShader(mesh);
        FxGlState.settle();
    }
}
