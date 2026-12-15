package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.GuideToggle;
import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.item.artifact.Awakening;
import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Films of the drawing screens in use ("drawfilm_" shots): in the world holding the thing, used so the screen comes up,
 * the pen drawing the glyph stroke by stroke at a hand's pace (the ring left open, the sigil and signs, then the ring
 * closed), what follows as the player sees it, and the screen put away again. The pen moves every frame through the
 * screen's own mouse handling, on the film's clock; the shoes' second film hides the guide with the screen's switch and
 * shows it again with H, both through the screen's real input.
 */
final class DrawFilms {
    private DrawFilms() {}

    private static final Vec3 EYE = new Vec3(0.5, 222.62, 0.5);
    private static final float OPEN_AT = 1.0f, SETTLE = 0.5f, AFTER = 1.6f, GONE = 1.4f;

    private enum Kind { DRAW, READ, SHOES_OWN }

    /** One film: the scene it stages, what is drawn (page units, in drawing order), and its own timeline. */
    /** {@code tool}: the pen to draw with instead of the scene's ink pen ("none" for the bare finger), or null. */
    private record Film(String name, String scene, Kind kind, List<Sample> line, float length, String tool) {}

    /** Where the pen is at a moment of the drawing, seconds from when it starts, and whether it is on the page. */
    private record Sample(float t, float u, float v, boolean down) {}

    private static final List<Film> FILMS = new ArrayList<>();

    static {
        add("paper", "paper", Kind.DRAW, glyph("lantern", 11));
        add("palm_quire", "palm_quire", Kind.DRAW, glyph("fire_bolts", 12));
        add("shoes_guide", "boots", Kind.DRAW, shoes(GlyphLibrary.byName("wind_underfoot"), true));
        add("shoes_own_spell", "boots", Kind.SHOES_OWN, shoes(GlyphLibrary.byName("feather_fall"), false));
        add("washing_barrel", "artifact_washing_barrel", Kind.DRAW, artifact("washing_barrel"));
        add("raincleaver", "artifact_raincleaver", Kind.DRAW, artifact("raincleaver"));
        add("mirror_mantle", "artifact_mirror_mantle", Kind.DRAW, artifact("mirror_mantle"));
        add("vapor_bubble", "artifact_vapor_bubble", Kind.DRAW, artifact("vapor_bubble"));
        add("witch_grimoire", "witch_grimoire", Kind.DRAW, glyph("lantern", 13));
        add("old_grimoire", "grimoire_basics", Kind.READ, List.of());
        add("glyph_plate", "plate", Kind.DRAW, glyph("lantern", 14));
        add("drawing_sheet", "sheet", Kind.DRAW, glyph("lantern", 15));
        // the hand holds whatever the player draws with
        add("pen_woodcruor_wand", "paper", Kind.DRAW, glyph("lantern", 16), "woodcruor_wand");
        add("pen_searneedle", "paper", Kind.DRAW, glyph("lantern", 17), "searneedle");
        add("pen_finger", "paper", Kind.DRAW, glyph("lantern", 18), "none");
    }

    private static void add(String name, String scene, Kind kind, List<float[]> strokes) {
        add(name, scene, kind, strokes, null);
    }

    private static void add(String name, String scene, Kind kind, List<float[]> strokes, String tool) {
        List<Sample> line = kind == Kind.READ ? List.of() : timeline(strokes);
        float drawn = drawn(line);
        float extra = kind == Kind.SHOES_OWN ? 1.2f + 1.1f : 0; // the switch before drawing, the guide shown again after
        FILMS.add(new Film("drawfilm_" + name, scene, kind, line, OPEN_AT + SETTLE + drawn + extra + AFTER + GONE, tool));
    }

