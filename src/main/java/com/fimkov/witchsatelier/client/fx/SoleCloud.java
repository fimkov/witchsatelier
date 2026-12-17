package com.fimkov.witchsatelier.client.fx;

import net.minecraft.world.phys.Vec3;

/** Animated anchor of the glass cloud, measured from the soles of the posed boots. */
public record SoleCloud(Vec3 sole, Vec3 outward, Vec3 across, double visibility) {
    public static final int APPEAR = 8, DISSIPATE = 14;

    public double easedVisibility() {
        return visibility * visibility * (3 - 2 * visibility);
    }

    public record Silhouette(Vec3 left, Vec3 up) {}

    /** Project the cloud's rounded volume, with its broad face parallel to the soles, into the view plane. */
    public Silhouette silhouette(Vec3 viewLeft, Vec3 viewUp) {
        Vec3 along = outward.cross(across).scale(0.82);
        Vec3 depth = outward.scale(0.38);

        double acrossX = across.dot(viewLeft), acrossY = across.dot(viewUp);
        double alongX = along.dot(viewLeft), alongY = along.dot(viewUp);
        double depthX = depth.dot(viewLeft), depthY = depth.dot(viewUp);
        double xx = acrossX * acrossX + alongX * alongX + depthX * depthX;
        double yy = acrossY * acrossY + alongY * alongY + depthY * depthY;
        double xy = acrossX * acrossY + alongX * alongY + depthX * depthY;

        // The major and minor axes of the projected ellipsoid follow the soles from any camera angle.
        double angle = 0.5 * Math.atan2(2 * xy, xx - yy);
        double spread = Math.hypot(xx - yy, 2 * xy);
        double major = Math.sqrt((xx + yy + spread) * 0.5);
        double minor = Math.sqrt(Math.max(0, (xx + yy - spread) * 0.5));
        double cos = Math.cos(angle), sin = Math.sin(angle);
        Vec3 left = viewLeft.scale(cos).add(viewUp.scale(sin)).scale(major);
        // The cloud texture's outer rim is already about two thirds as tall as it is wide.
        Vec3 up = viewLeft.scale(-sin).add(viewUp.scale(cos)).scale(minor / 0.64);
        return new Silhouette(left, up);
    }
}
