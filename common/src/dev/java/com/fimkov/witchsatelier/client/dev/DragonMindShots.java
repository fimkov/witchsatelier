package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.DragonBody;
import com.fimkov.witchsatelier.entity.DragonPart;
import com.fimkov.witchsatelier.entity.DragonProbe;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.spell.CloudBed;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.fimkov.witchsatelier.platform.Events;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The labyrinth dragon's wits seen from above ({@code film_dragonmind_*}), drawn as its parts' boxes over a small piece of the
 * city. A villager who has struck it stands in for the witch, since the camera's own player is no prey.
 */
final class DragonMindShots {
    private DragonMindShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final double G = B.getY() + 1;
    private static LabyrinthDragonEntity d;
    private static Villager v;
    /** Whether the parts' boxes are drawn, see-through, over the body. */
    private static boolean boxes;
    private static Vec3 eye, aim;
    private static int filmed;

    static void filmed(int t) {
        filmed = t;
        inWalls(t);
    }

    /** Counts what of the drawn body stands in blocks: the joints of its neck, tail, wings and trunk. */
    private static void inWalls(int t) {
        Minecraft mc = Minecraft.getInstance();
        if (t < 0 || d == null || mc.level == null || !(mc.level.getEntity(d.getId()) instanceof LabyrinthDragonEntity e) || !(e.motion instanceof com.fimkov.witchsatelier.client.model.DragonMotion m)) return;
        int[] from = {0, 5, 12, 26, 38, 95}, to = {5, 12, 13, 38, 38, 117};
        String[] names = {"trunk", "neck", "head", "tail", "", "wings"};
        StringBuilder out = new StringBuilder();
        var at = new org.joml.Vector3f();
        for (int g = 0; g < from.length; g++) {
            int in = 0;
            for (int i = from[g]; i < to[g]; i++) {
                m.point(i, 0, 0, 0, at);
                BlockPos p = BlockPos.containing(e.getX() + at.x, e.getY() + at.y, e.getZ() + at.z);
                if (mc.level.getBlockState(p).isCollisionShapeFullBlock(mc.level, p)) in++;
            }
            if (in > 0) out.append(' ').append(names[g]).append(' ').append(in);
        }
        WitchsAtelier.LOGGER.info("[visualcheck] walls {}{}", t, out);
    }

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("film_dragonchase_");
    }

    /** The camera goes with the hunt: over the prey's shoulder, high enough to see over the roofs. */
    static void clientTick(Minecraft mc, VisualCheck.Shot now, int t) {
        filmed(t);
        if (mc.player == null || v == null || d == null || t < 0 && eye != null) return;
        Vec3 prey = v.position().add(0, 1.2, 0), beast = d.position().add(0, 4, 0), off = prey.subtract(beast).multiply(1, 0, 1);
        off = off.length() < 1 ? new Vec3(0, 0, -1) : off.normalize();
        Vec3 wantEye = prey.add(off.scale(10)).add(0, 18, 0), wantAim = prey.lerp(beast, 0.5);
        eye = eye == null ? wantEye : eye.lerp(wantEye, 0.05);
        aim = aim == null ? wantAim : aim.lerp(wantAim, 0.12);
        Vec3 to = aim.subtract(eye);
        var p = mc.player;
        p.getAbilities().flying = true;
        p.setDeltaMovement(Vec3.ZERO);
        p.xo = p.xOld = p.getX(); p.yo = p.yOld = p.getY(); p.zo = p.zOld = p.getZ();
        p.yRotO = p.getYRot(); p.xRotO = p.getXRot();
        p.setPos(eye.x, eye.y - p.getEyeHeight(), eye.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        p.setYRot(p.yRotO + net.minecraft.util.Mth.wrapDegrees(yaw - p.yRotO));
        p.setXRot((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
    }

    /** What is heard in a film, for its sound to be laid under it afterwards. */
    private static void heard(com.fimkov.witchsatelier.platform.event.PlaySoundEvent e) {
        var s = e.getSound();
        if (s == null || !s.getLocation().getPath().startsWith("dragon_") && com.fimkov.witchsatelier.client.fx.LabyrinthFall.debugAge() < 0 && !com.fimkov.witchsatelier.client.fx.FaintClient.debugAny() && !com.fimkov.witchsatelier.client.fx.DropScene.directing() && !WayShots.on() || s.getSource() == net.minecraft.sounds.SoundSource.MUSIC) return;
        // from where the picture is taken
        var p = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        s.resolve(Minecraft.getInstance().getSoundManager());
        WitchsAtelier.LOGGER.info("[visualcheck] heard {} {} {} vol {} pitch {} off {}", filmed, s.getLocation().getPath(), s.getSound() == null ? "?" : s.getSound().getLocation().getPath(), s.getVolume() * com.fimkov.witchsatelier.client.MistClient.heard(s.getSource()), s.getPitch(), p.distanceTo(new Vec3(s.getX(), s.getY(), s.getZ())));
    }

    /** The parts as plain boxes, on the client: the head yellow, the wings pale, whoever it is after red. */
    private static void draw(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || mc.level == null || !boxes) return;
        // after the level: distant terrain is blended over whatever is drawn before it
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.set(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        PoseStack pose = new PoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        Vec3 eye = e.getCamera().getPosition();
        for (Entity one : mc.level.entitiesForRendering()) {
            if (one instanceof Villager) DebugRenderer.renderFilledBox(pose, buffers, one.getBoundingBox().inflate(0.3).move(eye.reverse()), 1, 0.1f, 0.1f, 1);
            if (!(one instanceof LabyrinthDragonEntity dragon)) continue;
            for (var part : dragon.getParts()) {
                if (!part.isPickable()) continue;
                DragonBody.Part kind = ((DragonPart) part).kind;
                boolean head = kind == DragonBody.Part.HEAD, wing = kind == DragonBody.Part.WING_LEFT || kind == DragonBody.Part.WING_RIGHT;
                DebugRenderer.renderFilledBox(pose, buffers, part.getBoundingBox().move(eye.reverse()), head ? 1 : wing ? 0.7f : 0.15f, head ? 0.85f : wing ? 0.8f : 0.35f, head ? 0.1f : wing ? 0.6f : 0.75f, 0.35f);
            }
        }
        buffers.endBatch();
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    static List<VisualCheck.Shot> shots() {
        Events.on(RenderLevelStageEvent.class, DragonMindShots::draw);
        Events.on(com.fimkov.witchsatelier.platform.event.PlaySoundEvent.class, DragonMindShots::heard);
        return List.of(
                far("near", 40), far("far", 120),
                chase("hunt", 520, l -> { city(l); prey(l, -7, 0, -7); dragon(l, -20.5, 0, -20.5); }, (l, t) -> {
                    double way = t * 0.22 % 56;
                    v.setPos(way < 14 ? -7 + way : way < 28 ? 7 : way < 42 ? 7 - (way - 28) : -7, G, way < 14 ? -7 : way < 28 ? way - 21 : way < 42 ? 7 : 7 - (way - 42));
                    float to = way < 14 ? -90 : way < 28 ? 0 : way < 42 ? 90 : 180;
                    v.setYRot(to);
                    v.yBodyRot = v.yHeadRot = to;
                }),
                chase("perch", 420, l -> { city(l); box(l, 6, 1, 6, 8, 19, 8, Blocks.STONE_BRICKS); prey(l, 7.5, 19, 7.5); dragon(l, -7.5, 0, -7.5); }, (l, t) -> {
                    if (t % 30 == 5) strike(1);
                    if (l.getBlockState(BlockPos.containing(v.getX(), v.getY() - 0.1, v.getZ())).isAir() && v.getY() > G) v.setPos(v.getX(), Math.max(G, v.getY() - 0.6), v.getZ());
                }),
                at("window", 420, new Vec3(-8.6, G + 4.2, -13), -42, 8, l -> {
                    city(l);
                    box(l, -3, 1, -3, 3, 6, 3, Blocks.STONE_BRICKS);
                    box(l, -2, 1, -2, 2, 5, 2, Blocks.AIR);
                    box(l, 0, 2, -3, 0, 3, -3, Blocks.GLASS);
                    prey(l, 1.5, 0, 1.5);
                    v.setShiftKeyDown(true);
                    dragon(l, 7.5, 0, -20.5);
                }),
                film("hunt", 520, l -> { city(l); prey(l, -7, 0, -7); dragon(l, -20.5, 0, -20.5); }, (l, t) -> {
                    double way = t * 0.22 % 56;
                    v.setPos(way < 14 ? -7 + way : way < 28 ? 7 : way < 42 ? 7 - (way - 28) : -7, G, way < 14 ? -7 : way < 28 ? way - 21 : way < 42 ? 7 : 7 - (way - 42));
                }),
                film("perch", 420, l -> { city(l); box(l, 6, 1, 6, 8, 19, 8, Blocks.STONE_BRICKS); prey(l, 7.5, 19, 7.5); dragon(l, -7.5, 0, -7.5); }, (l, t) -> {
                    if (t % 30 == 5) strike(1);
                    // it falls with its perch
                    if (l.getBlockState(BlockPos.containing(v.getX(), v.getY() - 0.1, v.getZ())).isAir() && v.getY() > G) v.setPos(v.getX(), Math.max(G, v.getY() - 0.6), v.getZ());
                }),
                film("window", 520, l -> {
                    city(l);
                    box(l, -3, 1, -3, 3, 6, 3, Blocks.STONE_BRICKS);
                    box(l, -2, 1, -2, 2, 5, 2, Blocks.AIR);
                    box(l, 0, 2, -3, 0, 3, -3, Blocks.GLASS);
                    prey(l, 1.5, 0, 1.5);
                    v.setShiftKeyDown(true);
                    dragon(l, -7.5, 0, -20.5);
                }, (l, t) -> {}),
                film("circle", 420, l -> { city(l); prey(l, 0.5, 0, -1.5); dragon(l, 0.5, 0, 0.5); }, (l, t) -> {
                    // someone who runs round under it, and after it when it springs away
                    double a = t * 0.11;
                    Vec3 want = new Vec3(d.getX() + Math.sin(a) * 2.4, G, d.getZ() + Math.cos(a) * 2.4), by = want.subtract(v.position());
                    v.setPos(by.length() > 0.28 ? v.position().add(by.normalize().scale(0.28)) : want);
                }),
                film("pool", 420, l -> {
                    city(l);
                    box(l, -9, -9, -9, 9, 0, 9, Blocks.SMOOTH_STONE);
                    box(l, -8, -8, -8, 8, 0, 8, Blocks.WATER);
                    prey(l, 0.5, -1, 0.5);
                    dragon(l, 0.5, 0, -20.5);
                }, (l, t) -> {
                    // from the middle on the swimmer is gone, and it has to come out by itself
                    v.setPos(t < 240 ? new Vec3(0.5 + Math.sin(t * 0.05) * 4, G - 1.3, 0.5) : new Vec3(-60, G, -60));
                }),
                film("cloud", 420, l -> {
                    city(l);
                    CloudBed.grow(l, new Vec3(0.5, G, 0.5), new Vec3(0, 1, 0), 3.2, null, true);
                    dragon(l, -7.5, 0, -20.5);
                }, (l, t) -> {}));
    }

    private static VisualCheck.Shot chase(String name, int ticks, Consumer<ServerLevel> set, BiConsumer<ServerLevel, Integer> during) {
        var s = film(name, ticks, set, during);
        return new VisualCheck.Shot("film_dragonchase_" + name, s.delay(), l -> { eye = aim = null; s.setup().accept(l); boxes = false; }, s.eye(), 0, 40, false, ticks, s.during());
    }

    private static VisualCheck.Shot at(String name, int ticks, Vec3 eye, float yaw, float pitch, Consumer<ServerLevel> set) {
        return at(name, ticks, eye, yaw, pitch, set, (l, t) -> {});
    }

    private static VisualCheck.Shot at(String name, int ticks, Vec3 eye, float yaw, float pitch, Consumer<ServerLevel> set, BiConsumer<ServerLevel, Integer> during) {
        var s = film(name, ticks, set, during);
        return new VisualCheck.Shot("film_dragonmindat_" + name, s.delay(), l -> { s.setup().accept(l); boxes = false; }, eye, yaw, pitch, false, ticks, s.during());
    }

    /** Four chunks of sight, and the dragon beyond them. */
    private static VisualCheck.Shot far(String name, int off) {
        return new VisualCheck.Shot("dragonfar_" + name, 160, l -> {
            city(l);
            boxes = false;
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) l.setChunkForced(x, (off >> 4) + z, true);
            box(l, -6, 0, off - 14, 6, 0, off + 10, Blocks.SMOOTH_STONE);
            dragon(l, 0.5, 0, off);
            d.setYRot(180);
            d.yBodyRot = 180;
            d.puppet = true;
            d.farSeen(true);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.renderDistance().set(4); mc.options.fov().set(50); });
        }, new Vec3(0.5, G + 7, -6), 0, 2, false);
    }

    private static VisualCheck.Shot film(String name, int ticks, Consumer<ServerLevel> set, BiConsumer<ServerLevel, Integer> during) {
        return new VisualCheck.Shot("film_dragonmind_" + name, name.equals("hunt") ? 300 : 80, l -> { set.accept(l); boxes = true; }, new Vec3(0, G + 36, -27), 0, 56, false, ticks, (l, t) -> {
            if (t == 1) {
                others(l);
                d.setNoAi(false);
                if (v != null) strike(1);
            }
            during.accept(l, t);
            if (t % 20 == 0) WitchsAtelier.LOGGER.info("[visualcheck] scene dragonmind {} tick {}: {} {} {} at {}, she has {}", name, t, DragonProbe.plan(d), d.mood(), d.act(), d.position(), v == null ? 0 : v.getHealth());
        });
    }

    private static void strike(float amount) {
        d.invulnerableTime = 0;
        d.hurt(d.damageSources().arrow(new Arrow(v.level(), v, new ItemStack(Items.ARROW), null), v), amount);
    }

    private static void box(ServerLevel l, int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) l.setBlock(B.offset(x, y, z), b.defaultBlockState(), 2);
    }

    /** Houses with streets of seven, but none in the middle. */
    private static void city(ServerLevel l) {
        StrangerShots.ground(l);
        v = null;
        d = null;
        others(l);
        box(l, -26, 0, -26, 26, 0, 26, Blocks.SMOOTH_STONE);
        int[] high = {4, 9, 6, 11, 0, 8, 5, 12, 7};
        for (int i = 0; i < 9; i++) if (high[i] > 0) {
            int x = -17 + i % 3 * 14, z = -17 + i / 3 * 14;
            box(l, x, 1, z, x + 6, high[i], z + 6, i % 2 == 0 ? Blocks.STONE_BRICKS : Blocks.POLISHED_ANDESITE);
        }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.options.fov().set(60));
    }

    /** Whoever played in an earlier film and got further off than the ground is cleared. */
    private static void others(ServerLevel l) {
        List<Entity> gone = new ArrayList<>();
        for (Entity one : l.getAllEntities()) if ((one instanceof LabyrinthDragonEntity || one instanceof Villager) && one != d && one != v) gone.add(one);
        gone.forEach(Entity::discard);
    }

    private static void prey(ServerLevel l, double x, double y, double z) {
        v = EntityType.VILLAGER.create(l);
        v.moveTo(x, G + y, z, 0, 0);
        v.setNoAi(true);
        v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        v.setHealth(1000);
        l.addFreshEntity(v);
    }

    private static void dragon(ServerLevel l, double x, double y, double z) {
        d = ModEntities.LABYRINTH_DRAGON.get().create(l);
        d.moveTo(x, G + y, z, 0, 0);
        d.guard(B.above(), 24);
        d.setPersistenceRequired();
        d.setNoAi(true);
        l.addFreshEntity(d);
    }
}
