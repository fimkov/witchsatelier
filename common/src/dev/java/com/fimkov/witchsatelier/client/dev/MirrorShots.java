package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.item.attire.Borrowshade;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Mirror Mantle of Borrowshade at work, worn by a second, server-side player so that the whole way round is shown
 * (her server veils her, and this client draws what it was told): {@code mirror_sheep_3p} and {@code mirror_cow_3p}
 * among real sheep and cows, {@code mirror_none_3p} crouching with no animal near, {@code mirror_cue_1p} the
 * first-person sheen (the camera's own player crouches among sheep), and the films {@code film_mirror_sheep} (crouch
 * by the sheep, become one, a husk walks past paying no heed, stand up and the illusion fades) and
 * {@code film_mirror_shade} (a mantle rubbed of its Mirror sign fading into the shade of a tree).
 */
final class MirrorShots {
    private MirrorShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    /** Where the wearer crouches. */
    private static final Vec3 SPOT = new Vec3(BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() + 0.5);

    private static ServerPlayer wearer;
    private static Husk husk;
    private static int age, life;
    private static volatile boolean cue;
    private static volatile int cueLife;
    /** In the first-person film the film's own clock says when she crouches and stands. */
    private static volatile boolean cueFilm, cueDown;
    /** While a scene of these is up: the client narrows its view onto it. */
    private static volatile boolean framing;
    private static boolean framed;
    private static boolean hooked;

    static List<VisualCheck.Shot> shots() {
        if (!hooked) {
            hooked = true;
            Events.on(ServerTickEvent.Post.class, MirrorShots::serverTick);
            Events.on(ClientTickEvent.Post.class, MirrorShots::clientTick);
        }
        List<VisualCheck.Shot> out = new ArrayList<>();
        Vec3 eye = new Vec3(SPOT.x + 0.5, SPOT.y + 1.55, SPOT.z + 3.6);
        out.add(new VisualCheck.Shot("mirror_sheep_3p", 40, l -> still(l, EntityType.SHEEP, false), eye, 172, 14, false));
        out.add(new VisualCheck.Shot("mirror_cow_3p", 40, l -> still(l, EntityType.COW, false), eye, 172, 14, false));
        out.add(new VisualCheck.Shot("mirror_none_3p", 40, l -> still(l, null, false), eye, 172, 14, false));
        out.add(new VisualCheck.Shot("mirror_shade_3p", 40, l -> still(l, null, true), eye, 172, 14, false));
        out.add(new VisualCheck.Shot("mirror_cue_1p", 60, l -> cueScene(l, false), new Vec3(SPOT.x, SPOT.y + 1.62, SPOT.z + 1.5), 180, 22, true));
        out.add(new VisualCheck.Shot("film_mirror_wrap_1p", 20, l -> cueScene(l, true), new Vec3(SPOT.x, SPOT.y + 1.62, SPOT.z + 1.5), 180, 22, true, 130,
                (l, t) -> cueDown = t >= 20 && t < 95));
        out.add(new VisualCheck.Shot("film_mirror_sheep", 20, l -> filmScene(l, false), new Vec3(SPOT.x + 0.6, SPOT.y + 1.9, SPOT.z + 5.4), 175, 13, false, 210,
                (l, t) -> sheepFilm(t)));
        out.add(new VisualCheck.Shot("film_mirror_shade", 20, l -> filmScene(l, true), new Vec3(SPOT.x + 0.6, SPOT.y + 1.7, SPOT.z + 4.4), 175, 10, false, 150,
                (l, t) -> shadeFilm(t)));
        return out;
    }

    private static void meadow(ServerLevel l) {
        VisualCheck.clear(l, BASE, 40);
        // and the sky above it, where other scenes leave things hanging
        for (int x = -40; x <= 40; x++) for (int z = -40; z <= 40; z++) for (int y = 15; y <= 40; y++) {
            BlockPos q = BASE.offset(x, y, z);
            if (!l.getBlockState(q).isAir()) l.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
        }
        framing = true;
        for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) {
            l.setBlock(BASE.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
            int h = Math.floorMod(x * 31 + z * 17, 11);
            if (h == 0) l.setBlock(BASE.offset(x, 1, z), Blocks.SHORT_GRASS.defaultBlockState(), 3);
            else if (h == 5 && Math.abs(x) + Math.abs(z) > 3) l.setBlock(BASE.offset(x, 1, z), Blocks.DANDELION.defaultBlockState(), 3);
        }
        l.setDayTime(5000);
        l.setWeatherParameters(12000, 0, false, false);
    }

