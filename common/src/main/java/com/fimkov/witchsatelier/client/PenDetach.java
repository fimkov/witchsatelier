package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.SetupEvent;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Pulling the ink vial off the Stranger's pen, seen from outside and from the eyes: the hands come together in front of
 * the chest, the free hand grips the vial on the pen's top, gives it one slow twist, tightens, and with the pop draws
 * it away and down, swinging a little past before it settles; the pen hand gives a little at the pop. The vial is part
 * of the pen's model ({@code ink_attached}) until the pop.
 */
public final class PenDetach {
    private PenDetach() {}

    /** Ticks the follow-through after the pop lasts. */
    public static final int AFTER = 14;

    private static final class Track {
        boolean capped;
        int fullAt = -10000;
        int popAt = -10000;
    }

    private static final Map<LivingEntity, Track> TRACK = new WeakHashMap<>();

    public static void init() {
        Events.on(SetupEvent.Client.class, e -> e.enqueueWork(() -> ItemProperties.register(ModItems.INK_PEN.get(),
                ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "ink_attached"),
                (stack, level, entity, seed) -> InkPenItem.inkAttached(stack) && (entity == null || since(entity, 0) < 0) ? 1 : 0)));
        // a pen made at the pen-maker's table: its model hands over to the pen's own renderer (see PenGeometry)
        Events.on(SetupEvent.Client.class, e -> e.enqueueWork(() -> ItemProperties.register(ModItems.INK_PEN.get(),
                ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "custom"),
                (stack, level, entity, seed) -> stack.has(com.fimkov.witchsatelier.registry.ModComponents.PEN_LOOK.get()) ? 1 : 0)));
        // which hat is on a hat block, which herbs are in a bundle
        Events.on(SetupEvent.Client.class, e -> e.enqueueWork(() -> {
            for (var b : java.util.List.of(ModItems.HAT_BLOCK, ModItems.HERB_BUNDLE)) ItemProperties.register(b.get(), ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "kind"), (stack, level, entity, seed) -> {
                var on = stack.getOrDefault(net.minecraft.core.component.DataComponents.BLOCK_STATE, net.minecraft.world.item.component.BlockItemStateProperties.EMPTY);
                Integer k = on.get(b == ModItems.HAT_BLOCK ? com.fimkov.witchsatelier.block.HatBlock.KIND : com.fimkov.witchsatelier.block.HerbBundleBlock.KIND);
                return k == null ? 0 : k / 8f;
            });
        }));
    }

    /** Ticks into pulling the vial off (with the frame's fraction), or -1 when not pulling. */
    public static float pulling(LivingEntity e, float partial) {
        update(e);
        if (!e.isUsingItem() || !InkPenItem.inkAttached(e.getUseItem())) {
            // a full pull the client has finished, waiting a tick or two for the server's word that the vial is off
            Track t = TRACK.get(e);
            return t != null && t.capped && e.tickCount - t.fullAt <= 6 ? InkPenItem.DETACH_TICKS : -1;
        }
        return Math.min(InkPenItem.DETACH_TICKS, e.getTicksUsingItem() + partial);
    }

    /** Ticks since the vial came off, while its follow-through lasts, or -1. A pull let go early does not pop. */
    public static float since(LivingEntity e, float partial) {
        update(e);
        Track t = TRACK.get(e);
        if (t == null) return -1;
        float s = e.tickCount - t.popAt + partial;
        return s >= 0 && s < AFTER ? s : -1;
    }

    /**
     * The pop is the moment the pen in hand turns from capped to plain, within a little of a full pull: that is when the
     * server's word of it arrives, for the puller and for those watching alike. (A local player who keeps the key down
     * may start a fresh pull of the still-capped pen in the tick between; that does not count.)
     */
    private static void update(LivingEntity e) {
        Track t = TRACK.get(e);
        boolean capped = InkPenItem.inkAttached(e.getMainHandItem()) || InkPenItem.inkAttached(e.getOffhandItem());
        if (t == null) {
            if (!capped) return;
            TRACK.put(e, t = new Track());
        }
        if (e.isUsingItem() && InkPenItem.inkAttached(e.getUseItem()) && e.getTicksUsingItem() >= InkPenItem.DETACH_TICKS - 3)
            t.fullAt = e.tickCount;
        if (t.capped && !capped && e.tickCount - t.fullAt <= 10 && e.tickCount - t.popAt >= AFTER
                && (e.getMainHandItem().getItem() instanceof InkPenItem || e.getOffhandItem().getItem() instanceof InkPenItem))
            t.popAt = e.tickCount;
        t.capped = capped;
    }

    static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static float spring(float t) {
        t = Mth.clamp(t, 0, 1);
        return 1 - (float) Math.exp(-5 * t) * Mth.cos(t * 9.5f);
    }

    /**
     * The arms while the vial is pulled off and just after; false when there is nothing to show. Values for one
     * frame, all in [0, 1]: {@code hold} how far the hands are gathered at the pen, {@code twist} the twist's arc,
     * {@code tight} the tightening before the pop, {@code fling} the free hand's swing away after it.
     */
    record Phase(float hold, float twist, float tight, float fling, float recoil, float flip, float drop) {}

    static Phase phase(LivingEntity e, float partial) {
        float s = since(e, partial);
        float p = s >= 0 ? -1 : pulling(e, partial);
        if (p >= 0) {
            float hold = smooth(p / 5f);
            float twist = Mth.sin(Mth.clamp((p - 5) / 8f, 0, 1) * Mth.PI);
            float tight = smooth((p - 12) / 6f);
            return new Phase(hold, twist, tight, 0, 0, hold, 0);
        }
        if (s < 0) return null;
        float u = s / AFTER;
        float hold = 1 - smooth(u / 0.55f);
        float fling = u < 0.18f ? smooth(u / 0.18f) : 1 - spring((u - 0.18f) / 0.82f);
        float recoil = Mth.sin(Mth.clamp(u / 0.4f, 0, 1) * Mth.PI);
        return new Phase(hold, 0, 1 - smooth(u / 0.15f), fling, recoil, hold, smooth((u - 0.4f) / 0.6f));
    }

    /** Third person: lays the arms, at the end of the model's own setup. True when it did. */
    /** The arms as the model left them, for the frame last posed: both mixins pose, and the second must not add twice. */
    private static LivingEntity lastE;
    private static float lastAge = Float.NaN;
    private static final float[] BASE = new float[6];

    static boolean pose(LivingEntity e, ModelPart rightArm, ModelPart leftArm, float age) {
        Phase ph = phase(e, age - e.tickCount);
        if (ph == null) return false;
        if (e == lastE && age == lastAge) {
            rightArm.xRot = BASE[0]; rightArm.yRot = BASE[1]; rightArm.zRot = BASE[2];
            leftArm.xRot = BASE[3]; leftArm.yRot = BASE[4]; leftArm.zRot = BASE[5];
        } else {
            lastE = e;
            lastAge = age;
            BASE[0] = rightArm.xRot; BASE[1] = rightArm.yRot; BASE[2] = rightArm.zRot;
            BASE[3] = leftArm.xRot; BASE[4] = leftArm.yRot; BASE[5] = leftArm.zRot;
        }
        boolean penRight = (e.getMainHandItem().getItem() instanceof InkPenItem) == (e.getMainArm() == HumanoidArm.RIGHT);
        ModelPart pen = penRight ? rightArm : leftArm, free = penRight ? leftArm : rightArm;
        float in = penRight ? -1 : 1; // the pen arm's inward yaw; the free arm's is the opposite
        float h = ph.hold();
        pen.xRot = Mth.lerp(h, pen.xRot, -1.2f) + 0.07f * ph.tight() + 0.3f * ph.recoil();
        pen.yRot = Mth.lerp(h, pen.yRot, in * 0.6f) + in * 0.16f * ph.twist();
        pen.zRot = Mth.lerp(h, pen.zRot, 0);
        free.xRot = Mth.lerp(h, free.xRot, -0.8f) + 0.1f * ph.twist() + 0.14f * ph.tight() + 0.55f * ph.fling();
        free.yRot = Mth.lerp(h, free.yRot, -in * 0.85f) + in * 0.85f * ph.fling();
        free.zRot = Mth.lerp(h, free.zRot, 0) + in * 0.25f * ph.fling();
        return true;
    }
}
