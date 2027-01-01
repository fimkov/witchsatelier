package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.fx.WaterDragonSky;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.WaterDragonEntity;
import com.fimkov.witchsatelier.entity.WaterDragonPath;
import com.fimkov.witchsatelier.spell.WaterDragon;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the Water Dragon as the anime does: a long body of bright water with a net of white strands running back over it,
 * ragged with tongues of water at every edge and ending in drops. The body is skinned over its way through the air, the head
 * is solid. Where the sun of the opened sky falls on it the water glows gold; by night and in shade it is clear blue. Where it
 * struck, a wave and a thin sheet of water run out and drain away: they are only drawn, the world stays dry.
 */
public class WaterDragonRenderer extends EntityRenderer<WaterDragonEntity> {
    private static final int FRAMES = 8, FULL = LightTexture.FULL_BRIGHT;
    private static final RenderType WATER = RenderType.entityTranslucentCull(texture("water")), GOLD = RenderType.entityTranslucentCull(texture("gold")),
            TONGUE = RenderType.entityTranslucent(texture("tongue")), SHEET = RenderType.entityTranslucent(texture("sheet")),
            TONGUE_GOLD = RenderType.entityTranslucent(texture("tongue_gold")),
            DROP = RenderType.entityTranslucent(texture("drop")), DROP_GOLD = RenderType.entityTranslucent(texture("drop_gold")), HALO = RenderType.eyes(texture("halo"));
    private static final RenderType[] STRANDS = new RenderType[FRAMES], SHINE = new RenderType[FRAMES];
    private static final int TONGUES = 64, DROPS = 110, CREST = 34;
    /** How long its head is, and how long the whole of it for the head to be so, in blocks. */
    private static final float HEAD = 9, USUAL = 54;

    static {
        for (int i = 0; i < FRAMES; i++) {
            STRANDS[i] = RenderType.entityTranslucentCull(texture("strands_" + i));
            SHINE[i] = RenderType.eyes(texture("strands_" + i));
        }
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/water_dragon/" + name + ".png");
    }

    public WaterDragonRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public ResourceLocation getTextureLocation(WaterDragonEntity e) {
        return texture("water");
    }

    @Override
    public boolean shouldRender(WaterDragonEntity e, Frustum frustum, double x, double y, double z) {
        return true;
    }

    /** How much of the sun's gold there is: all by day, none by night; the vault of the labyrinth lets a good deal through. */
    public static float sun(ClientLevel level, float partial) {
        if (level.dimension() == LabyrinthDragonEntity.LABYRINTH) return 0.85f;
        return Mth.clamp(Mth.cos(level.getSunAngle(partial)) * 3 + 0.5f, 0, 1);
    }

    /** One ring of a skin: its middle, its half width and half height as ways, how solid it is and how golden. */
    private record Ring(Vector3f at, Vector3f wide, Vector3f high, float v, float solid, float gold) {}

    /** A skin over rings, with so many sides; {@code turns} is how often the texture goes round it. */
    private record Skin(List<Ring> rings, int sides, float turns) {}

    private record Tongue(Vector3f[] way, float wide, float solid, float gold) {}

    /** Everything of one dragon at one moment. */
    private final class Shape {
        final WaterDragonEntity e;
        final WaterDragonPath path;
        final Vec3 now;
        final Vector3f eye;
        final float t, head, size, sun, top;
        final List<Skin> skins = new ArrayList<>(), bone = new ArrayList<>();
        final List<Tongue> tongues = new ArrayList<>();

        Shape(WaterDragonEntity e, Vec3 now, Vector3f eye, float t, float sun) {
            this.e = e;
            this.now = now;
            this.eye = eye;
            this.t = t;
            this.sun = sun;
            path = e.path();
            size = (float) (path.length / USUAL);
            top = (float) path.top;
            head = (float) path.head(t);
        }

        /** Where the neck meets the head: the nose is what strikes. */
        float nape() { return head - HEAD * size; }

        /** The line of the body so far behind the nape, swaying as it swims; the sway is none at the head. */
        Vector3f line(float d) {
            float s = nape() - d, f = d / (float) path.length;
            Vec3 p = e.place(s, now).subtract(now), side = path.along(s).cross(path.up(s));
            float calm = 1 - ease((t - path.rear) / 12f) * 0.7f, much = calm * Math.min(1, d / 12) * size;
            float sway = Mth.sin(d * 0.17f - t * 0.13f) * 1.15f * much, lift = Mth.sin(d * 0.13f - t * 0.1f + 1) * 0.8f * much;
            // the tail winds into a coil
            float coil = ease((f - 0.62f) / 0.38f) * 2.9f * size, a = d * 0.42f - t * 0.06f;
            Vec3 up = path.up(s);
            return p.add(side.scale(sway + coil * Mth.cos(a))).add(up.scale(lift + coil * Mth.sin(a))).toVector3f();
        }

        float thick(float d) {
            float f = d / (float) path.length;
            return size * Mth.lerp(ease(d / 5), 1.5f, 1.32f + 1.25f * Mth.sin((float) Math.PI * (float) Math.pow(Mth.clamp(f, 0, 1), 0.62))) * (1 - 0.94f * ease((f - 0.55f) / 0.45f));
        }

