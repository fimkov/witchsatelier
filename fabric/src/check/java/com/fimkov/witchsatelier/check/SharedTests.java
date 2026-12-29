package com.fimkov.witchsatelier.check;

import com.fimkov.witchsatelier.dev.SmokeServer;
import com.fimkov.witchsatelier.platform.Platform;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.gametest.GameTestHolder;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** Hands the GameTests both loaders share to Fabric's test server, named and set up as NeoForge does it. */
public final class SharedTests implements ModInitializer {
    /** Only the tests whose class name holds one of these, comma separated; all of them when it is empty. */
    private static final String ONLY = System.getProperty("witchsatelier.tests", "");

    @Override
    public void onInitialize() {
        if (System.getProperty("witchsatelier.smoke") != null && !Platform.INSTANCE.client()) SmokeServer.init();
        if (System.getProperty("fabric-api.gametest") == null) return;
        try {
            for (Class<?> c : classes()) register(c);
        } catch (IOException | ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<Class<?>> classes() throws IOException {
        Path in = FabricLoader.getInstance().getModContainer("witchsatelier_check").orElseThrow().findPath("com/fimkov/witchsatelier/gametest").orElseThrow();
        try (var files = Files.list(in)) {
            return files.map(f -> f.getFileName().toString()).filter(f -> f.endsWith("Tests.class"))
                    .filter(f -> ONLY.isEmpty() || List.of(ONLY.split(",")).stream().anyMatch(f::contains)).sorted()
                    .<Class<?>>map(f -> load("com.fimkov.witchsatelier.gametest." + f.replace(".class", "")))
                    .filter(c -> c.isAnnotationPresent(GameTestHolder.class)).toList();
        }
    }

    private static Class<?> load(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void register(Class<?> c) throws ReflectiveOperationException {
        String mod = c.getAnnotation(GameTestHolder.class).value();
        for (Method m : c.getDeclaredMethods()) {
            GameTest t = m.getAnnotation(GameTest.class);
            m.setAccessible(true);
            if (t != null) GameTestRegistry.getAllTestFunctions().add(new TestFunction(t.batch(),
                    c.getSimpleName().toLowerCase(Locale.ROOT) + "." + m.getName().toLowerCase(Locale.ROOT), mod + ":" + t.template(),
                    Rotation.NONE, t.timeoutTicks(), t.setupTicks(), t.required(), t.manualOnly(), t.attempts(), t.requiredSuccesses(), t.skyAccess(),
                    (GameTestHelper h) -> call(m, h)));
            if (m.isAnnotationPresent(BeforeBatch.class)) batch("BEFORE_BATCH_FUNCTIONS").put(m.getAnnotation(BeforeBatch.class).batch(), l -> call(m, l));
            if (m.isAnnotationPresent(AfterBatch.class)) batch("AFTER_BATCH_FUNCTIONS").put(m.getAnnotation(AfterBatch.class).batch(), l -> call(m, l));
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Consumer<Object>> batch(String field) throws ReflectiveOperationException {
        var f = GameTestRegistry.class.getDeclaredField(field);
        f.setAccessible(true);
        return (Map<String, Consumer<Object>>) f.get(null);
    }

    private static void call(Method m, Object with) {
        try {
            m.invoke(null, with);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
