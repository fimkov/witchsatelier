package com.fimkov.witchsatelier.entity;

import java.util.Random;

/**
 * How one of the people of Kalhn looks: which templates of face, hair, clothes, hat and cloak, and the colours that go into
 * them. All of it follows from a seed, so nobody has to be drawn by hand; pupils of one atelier share the clothes of that
 * atelier, as the witches' apprentices do.
 */
public record TownLook(boolean child, boolean woman, boolean old, float scale, String face, String hair, String beard, String outfit,
                       String hat, String hatPattern, String hatTip, String cloak, String cloakPattern, boolean glasses, String mark, int[] colours) {
    /** Who they are: a grown witch, a child, or one of the two of the Starry Sword. */
    public static final int GROWN = 0, CHILD = 1, NOLNOA = 2, TARTAH = 3;

    /** The places of the colours, as the templates number them. */
    public static final int SKIN = 1, HAIR = 2, EYE = 3, WHITE = 4, SHIRT = 5, COAT = 6, LEGS = 7, BOOTS = 8, LEATHER = 9, METAL = 10, LIPS = 11, BLUSH = 12, CLOAK = 13, CAPE = 14, TRIM = 15,
            CUFF = 16, LINE = 17, BEARD = 18, DARK = 19, TIP = 20, ACCENT = 21, PAPER = 22, APRON = 23, COLOURS = 24;

    private static final int[] SKINS = {0xF6D5B4, 0xF0C8A2, 0xE8B98F, 0xF3CDB0, 0xD9A277, 0xC08558, 0x9A6440, 0x74492F};
    private static final int[] HAIRS = {0x3A2C28, 0x54382A, 0x6E452C, 0x8A5A34, 0xA8683A, 0xB5533A, 0xD2A85C, 0xE4CB8C, 0x2E3038, 0x7F6E62, 0x9A7B56, 0x5D3440, 0x4B5566};
    private static final int[] GREYS = {0xD9D6CF, 0xB9B4AE, 0xE9E6E0, 0x9B9894};
    private static final int[] EYES = {0x4F8F86, 0x5F8FC0, 0x6E8B4E, 0x7A5638, 0x9A6B3C, 0x6F7F94, 0x8B6FA6, 0x3F6A5A};
    /** Cloak, cape, trim, coat, accent: worn together, so that no one is a patchwork. */
    private static final int[][] DRESS = {
            {0x3F7F7C, 0x2F5F62, 0xE2C878, 0xC9B68F, 0xB4574A}, {0x36506F, 0x8D8F94, 0xC9D2DA, 0x5A6C86, 0xC9A14E}, {0x6D5279, 0x86698F, 0xCDB3C9, 0x4E3F5C, 0xB65A6E},
            {0x99984A, 0x79523A, 0xE9DFB2, 0x6A6A3A, 0xA5553A}, {0x7C8F6A, 0x5F6F52, 0xE6DFC0, 0x8E7B5C, 0xC98A4E}, {0x9C5141, 0x7A3D33, 0xE8CFA4, 0x6B4A3C, 0x3F6F74},
            {0x5C6470, 0x454B57, 0xC7CCD0, 0x7E8794, 0xA9574E}, {0xD8CBB0, 0xA98F6C, 0x8A5A3C, 0x9FA58C, 0x4F7F88}, {0x3F5F4A, 0x2F4638, 0xC8B47A, 0x7B6A4A, 0xB56A3E},
            {0xB9808A, 0x8F5F6C, 0xF0DCD6, 0x8C6A7A, 0x6E8FA0}, {0x6F3344, 0x52242F, 0xD7B66A, 0x7A5648, 0x4B6B7C}, {0x8A8A4C, 0x66683A, 0xE9DFB2, 0x5C6E66, 0xB4643E},
            {0x7A5A42, 0x5A4030, 0xDCC49A, 0x5F7468, 0xC08A44}, {0x2F3440, 0x4A5162, 0xB9A878, 0x565E72, 0x9E4A4A}, {0xC49A4A, 0x8F6A34, 0xF1E6C4, 0x6D5A48, 0x3F6A74}, {0x4F7391, 0x36546E, 0xDDE4E4, 0x8A7D6A, 0xD08C5A}};
    /** The ateliers: every pupil of one wears the same hat, cloak and colours. */
    private static final int[][] ATELIERS = {{0x7FA6C0, 0x5A7F9B, 0xF2EAD8, 0x56728C, 0xC9A14E}, {0x86A17C, 0x647D5C, 0xF0E9CF, 0x5C7358, 0xB4643E}, {0x9C93BD, 0x746C96, 0xEFE6F2, 0x625A86, 0xD0A24E}, {0xC58A5C, 0x9A6440, 0xF4E8CC, 0x7C5A44, 0x3F6F74}};
    private static final int[] SHIRTS = {0xE4D9C0, 0xF0E9DA, 0xD6CDB8, 0xE9DCC8, 0xC9C6BC}, LEGWEAR = {0x5F4A3C, 0x4A4648, 0x6B5A48, 0x3F4A54, 0x57503C, 0x4B3A40}, SHOES = {0x6F4A34, 0x54403A, 0x7D5238, 0x463A34, 0x8B6A48};

    private static <T> T one(Random r, T[] of) { return of[r.nextInt(of.length)]; }

    private static int one(Random r, int[] of) { return of[r.nextInt(of.length)]; }

    private static String[] of(String s) { return s.split(" "); }

    public static TownLook of(int seed, int kin, int atelier) {
        Random r = new Random(seed * 7919L + 13);
        r.nextInt();
        boolean child = kin == CHILD || kin == TARTAH, woman = r.nextInt(100) < 52, old = !child && r.nextInt(100) < 24;
        int[] c = new int[COLOURS], d = DRESS[Math.floorMod(seed, DRESS.length)];
        if (atelier > 0) d = ATELIERS[(atelier - 1) % ATELIERS.length];
        // red with a white beard is somebody else
        if (atelier == 0 && old && (d == DRESS[5] || d == DRESS[10])) d = DRESS[Math.floorMod(seed / 16, 5)];
        c[SKIN] = one(r, SKINS);
        c[HAIR] = old && r.nextInt(4) > 0 ? one(r, GREYS) : one(r, HAIRS);
        c[EYE] = one(r, EYES);
        c[WHITE] = 0xF4F0EA;
        c[SHIRT] = atelier > 0 ? 0xF0E9DA : one(r, SHIRTS);
        c[COAT] = d[3];
        c[LEGS] = one(r, LEGWEAR);
        c[BOOTS] = one(r, SHOES);
        c[LEATHER] = 0x7A5236;
        c[METAL] = r.nextInt(3) > 0 ? 0xD6AD4C : 0xB4BABF;
        c[LIPS] = mix(c[SKIN], 0xA8504A, 0.55f);
        c[BLUSH] = mix(c[SKIN], 0xE2705E, 0.32f);
        c[CLOAK] = d[0];
        c[CAPE] = d[1];
        c[TRIM] = d[2];
        c[CUFF] = r.nextInt(3) > 0 ? 0xE6DFC8 : mix(d[2], 0xE6DFC8, 0.5f);
        c[LINE] = mix(d[1], 0x2F2A2C, 0.6f);
        c[BEARD] = mix(c[HAIR], 0x3A2C28, old ? 0.02f : 0.16f);
        c[DARK] = 0x33242A;
        c[TIP] = r.nextBoolean() ? 0x6D4630 : d[2];
        c[ACCENT] = d[4];
        c[PAPER] = 0xF2E8D0;
        c[APRON] = one(r, new int[]{0xB7A68C, 0xA2937F, 0xC7BBA2, 0x8D8A72});
        String[] patterns = of("plain plain band stars checks"), rings = of("plain plain rings stars patched");
        String face, hair, beard = null, outfit, hat, cloak;
        if (child) {
            face = woman ? one(r, of("girl girl child")) : one(r, of("boy child child"));
            hair = woman ? one(r, of("bob braids plait buns curly long braids")) : one(r, of("short messy messy curly swept bob"));
            outfit = atelier > 0 ? woman ? "pupilgirl" : "pupil" : woman ? one(r, of("smock playdress pupilgirl playdress")) : one(r, of("smock pupil smock tunic"));
            hat = one(r, of("short tall fold bell slouch"));
            cloak = one(r, of("capelet cape capelet mantle"));
        } else {
            face = old ? woman ? "soft" : "old" : woman ? one(r, of("woman woman soft")) : one(r, of("man man stern"));
            hair = woman ? one(r, old ? of("bun bun plait bob") : of("long bob bun plait braids curly tied")) : one(r, old ? of("bald bald tied short swept") : of("short swept messy tied curly short long"));
            if (!woman && r.nextInt(100) < (old ? 80 : 45)) beard = old ? one(r, of("full full goatee moustache")) : one(r, of("short full moustache goatee"));
            outfit = woman ? one(r, of("laced blouse gown pinafore gown blouse")) : one(r, of("tunic vest robe craftsman doublet traveller"));
            hat = one(r, of("tall short bent bell fold slouch needle tall"));
            cloak = outfit.equals("craftsman") || outfit.equals("pinafore") ? one(r, of("vest capelet cape")) : one(r, of("craft mantle robe ragged cape robe craft vest"));
        }
        String hatPattern = one(r, rings), cloakPattern = one(r, patterns), tip = one(r, of("tuft tuft ball star none"));
        if (atelier > 0) {
            Random a = new Random(atelier * 31L);
            hat = one(a, of("tall short fold bell"));
            cloak = one(a, of("cape capelet mantle"));
            hatPattern = atelier % 2 == 0 ? "rings" : "plain";
            cloakPattern = "band";
            tip = one(a, of("tuft ball star"));
            c[CUFF] = 0xEBE0C8;
            c[TIP] = d[2];
        }
        boolean glasses = r.nextInt(100) < (old ? 45 : child ? 9 : 12);
        String mark = r.nextInt(100) < (child ? 34 : 14) ? "freckles" : r.nextInt(100) < 10 ? "mole" : null;
        float scale = child ? 0.62f + 0.2f * r.nextFloat() : (old ? 0.93f : 0.96f) + 0.08f * r.nextFloat() - (woman ? 0.02f : 0);
        if (kin == NOLNOA) {
            put(c, SKIN, 0xE3B892, HAIR, 0xD9D6CF, BEARD, 0xDEDBD4, EYE, 0x6F7F84, SHIRT, 0x4A4642, COAT, 0x3B3835, LEGS, 0x4C5759, BOOTS, 0x7D5238, APRON, 0xA2937F, CLOAK, 0x99984A, CAPE, 0x79523A, CUFF, 0xDDD8C2, METAL, 0xB9A878, TIP, 0x6D4630);
            return new TownLook(false, false, true, 0.98f, "old", "bald", "full", "craftsman", "short", "plain", "tuft", "craft", "plain", true, null, c);
        }
        if (kin == TARTAH) {
            put(c, SKIN, 0xF6D5B4, HAIR, 0xB5633A, EYE, 0x9FB0C2, SHIRT, 0xE6DEC9, LEGS, 0x6B4A33, BOOTS, 0x54403A, APRON, 0xB7A06A, CLOAK, 0x99984A, CAPE, 0x79523A, CUFF, 0xDDD8C2, METAL, 0xC9B06A, TIP, 0x6D4630, TRIM, 0xC9BD9F);
            return new TownLook(true, false, false, 0.78f, "child", "messy", null, "smock", "tall", "plain", "tuft", "vest", "plain", false, null, c);
        }
        return new TownLook(child, woman, old, scale, face, hair, beard, outfit, hat, hatPattern, tip, cloak, cloakPattern, glasses, mark, c);
    }

    private static void put(int[] c, int... kv) { for (int i = 0; i < kv.length; i += 2) c[kv[i]] = kv[i + 1]; }

    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int s = 0; s <= 16; s += 8) out |= Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
        return out;
    }
}