        /** It gathers out of the clouds: a stretch of its way in which it is still mist. */
        float solid(float s) {
            return ease((s - 1) / 11);
        }

        float gold(float y, float face) {
            return sun * Mth.clamp(0.9f + 0.2f * face + 0.2f * Mth.clamp(y / Math.max(1, top), 0, 1), 0, 1);
        }

        void body() {
            float all = (float) path.length, step = 1.1f * size;
            List<Ring> rings = new ArrayList<>();
            Vector3f up = null;
            for (float d = -0.6f; d <= all; d += step) {
                float s = nape() - d;
                if (s < 0.5f) break;
                if (s > path.atStrike + 5) continue;
                Vector3f p = line(Math.max(0, d)), along = line(Math.max(0, d - 0.6f)).sub(line(Math.max(0, d) + 0.6f)).normalize();
                Vector3f back = path.up(s).toVector3f();
                up = back.sub(along.mul(back.dot(along), new Vector3f())).normalize();
                Vector3f side = along.cross(up, new Vector3f());
                // muscle runs back along it
                float r = thick(Math.max(0, d)) * (1 + 0.05f * Mth.sin(d * 0.9f + t * 0.35f)) * (1 + 1.5f * (1 - solid(s)));
                float a = solid(s);
                rings.add(new Ring(p, side.mul(r), up.mul(r, new Vector3f()).mul(0.94f), (d + t * 0.32f) / 4, a, 1));
                if (d >= 0) fringe(d, step, p, along, rings.getLast(), a);
            }
            if (rings.size() > 1) skins.add(new Skin(rings, 12, 3));
            limbs(all * 0.2f, 1);
            limbs(all * 0.5f, 0.85f);
        }

        /** Tongues along the back and here and there all round. */
        private void fringe(float d, float step, Vector3f p, Vector3f along, Ring r, float a) {
            float f = d / (float) path.length;
            int i = Math.round(d / step);
            float reach = size * (1 - 0.72f * f);
            Vector3f back = along.negate(new Vector3f());
            if (i % 2 == 0) for (int k = -1; k <= 1; k += 2) {
                float lean = k * (0.16f + 0.1f * hash(i, 3));
                streams(p, r, lean, back, (4.2f + 2 * hash(i, 4)) * reach, 1.5f * reach, a, i * 0.7f);
            }
            for (int k = 0; k < 2; k++) if (hash(i, 7 + k) < 0.8f)
                streams(p, r, (float) Math.PI * 2 * hash(i, 11 + k), back, (3 + 3.5f * hash(i, 17 + k)) * reach, (0.8f + 0.7f * hash(i, 23 + k)) * reach, a, i * 1.9f + k);
        }

        /** One tongue off a ring, {@code round} being the angle from the top of it: out, and then back with the stream. */
        private void streams(Vector3f p, Ring r, float round, Vector3f back, float length, float wide, float a, float phase) {
            Vector3f out = r.high.mul(Mth.cos(round), new Vector3f()).add(r.wide.mul(Mth.sin(round), new Vector3f()));
            Vector3f at = out.mul(0.82f, new Vector3f()).add(p);
            out.normalize();
            Vector3f across = out.cross(back, new Vector3f());
            int n = 4;
            Vector3f[] way = new Vector3f[n + 1];
            for (int i = 0; i <= n; i++) {
                way[i] = new Vector3f(at);
                float f = i / (float) n, flap = Mth.sin(t * 0.16f - f * 2.4f + phase) * 0.32f * f;
                at.add(new Vector3f(out).mul(0.72f * (1 - f) + 0.05f).add(new Vector3f(back).mul(0.45f + 0.6f * f)).add(new Vector3f(across).mul(flap)).mul(length / n));
            }
            tongues.add(new Tongue(way, wide, a, 1));
        }

        /** A pair of limbs that trail in the stream, each ending in three claws of water. */
        private void limbs(float d, float k) {
            float s = nape() - d;
            if (s < 6 || s > path.atStrike + 5) return;
            k *= size;
            Vector3f p = line(d), along = line(d - 0.6f).sub(line(d + 0.6f)).normalize(), up = path.up(s).toVector3f();
            up.sub(along.mul(up.dot(along), new Vector3f())).normalize();
            Vector3f side = along.cross(up, new Vector3f());
            float r = thick(d), a = solid(s);
            for (int m = -1; m <= 1; m += 2) {
                float swing = Mth.sin(t * 0.11f + m + d) * 0.5f;
                float[][] knee = {{0.6f * r, -0.5f * r, 0, 1.05f}, {r + 1.3f, -r - 0.5f, -0.6f, 0.9f}, {r + 2.3f, -r - 1.9f - swing, -2.5f, 0.66f}, {r + 2.2f, -r - 2.5f - swing * 1.6f, -5, 0.52f}, {r + 1.9f, -r - 3.1f - swing * 2, -6.6f, 0.62f}};
                List<Ring> rings = new ArrayList<>();
                Vector3f last = null;
                for (int i = 0; i < knee.length; i++) {
                    float[] q = knee[i];
                    Vector3f at = place(p, side, up, along, m * q[0] * (i == 0 ? 1 : k), q[1] * (i == 0 ? 1 : k), q[2] * k);
                    float[] n = knee[Math.min(knee.length - 1, i + 1)], b = knee[Math.max(0, i - 1)];
                    Vector3f to = new Vector3f(side).mul(m * (n[0] - b[0])).add(new Vector3f(up).mul(n[1] - b[1])).add(new Vector3f(along).mul(n[2] - b[2])).normalize();
                    rings.add(ring(at, to, along, q[3] * k, q[3] * k, (i * 2.2f + t * 0.3f) / 4, a));
                    last = at;
                }
                skins.add(new Skin(rings, 8, 1));
                for (int c = -1; c <= 1; c++) {
                    Vector3f[] way = new Vector3f[5];
                    for (int i = 0; i < 5; i++) {
                        float f = i / 4f;
                        way[i] = place(last, side, up, along, c * (0.35f + 1.3f * f) * k, (-1.1f * f - 1.6f * f * f) * k, (-2.6f * f + 0.9f * f * f) * k);
                    }
                    tongues.add(new Tongue(way, 1.15f * k, a, 1));
                }
            }
        }

