package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.DragonLeaves;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.glyph.ink.BloodInk;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives.Life;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell;
import com.fimkov.witchsatelier.platform.EventPriority;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.Platform;
import com.fimkov.witchsatelier.platform.event.AttackEntityEvent;
import com.fimkov.witchsatelier.platform.event.LivingIncomingDamageEvent;
import com.fimkov.witchsatelier.platform.event.PlayerInteractEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * What is played when his spell is gone: the city comes down from its pillar outwards, those in it float up through its broken vault
 * into the open sky, and to one of them the Stranger comes, while she hangs there senseless, and lets a drop of his blood fall into
 * her ink. The server only keeps the time, lifts people, leads the dragon and turns the ink: no block is touched, all that is seen
 * is drawn by the clients, which are told when it began. {@link LabyrinthLives} brings everybody home afterwards, and does so too
 * whenever this cannot go on.
 */
public final class LabyrinthEnd {
    /** In ticks from the moment the spell is gone: its ring tears; the light has run out of it; after a silence the city begins to fall. */
    public static final int TORN = 14, DARK = 36, FALL = 64;
    /** How many blocks further from the pillar it falls with every tick. */
    public static final float WAVE = 1.05f;
    /** The first and the last tick somebody is lifted, and how long after the ground under her went. */
    public static final int LIFT_FIRST = 120, LIFT_LAST = 235, LIFT_AFTER = 34;
    /** He comes to the one; his drop is over her, and her ink turns without a word or a sign; everybody is home. */
    public static final int DROP = 380, MEETS = DROP + 290, HOME = DROP + 370;
    /** How high they hang over the city: above its vault, and above the clouds. */
    public static final int SKY = 196;
    /** She can only cut it short once she has seen who is there: he has come up to her. */
    public static final int HURRY = DROP + 180;

