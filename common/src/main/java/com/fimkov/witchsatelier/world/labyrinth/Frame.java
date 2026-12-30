package com.fimkov.witchsatelier.world.labyrinth;


/**
 * A rectangle seen from one of its sides: {@code u} runs along that side, {@code v} into the rectangle, 0 being the row at the
 * side itself and what is less than 0 outside. Whatever is built in a frame can face any way.
 */
record Frame(CityStone s, int x0, int z0, int x1, int z1, int side) {
    int wide() {
        return side < 2 ? z1 - z0 + 1 : x1 - x0 + 1;
    }

    int deep() {
        return side < 2 ? x1 - x0 + 1 : z1 - z0 + 1;
    }

    int x(int u, int v) {
        return side == 0 ? x1 - v : side == 1 ? x0 + v : x0 + u;
    }

    int z(int u, int v) {
        return side == 2 ? z1 - v : side == 3 ? z0 + v : z0 + u;
    }

    /** Out of the rectangle on this side, into it, towards greater u, towards less. */
    int out() { return side; }
    int in() { return side ^ 1; }
    int more() { return side < 2 ? 2 : 0; }
    int less() { return side < 2 ? 3 : 1; }

    void set(int u, int y, int v, short b) {
        s.set(x(u, v), y, z(u, v), b);
    }

    void box(int u0, int y0, int v0, int u1, int y1, int v1, short b) {
        for (int u = u0; u <= u1; u++) for (int v = v0; v <= v1; v++) for (int y = y0; y <= y1; y++) set(u, y, v, b);
    }

    boolean spare(int u, int y, int v) {
        return s.spare(x(u, v), y, z(u, v));
    }

    boolean solid(int u, int y, int v) {
        return s.solid(x(u, v), y, z(u, v));
    }

    /** An opening with a round head in a wall lying along u: from {@code u0}, so many wide and high, through the rows v0 to v1. */
    void arch(int u0, int y0, int wide, int high, int v0, int v1, short with) {
        double r = wide / 2.0, spring = high - r;
        for (int i = 0; i < wide; i++) for (int k = 0; k < high; k++) {
            double a = i + 0.5 - r, b = k + 0.5 - spring;
            if (b > 0 && a * a + b * b > r * r + 0.2) continue;
            for (int v = v0; v <= v1; v++) set(u0 + i, y0 + k, v, with);
        }
    }
}