        void head() {
            float s = nape(), a = ease((s + 5) / 9) * (1 - ease((s + 2 - (float) path.atStrike) / 4));
            if (a <= 0.01f) return;
            float k = size;
            Vector3f root = e.place(Math.max(0, s), now).subtract(now).toVector3f();
            Vector3f fore = e.place(Math.max(1, s + HEAD * size), now).subtract(now).toVector3f().sub(root);
            if (s + HEAD * size > path.atStrike) fore = path.along(path.atStrike - 1).toVector3f();
            fore.normalize();
            Vector3f up = path.up(Math.max(0, s + 2)).toVector3f();
            up.sub(fore.mul(up.dot(fore), new Vector3f())).normalize();
            // it looks about a little as it comes, and throws its head back before it strikes
            float back = ease((t - path.rear + 16) / 14f) * (1 - ease((t - path.rear - 2) / 8f)), nod = Mth.sin(t * 0.09f) * 0.07f + back * 0.42f;
            Vector3f f = new Vector3f(fore).mul(Mth.cos(nod)).add(new Vector3f(up).mul(Mth.sin(nod))), u = new Vector3f(up).mul(Mth.cos(nod)).sub(new Vector3f(fore).mul(Mth.sin(nod)));
            Vector3f r = f.cross(u, new Vector3f());
            float v = t * 0.3f / 4;

            float[][] skull = {{-2.4f, 0, 1.5f, 1.42f}, {-0.7f, 0.35f, 1.95f, 1.7f}, {1, 0.72f, 2.1f, 1.5f}, {2.4f, 0.85f, 1.75f, 1.16f}, {3.5f, 0.62f, 1.22f, 0.8f}, {5.3f, 0.5f, 1.02f, 0.6f},
                    {7.1f, 0.56f, 1.02f, 0.6f}, {8.2f, 0.7f, 0.86f, 0.6f}, {8.9f, 0.55f, 0.42f, 0.36f}, {9, 0.5f, 0.02f, 0.02f}};
            List<Ring> rings = new ArrayList<>();
            for (float[] q : skull) rings.add(new Ring(place(root, r, u, f, 0, q[1] * k, q[0] * k), new Vector3f(r).mul(q[2] * k), new Vector3f(u).mul(q[3] * k), -q[0] / 4 + v, a, 1));
            skins.add(new Skin(rings, 10, 2));

            // the jaw hangs on its joint
            float gape = gape();
            Vector3f jf = new Vector3f(f).mul(Mth.cos(gape)).sub(new Vector3f(u).mul(Mth.sin(gape))), ju = new Vector3f(u).mul(Mth.cos(gape)).add(new Vector3f(f).mul(Mth.sin(gape)));
            Vector3f joint = place(root, r, u, f, 0, -0.55f * k, 0.3f * k);
            float[][] jaw = {{-0.7f, 0.1f, 1.35f, 0.75f}, {1.1f, -0.2f, 1.42f, 0.66f}, {3, -0.3f, 1.06f, 0.46f}, {5, -0.26f, 0.9f, 0.38f}, {6.7f, -0.16f, 0.76f, 0.36f}, {7.6f, 0, 0.3f, 0.22f}, {7.7f, 0, 0.02f, 0.02f}};
            rings = new ArrayList<>();
            for (float[] q : jaw) rings.add(new Ring(place(joint, r, ju, jf, 0, q[1] * k, q[0] * k), new Vector3f(r).mul(q[2] * k), new Vector3f(ju).mul(q[3] * k), -q[0] / 4 + v, a, 1));
            skins.add(new Skin(rings, 10, 2));

            for (int m = -1; m <= 1; m += 2) {
                // teeth of white water
                for (int i = 0; i < 6; i++) {
                    float z = 3.1f + i * 0.98f, big = i == 4 ? 1.5f : i == 5 ? 1.05f : 0.85f;
                    spike(place(root, r, u, f, m * (i == 5 ? 0.62f : 0.9f) * k, 0.12f * k, z * k), new Vector3f(u).mul(-big * k).add(new Vector3f(f).mul(-0.18f * k)), r, f, 0.27f * k, a);
                    if (i < 5) spike(place(joint, r, ju, jf, m * (i == 4 ? 0.55f : 0.82f) * k, 0.05f * k, (2.7f + i * 0.98f) * k), new Vector3f(ju).mul((i == 4 ? 1.3f : 0.8f) * k), r, jf, 0.24f * k, a);
                }
                // horns, and smaller ones under them
                horn(root, r, u, f, k, a, new float[][]{{m * 1.05f, 1.75f, 0.7f, 0.62f}, {m * 1.5f, 2.8f, -1.3f, 0.52f}, {m * 2.05f, 3.35f, -3.5f, 0.4f}, {m * 2.35f, 3.4f, -5.6f, 0.26f}, {m * 2.25f, 3.95f, -7.5f, 0.03f}});
                horn(root, r, u, f, k, a, new float[][]{{m * 1.75f, 0.7f, -0.1f, 0.45f}, {m * 2.7f, 0.95f, -1.8f, 0.34f}, {m * 3.3f, 1.3f, -3.4f, 0.2f}, {m * 3.5f, 1.9f, -4.7f, 0.02f}});
                // brows over the eyes
                horn(root, r, u, f, k, a, new float[][]{{m * 0.95f, 1.15f, 4.3f, 0.12f}, {m * 1.45f, 1.72f, 3, 0.36f}, {m * 1.75f, 2, 1.6f, 0.4f}, {m * 1.95f, 2.5f, -0.1f, 0.03f}});
                eye(place(root, r, u, f, m * 1.56f * k, 1.18f * k, 2.75f * k), r, u, f, m, k, a);
                // whiskers stream from the nose
                Vector3f[] way = new Vector3f[7];
                for (int i = 0; i < way.length; i++) {
                    float g = i / 6f;
                    way[i] = place(root, r, u, f, m * (0.8f + 2.9f * Mth.sin(g * 1.9f) + 0.5f * g * Mth.sin(t * 0.14f - g * 3.2f)) * k, (0.55f - 1.9f * g + 0.8f * g * Mth.sin(t * 0.12f - g * 3.6f + m)) * k, (8 - 12.5f * g) * k);
                }
                tongues.add(new Tongue(way, 0.6f * k, a, 1));
            }
            // the mane, longer above than below
            for (int i = 0; i < 15; i++) {
                float round = (float) Math.PI * 2 * i / 15, high = 0.5f + 0.5f * Mth.cos(round);
                Ring q = new Ring(root, new Vector3f(r).mul(1.95f * k), new Vector3f(u).mul(1.75f * k), 0, a, 1);
                streams(place(root, r, u, f, 0, 0.2f * k, -1.2f * k), q, round, new Vector3f(f).negate(), (4 + 3.5f * high + hash(i, 41)) * k, 1.9f * k, a, i * 2.3f);
            }
        }

