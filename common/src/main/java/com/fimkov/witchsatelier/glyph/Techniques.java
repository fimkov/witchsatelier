package com.fimkov.witchsatelier.glyph;

import com.fimkov.witchsatelier.advancement.MagicTrigger;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModAttachments;
import com.fimkov.witchsatelier.network.Net;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

public final class Techniques {
    private Techniques() {}

    public static boolean knowsImaginedRing(ServerPlayer p) {
        return ModAttachments.IMAGINED_RING.get(p);
    }

    public static void learnImaginedRing(ServerPlayer p) {
        if (knowsImaginedRing(p)) return;
        ModAttachments.IMAGINED_RING.set(p, true);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.4f);
        MagicTrigger.fire(p, "imagined_ring");
        sync(p);
    }

    public static void sync(ServerPlayer p) {
        if (p.connection == null || !p.connection.hasChannel(Payloads.Techniques.TYPE)) return;
        Net.toPlayer(p, new Payloads.Techniques(knowsImaginedRing(p), com.fimkov.witchsatelier.spell.WindHabit.of(p)));
    }
}
