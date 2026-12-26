package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.registry.ModSounds;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.ArrayList;
import java.util.List;

/**
 * The labyrinth dragon's voice: the game's own great beasts sounded together, each deepened (in sounds.json) and set in a
 * few ticks after the other, so that none is known by itself. Across the city only its weight arrives, and the cavern
 * answers after it.
 */
final class DragonVoice {
    /** One sound of several: when it sets in, in ticks. */
    private record Layer(DeferredHolder<SoundEvent, SoundEvent> sound, int delay) {}

    enum Call {
        ROAR(200, new Layer(ModSounds.DRAGON_ROAR, 0), new Layer(ModSounds.DRAGON_ROAR_DEEP, 0), new Layer(ModSounds.DRAGON_ROAR_THROAT, 1), new Layer(ModSounds.DRAGON_ROAR_CHEST, 3)),
        GROWL(56, new Layer(ModSounds.DRAGON_GROWL, 0), new Layer(ModSounds.DRAGON_GROWL_DEEP, 2)),
        /** Not its own: masonry that comes down. */
        RUMBLE(200, new Layer(ModSounds.DRAGON_COLLAPSE, 0), new Layer(ModSounds.DRAGON_COLLAPSE_DEEP, 2)),
        HURT(72, new Layer(ModSounds.DRAGON_HURT, 0), new Layer(ModSounds.DRAGON_HURT_DEEP, 1)),
        DEATH(200, new Layer(ModSounds.DRAGON_DEATH, 0), new Layer(ModSounds.DRAGON_DEATH_CHEST, 2), new Layer(ModSounds.DRAGON_DEATH_BREATH, 34));

        /** How far it carries, in blocks. The sounds' own reach in sounds.json is the same. */
        final int reach;
        private final Layer[] layers;

        Call(int reach, Layer... layers) {
            this.reach = reach;
            this.layers = layers;
        }
    }

    /** From here on it is heard as from across the city. */
    private static final double FAR = 60;

    /** Farther off than that the far cry sounds no fainter, and it is heard in every corner of its ground: whoever has called it down on them is to know. */
    private static final double FAINTEST = 120;

    private record Due(long at, SoundEvent sound, Vec3 from, float pitch, float volume, boolean far, int reach) {}

    private final LabyrinthDragonEntity dragon;
    private final List<Due> due = new ArrayList<>();

    DragonVoice(LabyrinthDragonEntity dragon) {
        this.dragon = dragon;
    }

    void say(Call call, float volume) {
        if (dragon.isSilent() || !(dragon.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        // one pitch for all, or they fall apart into several animals
        float pitch = 1 + dragon.getRandom().nextFloat() * 0.08f;
        Vec3 from = dragon.position().add(0, 6, 0);
        for (Layer l : call.layers) due.add(new Due(now + l.delay, l.sound.get(), from, pitch, volume, false, call.reach));
        if (call == Call.ROAR || call == Call.DEATH) for (int k = 0; k < 3; k++)
            due.add(new Due(now + 2 + k * 9, ModSounds.DRAGON_FAR.get(), from, 1, volume * (1 - 0.32f * k), true, call.reach));
        if (call == Call.RUMBLE) due.add(new Due(now + 3, ModSounds.DRAGON_COLLAPSE_DEEP.get(), from, 0.9f, volume, true, call.reach));
        tick();
    }

    private long rumbled;

    /** So much stone falling is heard over the whole city; a wall that goes piece by piece is one fall. */
    void rumble(float volume) {
        long now = dragon.level().getGameTime();
        if (now - rumbled < 24 && now >= rumbled) return;
        rumbled = now;
        say(Call.RUMBLE, volume);
    }

    void tick() {
        if (due.isEmpty() || !(dragon.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        due.removeIf(d -> {
            if (d.at > now) return false;
            var packet = new ClientboundSoundPacket(Holder.direct(d.sound), dragon.getSoundSource(), d.from.x, d.from.y, d.from.z, d.volume, d.pitch, dragon.getRandom().nextLong());
            for (ServerPlayer p : level.players()) {
                double off = p.getEyePosition().distanceTo(d.from);
                boolean hearsFar = off > FAR && (d.reach > 150);
                if (off > d.reach && !(hearsFar && dragon.within(p.position())) || hearsFar != d.far) continue;
                if (off <= FAINTEST) { p.connection.send(packet); continue; }
                Vec3 near = p.getEyePosition().lerp(d.from, FAINTEST / off);
                p.connection.send(new ClientboundSoundPacket(Holder.direct(d.sound), dragon.getSoundSource(), near.x, near.y, near.z, d.volume, d.pitch, dragon.getRandom().nextLong()));
            }
            return true;
        });
    }
}
