package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ClientConfig;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Keeps a shader pack built on both sides of a Windowway between dimensions. Iris takes the whole pack apart at every
 * change of dimension and builds it again for the new one: half a second or more in which nothing moves, right at the
 * step through the window. Going through a window, what was built for the place she leaves is kept instead, for the way
 * back, and the far side's is built ahead, at a moment when she stands still.
 *
 * <p>Iris keeps a pipeline by dimension already; it only empties that map each time. All of it is reached by name, so
 * the mod neither needs Iris nor breaks with one that is built otherwise: then it does what it always did.</p>
 */
public final class ShaderKeep {
    private ShaderKeep() {}

    /** More than the two sides of one window are not kept: each takes a good deal of the card's memory. */
    private static final int MOST = 2;

    private static boolean looked, there;
    private static Method getManager, prepare, currentDimension, currentPack;
    private static Field pipelines, counter;
    private static Object settings;
    private static final Map<Object, Map<Field, Object>> SETTINGS = new HashMap<>();

    /** Set for the whole pack and only once a pipeline first draws: of no dimension's own, and not there yet when it is built. */
    private static final java.util.Set<String> NOT_ITS_OWN = java.util.Set.of("reloadRequired", "blockStateIds", "blockTypeIds");
    /** A pipeline is being built ahead: the world on screen is not to be built anew for its sake. */
    private static boolean building;

    public static boolean building() {
        return building;
    }

    /** Whether the pack in use can stand built for two dimensions: its storage buffers, if any, serve only the last one built. */
    private static boolean packAllows() throws ReflectiveOperationException {
        Object pack = ((Optional<?>) currentPack.invoke(null)).orElse(null);
        return pack != null && ((Map<?, ?>) pack.getClass().getMethod("getBufferObjects").invoke(pack)).isEmpty();
    }

    private static boolean ofPack(Object pipeline) {
        return pipeline != null && pipeline.getClass().getSimpleName().equals("IrisRenderingPipeline");
    }

    /** Whether a crossing is changing the level just now. */
    private static boolean crossing;
    private static ResourceKey<Level> failed;

    static void crossing(boolean on) {
        crossing = on;
    }

    private static boolean look() {
        if (looked) return there;
        looked = true;
        try {
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
            Class<?> manager = Class.forName("net.irisshaders.iris.pipeline.PipelineManager");
            Class<?> id = Class.forName("net.irisshaders.iris.shaderpack.materialmap.NamespacedId");
            Class<?> world = Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings");
            getManager = iris.getMethod("getPipelineManager");
            currentDimension = iris.getMethod("getCurrentDimension");
            currentPack = iris.getMethod("getCurrentPack");
            prepare = manager.getMethod("preparePipeline", id);
            pipelines = manager.getDeclaredField("pipelinesPerDimension");
            pipelines.setAccessible(true);
            counter = manager.getDeclaredField("versionCounterForSodiumShaderReload");
            counter.setAccessible(true);
            settings = world.getField("INSTANCE").get(null);
            there = true;
        } catch (Throwable t) {
            there = false;
        }
        return there;
    }

