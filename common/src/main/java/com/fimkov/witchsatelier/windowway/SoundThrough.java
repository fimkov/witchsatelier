package com.fimkov.witchsatelier.windowway;

import com.fimkov.witchsatelier.platform.event.PlayLevelSoundEvent;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Sounds carry through open windows. A sound made in front of a far window is heard at the near one too, coming out
 * of its opening: played for whoever stands before the near window at the point the sound maps to through the pair,
 * quieter for how far it was from the far window, and a little dulled. The server does it, so a far window in
 * another place or dimension carries its sounds as well as one in sight. It is sent straight to those players, never
 * played in a level again: a sound goes through one window once, and two windows that face each other do not echo.
 */
public final class SoundThrough {
    private SoundThrough() {}

    /** How far in front of the far window a sound is still caught by it. */
    static final double CATCH = 16;
    /** How far from the near window someone may stand and hear what comes through. */
    static final double HEAR = 32;
    /** What of its loudness a sound keeps for going through, at the far window itself. */
    static final float KEEP = 0.7f;
    /** A sound comes through a little lower, as through an opening into another room. */
    static final float DULL = 0.96f;

    public static void onSoundAt(PlayLevelSoundEvent.AtPosition e) {
        if (e.getLevel() instanceof ServerLevel level) carry(level, e.getPosition(), e.getSound(), e.getSource(), e.getNewVolume(), e.getNewPitch());
    }

    public static void onSoundAtEntity(PlayLevelSoundEvent.AtEntity e) {
        if (e.getLevel() instanceof ServerLevel level)
            carry(level, e.getEntity().position(), e.getSound(), e.getSource(), e.getNewVolume(), e.getNewPitch());
    }

    private static void carry(ServerLevel level, Vec3 pos, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch) {
        if (sound == null || volume <= 0) return;
        WindowwayService.lookingAt(level, pos, CATCH, (there, near, far) -> {
            float v = volume * KEEP * (float) Math.max(0, 1 - far.center().distanceTo(pos) / CATCH);
            if (v < 0.03f) return;
            Vec3 at = PortalFrame.mapPoint(far, near, pos);
            long seed = level.getRandom().nextLong();
            for (ServerPlayer p : there.players()) {
                if (near.side(p.getEyePosition()) <= 0 || p.distanceToSqr(near.center()) > HEAR * HEAR) continue;
                p.connection.send(new ClientboundSoundPacket(sound, source, at.x, at.y, at.z, v, pitch * DULL, seed));
            }
        });
    }
}
