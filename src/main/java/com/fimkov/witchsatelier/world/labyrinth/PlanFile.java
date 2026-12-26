package com.fimkov.witchsatelier.world.labyrinth;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * A plan as it is kept with the world. A city is only drawn up once: a later build of the mod may plan others, but what is not yet
 * generated of this one, and the places the rest of the mod asks for, must go on being those of the city people have walked in.
 */
final class PlanFile {
    private PlanFile() {}

    private static final int FORM = 2;

    static void write(LabyrinthPlan plan, Path to) throws IOException {
        Files.createDirectories(to.getParent());
        Path fresh = Files.createTempFile(to.getParent(), "plan", ".tmp");
        try {
            try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(fresh))))) {
                o.writeInt(FORM);
                o.writeLong(plan.seed);
                // the numbers of the blocks are only good for this run of the game: their names are kept
                List<String> names = CityBlocks.names();
                Map<Short, Integer> used = new LinkedHashMap<>();
                for (LabyrinthPlan.Part[] column : plan.parts) for (LabyrinthPlan.Part p : column) for (short k : p.kinds()) used.putIfAbsent(k, used.size());
                o.writeInt(used.size());
                for (short k : used.keySet()) o.writeUTF(names.get(k));
                for (LabyrinthPlan.Part[] column : plan.parts) for (LabyrinthPlan.Part p : column) {
                    o.writeShort(p.kinds().length);
                    for (short k : p.kinds()) o.writeShort(used.get(k));
                    if (!p.whole()) o.write(p.which());
                }
                byte[] walk = plan.walk.toByteArray();
                o.writeInt(walk.length);
                o.write(walk);
                put(o, plan.places);
            }
            try {
                Files.move(fresh, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(fresh, to, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(fresh);
        }
    }

    static LabyrinthPlan read(Path from) throws IOException {
        try (DataInputStream i = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(from))))) {
            int form = i.readInt();
            if (form != FORM) throw new IOException("a labyrinth kept in a form this build does not know: " + form);
            long seed = i.readLong();
            short[] ids = new short[i.readInt()];
            for (int k = 0; k < ids.length; k++) ids[k] = CityBlocks.of(i.readUTF());
            LabyrinthPlan.Part[][] parts = new LabyrinthPlan.Part[LabyrinthPlan.CHUNKS * LabyrinthPlan.CHUNKS][(LabyrinthPlan.TOP - LabyrinthPlan.BOTTOM) / 16];
            for (LabyrinthPlan.Part[] column : parts) for (int p = 0; p < column.length; p++) {
                short[] kinds = new short[i.readShort()];
                for (int k = 0; k < kinds.length; k++) kinds[k] = ids[i.readShort()];
                byte[] which = kinds.length == 1 ? null : i.readNBytes(4096);
                column[p] = new LabyrinthPlan.Part(kinds, which);
            }
            BitSet walk = BitSet.valueOf(i.readNBytes(i.readInt()));
            return new LabyrinthPlan(seed, parts, walk, (LabyrinthPlan.Places) get(i, LabyrinthPlan.Places.class));
        } catch (RuntimeException e) {
            throw new IOException(e);
        }
    }

    private static void put(DataOutputStream o, Object v) throws IOException {
        switch (v) {
            case Integer n -> o.writeInt(n);
            case Float f -> o.writeFloat(f);
            case String s -> o.writeUTF(s);
            case Enum<?> e -> o.writeUTF(e.name());
            case List<?> l -> {
                o.writeInt(l.size());
                for (Object one : l) put(o, one);
            }
            case Record r -> {
                for (RecordComponent c : r.getClass().getRecordComponents()) {
                    try {
                        c.getAccessor().setAccessible(true);
                        put(o, c.getAccessor().invoke(r));
                    } catch (ReflectiveOperationException e) {
                        throw new IOException(e);
                    }
                }
            }
            default -> throw new IOException("a plan holds a " + v.getClass());
        }
    }

    private static Object get(DataInputStream i, Type t) throws IOException {
        if (t == int.class || t == Integer.class) return i.readInt();
        if (t == float.class) return i.readFloat();
        if (t == String.class) return i.readUTF();
        if (t instanceof ParameterizedType list) {
            int n = i.readInt();
            List<Object> out = new ArrayList<>();
            for (int k = 0; k < n; k++) out.add(get(i, list.getActualTypeArguments()[0]));
            return List.copyOf(out);
        }
        Class<?> c = (Class<?>) t;
        if (c.isEnum()) {
            String name = i.readUTF();
            for (Object one : c.getEnumConstants()) if (((Enum<?>) one).name().equals(name)) return one;
            throw new IOException("no " + name + " in " + c);
        }
        RecordComponent[] parts = c.getRecordComponents();
        Object[] with = new Object[parts.length];
        for (int k = 0; k < parts.length; k++) with[k] = get(i, parts[k].getGenericType());
        try {
            var made = c.getDeclaredConstructor(Arrays.stream(parts).map(RecordComponent::getType).toArray(Class[]::new));
            made.setAccessible(true);
            return made.newInstance(with);
        } catch (ReflectiveOperationException e) {
            throw new IOException(e);
        }
    }
}
