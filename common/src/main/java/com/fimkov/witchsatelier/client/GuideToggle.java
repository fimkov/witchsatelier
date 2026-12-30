package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Whether the faint guide glyph is shown on a page screen, kept on this computer for each player and each kind of thing
 * drawn on (the shoes' soles, a dormant artifact): hide it on the shoes to put a different spell on them, and it stays
 * hidden there next time, while artifacts keep theirs.
 */
public final class GuideToggle {
    private GuideToggle() {}

    private static Properties props;

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(WitchsAtelier.MODID + "-guides.properties");
    }

    private static Properties props() {
        if (props == null) {
            props = new Properties();
            Path f = file();
            if (Files.exists(f)) {
                try (Reader in = Files.newBufferedReader(f)) {
                    props.load(in);
                } catch (IOException e) {
                    WitchsAtelier.LOGGER.warn("Could not read {}: {}", f, e.toString());
                }
            }
        }
        return props;
    }

    private static String key(PageKind kind) {
        var p = Minecraft.getInstance().player;
        return (p == null ? "anyone" : p.getUUID().toString()) + "." + kind.name().toLowerCase(java.util.Locale.ROOT);
    }

    public static boolean shown(PageKind kind) {
        return !"off".equals(props().getProperty(key(kind)));
    }

    public static void toggle(PageKind kind) {
        boolean now = !shown(kind);
        if (now) props().remove(key(kind)); else props().setProperty(key(kind), "off");
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            try (Writer out = Files.newBufferedWriter(f)) {
                props().store(out, "Guide glyphs hidden on the page screen, by player and kind");
            }
        } catch (IOException e) {
            WitchsAtelier.LOGGER.warn("Could not write {}: {}", f, e.toString());
        }
    }
}
