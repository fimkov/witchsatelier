package com.fimkov.witchsatelier.neoforge;

import com.fimkov.witchsatelier.platform.Settings;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Keeps {@link Settings} in NeoForge's own config files, which its settings screen shows. */
final class SettingsFile {
    private SettingsFile() {}

    static ModConfigSpec of(Settings settings) {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        ModConfigSpec[] spec = new ModConfigSpec[1];
        for (Settings.Value<?> v : settings.values()) keep(b, v, spec);
        return spec[0] = b.build();
    }

    private static void keep(ModConfigSpec.Builder b, Settings.Value<?> v, ModConfigSpec[] spec) {
        if (!v.comment().isEmpty()) b.comment(v.comment());
        switch (v) {
            case Settings.BooleanValue x -> x.keepIn(store(b.define(x.path(), x.getDefault().booleanValue()), spec));
            case Settings.IntValue x -> x.keepIn(store(b.defineInRange(x.path(), x.getDefault(), x.min, x.max), spec));
            case Settings.DoubleValue x -> x.keepIn(store(b.defineInRange(x.path(), x.getDefault(), x.min, x.max), spec));
            default -> throw new IllegalArgumentException(String.join(".", v.path()));
        }
    }

    private static <T> Settings.Store<T> store(ModConfigSpec.ConfigValue<T> value, ModConfigSpec[] spec) {
        return new Settings.Store<>() {
            @Override
            public T get() { return spec[0].isLoaded() ? value.get() : value.getDefault(); }

            @Override
            public void set(T to) { value.set(to); }
        };
    }
}
