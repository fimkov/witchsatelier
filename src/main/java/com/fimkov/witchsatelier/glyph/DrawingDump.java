package com.fimkov.witchsatelier.glyph;

import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.mojang.logging.LogUtils;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class DrawingDump {
    private DrawingDump() {}

    static void save(List<InkStroke> strokes, double upAngle, GlyphReading reading, java.util.UUID who, int version) {
        List<List<Pt>> pts = new ArrayList<>();
        for (InkStroke s : strokes) pts.add(s.points());
        savePoints(pts, GlyphService.INK_WIDTH, upAngle, reading, "");
        record("surface", pts, GlyphService.INK_WIDTH, upAngle, reading, who, version, strokes.isEmpty() ? null : strokes.get(0).centroid());
    }

    public static void savePage(List<List<Pt>> strokes, double inkWidth, GlyphReading reading, java.util.UUID who, int version) {
        savePoints(strokes, inkWidth, Math.PI / 2, reading, "page_");
        record("page", strokes, inkWidth, Math.PI / 2, reading, who, version, null);
    }

    /** A server keeps a record of every glyph it reads only when its owner made the folder and this file in it. */
    private static final String RECORD_DIR = "witchsatelier-reads", RECORD_SWITCH = "ENABLED";
    /** At most this much is written a day. */
    private static final long RECORD_DAY_LIMIT = 8L << 20;

    /**
     * On a server whose owner switched it on, one JSON line per glyph read: who drew it, where on a surface, the
     * strokes, and what it was read as. Hurried redraws in the same place afterwards show which readings were wrong,
     * which is what the reader is tuned against. Off unless {@code witchsatelier-reads/ENABLED} exists.
     */
    private static void record(String kind, List<List<Pt>> strokes, double inkWidth, double upAngle, GlyphReading reading,
                               java.util.UUID who, int version, Pt at) {
        try {
            Path dir = FMLPaths.GAMEDIR.get().resolve(RECORD_DIR);
            if (!Files.exists(dir.resolve(RECORD_SWITCH))) return;
            Path file = dir.resolve(new java.text.SimpleDateFormat("yyyy-MM-dd").format(new Date()) + ".jsonl");
            if (Files.exists(file) && Files.size(file) > RECORD_DAY_LIMIT) return;
            StringBuilder sb = new StringBuilder("{\"t\":").append(System.currentTimeMillis() / 1000)
                    .append(",\"kind\":\"").append(kind).append("\",\"who\":\"").append(who)
                    .append("\",\"v\":").append(version)
                    .append(",\"ink\":").append(String.format(Locale.ROOT, "%.4f", inkWidth))
                    .append(",\"up\":").append(String.format(Locale.ROOT, "%.1f", Math.toDegrees(upAngle)));
            if (at != null) sb.append(",\"at\":[").append(String.format(Locale.ROOT, "%.2f,%.2f", at.x(), at.y())).append(']');
            sb.append(",\"read\":\"").append(reading.describe().replace('\n', ' ').replace("\\", "/").replace("\"", "'")).append("\",\"strokes\":[");
            for (int k = 0; k < strokes.size(); k++) {
                if (k > 0) sb.append(',');
                sb.append('[');
                List<Pt> s = strokes.get(k);
                for (int i = 0; i < s.size(); i++) {
                    if (i > 0) sb.append(',');
                    sb.append(String.format(Locale.ROOT, "%.3f,%.3f", s.get(i).x(), s.get(i).y()));
                }
                sb.append(']');
            }
            sb.append("]}\n");
            Files.writeString(file, sb, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (Exception e) {
            LogUtils.getLogger().debug("could not record the glyph read", e);
        }
    }

    private static void savePoints(List<List<Pt>> strokes, double inkWidth, double upAngle, GlyphReading reading, String prefix) {
        if (FMLEnvironment.production || strokes.isEmpty()) return;
        try {
            Path dir = FMLPaths.GAMEDIR.get().resolve("witchsatelier-drawings");
            Files.createDirectories(dir);
            StringBuilder sb = new StringBuilder();
            sb.append("#ink ").append(inkWidth).append('\n');
            sb.append("#up ").append(String.format(Locale.ROOT, "%.1f", Math.toDegrees(upAngle))).append('\n');
            sb.append("# read as: ").append(reading.describe().replace('\n', ' ')).append('\n');
            for (var s : strokes) {
                for (int i = 0; i < s.size(); i++) {
                    if (i > 0) sb.append(' ');
                    sb.append(String.format(Locale.ROOT, "%.4f %.4f", s.get(i).x(), s.get(i).y()));
                }
                sb.append('\n');
            }
            String what = reading.sigil() != null ? reading.sigil().name().toLowerCase(Locale.ROOT)
                    : reading.centerSign() != null ? reading.centerSign().name().toLowerCase(Locale.ROOT) : "nothing";
            String name = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss-SSS").format(new Date()) + "_" + prefix + what + "_" + reading.signs().size() + "signs.txt";
            Files.writeString(dir.resolve(name), sb.toString());
        } catch (Exception e) {
            LogUtils.getLogger().debug("could not save the drawing", e);
        }
    }
}
