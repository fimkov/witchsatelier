package com.fimkov.witchsatelier.entity;

/**
 * The labyrinth dragon's measures in blocks, standing at rest, facing +z of its own frame with its feet at y 0. The drawn
 * body and the server's hit boxes are both laid out by these, so what is seen is what is struck.
 */
public final class DragonBody {
    private DragonBody() {}

    /** The box it walks with: narrower than the body with its legs apart, so it fits the labyrinth's wide streets. */
    public static final float WIDTH = 4.6f, HEIGHT = 6.2f;
    /** Height of the back's line over the ground at the shoulders and at the hips. */
    public static final float SHOULDER_Y = 5.4f, HIP_Y = 5.0f;
    /** Forelegs' and hind legs' distance from the middle, forward and back, and either side. */
    public static final float SHOULDER_Z = 2.6f, HIP_Z = -2.6f, FORE_X = 1.25f, HIND_X = 1.35f;
    /** Lengths: neck from the chest to the back of the head, head to the tip of the snout, tail from the hips to the fork's tips. */
    public static final float NECK = 6.6f, HEAD = 3.2f, TAIL = 13.5f;
    /** Where the head hangs when it stands and looks ahead: up and forward of the middle. */
    public static final float HEAD_Y = 8.2f, HEAD_Z = 7.2f;
    /** Each wing from the shoulder to its tip, spread. */
    public static final float WING = 13f;
    /** The highest step its legs take without a leap: a low wall, a flat roof beside a stair. */
    public static final float STEP = 3.1f;
}