    private static final ResourceLocation ALOFT = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "labyrinth_aloft");

    /** How somebody comes home: where exactly instead of the place she went in at, and what happens there. */
    interface Arrival {
        DimensionTransition place(ServerPlayer who, DimensionTransition home);

        void there(ServerPlayer who);
    }

    private final LabyrinthLives lives;
    private final Life life;
    /** Those who are in it now. Whoever leaves the game or dies does not come back into it. */
    private final Set<UUID> there = new LinkedHashSet<>(), up = new HashSet<>();
    private DragonLeaves dragon;
    private int t = -1;
    private boolean several;

    private LabyrinthEnd(LabyrinthLives lives, Life life) {
        this.lives = lives;
        this.life = life;
    }

    /** Null when nobody is there to see it. */
    static LabyrinthEnd begin(LabyrinthLives lives, Life life) {
        return new LabyrinthEnd(lives, life);
    }

    public static void register() {
        Events.on(EventPriority.HIGHEST, LivingIncomingDamageEvent.class, e -> {
            if (e.getEntity() instanceof Player p && !p.level().isClientSide && !e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) && (taken(p) || aloft(p) || Faint.safe(p))) e.setCanceled(true);
        });
        Events.on(AttackEntityEvent.class, e -> { if (taken(e.getEntity())) e.setCanceled(true); });
        Events.on(PlayerInteractEvent.RightClickBlock.class, e -> { if (taken(e.getEntity())) e.setCanceled(true); });
        Events.on(PlayerInteractEvent.RightClickItem.class, e -> { if (taken(e.getEntity())) e.setCanceled(true); });
        Events.on(PlayerInteractEvent.LeftClickBlock.class, e -> { if (taken(e.getEntity())) e.setCanceled(true); });
        Events.on(PlayerInteractEvent.EntityInteract.class, e -> { if (taken(e.getEntity())) e.setCanceled(true); });
    }

    /** Whether she is in a labyrinth that comes down, on the server. */
    private static boolean taken(Player p) {
        if (!(p instanceof ServerPlayer who) || who.serverLevel().dimension() != LabyrinthDragonEntity.LABYRINTH) return false;
        Life l = LabyrinthLives.of(who.server).at(Cell.at(who.getX(), who.getZ()));
        return l != null && l.show != null && l.show.there.contains(who.getUUID());
    }

    /**
     * Whether she floats: no weight, and nothing in her way. The clients know it as well as the server, by the attribute they are told
     * of anyway; it is gone with her body and never saved.
     */
    public static boolean aloft(Player p) {
        if (p.level().dimension() != LabyrinthDragonEntity.LABYRINTH) return false;
        AttributeInstance weight = p.getAttribute(Attributes.GRAVITY);
        return weight != null && weight.hasModifier(ALOFT);
    }

    private static void lift(ServerPlayer p, boolean on) {
        AttributeInstance weight = p.getAttribute(Attributes.GRAVITY);
        if (weight == null) return;
        weight.removeModifier(ALOFT);
        if (on) weight.addTransientModifier(new AttributeModifier(ALOFT, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        p.resetFallDistance();
    }

    public int time() {
        return t;
    }

    public boolean sees(UUID who) {
        return there.contains(who);
    }

    /** When somebody that far from the pillar loses the ground under her feet. */
    public static int lifted(double from) {
        return Mth.clamp((int) (FALL + from / WAVE) + LIFT_AFTER, LIFT_FIRST, LIFT_LAST);
    }

    /** One tick on; true when it is over and everybody can be brought home. */
    boolean tick(MinecraftServer server, ServerLevel lab) {
        t++;
        if (t == 0) begin(server, lab);
        if (t % 20 == 10) for (UUID id : there) if (server.getPlayerList().getPlayer(id) instanceof ServerPlayer p) Net.toPlayer(p, new LabyrinthPayloads.Moment(t));
        Set<UUID> all = new LinkedHashSet<>(life.people.keySet());
        all.addAll(there);
        for (UUID id : all) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            boolean in = there.contains(id), known = life.people.containsKey(id);
            if (p != null && p.isAlive() && p.serverLevel() == lab && in && known) continue;
            if (in) leaves(id, p);
            // away from the game: she comes home when she is back
            if (p == null || !known) continue;
            if (p.isAlive() && p.serverLevel() != lab) lives.gone(life, id);
            else if (!p.isAlive() || p.tickCount > 5 && t > 0) lives.home(life, id, p, null);
        }
        if (there.isEmpty()) return true;
        choose(server);
        LabyrinthPlan plan = LabyrinthLives.plan(lab, life);
        if (plan == null) return t > 100;
        Vec3 from = spell(plan);
        for (UUID id : Set.copyOf(there)) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p.isSpectator()) continue;
            if (!up.contains(id) && t >= lifted(p.position().subtract(from).horizontalDistance())) {
                up.add(id);
                p.stopRiding();
                p.stopUsingItem();
                if (p.containerMenu != p.inventoryMenu) p.closeContainer();
                lift(p, true);
            }
            if (id.equals(life.chosen)) {
                if (t == DROP - 1 && p.containerMenu != p.inventoryMenu) p.closeContainer();
                if (t == MEETS && !life.dropped) drop(p);
            }
            if (t % 20 == 0) p.resetFallDistance();
        }
        if (dragon == null && t < FALL && life.dragon != null && lab.getEntity(life.dragon) instanceof LabyrinthDragonEntity d)
            dragon = new DragonLeaves(d, from, middle());
        if (dragon != null) dragon.tick(t);
        return t >= HOME;
    }

    /** Whichever way she goes, she is not in it any more. Her client sees by itself that she is elsewhere. */
    void leaves(UUID who, ServerPlayer p) {
        there.remove(who);
        if (p != null) lift(p, false);
    }

    /** Back on her feet. */
    static void lands(ServerPlayer p) {
        lift(p, false);
    }

    private void begin(MinecraftServer server, ServerLevel lab) {
        for (UUID id : life.people.keySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive() || p.serverLevel() != lab || !Cell.at(p.getX(), p.getZ()).equals(life.cell)) continue;
            there.add(id);
        }
        several = there.size() > 1;
        choose(server);
        tell(server);
    }

    /** Who ran after him first of those who are there; once he has come to one it stays her. */
    private void choose(MinecraftServer server) {
        if (life.dropped || life.chosen != null && (there.contains(life.chosen) || t >= DROP)) return;
        UUID was = life.chosen, now = null;
        for (UUID id : life.people.keySet()) {
            ServerPlayer p = there.contains(id) ? server.getPlayerList().getPlayer(id) : null;
            if (p == null || p.isSpectator()) continue;
            now = id;
            break;
        }
        // nobody is left to take her place: it is still hers, and reaches her at home
        if (now == null || now.equals(was)) return;
        life.chosen = now;
        lives.setDirty();
        if (t > 0) tell(server);
    }

    /** Whether the drop is hers and nobody else's from now on, should she not stay. */
    boolean hers(UUID who) {
        return t >= DROP || there.stream().allMatch(who::equals);
    }

    private void tell(MinecraftServer server) {
        ServerLevel lab = LabyrinthLives.labyrinth(server);
        LabyrinthPlan plan = LabyrinthLives.plan(lab, life);
        if (plan == null) return;
        LabyrinthPayloads.Fall fall = new LabyrinthPayloads.Fall(life.cell.corner(), t, life.chosen, plan.face, plan.boxes, plan.posts);
        for (UUID id : there) if (server.getPlayerList().getPlayer(id) instanceof ServerPlayer p) Net.toPlayer(p, fall);
    }

    private Vec3 middle() {
        return Vec3.atLowerCornerOf(life.cell.corner()).add(LabyrinthPlan.SIZE / 2.0, 0, LabyrinthPlan.SIZE / 2.0);
    }

    private Vec3 spell(LabyrinthPlan plan) {
        return Vec3.atCenterOf(life.cell.corner().offset(plan.face.x(), plan.face.y(), plan.face.z()));
    }

    private void drop(ServerPlayer p) {
        life.dropped = true;
        lives.setDirty();
        BloodInk.drop(p);
    }

    /** She has seen enough: the drop falls at once, and she is home. The others still have their time in the sky. */
    public static void hurry(ServerPlayer p) {
        Life l = LabyrinthLives.of(p.server).lifeOf(p.getUUID());
        if (l == null || l.show == null || l.show.t < HURRY || !p.getUUID().equals(l.chosen) || !l.show.there.contains(p.getUUID())) return;
        LabyrinthEnd show = l.show;
        if (!l.dropped) show.drop(p);
        Arrival lies = show.arrival(p.getUUID());
        show.there.remove(p.getUUID());
        lift(p, false);
        Net.toPlayer(p, new LabyrinthPayloads.Over());
        show.lives.home(l, p.getUUID(), p, lies);
    }

    /** The clients let go of what they drew. Whoever hangs in the air stays there until she is brought home: under her is only rock. */
    void over() {
        MinecraftServer server = Platform.INSTANCE.server();
        if (server == null) return;
        for (UUID id : there) if (server.getPlayerList().getPlayer(id) instanceof ServerPlayer p) Net.toPlayer(p, new LabyrinthPayloads.Over());
    }

    /** The one lies senseless where she went in; the others come down about her; whoever was not in it simply stands there. */
    Arrival arrival(UUID who) {
        if (!there.contains(who)) return null;
        if (who.equals(life.chosen) && t >= DROP) return new Arrival() {
            @Override
            public DimensionTransition place(ServerPlayer p, DimensionTransition home) {
                return home;
            }

            @Override
            public void there(ServerPlayer p) {
                Faint.lie(p, several);
            }
        };
        return new Arrival() {
            @Override
            public DimensionTransition place(ServerPlayer p, DimensionTransition home) {
                return p.isSpectator() ? home : about(p, home);
            }

            @Override
            public void there(ServerPlayer p) {
                if (!p.isSpectator() && !p.onGround()) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, true, false, false));
            }
        };
    }

    /** A free place some steps from where she went in, and above it, as far as there is nothing in the way, up to seven blocks. */
    private static DimensionTransition about(ServerPlayer p, DimensionTransition home) {
        ServerLevel level = home.newLevel();
        float from = p.getRandom().nextFloat() * Mth.TWO_PI;
        for (int k = 0; k < 24; k++) {
            float a = from + k * 2.4f, far = 5.5f + k % 4 * 1.2f;
            BlockPos at = BlockPos.containing(home.pos().add(Mth.cos(a) * far, 0, Mth.sin(a) * far));
            for (int y : new int[]{0, 1, -1, 2, -2, 3, -3}) {
                Vec3 feet = Vec3.atBottomCenterOf(at.above(y));
                if (!level.isLoaded(at) || !LabyrinthLives.stands(level, p, feet)) continue;
                int up = 0;
                while (up < 7 && level.getBlockState(at.above(y + up + 2)).getCollisionShape(level, at.above(y + up + 2)).isEmpty()) up++;
                Vec3 look = home.pos().subtract(feet);
                return new DimensionTransition(level, feet.add(0, up, 0), Vec3.ZERO, (float) Math.toDegrees(Math.atan2(-look.x, look.z)), 0, DimensionTransition.DO_NOTHING);
            }
        }
        return home;
    }
}
