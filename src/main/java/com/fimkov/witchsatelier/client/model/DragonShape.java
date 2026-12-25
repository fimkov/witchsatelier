package com.fimkov.witchsatelier.client.model;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the labyrinth dragon is built of: boxes fixed to bones, and the membranes hung between bones. Every bone's own frame has
 * z along it, y to its back or front side and x to the left. Boxes are measured in texels, 8 to a block on the body and 16 on
 * the head, and laid out on the texture in the order they are named here, so the texture has to be painted anew whenever a
 * box is added or changes its size.
 */
public final class DragonShape {
    private DragonShape() {}

    public static final int TEX = 512;

    // bones ----------------------------------------------------------------------------------------------------------
    public static final int NECKS = 7, TAILS = 12, SPINES = 5;
    public static final int HIPS = 0, WAIST = 1, CHEST = 4, NECK = 5, HEAD = NECK + NECKS, JAW = HEAD + 1, GULLET = JAW + 1, TONGUE = GULLET + 1,
            LID = TONGUE + 3, PUPIL = LID + 2, HORN = PUPIL + 2, SIDE = HORN + 2, TAIL = SIDE + 2, SPINE = TAIL + TAILS, LEG = SPINE + SPINES;
    /** Of a leg: upper, lower, foot, shoulder blade, then two for each of four toes, and the knee. Legs go left fore, right fore, left hind, right hind. */
    public static final int LEG_BONES = 13, KNEE = 12, WING = LEG + 4 * LEG_BONES;
    /** Of a wing: upper arm, forearm, thumb, then two for each of four fingers. The left wing first. */
    public static final int WING_BONES = 11, BONES = WING + 2 * WING_BONES;

    // lengths in blocks ----------------------------------------------------------------------------------------------
    public static final float NECK_L = 6.6f / NECKS, TAIL_L = 11.2f / TAILS;
    public static final float ARM = 1.85f, FOREARM = 2.0f, PALM = 0.62f, THIGH = 2.05f, SHANK = 1.95f, META = 1.35f, TOE_A = 0.55f, TOE_B = 0.5f;
    public static final float WING_ARM = 2.7f, WING_FORE = 3.7f;
    static final float[] FINGER_A = {3.6f, 3.5f, 3.3f, 2.9f}, FINGER_B = {3.7f, 3.4f, 3.2f, 2.8f};
    static final float[] SPINE_L = {2.3f, 1.7f, 1.35f, 1.7f, 2.3f};
    /** The spread wing laid flat (out, forward): membranes take their texels from here, so these stay square on a spread wing. */
    static final float[][] FLAT = {{0.92f, -0.36f}, {0.94f, 0.34f}, {0.93f, -0.34f, 0.80f, -0.60f}, {0.68f, -0.73f, 0.56f, -0.83f}, {0.30f, -0.95f, 0.24f, -0.97f}, {-0.10f, -0.99f, -0.14f, -0.99f}};
    static final float FLANK = 4.6f;

    // boxes ----------------------------------------------------------------------------------------------------------
    public static final class Box {
        public String name;
        public int bone, u, v, w, h, d;
        public boolean mirror;
        /** Its ends are cut to meet its neighbours' at the joints: the pieces of neck and tail, which bend as one skin. */
        public boolean mitred;
        /** Eight corners, bit 0 for +x, bit 1 for +y, bit 2 for +z; then the three axes the faces look along. */
        public final float[] corner = new float[24], axis = new float[9];
    }

    /** A sheet of membrane's place on the texture. */
    public record Sheet(String name, int u, int v, int w, int h) {}

    public static final Box[] BOXES;
    public static final Map<String, Sheet> SHEETS = new HashMap<>();

    private static final List<Box> made = new ArrayList<>();
    private static float density = 8;
    private static boolean mirror, mitred;
    private static final Matrix4f place = new Matrix4f();

