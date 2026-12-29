package com.fimkov.witchsatelier.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The game draws a line of a tooltip as long as it is, off the screen if need be; NeoForge breaks it. */
final class LongLines {
    private LongLines() {}

    static void broken(List<Component> lines) {
        Minecraft mc = Minecraft.getInstance();
        int most = Math.max(120, mc.getWindow().getGuiScaledWidth() / 2 - 24);
        List<Component> out = new ArrayList<>();
        for (Component line : lines) {
            if (mc.font.width(line) <= most) out.add(line);
            else for (FormattedText part : mc.font.getSplitter().splitLines(line, most, Style.EMPTY)) out.add(whole(part));
        }
        if (out.size() == lines.size()) return;
        lines.clear();
        lines.addAll(out);
    }

    private static Component whole(FormattedText part) {
        MutableComponent c = Component.empty();
        part.visit((style, text) -> {
            c.append(Component.literal(text).withStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return c;
    }
}
