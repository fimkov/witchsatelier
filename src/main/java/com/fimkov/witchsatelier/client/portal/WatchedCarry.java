package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.windowway.WatchedCrossing;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Carries someone else across a pair of windows on this client, as {@link WatchedCrossing} tells of it: where she
 * stands on this screen, where she stood a tick ago and where she is on her way to, her look, her body's and head's
 * turn and her cape, all go through the pair together. Her new place from the server then comes in a few steps out of
 * the far window, and she walks on from where she was instead of sliding across the world.
 */
public final class WatchedCarry {
    private WatchedCarry() {}

    public static void carried(Payloads.WindowwayCarried p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity e = mc.level.getEntity(p.entity());
        // this client steps its own player through itself; whoever rides or is ridden goes with what carries them
        if (e == null || e == mc.player || e.isControlledByLocalInstance() || e.isPassenger() || e.isVehicle()) return;
        PortalFrame from = WindowwayClient.frame(p.from());
        WindowwayClient.Dest to = from == null ? null : WindowwayClient.dest(from);
        if (to == null || !to.here() || to.frame().id() != p.to()) return;
        if (!WatchedCrossing.atWindow(from, e.position().add(0, e.getBbHeight() / 2, 0))) return;
        carry(e, from, to.frame());
    }

    static void carry(Entity e, PortalFrame from, PortalFrame to) {
        double height = e.getBbHeight();
        float yaw = e.getYRot(), pitch = e.getXRot();
        float turn = WatchedCrossing.turn(from, to, yaw, pitch);
        float pitchNow = WatchedCrossing.look(from, to, yaw, pitch)[1];
        float pitchOld = WatchedCrossing.look(from, to, e.yRotO, e.xRotO)[1];
        // where she is on her way to: the last place the server told of, not yet reached on this screen
        Vec3 target = WatchedCrossing.feet(from, to, new Vec3(e.lerpTargetX(), e.lerpTargetY(), e.lerpTargetZ()), height);
        float yawTarget = e.lerpTargetYRot() + turn, pitchTarget = WatchedCrossing.look(from, to, e.lerpTargetYRot(), e.lerpTargetXRot())[1];
        Vec3 now = WatchedCrossing.feet(from, to, e.position(), height);
        Vec3 old = WatchedCrossing.feet(from, to, new Vec3(e.xo, e.yo, e.zo), height);
        Vec3 older = WatchedCrossing.feet(from, to, new Vec3(e.xOld, e.yOld, e.zOld), height);

        e.setPos(now);
        e.xo = old.x; e.yo = old.y; e.zo = old.z;
        e.xOld = older.x; e.yOld = older.y; e.zOld = older.z;
        // every yaw turns by the same amount, unwrapped, so nothing drawn between two ticks swings the long way round
        e.setYRot(yaw + turn);
        e.setXRot(pitchNow);
        e.yRotO += turn;
        e.xRotO = pitchOld;
        e.setDeltaMovement(PortalFrame.mapDir(from, to, e.getDeltaMovement()));
        if (e instanceof LivingEntity l) {
            l.yBodyRot += turn; l.yBodyRotO += turn;
            l.yHeadRot += turn; l.yHeadRotO += turn;
            // a turn of the head on its way is let go of: it was toward the near side's bearings
            l.lerpHeadTo(l.yHeadRot, 1);
        }
        if (e instanceof Player pl) {
            Vec3 cloak = WatchedCrossing.feet(from, to, new Vec3(pl.xCloak, pl.yCloak, pl.zCloak), height);
            Vec3 cloakO = WatchedCrossing.feet(from, to, new Vec3(pl.xCloakO, pl.yCloakO, pl.zCloakO), height);
            pl.xCloak = cloak.x; pl.yCloak = cloak.y; pl.zCloak = cloak.z;
            pl.xCloakO = cloakO.x; pl.yCloakO = cloakO.y; pl.zCloakO = cloakO.z;
        }
        e.lerpTo(target.x, target.y, target.z, yawTarget, pitchTarget, 3);
    }
}