    /**
     * A box of w, h, d texels on a bone, its middle at x and y and its near end at z, in blocks; within {@link #place}. Boxes of
     * one name share their texels.
     */
    private static void box(String name, int bone, int w, int h, int d, float x, float y, float z) {
        Box b = new Box();
        b.name = name;
        b.bone = bone;
        b.w = w;
        b.h = h;
        b.d = d;
        b.mirror = mirror;
        b.mitred = mitred;
        float hw = w / density / 2, hh = h / density / 2, l = d / density, m = mirror ? -1 : 1;
        Vector3f p = new Vector3f();
        for (int i = 0; i < 8; i++) {
            place.transformPosition(p.set(x + ((i & 1) != 0 ? hw : -hw), y + ((i & 2) != 0 ? hh : -hh), z + ((i & 4) != 0 ? l : 0)));
            b.corner[i * 3] = p.x * m;
            b.corner[i * 3 + 1] = p.y;
            b.corner[i * 3 + 2] = p.z;
        }
        for (int i = 0; i < 3; i++) {
            place.transformDirection(p.set(i == 0 ? 1 : 0, i == 1 ? 1 : 0, i == 2 ? 1 : 0)).normalize();
            b.axis[i * 3] = p.x * m;
            b.axis[i * 3 + 1] = p.y;
            b.axis[i * 3 + 2] = p.z;
        }
        made.add(b);
    }

    private static Matrix4f put(float x, float y, float z) {
        return place.identity().translate(x, y, z);
    }

    /** A thorn of three steps, leaning back. */
    private static void thorn(int bone, float y, float z, int size, float lean) {
        put(0, y, z).rotateX(-lean);
        float k = 1 / 8f;
        int s = size;
        box("thorn" + s + "a", bone, s > 6 ? 3 : 2, 3, s, 0, k * 0.5f, -s * k / 2);
        box("thorn" + s + "b", bone, 2, 3, s - 2, 0, k * 3, -s * k / 2 + k * 0.4f);
        box("thorn" + s + "c", bone, 1, 3, Math.max(1, s - 4), 0, k * 5.4f, -s * k / 2 + k * 0.8f);
        if (s > 6) box("thorn" + s + "d", bone, 1, 2, 1, 0, k * 7.6f, -s * k / 2 + k * 1.2f);
        place.identity();
    }

    /** Where a horn's joints lie in its own bone, and how its pieces taper: shared with the frill hung on it. */
    static final float[][] HORN_AT = horn(new float[]{10, 9, 9, 8, 7}, new float[]{0, 0.05f, 0.10f, 0.14f, 0.17f}),
            SIDE_AT = horn(new float[]{8, 7, 7, 6}, new float[]{-0.06f, 0.08f, 0.18f, 0.24f});

    private static float[][] horn(float[] lengths, float[] bends) {
        float[][] out = new float[lengths.length + 1][4];
        float a = 0, y = 0, z = 0;
        for (int i = 0; i < lengths.length; i++) {
            a += bends[i];
            out[i] = new float[]{0, y, z, a};
            y += Math.sin(a) * lengths[i] / 16;
            z += Math.cos(a) * lengths[i] / 16;
        }
        out[lengths.length] = new float[]{0, y, z, a};
        return out;
    }

    private static void horn(String name, int bone, float[][] at, int[] widths) {
        for (int i = 0; i < widths.length; i++) {
            float dy = at[i + 1][1] - at[i][1], dz = at[i + 1][2] - at[i][2];
            put(0, at[i][1], at[i][2]).rotateX(-at[i][3]);
            box(name + i, bone, widths[i], widths[i], Math.round((float) Math.sqrt(dy * dy + dz * dz) * 16) + (i == widths.length - 1 ? 1 : 2), 0, 0, -0.06f);
        }
        place.identity();
    }

    /** A tooth is a cube set on its edge and sunk half into the gum, so a plain triangle shows. Across the tip of a jaw it is turned the other way. */
    private static void tooth(int bone, float x, float y, float z, boolean big, boolean across) {
        float half = (big ? 4 : 3) / 32f;
        put(x / 16, y / 16, z / 16);
        if (across) place.rotateY((float) Math.PI / 2);
        place.rotateX((float) Math.PI / 4);
        box(big ? "fang" : "tooth", bone, 2, big ? 4 : 3, big ? 4 : 3, 0, 0, -half);
        place.identity();
    }

