package com.fimkov.witchsatelier.client.fx;

/**
 * The Drawn style's flipbooks. A particle shows its {@code intro} drawings once, cycles the loop drawings, and
 * leaves through its {@code outro} drawings (changing shape, never fading). Each drawing is held for {@code hold}
 * ticks: on 2s or 3s, as hand-drawn animation is, picked from the tick age so it steps the same at any frame rate.
 */
public enum CelKind {
    //           frames intro outro hold size   along  tinted
    FLAME(8, 1, 2, 2, 0.20f, 0, false),
    BURST(6, 6, 0, 2, 0.55f, 0, false),
    PUFF(6, 1, 3, 3, 0.28f, 0, true),
    SPLASH(5, 5, 0, 2, 0.32f, 0, false),
    DROP(5, 1, 2, 2, 0.075f, 0, false),
    SICKLE(6, 1, 3, 2, 0.38f, 0, false),
    STREAK(5, 1, 2, 2, 0.075f, 4, false),
    STAR(6, 2, 2, 2, 0.17f, 0, true),
    BOLT(4, 0, 0, 2, 0.30f, 2, false);

    public final int frames, intro, outro, hold;
    public final float size;
    /** Drawn as a strip along the particle's flight, this many times longer than wide; 0 = a camera-facing square. */
    public final int along;
    /** Grey drawings, tinted by the particle's colour; the others carry their element's own palette. */
    public final boolean tinted;

    CelKind(int frames, int intro, int outro, int hold, float size, int along, boolean tinted) {
        this.frames = frames;
        this.intro = intro;
        this.outro = outro;
        this.hold = hold;
        this.size = size;
        this.along = along;
        this.tinted = tinted;
    }

    public int loop() {
        return frames - intro - outro;
    }

    /** True if the flipbook plays once through and the particle is gone after it. */
    public boolean once() {
        return loop() == 0 && outro == 0;
    }

    /**
     * The drawing for a particle of this kind at tick {@code age} of {@code lifetime}: intro drawings first, the
     * loop until the outro must start, then the outro, which ends exactly on the last tick.
     */
    public int frame(int age, int lifetime) {
        int step = Math.max(0, age) / hold;
        if (once()) return Math.min(frames - 1, step);
        int steps = Math.max(intro + outro, lifetime / hold);
        int outroStart = steps - outro;
        if (outro > 0 && step >= outroStart) return intro + loop() + Math.min(outro - 1, step - outroStart);
        if (step < intro) return step;
        int loop = loop();
        return loop <= 0 ? Math.max(0, intro - 1) : intro + (step - intro) % loop;
    }
}
