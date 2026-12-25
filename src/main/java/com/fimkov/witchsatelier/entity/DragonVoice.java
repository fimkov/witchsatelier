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
        HURT(72, new Layer(ModSounds.DRAGON_HURT, 0), new Layer(ModSounds.DRAGON_HURT_DEEP, 1)),
        DEATH(200, new Layer(ModSounds.DRAGON_DEATH, 0), new Layer(ModSounds.DRAGON_DEATH_CHEST, 2), new Layer(ModSounds.DRAGON_DEATH_BREATH, 34)),
        STEP(96, new Layer(ModSounds.DRAGON_STEP, 0));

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
        Vec3 from = dragon.position().add(0, call == Call.STEP ? 0.5 : 6, 0);
        for (Layer l : call.layers) due.add(new Due(now + l.delay, l.sound.get(), from, pitch, volume, false, call.reach));
        if (call == Call.ROAR || call == Call.DEATH) for (int k = 0; k < 3; k++)
            due.add(new Due(now + 2 + k * 9, ModSounds.DRAGON_FAR.get(), from, 1, volume * (1 - 0.32f * k), true, call.reach));
        tick();
    }

    void tick() {
        if (due.isEmpty() || !(dragon.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        due.removeIf(d -> {
            if (d.at > now) return false;
            var packet = new ClientboundSoundPacket(Holder.direct(d.sound), dragon.getSoundSource(), d.from.x, d.from.y, d.from.z, d.volume, d.pitch, dragon.getRandom().nextLong());
            for (ServerPlayer p : level.players()) {
                double off = p.getEyePosition().distanceTo(d.from);
                if (off > d.reach) continue;
                boolean hearsFar = off > FAR && (d.reach > 150);
                if (hearsFar == d.far) p.connection.send(packet);
            }
            return true;
        });
    }
}