        /** Wide as it roars out of the clouds, half shut as it comes round, and wide again to swallow what it strikes. */
        private float gape() {
            float roar = ease((t - WaterDragonPath.OPEN - 6) / 14f) * (1 - ease((t - WaterDragonPath.OPEN - 46) / 22f)), strike = ease((t - path.rear + 8) / 16f);
            return 0.2f + 0.07f * Mth.sin(t * 0.1f) + 0.5f * roar + 0.72f * strike;
        }

        private void horn(Vector3f root, Vector3f r, Vector3f u, Vector3f f, float k, float a, float[][] way) {
            List<Ring> rings = new ArrayList<>();
            for (int i = 0; i < way.length; i++) {
                float[] n = way[Math.min(way.length - 1, i + 1)], b = way[Math.max(0, i - 1)], q = way[i];
                Vector3f to = new Vector3f(r).mul(n[0] - b[0]).add(new Vector3f(u).mul(n[1] - b[1])).add(new Vector3f(f).mul(n[2] - b[2])).normalize();
                rings.add(ring(place(root, r, u, f, q[0] * k, q[1] * k, q[2] * k), to, r, q[3] * k, q[3] * k, i * 0.45f + t * 0.06f, a));
            }
            skins.add(new Skin(rings, 6, 1));
        }

        private void spike(Vector3f at, Vector3f to, Vector3f r, Vector3f f, float wide, float a) {
            bone.add(new Skin(List.of(new Ring(at, new Vector3f(r).mul(wide), new Vector3f(f).mul(wide), 0, a, 1),
                    new Ring(new Vector3f(at).add(to), new Vector3f(r).mul(0.02f), new Vector3f(f).mul(0.02f), 0, a, 1)), 4, 0));
        }

        private void eye(Vector3f at, Vector3f r, Vector3f u, Vector3f f, int m, float k, float a) {
            Vector3f out = new Vector3f(r).mul(m).add(new Vector3f(f).mul(0.35f)).normalize(), along = new Vector3f(f).sub(new Vector3f(out).mul(f.dot(out))).normalize();
            List<Ring> rings = new ArrayList<>();
            float[][] q = {{-0.2f, 0.62f, 0.36f}, {0.16f, 0.5f, 0.28f}, {0.24f, 0.05f, 0.05f}};
            for (float[] w : q) rings.add(new Ring(new Vector3f(out).mul(w[0] * k).add(at), new Vector3f(along).mul(w[1] * k), new Vector3f(u).mul(w[2] * k), 0, a, 1));
            bone.add(new Skin(rings, 6, 0));
        }
    }