    static {
        // torso
        box("chest.main", CHEST, 19, 14, 24, 0, -0.10f, -1.75f);
        box("chest.ridge", CHEST, 13, 3, 25, 0, 0.92f, -1.85f);
        box("chest.keel", CHEST, 13, 5, 22, 0, -1.2f, -1.45f);
        box("chest.front", CHEST, 16, 15, 7, 0, -0.10f, 1.1f);
        box("hips.main", HIPS, 16, 12, 21, 0, 0.02f, -1.4f);
        box("hips.ridge", HIPS, 10, 2, 22, 0, 0.86f, -1.5f);
        box("hips.belly", HIPS, 11, 3, 20, 0, -0.85f, -1.3f);
        int[][] waist = {{14, 10}, {13, 9}, {15, 11}};
        for (int i = 0; i < 3; i++) {
            box("waist" + i + ".main", WAIST + i, waist[i][0], waist[i][1], 11, 0, 0.05f, -0.7f);
            box("waist" + i + ".ridge", WAIST + i, waist[i][0] - 5, 2, 11, 0, 0.05f + waist[i][1] / 16f + 0.06f, -0.7f);
            box("waist" + i + ".belly", WAIST + i, waist[i][0] - 4, 2, 11, 0, 0.05f - waist[i][1] / 16f - 0.09f, -0.7f);
        }
        // neck and tail: a wide box with a narrower one over and under it, so the section is round rather than square
        int[] nw = {15, 13, 12, 11, 10, 9, 8}, nh = {12, 11, 10, 9, 8, 7, 6};
        mitred = true;
        for (int i = 0; i < NECKS; i++) {
            float half = nh[i] / 16f;
            box("neck" + i + ".main", NECK + i, nw[i], nh[i], 8, 0, 0, 0);
            box("neck" + i + ".ridge", NECK + i, nw[i] - 4, 1, 8, 0, half + 0.06f, 0);
            box("neck" + i + ".belly", NECK + i, nw[i] - 3, 2, 8, 0, -half - 0.1f, 0);
        }
        int[] tw = {14, 13, 12, 11, 10, 9, 8, 7, 6, 5, 4, 3}, th = {11, 10, 9, 8, 8, 7, 6, 5, 5, 4, 3, 2};
        for (int i = 0; i < TAILS; i++) {
            float half = th[i] / 16f;
            box("tail" + i + ".main", TAIL + i, tw[i], th[i], 8, 0, 0, 0);
            if (i < 9) box("tail" + i + ".ridge", TAIL + i, tw[i] - (i < 6 ? 4 : 3), 1, 8, 0, half + 0.06f, 0);
            if (i < 9) box("tail" + i + ".belly", TAIL + i, tw[i] - (i < 6 ? 4 : 3), 1, 8, 0, -half - 0.06f, 0);
        }
        mitred = false;
        for (int i = 0; i < SPINES; i++) {
            int l = Math.round(SPINE_L[i] * 8);
            box("spine.a" + l, SPINE + i, 2, 2, l / 2, 0, 0, -0.1f);
            box("spine.b" + l, SPINE + i, 1, 1, l - l / 2 + 1, 0, 0, l / 2 / 8f - 0.12f);
        }
        // thorns in groups: behind the head, down the neck, on the shoulders, over the hips
        thorn(NECK + 6, 0.30f, 0.20f, 6, 0.75f);
        thorn(NECK + 5, 0.36f, 0.35f, 6, 0.1f);
        thorn(NECK + 3, 0.42f, 0.5f, 6, 0.15f);
        thorn(NECK + 2, 0.48f, 0.4f, 6, 0.15f);
        thorn(NECK + 1, 0.54f, 0.2f, 6, 0.2f);
        thorn(CHEST, 1.12f, 1.0f, 8, 0.25f);
        thorn(CHEST, 1.12f, -0.1f, 6, 0.25f);
        thorn(HIPS, 1.0f, 0.55f, 6, 0.2f);
        thorn(HIPS, 1.0f, -0.6f, 9, 0.25f);
        thorn(TAIL, 0.74f, 0.25f, 9, 0.3f);
        thorn(TAIL + 1, 0.68f, 0.55f, 6, 0.3f);

        // head, twice as fine
        density = 16;
        float q = 1 / 16f;
        box("skull", HEAD, 17, 12, 18, 0, 2.5f * q, -3 * q);
        box("crown", HEAD, 11, 3, 16, 0, 9.4f * q, -2 * q);
        box("cheek", HEAD, 19, 7, 14, 0, -1.2f * q, 0);
        put(0, 3.2f * q, 13 * q).rotateX(0.16f);
        box("snout.back", HEAD, 13, 9, 19, 0, -1.6f * q, 0);
        box("nose", HEAD, 5, 2, 30, 0, 3.6f * q, -1 * q);
        put(0, -0.6f * q, 30 * q).rotateX(0.10f);
        box("snout.fore", HEAD, 10, 7, 15, 0, -0.2f * q, 0);
        put(0, -2.0f * q, 44 * q).rotateX(0.18f);
        box("beak", HEAD, 8, 7, 6, 0, -0.2f * q, 0);
        box("beak.tip", HEAD, 5, 6, 2, 0, -1.6f * q, 5.4f * q);
        for (int s = 0; s < 2; s++) {
            mirror = s == 1;
            put(3.4f * q, 2.4f * q, 39 * q).rotateY(0.15f);
            box("nostril", HEAD, 3, 4, 6, 0, 0, 0);
            // the brow slants down to the nose over an eye set half forward, half aside
            put(6.6f * q, 8.2f * q, 7 * q).rotateY(0.10f).rotateX(0.20f).rotateZ(0.30f);
            box("brow", HEAD, 6, 4, 15, 0, 0, 0);
            put(5.6f * q, 3.1f * q, 11 * q).rotateY(0.62f);
            box("eye", HEAD, 8, 7, 8, 0, 0, 0);
            put(7.2f * q, -1.6f * q, 11 * q).rotateY(-0.22f);
            box("cheekbone", HEAD, 4, 3, 17, 0, 0, 0);
            place.identity();
            box("lid", LID + s, 8, 7, 1, 0, -3.5f * q, 0);
            box("pupil", PUPIL + s, 1, 4, 1, 0, 0, -0.5f * q);
            horn("horn", HORN + s, HORN_AT, new int[]{8, 7, 5, 4, 2});
            horn("side", SIDE + s, SIDE_AT, new int[]{6, 5, 4, 2});
        }
        mirror = false;
        box("jaw.back", JAW, 14, 7, 17, 0, -3.7f * q, -1 * q);
        box("jaw.mid", JAW, 11, 5, 16, 0, -2.6f * q, 15 * q);
        box("jaw.tip", JAW, 9, 4, 13, 0, -1.9f * q, 30 * q);
        // the dark of the throat: it turns by half with the jaw and shuts what opens behind the hinge
        box("gullet", GULLET, 13, 13, 9, 0, -1.5f * q, -8 * q);
        box("tongue0", TONGUE, 7, 3, 13, 0, 0, 0);
        box("tongue1", TONGUE + 1, 6, 2, 12, 0, 0, 0);
        box("tongue2", TONGUE + 2, 4, 2, 9, 0, 0, 0);
        for (int s = -1; s <= 1; s += 2) {
            // upper teeth stand outside the lower jaw, lower ones go up inside the upper
            for (int i = 0; i < 4; i++) tooth(HEAD, s * (6.1f - i * 0.1f), -3.3f - i * 0.70f, 16 + i * 4.8f, i == 3, false);
            for (int i = 0; i < 3; i++) tooth(HEAD, s * 4.6f, -4.5f - i * 0.52f, 34.5f + i * 4.6f, i == 1, false);
            tooth(HEAD, s * 3.4f, -6.3f, 47.6f, true, false);
            tooth(HEAD, s * 1.3f, -7.0f, 51.0f, false, true);
            for (int i = 0; i < 5; i++) tooth(JAW, s * (i == 0 ? 5.6f : i < 3 ? 4.6f : 3.7f), 0.2f, 13.6f + i * 5.0f, i == 3, false);
            tooth(JAW, s * 3.6f, 0.4f, 39.4f, true, false);
            tooth(JAW, s * 1.4f, 0.4f, 42.0f, false, true);
        }

        density = 8;
        for (int s = 0; s < 2; s++) {
            mirror = s == 1;
            limb("fore", LEG + s * LEG_BONES);
            limb("hind", LEG + (2 + s) * LEG_BONES);
            int w = WING + s * WING_BONES;
            box("wing.root", w, 7, 7, 9, 0, 0, -0.35f);
            box("wing.arm", w, 5, 5, 20, 0, 0, 0.3f);
            box("wing.elbow", w + 1, 6, 6, 6, 0, 0, -0.35f);
            box("wing.fore", w + 1, 4, 4, 29, 0, 0, 0.1f);
            box("wing.wrist", w + 1, 5, 5, 6, 0, 0, WING_FORE - 0.4f);
            box("wing.thumb", w + 2, 2, 2, 5, 0, 0, 0);
            box("claw", w + 2, 1, 1, 3, 0, 0, 0.55f);
            for (int f = 0; f < 4; f++) {
                int a = Math.round(FINGER_A[f] * 8), b = Math.round(FINGER_B[f] * 8);
                box("finger.a" + f, w + 3 + f * 2, 3, 3, a + 1, 0, 0, -0.06f);
                box("finger.b" + f, w + 4 + f * 2, 2, 2, b - 7, 0, 0, -0.1f);
                box("finger.tip", w + 4 + f * 2, 1, 1, 9, 0, 0, FINGER_B[f] - 1.05f);
            }
        }
        mirror = false;
        BOXES = made.toArray(new Box[0]);

        // the texture: boxes by name, tallest first, in rows; then the membranes
        List<int[]> free = new ArrayList<>();
        Map<String, Box> named = new java.util.LinkedHashMap<>();
        for (Box b : made) named.putIfAbsent(b.name, b);
        List<Box> order = new ArrayList<>(named.values());
        order.sort((a, b) -> b.h + b.d - a.h - a.d);
        int x = 0, y = 0, row = 0;
        // membranes first, across the top
        x = sheet("wing", 0, 0, 104, 64);
        x = sheet("frill", x, 0, 40, 42);
        x = sheet("frill.side", x, 0, 30, 42);
        x = sheet("fork", x, 0, 12, 20);
        sheet("web", x, 0, 18, 14);
        x = 0;
        y = 65;
        for (Box b : order) {
            int w = 2 * (b.w + b.d), h = b.h + b.d;
            if (x + w > TEX) {
                x = 0;
                y += row;
                row = 0;
            }
            b.u = x;
            b.v = y;
            x += w;
            row = Math.max(row, h);
        }
        for (Box b : made) {
            Box a = named.get(b.name);
            if (a.w != b.w || a.h != b.h || a.d != b.d) throw new IllegalStateException(b.name + " has two sizes");
            b.u = a.u;
            b.v = a.v;
        }
        if (y + row > TEX) throw new IllegalStateException("the dragon's texture is full: " + (y + row));
    }