    /** A tree whose crown shades the spot where she crouches. */
    private static void tree(ServerLevel l) {
        BlockPos trunk = BASE.offset(-1, 1, -1);
        for (int y = 0; y < 4; y++) l.setBlock(trunk.above(y), Blocks.OAK_LOG.defaultBlockState(), 3);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = 3; y <= 5; y++) {
            if (Math.abs(x) + Math.abs(z) + (y - 3) > 5 || (x == 0 && z == 0 && y < 4)) continue;
            l.setBlock(trunk.offset(x, y, z), Blocks.OAK_LEAVES.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 3);
        }
        // the patch under the crown kept clear of flowers
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) l.setBlock(BASE.offset(x, 1, z), Blocks.AIR.defaultBlockState(), 3);
    }

    private static void animals(ServerLevel l, EntityType<? extends Mob> type) {
        double[][] at = {{2.3, 0.9, 140}, {-2.0, 1.6, 60}, {1.2, -2.2, 200}, {-3.4, -1.5, 100}};
        DyeColor[] wool = {DyeColor.WHITE, DyeColor.WHITE, DyeColor.LIGHT_GRAY, DyeColor.WHITE};
        for (int i = 0; i < at.length; i++) {
            Mob m = type.create(l);
            if (m == null) continue;
            m.moveTo(SPOT.x + at[i][0], SPOT.y, SPOT.z + at[i][1], (float) at[i][2], 0);
            m.setYHeadRot((float) at[i][2]);
            m.setYBodyRot((float) at[i][2]);
            m.setNoAi(true);
            if (m instanceof Sheep s) s.setColor(wool[i]);
            l.addFreshEntity(m);
        }
    }

    @SuppressWarnings("removal")
    private static ServerPlayer join(ServerLevel l) {
        leave();
        var server = l.getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.nameUUIDFromBytes("borrowshade".getBytes()), "Wearer"), false);
        ServerPlayer p = new ServerPlayer(server, l, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        // she is saved as she left the last run (perhaps hurt, or worse): start her afresh
        p.removeAllEffects();
        p.setHealth(p.getMaxHealth());
        p.deathTime = 0;
        p.clearFire();
        p.teleportTo(l, SPOT.x, SPOT.y, SPOT.z, 0, 0);
        p.setYHeadRot(0);
        p.setYBodyRot(0);
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.WITCH_HAT.get()));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.MIRROR_MANTLE.get()));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.INK_PEN.get()));
        wearer = p;
        age = 0;
        cue = false;
        return p;
    }

    private static void leave() {
        if (wearer != null) {
            Borrowshade.clear(wearer);
            wearer.getServer().getPlayerList().remove(wearer);
            wearer.discard();
            wearer = null;
        }
        if (husk != null) {
            husk.discard();
            husk = null;
        }
    }

    private static void crouch(boolean down) {
        if (wearer == null) return;
        wearer.setShiftKeyDown(down);
        wearer.setPose(down ? Pose.CROUCHING : Pose.STANDING);
    }

    private static void struck() {
        if (wearer != null) Borrowshade.strike(wearer.getItemBySlot(EquipmentSlot.CHEST));
    }

    private static void still(ServerLevel l, EntityType<? extends Mob> type, boolean shade) {
        meadow(l);
        if (shade) tree(l);
        if (type != null) animals(l, type);
        join(l);
        if (shade) struck();
        crouch(true);
        life = 200;
    }

    private static void cueScene(ServerLevel l, boolean film) {
        leave();
        meadow(l);
        animals(l, EntityType.SHEEP);
        cue = true;
        cueFilm = film;
        cueDown = false;
        cueLife = film ? 0 : 150;
        age = 0;
        life = film ? 260 : 150;
        var me = VisualCheck.player(l.getServer());
        if (me != null) {
            me.getInventory().clearContent();
            me.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.MIRROR_MANTLE.get()));
        }
    }

    private static void filmScene(ServerLevel l, boolean shade) {
        meadow(l);
        if (shade) tree(l);
        else animals(l, EntityType.SHEEP);
        join(l);
        if (shade) struck();
        life = 600;
    }

    /** She stands by the sheep, crouches, and is one; a husk walks by her; she stands, and is herself again. */
    private static void sheepFilm(int t) {
        if (t == 20) crouch(true);
        if (t == 50 && wearer != null) {
            ServerLevel l = wearer.serverLevel();
            husk = EntityType.HUSK.create(l);
            if (husk != null) {
                husk.moveTo(SPOT.x - 8, SPOT.y, SPOT.z - 0.8, -90, 0);
                husk.setPersistenceRequired();
                l.addFreshEntity(husk);
            }
        }
        if (husk != null && t >= 50 && t % 5 == 0 && t < 175)
            husk.getNavigation().moveTo(SPOT.x + 10, SPOT.y, SPOT.z - 0.8, 0.9);
        if (t == 150) crouch(false);
    }

    /** With the struck mantle, she crouches under the tree and fades into its shade, then stands up out of it. */
    private static void shadeFilm(int t) {
        if (t == 20) crouch(true);
        if (t == 100) crouch(false);
    }

    private static void serverTick(ServerTickEvent.Post e) {
        if (wearer == null && !cue) return;
        age++;
        if (wearer != null) {
            // a player made here is not ticked by a connection, so its worn mantle is ticked by hand
            ItemStack worn = wearer.getItemBySlot(EquipmentSlot.CHEST);
            if (worn.is(ModItems.MIRROR_MANTLE.get())) Borrowshade.tick(wearer, worn);
        }
        if (cue && age == 3) {
            var me = VisualCheck.player(e.getServer());
            if (me != null) {
                me.setGameMode(GameType.SURVIVAL);
                me.getAbilities().flying = false;
                me.onUpdateAbilities();
            }
        }
        if (age > life) {
            leave();
            cue = false;
            framing = false;
        }
    }

    private static void clientTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (framing != framed) {
            framed = framing;
            mc.options.fov().set(framing ? 55 : 70);
        }
        if (cueFilm) {
            mc.options.keyShift.setDown(cueDown && cue);
            if (!cue) cueFilm = false;
        }
        if (cueLife > 0) {
            cueLife--;
            mc.options.keyShift.setDown(cueLife > 0);
        }
    }
}
