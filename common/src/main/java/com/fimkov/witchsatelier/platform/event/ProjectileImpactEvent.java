package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;

public final class ProjectileImpactEvent extends CancellableEvent {
    private final Projectile projectile;
    private final HitResult rayTraceResult;

    public ProjectileImpactEvent(Projectile projectile, HitResult rayTraceResult) {
        this.projectile = projectile;
        this.rayTraceResult = rayTraceResult;
    }

    public Projectile getProjectile() { return projectile; }

    public HitResult getRayTraceResult() { return rayTraceResult; }
}
