package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.entity.FerryEntity;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Whoever walks about on the deck of the ferry goes along with it, and does not fall over the rail; a jump takes one over it
 * all the same. Everybody sees to it for themselves, as only their own side knows where they are at this moment.
 */
public final class FerryRide {
    private static int on = -1;

    private FerryRide() {}

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.isPaused()) return;
        if (p.isPassenger() || p.isSpectator() || p.getAbilities().flying) { on = -1; return; }
        FerryEntity f = null;
        for (FerryEntity q : p.level().getEntitiesOfClass(FerryEntity.class, p.getBoundingBox().inflate(2, 4, 2))) f = q;
        if (f == null) { on = -1; return; }
        Vec3 by = f.position().subtract(f.xo, f.yo, f.zo), at = f.local(p.position().add(by));
        boolean over = Math.abs(at.x) < FerryEntity.WIDE && Math.abs(at.z) < FerryEntity.LONG && at.y > FerryEntity.DECK - 0.3 && at.y < FerryEntity.DECK + 3;
        if (!over) { on = -1; return; }
        Vec3 to = at, in = f.railed(at);
        if (at.y < FerryEntity.DECK + 0.9) {
            if (on == f.getId()) to = in;
            else if (in.distanceToSqr(at) < 1e-6 && at.x > -2.4) on = f.getId();
        }
        if (at.x < -3) on = -1;
        Vec3 w = f.world(f.position(), to.x, to.y, to.z);
        if (w.distanceToSqr(p.position()) > 1e-10) p.setPos(w.x, w.y, w.z);
    }
}
