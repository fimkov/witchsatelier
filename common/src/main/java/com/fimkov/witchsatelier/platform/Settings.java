package com.fimkov.witchsatelier.platform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/** A set of settings with their names, ranges and what they are for. The loader keeps the values in a file of its own kind. */
public final class Settings {
    /** One setting. It has its default until the loader has read the file. */
    public static class Value<T> {
        private final List<String> path;
        private final String comment;
        private final T first;
        private Store<T> store;

        Value(List<String> path, String comment, T first) {
            this.path = path;
            this.comment = comment;
            this.first = first;
        }

        public List<String> path() { return path; }

        public String comment() { return comment; }

        public T getDefault() { return first; }

        public T get() { return store == null ? first : store.get(); }

        public void set(T value) {
            if (store == null) throw new IllegalStateException(String.join(".", path) + " is not loaded yet");
            store.set(value);
        }

        /** Where its value is kept; only the loaders call it. */
        public void keepIn(Store<T> store) { this.store = store; }
    }

    public interface Store<T> {
        T get();

        void set(T value);
    }

    public static final class BooleanValue extends Value<Boolean> {
        BooleanValue(List<String> path, String comment, boolean first) { super(path, comment, first); }
    }

    public static final class IntValue extends Value<Integer> {
        public final int min, max;

        IntValue(List<String> path, String comment, int first, int min, int max) {
            super(path, comment, first);
            this.min = min;
            this.max = max;
        }
    }

    public static final class DoubleValue extends Value<Double> {
        public final double min, max;

        DoubleValue(List<String> path, String comment, double first, double min, double max) {
            super(path, comment, first);
            this.min = min;
            this.max = max;
        }
    }

    private final List<Value<?>> values;

    private Settings(List<Value<?>> values) {
        this.values = values;
    }

    public List<Value<?>> values() { return values; }

    public static final class Builder {
        private final List<Value<?>> values = new ArrayList<>();
        private final Deque<String> group = new ArrayDeque<>();
        private String comment = "";

        public Builder comment(String comment) {
            this.comment = comment;
            return this;
        }

        public Builder push(String name) {
            group.addLast(name);
            return this;
        }

        public Builder pop() {
            group.removeLast();
            return this;
        }

        public BooleanValue define(String name, boolean first) {
            return add(new BooleanValue(path(name), comment, first));
        }

        public IntValue defineInRange(String name, int first, int min, int max) {
            return add(new IntValue(path(name), comment, first, min, max));
        }

        public DoubleValue defineInRange(String name, double first, double min, double max) {
            return add(new DoubleValue(path(name), comment, first, min, max));
        }

        public Settings build() { return new Settings(Collections.unmodifiableList(values)); }

        private List<String> path(String name) {
            List<String> p = new ArrayList<>(group);
            p.add(name);
            return List.copyOf(p);
        }

        private <V extends Value<?>> V add(V value) {
            values.add(value);
            comment = "";
            return value;
        }
    }
}