    private static Ring ring(Vector3f at, Vector3f to, Vector3f hint, float wide, float high, float v, float a) {
        Vector3f x = hint.sub(to.mul(hint.dot(to), new Vector3f()), new Vector3f());
        if (x.lengthSquared() < 1e-4f) x.set(0, 1, 0).sub(to.mul(to.y, new Vector3f()));
        x.normalize();
        return new Ring(at, new Vector3f(x).mul(wide), to.cross(x, new Vector3f()).mul(high), v, a, 1);
    }

    private static Vector3f place(Vector3f root, Vector3f r, Vector3f u, Vector3f f, float x, float y, float z) {
        return new Vector3f(root).add(r.x * x + u.x * y + f.x * z, r.y * x + u.y * y + f.y * z, r.z * x + u.z * y + f.z * z);
    }

    static float ease(float f) {
        f = Mth.clamp(f, 0, 1);
        return f * f * (3 - 2 * f);
    }

    static float hash(int a, int b) {
        int h = a * 0x27d4eb2d + b * 0x165667b1;
        h = (h ^ h >>> 15) * 0x85ebca6b;
        return ((h ^ h >>> 13) & 0xFFFF) / 65536f;
    }

    // ------------------------------------------------------------------------------------------------ drawn

    @Override
    public void render(WaterDragonEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        if (e.path() == null || PackDraws.shadow()) return;
        WaterDragonSky.seen(e, partial);
        Vec3 now = e.getPosition(partial), cam = entityRenderDispatcher.camera.getPosition();
        Vector3f eye = cam.subtract(now).toVector3f();
        ClientLevel level = (ClientLevel) e.level();
        float t = (float) e.age(partial), sun = sun(level, partial);
        PoseStack.Pose m = pose.last();
        WaterDragonSky.clouds(e, now, t, partial, m, buffers);
        Shape s = new Shape(e, now, eye, t, sun);
        if (t > WaterDragonPath.OPEN - 4 && s.nape() - s.path.length < s.path.atStrike + 5) {
            s.body();
            s.head();
            draw(s, m, buffers);
        }
        if (t >= s.path.strike) floods(s, m, buffers);
    }

    private void draw(Shape s, PoseStack.Pose m, MultiBufferSource buffers) {
        int frame = Math.floorMod((int) (s.t / 2.5f), FRAMES);
        if (s.sun < 0.99f) skins(s, s.skins, buffers.getBuffer(WATER), m, 0, 0);
        else skins(s, s.skins, buffers.getBuffer(WATER), m, 0, 1);
        if (s.sun > 0.01f) skins(s, s.skins, buffers.getBuffer(GOLD), m, 0, 2);
        skins(s, s.bone, buffers.getBuffer(TONGUE), m, 0, 3);
        skins(s, s.skins, buffers.getBuffer(STRANDS[frame]), m, 0.16f * s.size, 4);
        if (s.sun < 0.99f) spray(s, buffers, m, false);
        if (s.sun > 0.01f) {
            spray(s, buffers, m, true);
            // (a shader pack does not add light to light: it would paint these over the gold, dark)
            if (PackDraws.on()) return;
            skins(s, s.skins, buffers.getBuffer(SHINE[frame]), m, 0.2f * s.size, 5);
            halo(s, buffers.getBuffer(HALO), m);
        }
    }

    private void spray(Shape s, MultiBufferSource buffers, PoseStack.Pose m, boolean gold) {
        VertexConsumer out = buffers.getBuffer(gold ? TONGUE_GOLD : TONGUE);
        for (Tongue g : s.tongues) tongue(s, g, out, m, gold);
        drops(s, buffers.getBuffer(gold ? DROP_GOLD : DROP), m, gold);
    }

