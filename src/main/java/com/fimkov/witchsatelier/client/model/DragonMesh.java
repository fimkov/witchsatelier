package com.fimkov.witchsatelier.client.model;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static com.fimkov.witchsatelier.client.model.DragonShape.*;

/**
 * Turns the bones of a {@link DragonMotion} into faces: the boxes, and the membranes stretched between whatever bones hold
 * them, so they follow every pose without tearing. One lives in the renderer and keeps its arrays.
 */
public final class DragonMesh {
    private static final int ALONG = 8, ACROSS = 4;
    private static final float WING_X = 4 / 8f, WING_Z = 1;
    /** Where the last sheet of the wing holds to the flank: bone, out, up, forward. */
    private static final float[][] FLANKS = {{CHEST, 0.92f, 0.80f, -0.15f}, {CHEST, 1.05f, 0.45f, -1.4f}, {WAIST + 1, 0.80f, 0.35f, 0.2f}, {WAIST, 0.82f, 0.35f, -0.1f}, {HIPS, 0.90f, 0.42f, 0.4f}};

    private static final float SHINE = 0.62f;

    private final float[] r = new float[BONES * 12];
    private final float[] corner = new float[24], normal = new float[9], cut = new float[(NECKS + TAILS + 2) * 12];
    private final Vector3f p = new Vector3f();

    // a membrane's edges and grid
    private final float[] edgeA = new float[(ALONG + 1) * 3], edgeB = new float[(ALONG + 1) * 3], grid = new float[(ALONG + 1) * (ACROSS + 1) * 3], uv = new float[(ALONG + 1) * (ACROSS + 1) * 2];
    private final float[] flatA = new float[(ALONG + 1) * 2], flatB = new float[(ALONG + 1) * 2];

    private VertexConsumer out;
    private int overlay, color;

    /** Six faces of a box: the corner their texels start from, then the ends of the first row, the first column, and the far corner. */
    private static final int[][] FACES = {
            // left +x, right -x, up +y, down -y, fore +z, back -z: top left, bottom left, bottom right, top right as seen from outside
            {7, 5, 1, 3}, {2, 0, 4, 6}, {2, 6, 7, 3}, {4, 0, 1, 5}, {6, 4, 5, 7}, {3, 1, 0, 2}};

    /** Where a face lies on its box's texture: left, top, width, height. */
    public static void rect(Box b, int face, int[] o) {
        switch (face) {
            case 0 -> set(o, b.d + b.w, b.d, b.d, b.h);
            case 1 -> set(o, 0, b.d, b.d, b.h);
            case 2 -> set(o, b.d, 0, b.w, b.d);
            case 3 -> set(o, b.d + b.w, 0, b.w, b.d);
            case 4 -> set(o, b.d, b.d, b.w, b.h);
            default -> set(o, 2 * b.d + b.w, b.d, b.w, b.h);
        }
        o[0] += b.u;
        o[1] += b.v;
    }

    private static void set(int[] o, int a, int b, int c, int d) {
        o[0] = a;
        o[1] = b;
        o[2] = c;
        o[3] = d;
    }

    public static int corner(int face, int i) {
        return FACES[face][i];
    }

    private static final int[] EYES = java.util.stream.IntStream.range(0, BOXES.length).filter(i -> BOXES[i].name.equals("eye")).toArray();
    private static final float[] UV = new float[BOXES.length * 24];

    static {
        int[] o = new int[4];
        for (int i = 0; i < BOXES.length; i++) for (int f = 0; f < 6; f++) {
            rect(BOXES[i], f, o);
            int k = i * 24 + f * 4;
            UV[k] = o[0] / (float) TEX;
            UV[k + 1] = o[1] / (float) TEX;
            UV[k + 2] = (o[0] + o[2]) / (float) TEX;
            UV[k + 3] = (o[1] + o[3]) / (float) TEX;
        }
    }