    /** How long the drawing takes; reading takes a fixed while. */
    private static float drawn(List<Sample> line) {
        return line.isEmpty() ? 6.0f : line.get(line.size() - 1).t();
    }

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("drawfilm_") || s.name().startsWith("showcase_draw");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("drawfilm_")) return out;
        for (Film f : FILMS)
            out.add(new VisualCheck.Shot(f.name(), 50, l -> stage(l, f), EYE, 180, 10, true,
                    Math.round(f.length() * 20) + 4, null));
        WitchsAtelier.LOGGER.info("[visualcheck] draw films: {}", out.size());
        return out;
    }

    /** A film for the store gallery: the scene's own staging, then {@code world} dresses the surroundings. */
    static VisualCheck.Shot showcase(String name, String scene, boolean shoes, java.util.function.Consumer<net.minecraft.server.level.ServerLevel> world,
                                     float yaw, float pitch) {
        List<Sample> line = human(shoes ? shoes(GlyphLibrary.byName("wind_underfoot"), true) : glyph("fire_bolts", 12));
        float len = OPEN_AT + SETTLE + drawn(line) + 1.6f;
        Film f = new Film(name, scene, Kind.DRAW, line, len, null);
        FILMS.add(f);
        return new VisualCheck.Shot(name, 50, l -> {
            PageScreen.debugDim = 0.35f;
            stage(l, f);
            world.accept(l);
        }, EYE, yaw, pitch, true, Math.round(len * 20) + 4, null);
    }

    /** The scene, and an inkwell carried so the pen does not run dry over a whole glyph. */
    private static void stage(net.minecraft.server.level.ServerLevel l, Film f) {
        DrawScreenShots.stageScene(l, f.scene());
        // no advancement toasts or chat lines over the film
        l.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false, l.getServer());
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        var well = new net.minecraft.world.item.ItemStack(com.fimkov.witchsatelier.registry.ModItems.INKWELL.get());
        com.fimkov.witchsatelier.item.InkwellItem.setContents(well, new com.fimkov.witchsatelier.glyph.ink.LoadedInk(InkType.CONJURING, 4096));
        p.getInventory().setItem(20, well);
        if (f.tool() != null) {
            var tool = net.minecraft.world.item.ItemStack.EMPTY;
            if (!f.tool().equals("none")) {
                tool = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, f.tool())));
                com.fimkov.witchsatelier.item.InkPenItem.setLoaded(tool, InkType.CONJURING, com.fimkov.witchsatelier.item.InkPenItem.NIB_CAPACITY);
            }
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, tool);
        }
    }

    // ---- what is drawn --------------------------------------------------------------------------------------------

    /** A glyph as a hand draws it: the ring left open, then everything inside, then the stroke that closes the ring. */
    private static List<float[]> glyph(GlyphLibrary.Recipe recipe, long seed, float scale, float dy) {
        GlyphPages.Page pg = GlyphLibrary.draw(recipe, RandomSource.create(seed), true, InkType.CONJURING);
        List<float[]> out = new ArrayList<>();
        for (var s : pg.strokes()) out.add(s.pts().clone());
        float[] ring = out.get(0);
        int n = ring.length / 2;
        double a0 = Math.atan2(ring[1], ring[0]), a1 = Math.atan2(ring[n * 2 - 1], ring[n * 2 - 2]);
        double r0 = Math.hypot(ring[0], ring[1]), r1 = Math.hypot(ring[n * 2 - 2], ring[n * 2 - 1]);
        // the ring runs the way its angle grows: the gap is from where it ended round to where it began
        while (a0 < a1) a0 += Math.PI * 2;
        int m = 18;
        float[] close = new float[m * 2];
        for (int i = 0; i < m; i++) {
            double t = i / (m - 1.0);
            double a = a1 - 0.12 + (a0 - a1 + 0.24) * t, rr = r1 + (r0 - r1) * t;
            close[i * 2] = (float) (Math.cos(a) * rr);
            close[i * 2 + 1] = (float) (Math.sin(a) * rr);
        }
        out.add(close);
        if (scale != 1 || dy != 0) for (float[] s : out) for (int i = 0; i + 1 < s.length; i += 2) { s[i] *= scale; s[i + 1] = s[i + 1] * scale + dy; }
        return out;
    }

    private static List<float[]> glyph(String name, long seed) {
        return glyph(GlyphLibrary.byName(name), seed, 1, 0);
    }

    private static List<float[]> artifact(String name) {
        for (Awakening.Entry e : Awakening.ALL) if (e.glyph().name().equals(name)) return glyph(e.glyph(), 21, 1, 0);
        return List.of();
    }

    /** The shoes' seals, drawn where the sole guide puts them and split over the two soles as a hand lifts the pen between them. */
    private static List<float[]> shoes(GlyphLibrary.Recipe toe, boolean heel) {
        PageKind.Soles soles = PageKind.Soles.PLAIN;
        List<float[]> out = new ArrayList<>();
        float k = (float) (soles.toeRadius() / GlyphLibrary.OUTER_RADIUS);
        for (float[] s : glyph(toe, 31, k, soles.toeCentre())) out.addAll(PageKind.splitForSoles(s, 1));
        if (heel) {
            float kh = (float) (soles.heelRadius() / GlyphLibrary.OUTER_RADIUS);
            for (float[] s : glyph(GlyphLibrary.SYLPH_HEEL, 32, kh, soles.heelCentre())) out.addAll(PageKind.splitForSoles(s, 1));
        }
        return out;
    }

    private static float[] wobble(float[] s, java.util.Random r) {
        float[] o = s.clone();
        float p1 = r.nextFloat() * 6, p2 = r.nextFloat() * 6, a = (0.010f + r.nextFloat() * 0.006f) * (s.length > 80 ? 1f : 0.3f);
        for (int i = 0; i + 1 < o.length; i += 2) {
            int k = i / 2;
            o[i] += a * (float) (Math.sin(p1 + k * 0.14) + 0.6 * Math.sin(p2 + k * 0.37)) + (r.nextFloat() - 0.5f) * 0.004f;
            o[i + 1] += a * (float) (Math.cos(p1 + k * 0.17) + 0.6 * Math.sin(p2 + k * 0.41)) + (r.nextFloat() - 0.5f) * 0.004f;
        }
        return o;
    }

    /** A hand's way through the strokes: long strokes in two overlapping arcs, wobble, eased speed, lifted arcs between strokes. */
    private static List<Sample> human(List<float[]> strokes) {
        java.util.Random r = new java.util.Random(7);
        List<float[]> parts = new ArrayList<>();
        for (float[] s : strokes) {
            int n = s.length / 2;
            if (n > 40) {
                int a = (int) (n * 0.58), b = (int) (n * 0.46);
                parts.add(java.util.Arrays.copyOfRange(s, 0, a * 2));
                float[] second = java.util.Arrays.copyOfRange(s, b * 2, n * 2);
                for (int i = 0; i + 1 < second.length; i += 2) { second[i] *= 1.012f; second[i + 1] *= 1.012f; }
                parts.add(second);
            } else parts.add(s);
        }
        List<Sample> out = new ArrayList<>();
        float t = 0, u = 0.95f, v = -0.95f;
        final float dt = 1 / 90f;
        out.add(new Sample(0, u, v, false));
        for (float[] raw : parts) {
            float[] s = wobble(raw, r);
            int n = s.length / 2;
            if (n < 2) continue;
            // lifted, to the start, along an arc, then a small settle
            float d = (float) Math.hypot(s[0] - u, s[1] - v), dur = Math.max(0.3f, d / 2.6f);
            float nx = -(s[1] - v) / Math.max(d, 1e-3f), ny = (s[0] - u) / Math.max(d, 1e-3f), bulge = 0.12f * d + 0.02f;
            for (float x = dt; x < dur; x += dt) {
                float e = x / dur; e = e * e * (3 - 2 * e);
                float arc = (float) Math.sin(Math.PI * e) * bulge;
                out.add(new Sample(t + x, u + (s[0] - u) * e + nx * arc, v + (s[1] - v) * e + ny * arc, false));
            }
            t += dur;
            out.add(new Sample(t, s[0], s[1], false));
            t += 0.12f + r.nextFloat() * 0.14f;
            out.add(new Sample(t, s[0], s[1], true));
            float[] cum = new float[n];
            for (int i = 1; i < n; i++) cum[i] = cum[i - 1] + (float) Math.hypot(s[i * 2] - s[i * 2 - 2], s[i * 2 + 1] - s[i * 2 - 1]);
            float len = cum[n - 1], speed = n > 40 ? 2.2f : 2.8f, total = Math.max(0.25f, len / speed);
            int j = 1;
            for (float x = dt; x < total; x += dt) {
                float e = x / total; e = e * e * (3 - 2 * e);
                float at = e * len;
                while (j < n - 1 && cum[j] < at) j++;
                float f = (at - cum[j - 1]) / Math.max(1e-4f, cum[j] - cum[j - 1]);
                out.add(new Sample(t + x, s[j * 2 - 2] + (s[j * 2] - s[j * 2 - 2]) * f, s[j * 2 - 1] + (s[j * 2 + 1] - s[j * 2 - 1]) * f, true));
            }
            t += total;
            u = s[n * 2 - 2]; v = s[n * 2 - 1];
            out.add(new Sample(t, u, v, true));
            t += 0.05f;
            out.add(new Sample(t, u, v, false));
            t += 0.08f + r.nextFloat() * 0.12f; // a breath before the next
            out.add(new Sample(t, u, v, false));
        }
        float ru = 1.05f, rv = -0.7f;
        for (float x = dt; x < 0.5f; x += dt) {
            float e = x / 0.5f; e = e * e * (3 - 2 * e);
            out.add(new Sample(t + x, u + (ru - u) * e, v + (rv - v) * e, false));
        }
        float limit = 9.5f;
        if (t > limit) {
            float k = limit / (t + 0.5f);
            List<Sample> quick = new ArrayList<>();
            for (Sample p : out) quick.add(new Sample(p.t() * k, p.u(), p.v(), p.down()));
            return quick;
        }
        // the hand breathes: a slow bob on everything
        List<Sample> bob = new ArrayList<>();
        for (Sample p : out) bob.add(new Sample(p.t(), p.u() + 0.004f * (float) Math.sin(p.t() * 2.0), p.v() + 0.005f * (float) Math.cos(p.t() * 1.7), p.down()));
        return bob;
    }

    /**
     * The pen's way through the strokes on a clock: it travels lifted to each stroke's start, rests a moment as it touches,
     * draws at a steady hand's pace, and lifts.
     */
    private static List<Sample> timeline(List<float[]> strokes) {
        List<Sample> out = new ArrayList<>();
        float t = 0, u = 0.95f, v = -0.95f;
        final float travel = 4.2f, draw = 3.2f, dt = 1 / 90f;
        out.add(new Sample(0, u, v, false));
        for (float[] s : strokes) {
            int n = s.length / 2;
            if (n == 0) continue;
            // lifted, to the start, easing in and out
            float d = (float) Math.hypot(s[0] - u, s[1] - v), dur = Math.max(0.18f, d / travel);
            for (float x = dt; x < dur; x += dt) {
                float e = x / dur;
                e = e * e * (3 - 2 * e);
                out.add(new Sample(t + x, u + (s[0] - u) * e, v + (s[1] - v) * e, false));
            }
            t += dur;
            out.add(new Sample(t, s[0], s[1], false));
            t += 0.08f;
            out.add(new Sample(t, s[0], s[1], true));
            for (int i = 1; i < n; i++) {
                float seg = (float) Math.hypot(s[i * 2] - s[i * 2 - 2], s[i * 2 + 1] - s[i * 2 - 1]);
                t += seg / draw;
                out.add(new Sample(t, s[i * 2], s[i * 2 + 1], true));
            }
            u = s[n * 2 - 2];
            v = s[n * 2 - 1];
            t += 0.06f;
            out.add(new Sample(t, u, v, false));
        }
        // and away to rest at the side
        float ru = 1.05f, rv = -0.7f;
        for (float x = dt; x < 0.4f; x += dt) {
            float e = x / 0.4f;
            e = e * e * (3 - 2 * e);
            out.add(new Sample(t + x, u + (ru - u) * e, v + (rv - v) * e, false));
        }
        // a long glyph (the shoes' two seals) drawn a little quicker, to keep the film short
        float limit = 8.0f;
        if (t > limit) {
            float k = limit / (t + 0.4f);
            List<Sample> quick = new ArrayList<>();
            for (Sample p : out) quick.add(new Sample(p.t() * k, p.u(), p.v(), p.down()));
            return quick;
        }
        return out;
    }

    // ---- the client side ------------------------------------------------------------------------------------------

    private static Film current;
    private static float drawStart;
    private static int fed;
    private static boolean opened, hid, shown, put;
    private static int turned;

    private static Film filmOf(VisualCheck.Shot s) {
        for (Film f : FILMS) if (f.name().equals(s.name())) return f;
        return null;
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int filmTick) {
        Film f = filmOf(now);
        if (f == null) return;
        mc.getToasts().clear();
        if (filmTick < 0) {
            // staging, before the film runs: the guide shown, nothing open
            current = null;
            for (PageKind k : new PageKind[]{PageKind.BOOTS, PageKind.ARTIFACT}) if (!GuideToggle.shown(k)) GuideToggle.toggle(k);
            PageScreen.debugFrame = null;
            if (mc.screen instanceof PageScreen) mc.setScreen(null);
            return;
        }
        if (current != f) {
            current = f;
            opened = hid = shown = put = false;
            fed = turned = 0;
        }
        float c = FilmRecorder.clock();
        if (!opened && c >= OPEN_AT) {
            opened = true;
            if (mc.player != null) mc.player.swing(InteractionHand.MAIN_HAND);
            drawStart = c + SETTLE + (f.kind() == Kind.SHOES_OWN ? 1.2f : 0);
            PageScreen.debugFrame = DrawFilms::frame;
            mc.setScreen(DrawScreenShots.screenFor(f.scene()));
            return;
        }
        if (!opened || !(mc.screen instanceof PageScreen ps)) return;
        float drawn = drawn(f.line());
        float s = c - drawStart;
        // the shoes' own spell: the guide hidden with the switch first, and shown again with H once the seal is down
        if (f.kind() == Kind.SHOES_OWN) {
            int[] b = ps.debugGuideButton();
            if (!hid && b != null && s > -0.7f) {
                hid = true;
                ps.mouseClicked(b[0], b[1], 0);
                WitchsAtelier.LOGGER.info("[visualcheck] guide switch clicked: shown now {}", GuideToggle.shown(PageKind.BOOTS));
            }
            if (!shown && s > drawn + 0.5f) {
                shown = true;
                ps.keyPressed(GLFW.GLFW_KEY_H, 0, 0);
                WitchsAtelier.LOGGER.info("[visualcheck] H pressed: shown now {}", GuideToggle.shown(PageKind.BOOTS));
            }
        }
        if (f.kind() == Kind.READ) {
            // turning the pages at a reader's pace, and one back
            int want = s < 0.6f ? 0 : Math.min(5, 1 + (int) ((s - 0.6f) / 1.1f));
            while (turned < want) {
                turned++;
                ps.debugTurn(turned == 5 ? -1 : 1);
            }
        }
        float end = drawn + AFTER + (f.kind() == Kind.SHOES_OWN ? 1.1f : 0);
        if (!put && s > end) {
            put = true;
            ps.onClose();
        }
    }

    /** Each frame: the pen moved through every point of its way up to the film's clock, as the mouse would have moved. */
    private static void frame(PageScreen ps) {
        Film f = current;
        if (f == null || f.line().isEmpty()) return;
        float s = FilmRecorder.clock() - drawStart;
        List<Sample> line = f.line();
        if (s < 0) {
            Sample first = line.get(0);
            ps.debugCursor(first.u(), first.v(), false);
            return;
        }
        while (fed < line.size() && line.get(fed).t() <= s) {
            Sample p = line.get(fed++);
            ps.debugCursor(p.u(), p.v(), p.down());
        }
    }
}
