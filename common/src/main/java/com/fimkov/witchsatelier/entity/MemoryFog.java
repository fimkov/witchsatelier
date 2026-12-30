package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.platform.event.PlayerTickEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The fog the knights' rite of forgetting leaves over a witch's memory of forbidden magic. While it lasts, a forbidden
 * glyph they complete (a ring closed on the ground, on a page or palm quire, with V, a page waking by itself, a Glyph
 * Plate set down, the soles of their shoes) does not cast: one small flower drops where it was, and the glyph rubs
 * itself out. Ordinary magic works as ever.
 * <p>
 * The fog lasts {@link #TICKS} of the player's own time on the server: it is a count of ticks kept in the player's data,
 * taken down only while the player is online, kept across relogs and through death. When it lifts, a quiet chime.
 */
public final class MemoryFog {
    public static final String KEY = "witchsatelier_memory_fog";
    /** Three hours online. */
    public static final int TICKS = 3 * 60 * 60 * 20;

    /** The small flowers a forgotten glyph turns into (no wither roses, nothing tall). */
    static final Item[] FLOWERS = {Items.POPPY, Items.DANDELION, Items.CORNFLOWER, Items.AZURE_BLUET, Items.OXEYE_DAISY,
            Items.ALLIUM, Items.BLUE_ORCHID, Items.LILY_OF_THE_VALLEY, Items.PINK_TULIP, Items.WHITE_TULIP};

    private MemoryFog() {}

    /** Ticks of fog left for this player, 0 when there is none. */
    public static int left(Player p) {
        return p.getPersistentData().getInt(KEY);
    }

    public static boolean active(Player p) {
        return left(p) > 0;
    }

    /** Lays the fog over the player's memory for its full length (again from the start if it was already there). */
    public static void start(Player p) {
        p.getPersistentData().putInt(KEY, TICKS);
    }

    public static void clear(Player p) {
        p.getPersistentData().remove(KEY);
    }

    /** Takes one tick off while the player is online (a player tick runs only then); a quiet chime when it lifts. */
    public static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        int t = left(p);
        if (t <= 0) return;
        if (t > 1) {
            p.getPersistentData().putInt(KEY, t - 1);
            return;
        }
        clear(p);
        p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.35f, 1.3f);
    }

    /** Whether this player, in the fog, has just completed a forbidden glyph that must not cast. */
    public static boolean forgets(@Nullable ServerPlayer p, SpellProgram program) {
        return p != null && active(p) && Taboo.forbidden(program);
    }

    /** One small flower where a forgotten glyph was, with a few petals and a soft chime. */
    public static ItemEntity bloom(ServerLevel level, Vec3 at) {
        ItemStack flower = new ItemStack(FLOWERS[level.random.nextInt(FLOWERS.length)]);
        ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, flower, 0, 0.12, 0);
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
        level.sendParticles(ParticleTypes.CHERRY_LEAVES, at.x, at.y + 0.1, at.z, 8, 0.25, 0.1, 0.25, 0);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5f, 1.6f);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AZALEA_LEAVES_PLACE, SoundSource.PLAYERS, 0.6f, 1.2f);
        return item;
    }

    public static boolean isFlower(ItemStack stack) {
        for (Item f : FLOWERS) if (stack.is(f)) return true;
        return false;
    }
}
