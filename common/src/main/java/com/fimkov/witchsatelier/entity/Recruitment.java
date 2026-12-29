package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.platform.event.CancellableEvent;
import com.fimkov.witchsatelier.advancement.MagicTrigger;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.RecruitPayloads;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.platform.EventPriority;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.AttackEntityEvent;
import com.fimkov.witchsatelier.platform.event.LivingDamageEvent;
import com.fimkov.witchsatelier.platform.event.LivingIncomingDamageEvent;
import com.fimkov.witchsatelier.platform.event.PlayerEvent;
import com.fimkov.witchsatelier.platform.event.PlayerInteractEvent;
import com.fimkov.witchsatelier.platform.event.ServerStoppedEvent;
import com.fimkov.witchsatelier.platform.event.ServerTickEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A Brimhat does not kill the witch it fights: it wants her. Its harm never leaves a player with less than a heart, and
 * once she is down to half her health (some seconds into the fight) it catches her: it steps up close out of its smoke,
 * she is held where she stands, the other Brimhats about stop, and it asks her to join them.
 * <p>
 * The asking is a scene on her own client ({@code client.fx.RecruitScene}); the server only holds her, keeps the stage
 * and takes her answers ({@link RecruitPayloads.Answer}). Her first no is asked again; a second no (or no answer for a
 * minute) and it says she is not ready, and goes back into the dark: she is free, and no Brimhat asks her again for a
 * day. A yes, and it puts its hat on her: her own hat goes to her bag (or to the ground), the Brimhat's Hat goes on with
 * the Curse of Binding, and it gives her a forbidden page and blood ink to draw it with. Wearing the hat, she passes as
 * one of them ({@link BrimhatEntity#wearsBrimhatHat}), and the Knights Moralis take her for one too.
 * <p>
 * One scene at a time per witch and per Brimhat. It ends at once, freeing her, if the Brimhat dies or is far, if she
 * dies, changes world or leaves the game.
 */
public final class Recruitment {
    private Recruitment() {}

    /** The stages, as sent to her client. */
    public static final int ASK = 0, ASK_AGAIN = 1, REFUSED = 2, BINDING = 3, END = 4;

    /** What a Brimhat's harm always leaves her while it may still ask: a heart. */
    public static final float KEEP_HEALTH = 2f;
    /** How long into a fight (since its first harm) before a Brimhat catches her, so that it is a fight first. */
    public static final int CATCH_DELAY = 80;
    /** A fight is over after this long without a Brimhat's harm. */
    static final int FIGHT_FORGET = 600;
    /** How long harm the world does her after a Brimhat's blow still counts as the Brimhat's. */
    static final int KNOCK_TICKS = 200;
    /** How far the Brimhat may be (catching, and while the scene plays) before it is called off. */
    public static final double REACH = 24;
    /** How close it steps up to her when it catches her. */
    static final double FACE_TO_FACE = 2.4;
    /** How far the other Brimhats stand down. */
    static final double STAND_DOWN = 40;
    /** After she refuses, no Brimhat asks her again for this long: a Minecraft day. */
    public static final int COOLDOWN = 24000;
    /** No answer for this long counts as no. */
    public static final int ANSWER_TIMEOUT = 1200;
    /** The not-ready line, his step back into the dark, and the world back. */
    public static final int REFUSE_TICKS = 100;
    /** The yes: her hat off, the Brimhat's Hat on, the gift, the end; ticks from the yes (the client's cutscene keeps time with these). */
    public static final int HAT_OFF = 50, HAT_ON = 150, GIFT = 180, BIND_END = 240;

    public static final String COOLDOWN_KEY = "witchsatelier_recruit_cooldown";

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, Fight> FIGHTS = new HashMap<>();

    private record Fight(long first, long last, int brimhat) {}

    private static final class Session {
        final ServerPlayer victim;
        final BrimhatEntity brimhat;
        final Vec3 anchor;
        Vec3 brimhatAnchor;
        final boolean hadNoAi;
        int stage = ASK, age;

        Session(ServerPlayer victim, BrimhatEntity brimhat) {
            this.victim = victim;
            this.brimhat = brimhat;
            this.anchor = victim.position();
            this.brimhatAnchor = brimhat.position();
            this.hadNoAi = brimhat.isNoAi();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** Whether this player is held in a Brimhat's scene now. */
    public static boolean held(LivingEntity e) {
        return e instanceof Player && SESSIONS.containsKey(e.getUUID());
    }

    /** Whether this Brimhat is asking someone now. */
    public static boolean asking(BrimhatEntity b) {
        for (Session s : SESSIONS.values()) if (s.brimhat == b) return true;
        return false;
    }

    /** The stage of her scene, or -1. */
    public static int stageOf(Player p) {
        Session s = SESSIONS.get(p.getUUID());
        return s == null ? -1 : s.stage;
    }

    /** Whether no Brimhat may ask her now: she refused not long ago. */
    public static boolean coolingDown(ServerPlayer p) {
        return p.getPersistentData().getLong(COOLDOWN_KEY) > p.serverLevel().getGameTime();
    }

    /** Whether a Brimhat may catch her at all: a witch in the game, not one of them already, not refused of late, not in another scene. */
    public static boolean catchable(ServerPlayer p) {
        if (p.isCreative() || p.isSpectator() || !p.isAlive() || p.isRemoved()) return false;
        if (BrimhatEntity.wearsBrimhatHat(p) || coolingDown(p) || held(p) || RiteSession.inRite(p)) return false;
        return true;
    }

    /** The Brimhat whose harm this is: its own blow or spell, or what the world did to her soon after it struck. */
    static @Nullable BrimhatEntity brimhatOf(ServerPlayer p, DamageSource source) {
        Entity by = source.getEntity(), direct = source.getDirectEntity();
        if (by instanceof BrimhatEntity b) return b;
        if (direct instanceof BrimhatEntity b) return b;
        if (direct instanceof Projectile pr && pr.getOwner() instanceof BrimhatEntity b) return b;
        if (by == null && p.getLastHurtByMob() instanceof BrimhatEntity b && p.tickCount - p.getLastHurtByMobTimestamp() < KNOCK_TICKS) return b;
        return null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the fight

    /** Last word on a blow to a player: a Brimhat that may still ask her never leaves her with less than a heart. */
    public static void onDamage(LivingDamageEvent.Pre e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getNewDamage() <= 0) return;
        if (held(p)) {
            e.setNewDamage(0);
            return;
        }
        DamageSource source = e.getSource();
        BrimhatEntity b = brimhatOf(p, source);
        if (b == null || !catchable(p) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        long now = p.serverLevel().getGameTime();
        Fight f = FIGHTS.get(p.getUUID());
        FIGHTS.put(p.getUUID(), new Fight(f == null || now - f.last() > FIGHT_FORGET ? now : f.first(), now, b.getId()));
        float dealt = Math.max(0, e.getNewDamage() - p.getAbsorptionAmount());
        if (p.getHealth() - dealt < KEEP_HEALTH) e.setNewDamage(p.getAbsorptionAmount() + Math.max(0, p.getHealth() - KEEP_HEALTH));
    }

    /** For the harness and the tests: a fight with this Brimhat that began {@code ago} ticks back. */
    public static void noteFight(ServerPlayer p, BrimhatEntity b, int ago) {
        long now = p.serverLevel().getGameTime();
        FIGHTS.put(p.getUUID(), new Fight(now - ago, now, b.getId()));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the scene

    /**
     * Catches her: the Brimhat steps up before her, she is held, the others stand down, and her client is told to ask.
     * Whether she may be caught is the caller's to judge ({@link #catchable}); does nothing if either is in a scene.
     */
    public static boolean begin(ServerPlayer p, BrimhatEntity b) {
        if (SESSIONS.containsKey(p.getUUID()) || asking(b) || !b.isAlive() || b.level() != p.level()) return false;
        ServerLevel sl = p.serverLevel();
        FIGHTS.remove(p.getUUID());
        // its own spells end: nothing it cast goes on hurting her or binding her while it asks
        for (ActiveSpell s : GlyphService.activeSpells(sl))
            if (!s.stopped() && b.getUUID().equals(s.caster)) GlyphService.stop(sl, s);
        stepUp(sl, b, p);
        Session s = new Session(p, b);
        b.setNoAi(true);
        b.getNavigation().stop();
        b.setTarget(null);
        b.setDeltaMovement(Vec3.ZERO);
        face(b, p);
        SESSIONS.put(p.getUUID(), s);
        standDown(s);
        p.stopUsingItem();
        p.clearFire();
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
        if (p.containerMenu != p.inventoryMenu) p.closeContainer();
        sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_PREPARE_MIRROR, SoundSource.HOSTILE, 0.8f, 0.6f);
        send(s);
        com.fimkov.witchsatelier.WitchsAtelier.LOGGER.debug("[recruit] {} caught by brimhat {}", p.getName().getString(), b.getId());
        return true;
    }

    /** It steps out of its smoke right before her, on her side of where it stood, if there is room. */
    private static void stepUp(ServerLevel sl, BrimhatEntity b, ServerPlayer p) {
        Vec3 d = b.position().subtract(p.position());
        Vec3 flat = new Vec3(d.x, 0, d.z);
        if (flat.lengthSqr() < 1e-4) flat = Vec3.directionFromRotation(0, p.getYRot());
        flat = flat.normalize();
        if (d.horizontalDistance() < FACE_TO_FACE + 0.6) return;
        Vec3 to = p.position().add(flat.scale(FACE_TO_FACE));
        Vec3 from = b.position();
        var box = b.getBoundingBox().move(to.subtract(from));
        if (!sl.noCollision(b, box)) return;
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, from.x, from.y + 1, from.z, 15, 0.3, 0.6, 0.3, 0.02);
        b.teleportTo(to.x, to.y, to.z);
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, to.x, to.y + 1, to.z, 15, 0.3, 0.6, 0.3, 0.02);
        sl.playSound(null, to.x, to.y, to.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1f, 0.8f);
    }

    private static void face(BrimhatEntity b, LivingEntity at) {
        Vec3 d = at.position().subtract(b.position());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        b.setYRot(yaw);
        b.setYHeadRot(yaw);
        b.setYBodyRot(yaw);
        double dy = at.getEyeY() - b.getEyeY();
        b.setXRot((float) -Math.toDegrees(Math.atan2(dy, d.horizontalDistance())));
    }

    /** The others about her let her be while it asks. */
    private static void standDown(Session s) {
        for (BrimhatEntity o : s.victim.serverLevel().getEntitiesOfClass(BrimhatEntity.class, s.victim.getBoundingBox().inflate(STAND_DOWN))) {
            if (o == s.brimhat) continue;
            if (o.getTarget() == s.victim) {
                o.setTarget(null);
                o.getNavigation().stop();
            }
            if (o.getLastHurtByMob() == s.victim) o.setLastHurtByMob(null);
        }
    }

    private static void send(Session s) {
        Net.toPlayer(s.victim, new RecruitPayloads.Stage(s.brimhat.getId(), s.stage));
    }

    private static void setStage(Session s, int stage) {
        s.stage = stage;
        s.age = 0;
        send(s);
    }

    /** Her answer, from her client. */
    public static void answer(ServerPlayer p, boolean yes) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null || (s.stage != ASK && s.stage != ASK_AGAIN)) return;
        if (yes) setStage(s, BINDING);
        else setStage(s, s.stage == ASK ? ASK_AGAIN : REFUSED);
    }

    public static void onTick(ServerTickEvent.Post e) {
        if (!FIGHTS.isEmpty()) fights(e);
        for (Iterator<Session> it = SESSIONS.values().iterator(); it.hasNext(); ) {
            Session s = it.next();
            s.age++;
            ServerPlayer p = s.victim;
            BrimhatEntity b = s.brimhat;
            boolean herGone = p.isRemoved() || !p.isAlive() || p.hasDisconnected();
            boolean itGone = b.isRemoved() || !b.isAlive() || b.level() != p.level() || b.distanceTo(p) > REACH;
            if (herGone || itGone) {
                it.remove();
                release(s);
                if (!herGone) Net.toPlayer(p, new RecruitPayloads.Stage(b.getId(), END));
                continue;
            }
            pin(p, s.anchor);
            pin(b, s.brimhatAnchor);
            face(b, p);
            if (s.age % 10 == 0) standDown(s);
            aura(p.serverLevel(), s);
            switch (s.stage) {
                case ASK, ASK_AGAIN -> {
                    if (s.age > ANSWER_TIMEOUT) setStage(s, REFUSED);
                }
                case REFUSED -> {
                    if (s.age >= REFUSE_TICKS) {
                        it.remove();
                        p.getPersistentData().putLong(COOLDOWN_KEY, p.serverLevel().getGameTime() + COOLDOWN);
                        vanish(s);
                        Net.toPlayer(p, new RecruitPayloads.Stage(b.getId(), END));
                    }
                }
                case BINDING -> {
                    if (s.age == HAT_OFF) hatOff(p);
                    if (s.age == HAT_ON) hatOn(p, s.brimhat.look());
                    if (s.age == GIFT) gift(p);
                    if (s.age >= BIND_END) {
                        it.remove();
                        vanish(s);
                        Net.toPlayer(p, new RecruitPayloads.Stage(b.getId(), END));
                    }
                }
                default -> {}
            }
        }
    }

    /** A fight that has gone on long enough, with her at half her health and the Brimhat near: it catches her. */
    private static void fights(ServerTickEvent.Post e) {
        for (Iterator<Map.Entry<UUID, Fight>> it = FIGHTS.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            ServerPlayer p = e.getServer().getPlayerList().getPlayer(en.getKey());
            Fight f = en.getValue();
            if (p == null || !catchable(p)) {
                it.remove();
                continue;
            }
            long now = p.serverLevel().getGameTime();
            if (now - f.last() > FIGHT_FORGET) {
                it.remove();
                continue;
            }
            if (now - f.first() < CATCH_DELAY || p.getHealth() > p.getMaxHealth() / 2) continue;
            if (!(p.serverLevel().getEntity(f.brimhat()) instanceof BrimhatEntity b) || !b.isAlive() || b.distanceTo(p) > REACH) continue;
            if (asking(b)) continue;
            it.remove();
            begin(p, b);
        }
    }

    private static void pin(LivingEntity e, Vec3 at) {
        if (e.position().distanceToSqr(at) > 1e-4) e.teleportTo(at.x, at.y, at.z);
        e.setDeltaMovement(Vec3.ZERO);
        e.fallDistance = 0;
        if (e instanceof ServerPlayer p) p.hurtMarked = true;
    }

    /** What everyone else sees: a dark haze about the Brimhat and a thread of it to her. */
    private static void aura(ServerLevel sl, Session s) {
        if (s.age % 3 != 0) return;
        RandomSource r = sl.random;
        BrimhatEntity b = s.brimhat;
        double a = r.nextDouble() * Math.PI * 2, rad = 0.5 + r.nextDouble() * 0.4;
        sl.sendParticles(ParticleTypes.SQUID_INK, b.getX() + Math.cos(a) * rad, b.getY() + 0.1 + r.nextDouble() * 1.8, b.getZ() + Math.sin(a) * rad,
                1, 0, 0.02, 0, 0.01);
        if (s.age % 6 == 0) sl.sendParticles(ParticleTypes.SMOKE, b.getX(), b.getY() + 0.2, b.getZ(), 3, 0.4, 0.05, 0.4, 0.005);
        if (s.age % 9 == 0) {
            double k = r.nextDouble();
            Vec3 at = b.position().add(0, 1.2, 0).lerp(s.victim.position().add(0, 1.0, 0), k);
            sl.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.002);
        }
    }

    /** It goes back into its smoke, as it steps about in a fight, and is gone. */
    private static void vanish(Session s) {
        BrimhatEntity b = s.brimhat;
        ServerLevel sl = s.victim.serverLevel();
        if (b.isRemoved()) return;
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, b.getX(), b.getY() + 1, b.getZ(), 25, 0.35, 0.7, 0.35, 0.02);
        sl.sendParticles(ParticleTypes.SQUID_INK, b.getX(), b.getY() + 1, b.getZ(), 12, 0.3, 0.6, 0.3, 0.02);
        sl.playSound(null, b.getX(), b.getY(), b.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1f, 0.7f);
        b.discard();
    }

    private static void release(Session s) {
        if (!s.brimhat.isRemoved()) s.brimhat.setNoAi(s.hadNoAi);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the yes

    /** Her own hat comes off, into her bag or onto the ground; never lost. */
    static void hatOff(ServerPlayer p) {
        ItemStack old = p.getItemBySlot(EquipmentSlot.HEAD);
        if (old.isEmpty()) return;
        p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        give(p, old);
    }

    /** The Brimhat's Hat goes on, bound: Curse of Binding, and a line in its tooltip to say who put it there. */
    static void hatOn(ServerPlayer p, int look) {
        hatOff(p);
        p.setItemSlot(EquipmentSlot.HEAD, boundHat(p.serverLevel(), look));
        ServerLevel sl = p.serverLevel();
        sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1f, 0.8f);
        sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 0.5f, 1.6f);
    }

    public static ItemStack boundHat(ServerLevel sl) {
        return boundHat(sl, BrimhatEntity.LOOKS - 1);
    }

    /** The hat a Brimhat draws for her: his own hat's trim ({@link BrimhatEntity#look}), bound to her head. */
    public static ItemStack boundHat(ServerLevel sl, int look) {
        ItemStack hat = new ItemStack(ModItems.BRIMHAT_HAT.get());
        com.fimkov.witchsatelier.item.attire.WitchAttireItem.setBrimTrim(hat, look);
        hat.enchant(sl.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.BINDING_CURSE), 1);
        hat.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("item.witchsatelier.brimhat_hat.bound")
                .withStyle(Style.EMPTY.withItalic(false).withColor(0x9A3040)))));
        return hat;
    }

    /** A page of the forbidden library with one of its curses on it, and blood ink to draw it with. */
    static void gift(ServerPlayer p) {
        give(p, cursePage(p.getRandom()));
        give(p, new ItemStack(ModItems.BLOOD_INK.get()));
        MagicTrigger.fire(p, "brimhat_recruit");
        ServerLevel sl = p.serverLevel();
        sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 0.7f);
    }

    /** A torn page with a curse glyph of the forbidden library (not Petrification: that one the old picture books carry). */
    public static ItemStack cursePage(RandomSource rnd) {
        List<GlyphLibrary.Recipe> curses = new ArrayList<>(GlyphLibrary.FORBIDDEN);
        curses.removeIf(r -> r.name().equals("petrification"));
        GlyphLibrary.Recipe r = curses.get(rnd.nextInt(curses.size()));
        ItemStack page = new ItemStack(ModItems.TORN_PAGE.get());
        page.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(GlyphLibrary.draw(r, rnd, true, InkType.BLOOD)), 0));
        page.set(ModComponents.GRIMOIRE_ENTRIES.get(), List.of(r.name()));
        return page;
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack) && !stack.isEmpty()) p.drop(stack, false);
        p.inventoryMenu.broadcastChanges();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // holding her

    /** Nothing harms her while she is held. */
    public static void onIncomingDamage(LivingIncomingDamageEvent e) {
        if (!SESSIONS.isEmpty() && held(e.getEntity())) e.setCanceled(true);
    }

    /** She does nothing while she is held: no blows, no using things. */
    public static void onAttack(AttackEntityEvent e) {
        if (held(e.getEntity())) e.setCanceled(true);
    }

    private static void onInteract(PlayerInteractEvent e) {
        if (!SESSIONS.isEmpty() && held(e.getEntity()) && e instanceof CancellableEvent c) c.setCanceled(true);
    }

    /** Hooks the asking into the game's events. */
    public static void listen() {
        Events.on(ServerTickEvent.Post.class, Recruitment::onTick);
        Events.on(EventPriority.LOW, LivingDamageEvent.Pre.class, Recruitment::onDamage);
        Events.on(EventPriority.HIGHEST, LivingIncomingDamageEvent.class, Recruitment::onIncomingDamage);
        Events.on(AttackEntityEvent.class, Recruitment::onAttack);
        Events.on(PlayerInteractEvent.RightClickItem.class, e -> onInteract(e));
        Events.on(PlayerInteractEvent.RightClickBlock.class, e -> onInteract(e));
        Events.on(PlayerInteractEvent.LeftClickBlock.class, e -> onInteract(e));
        Events.on(PlayerInteractEvent.EntityInteract.class, e -> onInteract(e));
        Events.on(PlayerInteractEvent.EntityInteractSpecific.class, e -> onInteract(e));
        Events.on(PlayerEvent.PlayerLoggedOutEvent.class, Recruitment::onLogout);
        Events.on(PlayerEvent.PlayerChangedDimensionEvent.class, Recruitment::onChangeDimension);
        Events.on(ServerStoppedEvent.class, e -> clear());
    }

    /** She leaves the game: the scene is over, the Brimhat let go. */
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        FIGHTS.remove(e.getEntity().getUUID());
        Session s = SESSIONS.remove(e.getEntity().getUUID());
        if (s != null) release(s);
    }

    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        Session s = SESSIONS.remove(e.getEntity().getUUID());
        if (s != null) release(s);
    }

    public static void clear() {
        for (Session s : SESSIONS.values()) release(s);
        SESSIONS.clear();
        FIGHTS.clear();
    }

    /** How many scenes are playing (for the gametests). */
    public static int active() {
        return SESSIONS.size();
    }
}