    /** Draws it all but the glow of its eyes; {@code light} holds one packed light for every bone. */
    public void draw(DragonMotion m, Matrix4f pose, VertexConsumer to, int[] light, int overlay, int color) {
        out = to;
        this.overlay = overlay;
        this.color = color;
        carry(m, pose);
        joints(NECK, NECKS, 0);
        joints(TAIL, TAILS, NECKS + 1);
        for (int i = 0; i < BOXES.length; i++) {
            Box b = BOXES[i];
            if (b.mitred) mitred(b, i * 24, light[b.bone]);
            else box(b, i * 24, light[b.bone]);
        }
        wing(m, 0, light);
        wing(m, 1, light);
        frill(light[HEAD]);
        web(light[HEAD]);
        fork(light[SPINE]);
        out = null;
    }

    /** The bones in the pose's own space. */
    private void carry(DragonMotion m, Matrix4f pose) {
        float[] s = m.bones;
        for (int i = 0; i < BONES; i++) {
            int o = i * 12;
            for (int c = 0; c < 4; c++) {
                p.set(s[o + c * 3], s[o + c * 3 + 1], s[o + c * 3 + 2]);
                if (c < 3) pose.transformDirection(p);
                else pose.transformPosition(p);
                r[o + c * 3] = p.x;
                r[o + c * 3 + 1] = p.y;
                r[o + c * 3 + 2] = p.z;
            }
        }
    }

    /** The cuts between the pieces of a chain: at each joint halfway between its two pieces' directions, wide enough that neither gets thinner there. */
    private void joints(int first, int n, int at) {
        for (int i = 0; i <= n; i++) {
            int a = (first + Math.max(i - 1, 0)) * 12, b = (i < n ? first + i : first == NECK ? HEAD : first + n - 1) * 12, o = (at + i) * 12;
            for (int c = 0; c < 2; c++) {
                float x = (r[a + c * 3] + r[b + c * 3]) / 2, y = (r[a + c * 3 + 1] + r[b + c * 3 + 1]) / 2, z = (r[a + c * 3 + 2] + r[b + c * 3 + 2]) / 2;
                float own = r[b + c * 3] * r[b + c * 3] + r[b + c * 3 + 1] * r[b + c * 3 + 1] + r[b + c * 3 + 2] * r[b + c * 3 + 2], k = Math.min(1.5f, own / Math.max(1e-4f, x * x + y * y + z * z));
                cut[o + c * 3] = x * k;
                cut[o + c * 3 + 1] = y * k;
                cut[o + c * 3 + 2] = z * k;
            }
            // the two ends reach a little into what they grow from
            float in = i == 0 ? -0.15f : i < n ? 0 : first == NECK ? 0.05f : TAIL_L + 0.05f;
            for (int q = 0; q < 3; q++) cut[o + 9 + q] = r[b + 9 + q] + r[b + 6 + q] * in;
        }
    }