    /** What a pipeline set for the whole renderer as it was built: put back when it is taken up again. */
    private static Map<Field, Object> readSettings() throws IllegalAccessException {
        Map<Field, Object> out = new HashMap<>();
        for (Field f : settings.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || NOT_ITS_OWN.contains(f.getName())) continue;
            f.setAccessible(true);
            out.put(f, f.get(settings));
        }
        return out;
    }

    private static void writeSettings(Map<Field, Object> from) throws IllegalAccessException {
        for (Map.Entry<Field, Object> e : from.entrySet()) e.getKey().set(settings, e.getValue());
    }

    /** Iris is about to take apart all it built. Returns true when it is kept, for the way back through a window. */
    public static boolean keep(Object manager) {
        try {
            if (!crossing || !ClientConfig.keepShaders() || !look()) {
                SETTINGS.clear();
                failed = null;
                return false;
            }
            Map<?, ?> built = (Map<?, ?>) pipelines.get(manager);
            Object to = currentDimension.invoke(null);
            if (!packAllows() || built.isEmpty() || (built.size() >= MOST && !built.containsKey(to))) {
                SETTINGS.clear();
                return false;
            }
            counter.setInt(manager, counter.getInt(manager) + 1);
            return true;
        } catch (Throwable t) {
            WitchsAtelier.LOGGER.debug("shader pipelines are not kept", t);
            return false;
        }
    }

    /** Iris took up the pipeline of {@code dimension}, new or kept. */
    public static void prepared(Object dimension) {
        if (!look()) return;
        try {
            Map<Field, Object> was = SETTINGS.get(dimension);
            if (was == null) SETTINGS.put(dimension, readSettings());
            else if (crossing) writeSettings(was);
        } catch (Throwable t) {
            WitchsAtelier.LOGGER.debug("shader settings are not kept", t);
        }
    }

    private static Object nether;
    private static boolean noNether;

    /**
     * What a pack is to take the labyrinth for: the Nether, which has a roof as well, instead of the overworld with its sky and
     * sun. Null where nothing is to be changed: elsewhere, and with a pack that names the labyrinth itself.
     */
    public static Object roofed(Object own) {
        ClientLevel level = Minecraft.getInstance().level;
        if (own == null || level == null || level.dimension() != LabyrinthDragonEntity.LABYRINTH) return null;
        try {
            return look() && !named(own) ? nether() : null;
        } catch (Throwable t) {
            noNether = true;
            WitchsAtelier.LOGGER.debug("the shader pack is not told of the labyrinth's roof", t);
            return null;
        }
    }

    private static Object nether() throws ReflectiveOperationException {
        if (nether == null && !noNether) {
            nether = prepare.getParameterTypes()[0].getConstructor(String.class, String.class)
                    .newInstance(Level.NETHER.location().getNamespace(), Level.NETHER.location().getPath());
        }
        return nether;
    }

    /** Whether the pack in use has something of its own for that dimension. */
    private static boolean named(Object dimension) throws ReflectiveOperationException {
        Object pack = ((Optional<?>) currentPack.invoke(null)).orElse(null);
        return pack != null && ((Map<?, ?>) pack.getClass().getMethod("getDimensionMap").invoke(pack)).containsKey(dimension);
    }

    /** The name Iris builds the pipeline of a dimension under. */
    private static Object nameOf(ResourceKey<Level> dim, String dimType) throws ReflectiveOperationException {
        Class<?> id = prepare.getParameterTypes()[0];
        var make = id.getConstructor(String.class, String.class);
        Object own = make.newInstance(dim.location().getNamespace(), dim.location().getPath());
        Object pack = ((Optional<?>) currentPack.invoke(null)).orElse(null);
        if (pack == null) return null;
        Map<?, ?> named = (Map<?, ?>) pack.getClass().getMethod("getDimensionMap").invoke(pack);
        if (named.containsKey(own)) return own;
        if (dim == LabyrinthDragonEntity.LABYRINTH) return nether();
        Minecraft mc = Minecraft.getInstance();
        ResourceLocation type = ResourceLocation.tryParse(dimType);
        ResourceLocation effects = type == null || mc.level == null ? null
                : mc.level.registryAccess().registry(Registries.DIMENSION_TYPE).flatMap(r -> r.getOptional(type)).map(t -> t.effectsLocation()).orElse(null);
        if (Level.END.location().equals(effects) || Level.NETHER.location().equals(effects)) return make.newInstance(effects.getNamespace(), effects.getPath());
        return own;
    }

    /** Whether the pack is still to be built for a dimension seen through a window. */
    public static boolean missing(ResourceKey<Level> dim, String dimType) {
        if (dim.equals(failed) || !ClientConfig.keepShaders() || !look()) return false;
        try {
            Object name = nameOf(dim, dimType);
            Map<?, ?> built = (Map<?, ?>) pipelines.get(getManager.invoke(null));
            Object mine = built.get(currentDimension.invoke(null));
            return name != null && ofPack(mine) && packAllows() && built.size() < MOST && !built.containsKey(name);
        } catch (Throwable t) {
            failed = dim;
            WitchsAtelier.LOGGER.debug("no shader pack can be built ahead for {}", dim.location(), t);
            return false;
        }
    }

    /** Builds the pack for a dimension seen through a window, and takes up this one's again. */
    public static void build(ResourceKey<Level> dim, String dimType) {
        try {
            Object manager = getManager.invoke(null), here = currentDimension.invoke(null), name = nameOf(dim, dimType);
            if (name == null) return;
            Map<Field, Object> mine = readSettings();
            Field reload = settings.getClass().getDeclaredField("reloadRequired");
            reload.setAccessible(true);
            boolean due = reload.getBoolean(settings);
            long started = System.nanoTime();
            building = true;
            try {
                prepare.invoke(manager, name);
            } finally {
                prepare.invoke(manager, here);
                writeSettings(mine);
                reload.setBoolean(settings, due);
                building = false;
            }
            Map<?, ?> built = (Map<?, ?>) pipelines.get(manager);
            if (!ofPack(built.get(name))) {
                built.remove(name);
                SETTINGS.remove(name);
                failed = dim;
                return;
            }
            WitchsAtelier.LOGGER.info("The shader pack is ready for {} before she goes there ({} ms)", dim.location(), (System.nanoTime() - started) / 1_000_000);
        } catch (Throwable t) {
            failed = dim;
            WitchsAtelier.LOGGER.warn("The shader pack could not be built ahead for {}", dim.location(), t);
        }
    }
}
