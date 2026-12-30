package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.platform.Settings;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.fabricmc.loader.api.FabricLoader;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps {@link Settings} in {@code config/<name>.json}: every setting with what it is for, its default and its range beside it. */
final class SettingsFile {
    private final Path file;
    private final Settings settings;
    private final Map<Settings.Value<?>, Object> values = new ConcurrentHashMap<>();
    /** What the server this client is on goes by instead; null where the game is its own server. */
    private volatile @Nullable Map<Settings.Value<?>, Object> told;

    private SettingsFile(Path file, Settings settings) {
        this.file = file;
        this.settings = settings;
    }

    static SettingsFile keep(String name, Settings settings) {
        SettingsFile f = new SettingsFile(FabricLoader.getInstance().getConfigDir().resolve(name + ".json"), settings);
        f.read();
        f.write();
        return f;
    }

    /** The values as numbers, in the order the settings are in. */
    List<Double> told() {
        return settings.values().stream().map(v -> values.get(v) instanceof Boolean b ? (Double) (b ? 1.0 : 0.0) : (Double) ((Number) values.get(v)).doubleValue()).toList();
    }

    /** Goes by those from now on, or by the file again for null. */
    void goBy(@Nullable List<Double> numbers) {
        List<? extends Settings.Value<?>> all = List.copyOf(settings.values());
        if (numbers == null || numbers.size() != all.size()) {
            told = null;
            return;
        }
        Map<Settings.Value<?>, Object> to = new HashMap<>();
        for (int i = 0; i < all.size(); i++) {
            double n = numbers.get(i);
            to.put(all.get(i), switch (all.get(i).getDefault()) {
                case Boolean b -> n != 0;
                case Integer x -> (int) n;
                default -> n;
            });
        }
        told = to;
    }

    /** Whether the server this client is on decides them now. */
    boolean toldByServer() { return told != null; }

    private void read() {
        JsonObject root = new JsonObject();
        if (Files.exists(file)) {
            try {
                root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                WitchsAtelier.LOGGER.warn("{} cannot be read, so its settings are the defaults again", file, e);
            }
        }
        for (Settings.Value<?> v : settings.values()) keep(v, root);
    }

    private <T> void keep(Settings.Value<T> v, JsonObject root) {
        values.put(v, sane(v, at(root, v.path())));
        v.keepIn(new Settings.Store<>() {
            @Override
            @SuppressWarnings("unchecked")
            public T get() {
                var there = told;
                return (T) (there != null ? there : values).get(v);
            }

            @Override
            public void set(T value) {
                values.put(v, value);
                write();
            }
        });
    }

    private static JsonElement at(JsonObject root, List<String> path) {
        JsonElement e = root;
        for (String s : path) e = e instanceof JsonObject o ? o.get(s) : null;
        return e;
    }

    /** What the file says, brought into the setting's range; the default for what is no such value. */
    private static Object sane(Settings.Value<?> v, JsonElement e) {
        if (!(e instanceof JsonPrimitive p)) return v.getDefault();
        return switch (v) {
            case Settings.BooleanValue b when p.isBoolean() -> p.getAsBoolean();
            case Settings.IntValue i when p.isNumber() -> Math.clamp(p.getAsLong(), i.min, i.max);
            case Settings.DoubleValue d when p.isNumber() -> Math.clamp(p.getAsDouble(), d.min, d.max);
            default -> v.getDefault();
        };
    }

    private void write() {
        JsonObject root = new JsonObject();
        for (Settings.Value<?> v : settings.values()) {
            JsonObject in = root;
            List<String> path = v.path();
            for (String s : path.subList(0, path.size() - 1)) {
                if (!in.has(s)) in.add(s, new JsonObject());
                in = in.getAsJsonObject(s);
            }
            String name = path.getLast();
            in.addProperty("//" + name, about(v));
            Object x = values.get(v);
            if (x instanceof Boolean b) in.addProperty(name, b);
            else in.addProperty(name, (Number) x);
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root) + "\n");
        } catch (IOException e) {
            WitchsAtelier.LOGGER.warn("{} cannot be written", file, e);
        }
    }

    private static String about(Settings.Value<?> v) {
        String range = switch (v) {
            case Settings.IntValue i -> ", " + i.min + " to " + i.max;
            case Settings.DoubleValue d -> ", " + d.min + " to " + d.max;
            default -> "";
        };
        return (v.comment() + " Default: " + v.getDefault() + range).strip();
    }
}