    private void mitred(Box b, int uvAt, int light) {
        float[] c = b.corner, q = corner;
        int near = (b.bone < TAIL ? b.bone - NECK : b.bone - TAIL + NECKS + 1) * 12;
        for (int i = 0; i < 8; i++) {
            int o = i < 4 ? near : near + 12;
            float x = c[i * 3], y = c[i * 3 + 1];
            for (int k = 0; k < 3; k++) q[i * 3 + k] = cut[o + k] * x + cut[o + 3 + k] * y + cut[o + 9 + k];
        }
        for (int f = 0; f < 6; f++) {
            int[] at = FACES[f];
            int v0 = at[0] * 3, v1 = at[1] * 3, v2 = at[2] * 3, v3 = at[3] * 3, k = uvAt + f * 4;
            float ux = q[v2] - q[v0], uy = q[v2 + 1] - q[v0 + 1], uz = q[v2 + 2] - q[v0 + 2], vx = q[v3] - q[v1], vy = q[v3 + 1] - q[v1 + 1], vz = q[v3 + 2] - q[v1 + 2];
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = 1 / Math.max(1e-5f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
            for (int i = 0; i < 4; i++) {
                int v = at[i] * 3;
                out.addVertex(q[v], q[v + 1], q[v + 2], color, i < 2 ? UV[k] : UV[k + 2], i == 0 || i == 3 ? UV[k + 1] : UV[k + 3], overlay, light, nx * l, ny * l, nz * l);
            }
        }
    }

    private void box(Box b, int uvAt, int light) {
        int o = b.bone * 12;
        float[] r = this.r, c = b.corner, q = corner, n = normal;
        for (int i = 0; i < 24; i += 3) {
            float x = c[i], y = c[i + 1], z = c[i + 2];
            q[i] = r[o] * x + r[o + 3] * y + r[o + 6] * z + r[o + 9];
            q[i + 1] = r[o + 1] * x + r[o + 4] * y + r[o + 7] * z + r[o + 10];
            q[i + 2] = r[o + 2] * x + r[o + 5] * y + r[o + 8] * z + r[o + 11];
        }
        for (int i = 0; i < 9; i += 3) {
            float x = b.axis[i], y = b.axis[i + 1], z = b.axis[i + 2];
            n[i] = r[o] * x + r[o + 3] * y + r[o + 6] * z;
            n[i + 1] = r[o + 1] * x + r[o + 4] * y + r[o + 7] * z;
            n[i + 2] = r[o + 2] * x + r[o + 5] * y + r[o + 8] * z;
        }
        for (int f = 0; f < 6; f++) {
            int a = (f >> 1) * 3;
            float s = (f & 1) == 0 ? 1 : -1, nx = n[a] * s, ny = n[a + 1] * s, nz = n[a + 2] * s;
            int k = uvAt + f * 4;
            float u0 = UV[k], v0 = UV[k + 1], u1 = UV[k + 2], v1 = UV[k + 3];
            for (int j = 0; j < 4; j++) {
                // a mirrored box is walked round the other way
                int i = b.mirror ? 3 - j : j, v = FACES[f][i] * 3;
                out.addVertex(q[v], q[v + 1], q[v + 2], color, i < 2 ? u0 : u1, i == 0 || i == 3 ? v0 : v1, overlay, light, nx, ny, nz);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ membranes

    private void point(int bone, float x, float y, float z, float[] to, int i) {
        int o = bone * 12;
        to[i * 3] = r[o] * x + r[o + 3] * y + r[o + 6] * z + r[o + 9];
        to[i * 3 + 1] = r[o + 1] * x + r[o + 4] * y + r[o + 7] * z + r[o + 10];
        to[i * 3 + 2] = r[o + 2] * x + r[o + 5] * y + r[o + 8] * z + r[o + 11];
    }

    /** A finger from the wrist to its tip, four steps to each of its bones, in space and laid flat. */
    private void finger(int w, int f, float[] edge, float[] flat) {
        int bone = WING + w * WING_BONES + 3 + f * 2;
        float[] d = FLAT[2 + f];
        float x = WRIST_X, z = WRIST_Z;
        for (int i = 0; i <= ALONG; i++) {
            boolean outer = i > ALONG / 2;
            float k = (outer ? i - ALONG / 2 : i) / (ALONG / 2f) * (outer ? FINGER_B[f] : FINGER_A[f]);
            point(outer ? bone + 1 : bone, 0, 0, k, edge, i);
            flat[i * 2] = outer ? x + d[0] * FINGER_A[f] + d[2] * k : x + d[0] * k;
            flat[i * 2 + 1] = outer ? z + d[1] * FINGER_A[f] + d[3] * k : z + d[1] * k;
        }
    }

    private static final float ELBOW_X = FLAT[0][0] * WING_ARM, ELBOW_Z = FLAT[0][1] * WING_ARM, WRIST_X = ELBOW_X + FLAT[1][0] * WING_FORE, WRIST_Z = ELBOW_Z + FLAT[1][1] * WING_FORE;
    private final float[] mid = new float[(ALONG + 1) * 3], midFlat = new float[(ALONG + 1) * 2], flank = new float[(ALONG + 1) * 3], flankFlat = new float[(ALONG + 1) * 2];

    private void wing(DragonMotion m, int w, int[] light) {
        int bone = WING + w * WING_BONES;
        float billow = m.billow(w), s = w == 0 ? 1 : -1;
        int near = light[bone], far = light[bone + 4];
        for (int f = 0; f < 3; f++) {
            finger(w, f, edgeA, flatA);
            finger(w, f + 1, edgeB, flatB);
            sheet(w, billow, far, far);
        }
        finger(w, 3, edgeA, flatA);
        // the flank, and a line between it and the last finger from the elbow back, along which the sheet gives
        for (int i = 0; i <= ALONG; i++) {
            int k = Math.min(i / 2, 3);
            float t = i / 2f - k;
            point((int) FLANKS[k][0], s * FLANKS[k][1], FLANKS[k][2], FLANKS[k][3], edgeB, i);
            float x = edgeB[i * 3], y = edgeB[i * 3 + 1], z = edgeB[i * 3 + 2];
            point((int) FLANKS[k + 1][0], s * FLANKS[k + 1][1], FLANKS[k + 1][2], FLANKS[k + 1][3], edgeB, i);
            edgeB[i * 3] = x + (edgeB[i * 3] - x) * t;
            edgeB[i * 3 + 1] = y + (edgeB[i * 3 + 1] - y) * t;
            edgeB[i * 3 + 2] = z + (edgeB[i * 3 + 2] - z) * t;
            flatB[i * 2] = -0.05f * i / ALONG;
            flatB[i * 2 + 1] = -FLANK * i / ALONG;
        }
        int elbow = (bone + 1) * 12 + 9, last = ALONG * 3;
        for (int i = 0; i <= ALONG; i++) {
            float t = i / (float) ALONG;
            for (int k = 0; k < 3; k++) {
                float e = r[elbow + k], end = e + ((edgeA[last + k] + edgeB[last + k]) / 2 - e) * 0.86f;
                mid[i * 3 + k] = e + (end - e) * t;
            }
            for (int k = 0; k < 2; k++) {
                float e = k == 0 ? ELBOW_X : ELBOW_Z, end = e + ((flatA[ALONG * 2 + k] + flatB[ALONG * 2 + k]) / 2 - e) * 0.86f;
                midFlat[i * 2 + k] = e + (end - e) * t;
            }
        }
        System.arraycopy(edgeB, 0, flank, 0, flank.length);
        System.arraycopy(flatB, 0, flankFlat, 0, flankFlat.length);
        System.arraycopy(mid, 0, edgeB, 0, mid.length);
        System.arraycopy(midFlat, 0, flatB, 0, midFlat.length);
        sheet(w, billow, far, near);
        System.arraycopy(mid, 0, edgeA, 0, mid.length);
        System.arraycopy(midFlat, 0, flatA, 0, midFlat.length);
        System.arraycopy(flank, 0, edgeB, 0, flank.length);
        System.arraycopy(flankFlat, 0, flatB, 0, flankFlat.length);
        sheet(w, billow, near, near);
        // the small sheet before the elbow
        for (int i = 0; i <= ALONG; i++) {
            boolean outer = i > ALONG / 2;
            float k = (outer ? i - ALONG / 2 : i) / (ALONG / 2f), t = i / (float) ALONG;
            point(outer ? bone + 1 : bone, 0, 0, k * (outer ? WING_FORE : WING_ARM), edgeB, i);
            flatB[i * 2] = outer ? ELBOW_X + (WRIST_X - ELBOW_X) * k : ELBOW_X * k;
            flatB[i * 2 + 1] = outer ? ELBOW_Z + (WRIST_Z - ELBOW_Z) * k : ELBOW_Z * k;
            point(bone, 0, 0, 0, edgeA, i);
            int wrist = (bone + 3) * 12 + 9;
            for (int q = 0; q < 3; q++) edgeA[i * 3 + q] += (r[wrist + q] - edgeA[i * 3 + q]) * t;
            flatA[i * 2] = WRIST_X * t;
            flatA[i * 2 + 1] = WRIST_Z * t;
        }
        sheet(w, 0, near, near);
    }

    /** One sheet of the wing between two edges: it bellies with the air and hangs where its bones come close together. */
    private void sheet(int w, float billow, int lightA, int lightB) {
        Sheet place = SHEETS.get("wing");
        for (int i = 0; i <= ALONG; i++) {
            float ax = edgeA[i * 3], ay = edgeA[i * 3 + 1], az = edgeA[i * 3 + 2], bx = edgeB[i * 3], by = edgeB[i * 3 + 1], bz = edgeB[i * 3 + 2];
            float fx = flatB[i * 2] - flatA[i * 2], fz = flatB[i * 2 + 1] - flatA[i * 2 + 1], full = fx * fx + fz * fz, now = (bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az);
            float loose = (float) Math.sqrt(Math.max(0, full - now)), belly = billow * (float) Math.sqrt(full);
            for (int j = 0; j <= ACROSS; j++) {
                float t = j / (float) ACROSS, k = 4 * t * (1 - t);
                int o = (i * (ACROSS + 1) + j);
                grid[o * 3] = ax + (bx - ax) * t;
                grid[o * 3 + 1] = ay + (by - ay) * t + k * (belly - 0.16f * loose);
                grid[o * 3 + 2] = az + (bz - az) * t;
                uv[o * 2] = (place.u() + (flatA[i * 2] + fx * t + WING_X) * 8) / TEX;
                uv[o * 2 + 1] = (place.v() + (WING_Z - flatA[i * 2 + 1] - fz * t) * 8) / TEX;
            }
        }
        weave(ALONG, ACROSS, lightA, lightB);
    }

    /** The cream frill: between the great horns, and from each of them down to the side horn. */
    private void frill(int light) {
        for (int s = 0; s < 3; s++) {
            Sheet place = SHEETS.get(s == 0 ? "frill" : "frill.side");
            int a = s == 2 ? HORN + 1 : HORN, b = s == 0 ? HORN + 1 : SIDE + s - 1, back = HEAD * 12 + 6;
            int n = HORN_AT.length - 1;
            for (int i = 0; i <= n; i++) {
                float t = i / (float) n, at = t * (SIDE_AT.length - 1);
                int k = Math.min((int) at, SIDE_AT.length - 2);
                point(a, 0, HORN_AT[i][1], HORN_AT[i][2], edgeA, i);
                if (s == 0) point(b, 0, HORN_AT[i][1], HORN_AT[i][2], edgeB, i);
                else point(b, 0, SIDE_AT[k][1] + (SIDE_AT[k + 1][1] - SIDE_AT[k][1]) * (at - k), SIDE_AT[k][2] + (SIDE_AT[k + 1][2] - SIDE_AT[k][2]) * (at - k), edgeB, i);
                for (int j = 0; j <= ACROSS; j++) {
                    float v = j / (float) ACROSS, sag = -0.16f * 4 * v * (1 - v) * t;
                    int o = i * (ACROSS + 1) + j;
                    for (int q = 0; q < 3; q++) grid[o * 3 + q] = edgeA[i * 3 + q] + (edgeB[i * 3 + q] - edgeA[i * 3 + q]) * v + r[back + q] * sag;
                    uv[o * 2] = (place.u() + v * place.w()) / TEX;
                    uv[o * 2 + 1] = (place.v() + (1 - t) * place.h()) / TEX;
                }
            }
            weave(n, ACROSS, light, light);
        }
    }

    /** The corners of the mouth: a dark skin from the upper jaw to the lower one, drawn in deeper the wider it gapes. */
    private void web(int light) {
        Sheet place = SHEETS.get("web");
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i <= 4; i++) {
                float t = i / 4f;
                point(HEAD, s * 5.9f / 16, (-3.4f - 1.0f * t) / 16, (3 + 16.5f * t) / 16, edgeA, i);
                point(JAW, s * 5.6f / 16, -0.4f / 16, (-0.5f + 16.5f * t) / 16, edgeB, i);
                for (int j = 0; j <= ACROSS; j++) {
                    float v = j / (float) ACROSS, in = 0.40f * 4 * v * (1 - v) * t;
                    int o = i * (ACROSS + 1) + j;
                    for (int q = 0; q < 3; q++) {
                        float x = edgeA[i * 3 + q] + (edgeB[i * 3 + q] - edgeA[i * 3 + q]) * v;
                        grid[o * 3 + q] = x + ((edgeA[q] + edgeB[q]) / 2 - x) * in;
                    }
                    uv[o * 2] = (place.u() + t * place.w()) / TEX;
                    uv[o * 2 + 1] = (place.v() + v * place.h()) / TEX;
                }
            }
            weave(4, ACROSS, light, light);
        }
    }

    private void fork(int light) {
        Sheet place = SHEETS.get("fork");
        for (int s = 0; s < SPINES - 1; s++) {
            for (int i = 0; i <= 3; i++) {
                float t = i / 3f;
                point(SPINE + s, 0, 0, t * SPINE_L[s], edgeA, i);
                point(SPINE + s + 1, 0, 0, t * SPINE_L[s + 1], edgeB, i);
                for (int j = 0; j <= 2; j++) {
                    float v = j / 2f;
                    int o = i * 3 + j;
                    for (int q = 0; q < 3; q++) grid[o * 3 + q] = edgeA[i * 3 + q] + (edgeB[i * 3 + q] - edgeA[i * 3 + q]) * v;
                    uv[o * 2] = (place.u() + (s % 2 == 0 ? v : 1 - v) * place.w()) / TEX;
                    uv[o * 2 + 1] = (place.v() + (1 - t) * place.h()) / TEX;
                }
            }
            weave(3, 2, light, light);
        }
    }

    /** The grid as faces, each seen from both sides and lit on each by its own side. */
    private void weave(int n, int m, int lightA, int lightB) {
        for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) {
            int a = i * (m + 1) + j, b = a + 1, c = a + m + 2, d = a + m + 1, light = j * 2 < m ? lightA : lightB;
            float ux = grid[c * 3] - grid[a * 3], uy = grid[c * 3 + 1] - grid[a * 3 + 1], uz = grid[c * 3 + 2] - grid[a * 3 + 2];
            float vx = grid[d * 3] - grid[b * 3], vy = grid[d * 3 + 1] - grid[b * 3 + 1], vz = grid[d * 3 + 2] - grid[b * 3 + 2];
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l < 1e-6f) continue;
            // light goes through a membrane: neither side is ever in its own shadow
            nx *= 0.45f / l;
            ny = ny * 0.45f / l;
            nz *= 0.45f / l;
            knot(a, light, nx, ny, nz);
            knot(b, light, nx, ny, nz);
            knot(c, light, nx, ny, nz);
            knot(d, light, nx, ny, nz);
            knot(d, light, -nx, -ny, -nz);
            knot(c, light, -nx, -ny, -nz);
            knot(b, light, -nx, -ny, -nz);
            knot(a, light, -nx, -ny, -nz);
        }
    }

    private void knot(int i, int light, float nx, float ny, float nz) {
        out.addVertex(grid[i * 3], grid[i * 3 + 1], grid[i * 3 + 2], color, uv[i * 2], uv[i * 2 + 1], overlay, light, nx, ny + SHINE, nz);
    }

    /** The eyes' own faint light, over the drawn eyes. */
    public void eyes(DragonMotion m, Matrix4f pose, VertexConsumer to, int light, int overlay) {
        carry(m, pose);
        for (int i : EYES) {
            Box b = BOXES[i];
            float open = 1 - m.eyeGlow[b.mirror ? 1 : 0];
            if (open < 0.15f) continue;
            int g = Math.round(150 * open);
            out = to;
            this.overlay = overlay;
            color = 0xFF000000 | g << 16 | g << 8 | g;
            box(b, i * 24, light);
        }
        out = null;
    }
}