    /** The glow of the gold on the air all along it. */
    private void halo(Shape s, VertexConsumer out, PoseStack.Pose m) {
        for (float d = -HEAD * s.size * 0.6f; d < s.path.length * 0.95f; d += 2.4f * s.size) {
            float at = s.nape() - d, a = s.solid(at) * (1 - ease((at - (float) s.path.atStrike + 2) / 5));
            if (at < 0.5f || a <= 0.01f) continue;
            Vector3f p = s.line(Math.max(0, d));
            if (d < 0) p.add(s.path.along(at).scale(-d).toVector3f());
            float r = (s.thick(Math.max(0, d)) * 1.9f + 1.6f * s.size), g = a * s.gold(p.y, 1) * 0.2f;
            Vector3f to = new Vector3f(s.eye).sub(p), side = new Vector3f(to.z, 0, -to.x);
            // (no glow right before the eyes of one it passes through)
            g *= Mth.clamp((to.length() - r) / r, 0, 1);
            if (g <= 0.004f || side.lengthSquared() < 1e-4f) continue;
            side.normalize(r);
            Vector3f up = new Vector3f(to).cross(side).normalize(r);
            int c = argb(1, g, g * 0.72f, g * 0.2f);
            for (int k = 0; k < 4; k++) {
                int i = k == 1 || k == 2 ? 1 : -1, j = k >= 2 ? 1 : -1;
                out.addVertex(m, p.x + side.x * i + up.x * j, p.y + side.y * i + up.y * j, p.z + side.z * i + up.z * j).setColor(c).setUv((i + 1) / 2f, (j + 1) / 2f)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL).setNormal(m, 0, 1, 0);
            }
        }
    }

    /** {@code what}: the water, the same only where the gold over it lets it be seen, the gold, bone, the strands, their shine. */
    private void skins(Shape s, List<Skin> skins, VertexConsumer out, PoseStack.Pose m, float more, int what) {
        for (Skin k : skins) {
            int n = k.sides;
            float[][] was = null;
            for (Ring r : k.rings) {
                float[][] is = new float[n + 1][];
                float rw = r.wide.length(), rh = r.high.length(), ew = (rw + more) / Math.max(1e-4f, rw), eh = (rh + more) / Math.max(1e-4f, rh);
                if (rw < 0.05f) ew = eh = 1;
                for (int i = 0; i <= n; i++) {
                    float a = Mth.TWO_PI * i / n, c = Mth.cos(a), q = Mth.sin(a);
                    float nx = r.wide.x * c / rw + r.high.x * q / rh, ny = r.wide.y * c / rw + r.high.y * q / rh, nz = r.wide.z * c / rw + r.high.z * q / rh;
                    float l = Mth.sqrt(nx * nx + ny * ny + nz * nz);
                    if (l < 1e-5f) { nx = nz = 0; ny = l = 1; }
                    float x = r.at.x + r.wide.x * c * ew + r.high.x * q * eh, y = r.at.y + r.wide.y * c * ew + r.high.y * q * eh, z = r.at.z + r.wide.z * c * ew + r.high.z * q * eh;
                    is[i] = new float[]{x, y, z, nx / l, ny / l, nz / l, k.turns * i / n, r.v, r.solid, s.gold(y, ny / l)};
                }
                if (was != null && (r.solid > 0.004f || was[0][8] > 0.004f)) for (int i = 0; i < n; i++) {
                    // the near ring first, seen from without
                    corner(out, m, is[i], what);
                    corner(out, m, was[i], what);
                    corner(out, m, was[i + 1], what);
                    corner(out, m, is[i + 1], what);
                }
                was = is;
            }
        }
    }

    /** That light is a torch's in a shader pack, and would turn the water rosy: as far as it is not gold, its warmth is taken out. */
    private static int cool(int colour, float gold) {
        if (!PackDraws.on()) return colour;
        float r = Mth.lerp(gold, 0.42f, 1), g = Mth.lerp(gold, 0.74f, 1);
        return colour & 0xFF0000FF | (int) ((colour >> 16 & 255) * r) << 16 | (int) ((colour >> 8 & 255) * g) << 8;
    }

    /** The water's own light. A shader pack makes far less of it in the dark than the game does. */
    private static int lit(int block) {
        return LightTexture.pack(PackDraws.on() ? Math.max(block, 13) : block, 15);
    }

    private static void corner(VertexConsumer out, PoseStack.Pose m, float[] p, int what) {
        float gold = p[9], a = p[8], u = p[6], v = p[7];
        int colour, light = FULL;
        switch (what) {
            case 0, 1 -> {
                colour = argb(a * 0.84f, 1, 1, 1);
                light = lit(7 + (int) (8 * gold));
            }
            // where the sky's light does not reach the gold is deeper, never grey
            case 2 -> {
                float low = Mth.clamp(0.35f - p[4] * 0.65f, 0, 1);
                colour = argb(a * gold, 1, 1 - 0.16f * low, 1 - 0.4f * low);
            }
            case 3 -> {
                colour = argb(a, 1, 1, Mth.lerp(gold, 1, 0.86f));
                u = 0.5f / 16;
                v = 0.5f / 64;
            }
            case 4 -> {
                colour = argb(a * 0.96f, Mth.lerp(gold, 0.86f, 1), Mth.lerp(gold, 0.95f, 0.98f), Mth.lerp(gold, 1, 0.74f));
                light = lit(10 + (int) (5 * gold));
            }
            default -> {
                float g = a * gold * 0.34f;
                colour = argb(1, g, g * 0.8f, g * 0.38f);
            }
        }
        // (light itself has no dark side: the brighter the gold, the less the water is shaded)
        float ny = Mth.lerp(gold, p[4], 1), nx = p[3] * (1 - gold), nz = p[5] * (1 - gold);
        out.addVertex(m, p[0], p[1], p[2]).setColor(cool(colour, gold)).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m, nx, ny, nz);
    }

    private static int argb(float a, float r, float g, float b) {
        return (int) (Mth.clamp(a, 0, 1) * 255) << 24 | (int) (Mth.clamp(r, 0, 1) * 255) << 16 | (int) (Mth.clamp(g, 0, 1) * 255) << 8 | (int) (Mth.clamp(b, 0, 1) * 255);
    }

    private static void tongue(Shape s, Tongue g, VertexConsumer out, PoseStack.Pose m, boolean golden) {
        int n = g.way.length - 1;
        Vector3f side = new Vector3f();
        float[] was = null;
        for (int i = 0; i <= n; i++) {
            Vector3f p = g.way[i], a = g.way[Math.max(0, i - 1)], b = g.way[Math.min(n, i + 1)];
            b.sub(a, side).cross(s.eye.x - p.x, s.eye.y - p.y, s.eye.z - p.z);
            if (side.lengthSquared() > 1e-6f) side.normalize(g.wide * 0.5f);
            float gold = s.gold(p.y, 0.25f), v = i / (float) n;
            float[] is = {p.x - side.x, p.y - side.y, p.z - side.z, p.x + side.x, p.y + side.y, p.z + side.z, v, gold};
            if (was != null) {
                flat(out, m, was[0], was[1], was[2], 0, was[6], g.solid, was[7], golden);
                flat(out, m, was[3], was[4], was[5], 1, was[6], g.solid, was[7], golden);
                flat(out, m, is[3], is[4], is[5], 1, is[6], g.solid, is[7], golden);
                flat(out, m, is[0], is[1], is[2], 0, is[6], g.solid, is[7], golden);
            }
            was = is;
        }
    }

    /** Foam and tongues: near white, and over that, as far as the sun reaches, all gold. */
    private static void flat(VertexConsumer out, PoseStack.Pose m, float x, float y, float z, float u, float v, float a, float gold, boolean golden) {
        out.addVertex(m, x, y, z).setColor(golden ? argb(a * gold, 1, 1, 1) : cool(argb(a, 0.66f, 0.85f, 1), 0)).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(lit(9 + (int) (6 * gold))).setNormal(m, 0, 1, 0);
    }

    /** What tears off it and falls behind. */
    private void drops(Shape s, VertexConsumer out, PoseStack.Pose m, boolean golden) {
        for (int i = 0; i < DROPS; i++) {
            float turn = (s.t * (0.022f + 0.012f * hash(i, 61)) + hash(i, 62)) % 1, d = hash(i, 63) * (float) s.path.length * 0.92f + 6 * turn, at = s.nape() - d;
            if (at < 4 || at > s.path.atStrike + 2) continue;
            float round = Mth.TWO_PI * hash(i, 64), r = s.thick(d) + (0.4f + 2.6f * hash(i, 65)) * turn * s.size;
            Vec3 up = s.path.up(at), side = s.path.along(at).cross(up);
            Vector3f p = s.line(d).add(side.scale(Math.sin(round) * r).add(up.scale(Math.cos(round) * r)).toVector3f());
            p.y -= 7 * turn * turn;
            dot(out, m, p, s.eye, (0.14f + 0.22f * hash(i, 66)) * s.size * Mth.sin((float) Math.PI * Math.min(1, turn * 1.02f + 0.06f)), 2.3f, s.solid(at), s.gold(p.y, 0), golden);
        }
    }

    /** A drop turned to the eye, drawn out to a point behind as it falls. */
    private static void dot(VertexConsumer out, PoseStack.Pose m, Vector3f p, Vector3f eye, float r, float tall, float a, float gold, boolean golden) {
        if (r <= 0.01f) return;
        Vector3f to = new Vector3f(eye).sub(p), side = new Vector3f(to.z, 0, -to.x);
        if (side.lengthSquared() < 1e-4f) return;
        side.normalize(r);
        Vector3f up = new Vector3f(to).cross(side).normalize(r * tall);
        if (up.y < 0) up.negate();
        flat(out, m, p.x - side.x - up.x, p.y - side.y - up.y, p.z - side.z - up.z, 0, 0, a, gold, golden);
        flat(out, m, p.x + side.x - up.x, p.y + side.y - up.y, p.z + side.z - up.z, 1, 0, a, gold, golden);
        flat(out, m, p.x + side.x + up.x, p.y + side.y + up.y, p.z + side.z + up.z, 1, 1, a, gold, golden);
        flat(out, m, p.x - side.x + up.x, p.y - side.y + up.y, p.z - side.z + up.z, 0, 1, a, gold, golden);
    }

    // ------------------------------------------------------------------------------------------------ the flood

    private static final int WIDE = 14;

    /** The ground round the place, one height for each block, as it was when the wave came. */
    private static float[] floor(WaterDragonEntity e) {
        if (e.look instanceof float[] f) return f;
        float[] f = new float[(2 * WIDE + 1) * (2 * WIDE + 1)];
        Vec3 at = e.position();
        for (int x = -WIDE; x <= WIDE; x++) for (int z = -WIDE; z <= WIDE; z++) {
            Vec3 under = WaterDragon.ground(e.level(), new Vec3(Mth.floor(at.x) + x + 0.5, at.y + 3.5, Mth.floor(at.z) + z + 0.5), 8);
            f[(x + WIDE) * (2 * WIDE + 1) + z + WIDE] = under == null || under.y > at.y + 3.4 ? Float.NaN : (float) (under.y - at.y);
        }
        e.look = f;
        return f;
    }

    /** The crown where it went in, the wave that runs out, and the sheet of water behind it that drains away. */
    private void floods(Shape s, PoseStack.Pose m, MultiBufferSource buffers) {
        float since = s.t - s.path.strike, front = (float) WaterDragon.front(since), dry = ease((since - 26) / 62f);
        float gold = s.sun * 0.55f;
        if (dry < 1) {
            VertexConsumer out = buffers.getBuffer(SHEET);
            float[] floor = floor(s.e);
            Vec3 at = s.e.position();
            float ox = (float) (Mth.floor(at.x) - at.x), oz = (float) (Mth.floor(at.z) - at.z), run = since * 0.05f;
            for (int x = -WIDE; x <= WIDE; x++) for (int z = -WIDE; z <= WIDE; z++) {
                float y = floor[(x + WIDE) * (2 * WIDE + 1) + z + WIDE], d = Mth.sqrt((x + ox + 0.5f) * (x + ox + 0.5f) + (z + oz + 0.5f) * (z + oz + 0.5f));
                // it drains from its rim inwards, unevenly
                float in = Mth.clamp((front - d) * 0.8f, 0, 1) * Mth.clamp((1 - dry) * 1.5f - d / 24 - hash(x + 40, z + 90) * 0.25f, 0, 1);
                if (Float.isNaN(y) || in <= 0.01f) continue;
                y += 0.07f;
                int c = argb(in * 0.8f, Mth.lerp(gold, 0.45f, 1), Mth.lerp(gold, 0.68f, 0.85f), Mth.lerp(gold, 0.98f, 0.5f));
                for (int k = 0; k < 4; k++) {
                    int i = k == 1 || k == 2 ? 1 : 0, j = k >= 2 ? 1 : 0;
                    out.addVertex(m, x + ox + i, y, z + oz + j).setColor(c).setUv((x + i) / 4f + run * 0.3f, (z + j) / 4f + run * 0.2f).setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(lit(7)).setNormal(m, 0, 1, 0);
                }
            }
            crest(s, m, buffers.getBuffer(SHEET), floor, ox, oz, front, since, gold);
        }
        if (s.sun < 0.99f) crown(s, m, buffers.getBuffer(TONGUE), since, false);
        if (s.sun > 0.01f) crown(s, m, buffers.getBuffer(TONGUE_GOLD), since, true);
    }

    private static float height(float[] floor, float ox, float oz, float x, float z) {
        int i = Mth.floor(x - ox) + WIDE, j = Mth.floor(z - oz) + WIDE, n = 2 * WIDE + 1;
        return i < 0 || j < 0 || i >= n || j >= n ? Float.NaN : floor[i * n + j];
    }

    /** The wave itself: a wall of water that leans out, lower the farther it has come. */
    private static void crest(Shape s, PoseStack.Pose m, VertexConsumer out, float[] floor, float ox, float oz, float front, float since, float gold) {
        float life = 1 - ease((since - 15) / 15f), tall = (0.5f + 2.5f * Mth.sin((float) Math.PI * Math.min(1, 0.18f + since / 34f))) * life;
        if (tall < 0.05f) return;
        int n = 64;
        float[][] shape = {{-3.1f, 0.04f}, {-1.7f, 0.42f}, {-0.6f, 0.86f}, {0.12f, 1}, {0.5f, 0.84f}, {0.3f, 0.45f}, {0.15f, 0}};
        float[] ground = new float[n + 1];
        float last = 0;
        for (int i = 0; i <= n; i++) {
            float a = Mth.TWO_PI * i / n, y = height(floor, ox, oz, Mth.cos(a) * front, Mth.sin(a) * front);
            if (!Float.isNaN(y)) last = y;
            ground[i] = last;
        }
        for (int i = 0; i < n; i++) for (int k = 0; k + 1 < shape.length; k++) for (int c = 0; c < 4; c++) {
            int side = c == 1 || c == 2 ? 1 : 0, row = k + (c >= 2 ? 1 : 0), at = (i + side) % n;
            float a = Mth.TWO_PI * at / n, high = tall * (0.82f + 0.3f * Mth.sin(at * 1.15f + since * 0.2f) * Mth.sin(at * 0.39f + 2));
            float ground0 = (ground[at] + ground[(at + 1) % n] + ground[(at + n - 1) % n]) / 3, r = Math.max(0.1f, front + shape[row][0] * (0.5f + 0.5f * life));
            out.addVertex(m, Mth.cos(a) * r, ground0 + shape[row][1] * high, Mth.sin(a) * r)
                    .setColor(argb(life * (row == 0 ? 0 : 0.95f), Mth.lerp(gold, 0.55f, 1), Mth.lerp(gold, 0.78f, 0.9f), Mth.lerp(gold, 1, 0.55f)))
                    .setUv((i + side) / 4f, row * 0.22f - since * 0.03f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(lit(8)).setNormal(m, 0, 1, 0);
        }
    }

    /** Tongues thrown up where its head went in: up, over and down again. */
    private static void crown(Shape s, PoseStack.Pose m, VertexConsumer out, float since, boolean golden) {
        for (int i = 0; i < 40; i++) {
            float late = 14 * hash(i, 71), t = since - late, whole = 22 + 12 * hash(i, 72);
            if (t <= 0 || t >= whole) continue;
            float a = Mth.TWO_PI * (i + hash(i, 73)) / 40, far = 0.1f + 0.17f * hash(i, 74), up = 0.44f + 0.42f * hash(i, 75), pull = 2 * up / whole;
            Vector3f[] way = new Vector3f[5];
            // its root lags behind its tip
            for (int k = 0; k < 5; k++) {
                float q = Math.max(0, t - 7 * (1 - k / 4f)), r = 1.2f + far * q;
                way[k] = new Vector3f(Mth.cos(a) * r, Math.max(-0.5f, up * q - pull * q * q / 2), Mth.sin(a) * r);
            }
            Tongue g = new Tongue(way, 1.5f * s.size * (0.7f + 0.6f * hash(i, 76)), Math.min(1, (whole - t) / 7), 1);
            tongue(s, g, out, m, golden);
        }
    }
}
