package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.config.ClientConfig;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.platform.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The settings in the game's own option screens, as NeoForge shows them: one page to choose from, then a page for each group. */
public final class SettingsScreen extends OptionsSubScreen {
    private static final String KEY = "witchsatelier.configuration.";

    public SettingsScreen(@Nullable Screen last) {
        super(last, Minecraft.getInstance().options, name("title"));
    }

    public static Screen client(Screen last) { return new Page(last, name("section.witchsatelier.client.toml.title"), ClientConfig.SPEC, List.of()); }

    public static Screen world(Screen last) { return new Page(last, name("section.witchsatelier.server.toml.title"), ServerConfig.SPEC, List.of()); }

    @Override
    protected void addOptions() {
        wide(name("section.witchsatelier.client.toml"), () -> client(this));
        Button world = wide(name("section.witchsatelier.server.toml"), () -> world(this));
        if (ServerSettings.file.toldByServer()) {
            world.active = false;
            world.setTooltip(Tooltip.create(name("server_decides")));
        }
    }

    private Button wide(Component label, java.util.function.Supplier<Screen> to) {
        Button b = Button.builder(label.copy().append("..."), x -> minecraft.setScreen(to.get())).width(310).build();
        list.addSmall(b, null);
        return b;
    }

    private static Component name(String key) { return Component.translatable(KEY + key); }

    /** The settings of one group and a button for each group within it. What is changed is kept when the page closes. */
    private static final class Page extends OptionsSubScreen {
        private final Settings settings;
        private final List<String> group;
        private final Map<Settings.Value<?>, Object> changed = new HashMap<>();
        private Button undo, reset;

        Page(Screen last, Component title, Settings settings, List<String> group) {
            super(last, Minecraft.getInstance().options, title);
            this.settings = settings;
            this.group = group;
        }

        private List<Settings.Value<?>> here() {
            return settings.values().stream().<Settings.Value<?>>filter(v -> v.path().subList(0, v.path().size() - 1).equals(group)).toList();
        }

        @Override
        protected void addOptions() {
            for (Settings.Value<?> v : here()) {
                Tooltip about = Tooltip.create(Component.literal(v.comment()));
                StringWidget label = new StringWidget(150, 20, name(v.path().getLast()), font).alignLeft();
                label.setTooltip(about);
                AbstractWidget w = widget(v, label.getMessage());
                w.setTooltip(about);
                list.addSmall(label, w);
            }
            Set<String> groups = new LinkedHashSet<>();
            for (Settings.Value<?> v : settings.values())
                if (v.path().size() > group.size() + 1 && v.path().subList(0, group.size()).equals(group)) groups.add(v.path().get(group.size()));
            for (String g : groups) {
                List<String> path = new java.util.ArrayList<>(group);
                path.add(g);
                list.addSmall(Button.builder(name(g).copy().append("..."), b -> minecraft.setScreen(new Page(this, name(g), settings, path))).width(310).build(), null);
            }
        }

        private Object now(Settings.Value<?> v) { return changed.getOrDefault(v, v.get()); }

        private void change(Settings.Value<?> v, Object to) {
            if (to.equals(v.get())) changed.remove(v);
            else changed.put(v, to);
            buttons();
        }

        private AbstractWidget widget(Settings.Value<?> v, Component label) {
            return switch (v) {
                case Settings.BooleanValue b -> CycleButton.onOffBuilder((Boolean) now(b)).displayOnlyValue().create(0, 0, 150, 20, label, (x, to) -> change(b, to));
                case Settings.IntValue i when i.max - i.min < 256 -> new Slider(i, (Integer) now(i));
                default -> field(v, label);
            };
        }

        private EditBox field(Settings.Value<?> v, Component label) {
            EditBox box = new EditBox(font, 150, 20, label);
            box.setValue(now(v).toString());
            box.setResponder(s -> {
                Object to = read(v, s);
                box.setTextColor(to == null ? 0xFF5555 : EditBox.DEFAULT_TEXT_COLOR);
                if (to != null) change(v, to);
            });
            return box;
        }

        /** What is written there, or null for what the setting cannot be. */
        private static @Nullable Object read(Settings.Value<?> v, String s) {
            try {
                if (v instanceof Settings.IntValue i) {
                    int n = Integer.parseInt(s.strip());
                    return n >= i.min && n <= i.max ? n : null;
                }
                Settings.DoubleValue d = (Settings.DoubleValue) v;
                double n = Double.parseDouble(s.strip().replace(',', '.'));
                return n >= d.min && n <= d.max ? n : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }

        @Override
        protected void addFooter() {
            if (here().isEmpty()) {
                super.addFooter();
                return;
            }
            LinearLayout row = layout.addToFooter(LinearLayout.horizontal().spacing(8));
            undo = row.addChild(Button.builder(name("undo"), b -> {
                changed.clear();
                rebuildWidgets();
            }).width(98).build());
            reset = row.addChild(Button.builder(Component.translatable("controls.reset"), b -> {
                for (Settings.Value<?> v : here()) change(v, v.getDefault());
                rebuildWidgets();
            }).width(98).build());
            row.addChild(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(98).build());
            buttons();
        }

        private void buttons() {
            if (undo == null) return;
            undo.active = !changed.isEmpty();
            reset.active = here().stream().anyMatch(v -> !now(v).equals(v.getDefault()));
        }

        @Override
        public void removed() {
            changed.forEach(Page::keep);
            changed.clear();
            super.removed();
        }

        @SuppressWarnings("unchecked")
        private static <T> void keep(Settings.Value<T> v, Object to) { v.set((T) to); }

        private final class Slider extends AbstractSliderButton {
            private final Settings.IntValue of;

            Slider(Settings.IntValue of, int now) {
                super(0, 0, 150, 20, Component.literal(Integer.toString(now)), (now - of.min) / (double) (of.max - of.min));
                this.of = of;
            }

            private int chosen() { return of.min + (int) Math.round(value * (of.max - of.min)); }

            @Override
            protected void updateMessage() { setMessage(Component.literal(Integer.toString(chosen()))); }

            @Override
            protected void applyValue() { change(of, chosen()); }
        }
    }
}
