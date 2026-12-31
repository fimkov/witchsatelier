package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.HeldPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.GlyphFrame;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.platform.event.LivingDamageEvent;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Knights Moralis do not kill the witch they hunt: they take her and erase what she knows of forbidden magic.
 * <p>
 * Capture: while a hunt is on, a blow that would leave the hunted player below {@link #CAPTURE_HEALTH} of their health
 * while the knights' binding light holds them ({@link KnightBinding}) does no harm; the rite of forgetting runs instead.
 * Sinsinger's Talons, which take only a witch held by the pennant, end in the same rite. The knights never kill: nothing
 * of theirs ({@link #byKnight}) leaves a player with less than half a heart, bound or not.
 * <p>
 * The rite ({@link #rite}): the player's screen is rubbed out to white like a page and comes back, they are left dizzy
 * and weak for a minute, every forbidden glyph they carry is rubbed out (pages, crumpled pages, palm quires, Glyph
 * Plates, grimoires and anything else holding glyph pages, and what such things hold in turn; not the ender chest, not
 * plates already set down), a fog lies over their memory of forbidden magic ({@link MemoryFog}), the hunt and the whole
 * debt are over, the knights go, and the villagers nearby forget what they saw ({@link Witnesses#forgetAll}).
 */
public final class Forgetting {
    /** What a knight's harm always leaves a player: half a heart. */
    public static final float KEEP_HEALTH = 1f;
    /** The share of their health below which a bound, hunted player is taken. */
    public static final float CAPTURE_HEALTH = 0.3f;
    /** How long the rite leaves the player dizzy and weak. */
    public static final int DAZE_TICKS = 60 * 20;
    /** The knights vanish about when the page is white. */
    public static final int LEAVE_TICKS = 30;

    private static final int NESTED = 2;

    private Forgetting() {}

    /** Whether this blow to a hunted player is the one at which the knights take them, given the health it would leave. */
    public static boolean captures(ServerPlayer p, DamageSource source, float healthLeft) {
        if (p.isCreative() || p.isSpectator() || !p.isAlive() || Taboo.huntOf(p) == 0) return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        return KnightBinding.isBound(p) && healthLeft < p.getMaxHealth() * CAPTURE_HEALTH;
    }

    /** How long after a knight's blow the harm the world does her still counts as the knight's doing. */
    static final int KNOCK_FALL_TICKS = 600;
    /** Where a knight's blow found her, so that harm it threw her into can put her back: x, y, z and the dimension. */
    public static final String KNOCKED_FROM = "witchsatelier:knocked_from";

    /** Whether the knight itself dealt this harm: its blade, its thrown pennant, its binding light or a spell it cast. */
    static boolean fromKnight(DamageSource source) {
        if (source.getEntity() instanceof KnightMoralisEntity || source.getDirectEntity() instanceof KnightMoralisEntity) return true;
        return source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile pr && pr.getOwner() instanceof KnightMoralisEntity;
    }

    /**
     * Whether this harm comes from a knight: dealt by the knight itself, or done by the world (a fall, water, lava,
     * fire, the void, a wall) soon after a knight struck or threw the player. Harm another mob or player deals is theirs.
     */
    public static boolean byKnight(ServerPlayer p, DamageSource source) {
        if (fromKnight(source)) return true;
        return source.getEntity() == null && p.getLastHurtByMob() instanceof KnightMoralisEntity
                && p.tickCount - p.getLastHurtByMobTimestamp() < KNOCK_FALL_TICKS;
    }

    /** Last word on a blow to a player (after armour and the like): a capturing blow does nothing and the rite runs. */
    public static void onDamage(LivingDamageEvent.Pre e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getNewDamage() <= 0) return;
        DamageSource source = e.getSource();
        // where she stood when the knight's harm found her, before its knockback throws her
        if (fromKnight(source) && p.onGround() && !p.isInLiquid()) {
            var at = new net.minecraft.nbt.CompoundTag();
            at.putDouble("x", p.getX());
            at.putDouble("y", p.getY());
            at.putDouble("z", p.getZ());
            at.putString("dim", p.level().dimension().location().toString());
            p.getPersistentData().put(KNOCKED_FROM, at);
        }
        // absorption is taken after this event, so only what gets past it reaches the health
        float dealt = Math.max(0, e.getNewDamage() - p.getAbsorptionAmount());
        if (dealt <= 0) return;
        // nor do the people of Kalhn kill: they see an attacker off (TownWind)
        if (source.getEntity() instanceof TownWitchEntity) {
            if (p.getHealth() - dealt < KEEP_HEALTH) e.setNewDamage(p.getAbsorptionAmount() + Math.max(0, p.getHealth() - KEEP_HEALTH));
            return;
        }
        if (captures(p, source, p.getHealth() - dealt)) {
            e.setNewDamage(0);
            RiteSession.begin(p, source.getEntity() instanceof KnightMoralisEntity k ? k : null);
            return;
        }
        // the knights take a witch alive and only ever erase: nothing of theirs, nor anything they threw her into,
        // leaves her with less than half a heart; the void is the one unblockable harm they can still answer for
        boolean intoVoid = source.is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD);
        if (p.getHealth() - dealt < KEEP_HEALTH && byKnight(p, source) && (intoVoid || !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))) {
            e.setNewDamage(p.getAbsorptionAmount() + Math.max(0, p.getHealth() - KEEP_HEALTH));
            // what the world does to her goes on (water, lava, the void): she is put back where the knight found her
            if (!fromKnight(source)) putBack(p);
        }
    }

    /** Puts her back where a knight's blow last found her, out of the water, fire or void it threw her into. */
    static void putBack(ServerPlayer p) {
        ServerLevel sl = p.serverLevel();
        var at = p.getPersistentData().getCompound(KNOCKED_FROM);
        Vec3 to;
        if (at.contains("x") && at.getString("dim").equals(sl.dimension().location().toString())) {
            to = new Vec3(at.getDouble("x"), at.getDouble("y"), at.getDouble("z"));
        } else {
            var spawn = sl.getSharedSpawnPos();
            to = Vec3.atBottomCenterOf(sl.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn));
        }
        p.teleportTo(sl, to.x, to.y, to.z, p.getYRot(), p.getXRot());
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
        p.fallDistance = 0;
        p.clearFire();
        p.setAirSupply(p.getMaxAirSupply());
    }

    /** The rite of forgetting on this player; {@code by} is the knight that took them, if any. */
    public static void rite(ServerPlayer p, @Nullable KnightMoralisEntity by) {
        rite(p, by, false);
    }

    /**
     * The rite of forgetting on this player. {@code scene}: it ends a {@link RiteSession} scene, whose client already
     * shows the picture going out, so the page fade is not sent.
     */
    public static void rite(ServerPlayer p, @Nullable KnightMoralisEntity by, boolean scene) {
        ServerLevel sl = p.serverLevel();
        for (ActiveSpell s : GlyphService.activeSpells(sl)) {
            if (!s.stopped() && s.program.has(SpellProgram.BIND) && s.caster != null && sl.getEntity(s.caster) instanceof KnightMoralisEntity)
                GlyphService.stop(sl, s);
        }
        Witnesses.forgetAll(sl, p);
        Taboo.settle(p, 0, LEAVE_TICKS);
        if (by != null) by.leave(LEAVE_TICKS);
        rubOutForbidden(p);
        com.fimkov.witchsatelier.spell.Curses.clearSkin(p);
        MemoryFog.start(p);

        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        p.removeEffect(MobEffects.WEAKNESS);
        p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, DAZE_TICKS, 0));
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, DAZE_TICKS, 0));

        if (!scene) Net.toPlayer(p, new Payloads.RiteFade());
        p.displayClientMessage(Component.translatable("message.witchsatelier.rite_of_forgetting"), true);
        double eye = p.getEyeY();
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            sl.sendParticles(ParticleTypes.END_ROD, p.getX() + Math.cos(a) * 0.6, eye, p.getZ() + Math.sin(a) * 0.6, 0,
                    -Math.cos(a), 0, -Math.sin(a), 0.04);
        }
        sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_PREPARE_BLINDNESS, SoundSource.HOSTILE, 0.8f, 0.6f);
        sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 0.6f, 0.5f);
    }

    /**
     * Rubs out every forbidden glyph the player carries: the inventory, the item held on the cursor and the crafting
     * grid, and whatever a carried shulker box or bundle holds. Returns how many glyphs were rubbed out.
     */
    public static int rubOutForbidden(ServerPlayer p) {
        int n = 0;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) n += rubOutForbidden(inv.getItem(i), 0);
        n += rubOutForbidden(p.containerMenu.getCarried(), 0);
        var grid = p.inventoryMenu.getCraftSlots();
        for (int i = 0; i < grid.getContainerSize(); i++) n += rubOutForbidden(grid.getItem(i), 0);
        if (n > 0) {
            inv.setChanged();
            p.containerMenu.broadcastChanges();
        }
        return n;
    }

    /** Rubs out the forbidden glyphs on one stack (and in what it holds), in place; how many. */
    public static int rubOutForbidden(ItemStack stack, int depth) {
        if (stack.isEmpty()) return 0;
        int n = 0;
        GlyphPages gp = stack.get(ModComponents.GLYPH_PAGES.get());
        if (gp != null) {
            PageKind kind = PageKind.of(stack);
            List<String> names = stack.get(ModComponents.GRIMOIRE_ENTRIES.get());
            for (int i = 0; i < gp.pages().size(); i++) {
                boolean named = names != null && i < names.size() && forbiddenRecipe(names.get(i));
                if (named || forbidden(gp.page(i), kind)) {
                    rubOut(stack, i);
                    n++;
                }
            }
        }
        if (depth >= NESTED) return n;
        ItemContainerContents box = stack.get(DataComponents.CONTAINER);
        if (box != null && box != ItemContainerContents.EMPTY) {
            NonNullList<ItemStack> items = NonNullList.withSize(Math.max(1, (int) box.stream().count()), ItemStack.EMPTY);
            box.copyInto(items);
            int inside = 0;
            for (ItemStack s : items) inside += rubOutForbidden(s, depth + 1);
            if (inside > 0) stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
            n += inside;
        }
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null && !bundle.isEmpty()) {
            List<ItemStack> items = new ArrayList<>();
            bundle.itemCopyStream().forEach(items::add);
            int inside = 0;
            for (ItemStack s : items) inside += rubOutForbidden(s, depth + 1);
            if (inside > 0) stack.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(items));
            n += inside;
        }
        return n;
    }

    /**
     * Rubs page {@code i} of a stack clean, in place: the glyph is gone, a library grimoire no longer knows which recipe
     * stood there (so it cannot draw it back), and a held spell from it stops as when its glyph is rubbed by hand.
     */
    public static void rubOut(ItemStack stack, int i) {
        GlyphPages gp = stack.get(ModComponents.GLYPH_PAGES.get());
        if (gp == null || i < 0 || i >= gp.pages().size()) return;
        GlyphPages clean = gp.withPage(i, Page.EMPTY);
        PageKind kind = PageKind.of(stack);
        if (kind != null) PageService.save(stack, kind, clean);
        else {
            stack.set(ModComponents.GLYPH_PAGES.get(), clean);
            HeldPages.prune(stack, clean);
        }
        List<String> names = stack.get(ModComponents.GRIMOIRE_ENTRIES.get());
        if (names != null && i < names.size() && !names.get(i).isEmpty()) {
            List<String> left = new ArrayList<>(names);
            left.set(i, "");
            stack.set(ModComponents.GRIMOIRE_ENTRIES.get(), List.copyOf(left));
        }
    }

    /** Whether a library recipe of this name is a forbidden glyph. */
    static boolean forbiddenRecipe(String name) {
        if (name == null || name.isEmpty()) return false;
        for (GlyphLibrary.Recipe r : GlyphLibrary.FORBIDDEN) if (r.name().equals(name)) return true;
        return false;
    }

    /** Whether the glyph drawn on a page reads as forbidden magic (the Pact's own test, {@link Taboo#forbidden}). */
    public static boolean forbidden(Page page, @Nullable PageKind kind) {
        if (page == null || page.isEmpty()) return false;
        if (kind != null && kind.gear()) return com.fimkov.witchsatelier.item.attire.GearGlyphs.forbidden(page, kind);
        // a pair of soles carries two seals, and either may be the forbidden one
        if (kind == PageKind.BOOTS)
            return forbiddenRead(PageKind.joinSoles(PageService.pointsOf(PageService.toeSeal(page))), page.version())
                    || forbiddenRead(PageKind.joinSoles(PageService.pointsOf(PageService.heelSeal(page))), page.version());
        return forbiddenRead(PageService.pointsOf(page), page.version());
    }

    private static boolean forbiddenRead(List<List<Pt>> pts, int version) {
        if (pts.isEmpty()) return false;
        try {
            GlyphReading r = GlyphAnalyzer.analyze(pts, PageService.PAGE_INK, version);
            if (r.ring() == null) return false;
            return Taboo.forbidden(SpellCompiler.compile(r, GlyphFrame.facing(new Vec3(0, 1, 0)), Vec3.ZERO, 1, 1, 1, 0));
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static boolean forbidden(Page page) {
        return forbidden(page, null);
    }
}