    private static int sheet(String name, int u, int v, int w, int h) {
        SHEETS.put(name, new Sheet(name, u, v, w, h));
        return u + w + 1;
    }

    private static void limb(String n, int bone) {
        if (n.equals("fore")) {
            box(n + ".blade", bone + 3, 4, 15, 12, 0, 0, -0.75f);
            box(n + ".up", bone, 8, 12, 12, 0, -0.05f, -0.6f);
            box(n + ".mid", bone, 6, 9, 9, 0, 0, 0.75f);
            // short, so its corners never stand out of the bend it covers
            box(n + ".elbow", bone + KNEE, 7, 9, 6, 0, 0, -0.375f);
            box(n + ".low", bone + 1, 5, 6, 17, 0, 0, 0);
            box(n + ".wrist", bone + 2, 6, 5, 6, 0, 0, -0.15f);
        } else {
            box(n + ".blade", bone + 3, 4, 12, 13, 0, 0, -0.85f);
            box(n + ".up", bone, 9, 15, 12, 0, -0.10f, -0.65f);
            box(n + ".mid", bone, 8, 12, 10, 0, 0, 0.8f);
            box(n + ".knee", bone + KNEE, 7, 11, 6, 0, 0, -0.375f);
            box(n + ".low", bone + 1, 5, 7, 17, 0, -0.05f, 0);
            box(n + ".meta", bone + 2, 6, 5, 13, 0, 0, -0.22f);
        }
        for (int t = 0; t < 4; t++) {
            box("toe.a", bone + 4 + t * 2, 3, 3, 6, 0, 0, -0.12f);
            box("toe.b", bone + 5 + t * 2, 2, 2, 5, 0, 0, -0.08f);
            box("toe.claw", bone + 5 + t * 2, 1, 2, 3, 0, 0, 0.42f);
        }
    }
}
