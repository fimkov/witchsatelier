package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.client.fx.RecruitScene;
import com.fimkov.witchsatelier.entity.BrimhatEntity;
import com.fimkov.witchsatelier.entity.Recruitment;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The Brimhat's asking ({@link RecruitScene}): stills of the words (recruit_ask and on), the fade, the yes cutscene's
 * moments (recruit_yes_*, from aside and from her eyes), the view of an onlooker; films of the catch, the dialogue, the
 * no, the yes (from aside and from her eyes).
 * Stills stop the scene's clock at a chosen moment; films play the real thing with the server deciding.
 */
final class RecruitShots {
    private RecruitShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    /** Where she stands, facing north; the Brimhat stands {@link #NEAR} before her. */
    private static final Vec3 STAND = new Vec3(B.getX() + 0.5, B.getY() + 1, B.getZ() + 3.5);
    private static final double NEAR = 2.4;
    private static final float PITCH = 13;

    /** What each still shows: the stage, seconds into the scene and the stage, the key-picked answer, her head, whether from her eyes. */
    private record Still(int stage, float scene, float at, int pick, String head, boolean eyes) {
        Still(int stage, float scene, float at, int pick, String head) {
            this(stage, scene, at, pick, head, false);
        }
    }

    private static final java.util.Map<String, Still> STILLS = new java.util.LinkedHashMap<>();

    static {
        STILLS.put("recruit_ask", new Still(Recruitment.ASK, 8, 7, -1, "witch"));
        STILLS.put("recruit_ask_yes", new Still(Recruitment.ASK, 8, 7.4f, 0, "witch"));
        STILLS.put("recruit_again", new Still(Recruitment.ASK_AGAIN, 14, 8, 1, "witch"));
        STILLS.put("recruit_writing", new Still(Recruitment.ASK, 2.0f, 1.2f, -1, "witch"));
        STILLS.put("recruit_notready", new Still(Recruitment.REFUSED, 20, 2.2f, -1, "witch"));
        STILLS.put("recruit_fade_a", new Still(Recruitment.ASK, 0.35f, 0.35f, -1, "witch"));
        STILLS.put("recruit_fade_b", new Still(Recruitment.ASK, 0.7f, 0.7f, -1, "witch"));
        STILLS.put("recruit_stepback", new Still(Recruitment.REFUSED, 20, 3.6f, -1, "witch"));
        float[] at = {0.9f, 1.9f, 2.5f, 3.2f, 4.0f, 4.9f, 5.8f, 6.5f, 7.15f, 7.55f, 7.8f, 8.5f, 10.8f};
        String[] name = {"lift", "risen", "hatoff", "dissolve", "draw", "gather", "form", "hook", "drop", "snap", "ripple", "gift", "descend"};
        for (int i = 0; i < at.length; i++)
            STILLS.put("recruit_yes_" + (i < 10 ? "0" : "") + i + "_" + name[i], new Still(Recruitment.BINDING, 20, at[i], -1, "witch"));
        STILLS.put("recruit_yes_fp_a_hat", new Still(Recruitment.BINDING, 20, 3.0f, -1, "witch", true));
        STILLS.put("recruit_yes_fp_b_ring", new Still(Recruitment.BINDING, 20, 6.2f, -1, "witch", true));
        STILLS.put("recruit_yes_fp_c_gift", new Still(Recruitment.BINDING, 20, 8.6f, -1, "witch", true));
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        for (var en : STILLS.entrySet()) {
            Still s = en.getValue();
            out.add(new VisualCheck.Shot(en.getKey(), 40, l -> stage(l, s.head(), false), STAND.add(0, 1.62, 0), 180, PITCH, false));
        }
        out.add(new VisualCheck.Shot("recruit_onlooker", 70, l -> stage(l, "witch", false), STAND.add(0, 1.62, 0), 180, PITCH, false));
        out.add(catchFilm());
        out.add(dialogueFilm());
        out.add(answerFilm("film_recruit_no", false, false));
        out.add(answerFilm("film_recruit_yes", true, false));
        out.add(answerFilm("film_recruit_yes_fp", true, true));
        out.add(onlookerFilm());
        // the whole scene once per look: the catch, a no given twice, a yes from aside and from her eyes
        for (int look = 1; look <= 3; look++) {
            String n = "film_recruit_" + look + "_";
            out.add(withLook(catchFilm(), n + "catch", look - 1));
            out.add(withLook(answerFilm("x", false, false), n + "no", look - 1));
            out.add(withLook(answerFilm("x", true, false), n + "yes", look - 1));
            out.add(withLook(answerFilm("x", true, true), n + "yes_fp", look - 1));
        }
        return out;
    }

    /** Which look the Brimhats these shots spawn wear; -1 leaves it to chance, as in the game. */
    private static int look = -1;

    private static VisualCheck.Shot withLook(VisualCheck.Shot s, String name, int lk) {
        return new VisualCheck.Shot(name, s.delay(), l -> { look = lk; s.setup().accept(l); }, s.eye(), s.yaw(), s.pitch(), s.firstPerson(),
                s.film(), s.during());
    }

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("recruit_") || s.name().startsWith("film_recruit_");
    }

    /** The platform, a wall of shelves behind him for the world to be seen going dark, her hat, and a still Brimhat before her. */
    private static BrimhatEntity stage(ServerLevel l, String head, boolean awake) {
        Recruitment.clear();
        com.fimkov.witchsatelier.client.model.HatSway.testWind = null;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            RecruitScene.finish();
            RecruitScene.frozen = -1;
            RecruitScene.onlooker = false;
            RecruitScene.debugCam = null;
            RecruitScene.filmClock = null;
            RecruitScene.debugEyes(false);
            FilmSkin.apply(mc);
        });
        VisualCheck.clear(l, B, 14);
        VisualCheck.platform(l, B, 14);
        for (int x = -6; x <= 6; x++) for (int y = 1; y <= 4; y++)
            l.setBlock(B.offset(x, y, -4), (x + y) % 3 == 0 ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.BOOKSHELF.defaultBlockState(), 3);
        for (int x : new int[] {-7, 7}) for (int y = 1; y <= 2; y++) l.setBlock(B.offset(x, y, 1), Blocks.SPRUCE_LOG.defaultBlockState(), 3);
        l.setBlock(B.offset(-7, 3, 1), Blocks.LANTERN.defaultBlockState(), 3);
        l.setBlock(B.offset(7, 3, 1), Blocks.LANTERN.defaultBlockState(), 3);
        l.setDayTime(6000);
        l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, l.getServer());
        ServerPlayer p = l.players().isEmpty() ? null : l.players().get(0);
        if (p != null) {
            p.removeAllEffects();
            p.setHealth(p.getMaxHealth());
            p.getPersistentData().remove(Recruitment.COOLDOWN_KEY);
            p.getInventory().clearContent();
            p.setItemSlot(EquipmentSlot.HEAD, switch (head) {
                case "witch" -> new ItemStack(ModItems.WITCH_HAT.get());
                case "bound" -> Recruitment.boundHat(l);
                default -> ItemStack.EMPTY;
            });
        }
        return brimhatAt(l, STAND.add(0, 0, -NEAR), awake);
    }

    private static BrimhatEntity brimhatAt(ServerLevel l, Vec3 at, boolean awake) {
        BrimhatEntity b = ModEntities.BRIMHAT.get().create(l);
        b.moveTo(at.x, at.y, at.z, 0, 0);
        b.finalizeSpawn(l, l.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.COMMAND, null);
        if (look >= 0) b.setLook(look);
        b.setNoAi(!awake);
        b.setYHeadRot(0);
        b.setYBodyRot(0);
        b.setPersistenceRequired();
        l.addFreshEntity(b);
        return b;
    }

    private static int brimhatId(Minecraft mc) {
        if (mc.level == null || mc.player == null) return 0;
        BrimhatEntity best = null;
        for (var e : mc.level.getEntitiesOfClass(BrimhatEntity.class, mc.player.getBoundingBox().inflate(20)))
            if (best == null || e.distanceToSqr(mc.player) < best.distanceToSqr(mc.player)) best = e;
        return best == null ? 0 : best.getId();
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        Still s = STILLS.get(now.name());
        if (s != null && timer <= 30 && timer > 0) {
            int id = brimhatId(mc);
            if (id == 0) return;
            RecruitScene.debugEyes(s.eyes());
            RecruitScene.debugShow(id, s.stage(), s.scene(), s.at());
            if (s.stage() == Recruitment.BINDING) RecruitScene.debugOldHat(new ItemStack(ModItems.WITCH_HAT.get()));
            RecruitScene.debugPick(s.pick());
            return;
        }
        if (now.name().equals("recruit_onlooker")) {
            if (timer == 60) {
                RecruitScene.onlooker = true;
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                RecruitScene.debugCam = new Vec3(STAND.x + 5.0, STAND.y + 1.9, STAND.z - 1.2);
                RecruitScene.debugYaw = 90;
                RecruitScene.debugPitch = 18;
                var server = mc.getSingleplayerServer();
                if (server != null) server.execute(() -> {
                    ServerLevel l = server.overworld();
                    ServerPlayer p = l.players().get(0);
                    l.getEntitiesOfClass(BrimhatEntity.class, p.getBoundingBox().inflate(20)).stream().findFirst()
                            .ifPresent(b -> Recruitment.begin(p, b));
                });
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // films: the real thing, the server deciding

    private static ServerPlayer her(ServerLevel l) {
        return l.players().isEmpty() ? null : l.players().get(0);
    }

    /** She stands as a witch in the game would: survival, on her feet, facing him. */
    private static void survive(ServerPlayer p) {
        p.setGameMode(GameType.SURVIVAL);
        p.getAbilities().flying = false;
        p.onUpdateAbilities();
        p.teleportTo(p.serverLevel(), STAND.x, STAND.y, STAND.z, 180, PITCH);
    }

    /** The catch: a Brimhat across the floor fighting her; a blow takes her to half health, it steps up out of its smoke, the world goes dark. */
    private static VisualCheck.Shot catchFilm() {
        Consumer<ServerLevel> setup = l -> {
            stage(l, "witch", false).discard();
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            ServerPlayer p = her(l);
            if (p == null) return;
            if (t == 1) {
                survive(p);
                p.setHealth(13);
                BrimhatEntity b = brimhatAt(l, STAND.add(0.5, 0, -6), true);
                b.setTarget(p);
                Recruitment.noteFight(p, b, Recruitment.CATCH_DELAY);
            }
            if (t == 40) {
                var b = l.getEntitiesOfClass(BrimhatEntity.class, p.getBoundingBox().inflate(24)).stream().findFirst().orElse(null);
                if (b != null) {
                    b.cast(BrimhatEntity.Spell.CURSE, p);
                    p.hurt(l.damageSources().indirectMagic(b, b), 4);
                }
            }
        };
        return new VisualCheck.Shot("film_recruit_catch", 10, setup, STAND.add(0, 1.62, 0), 180, 4, false, 230, during);
    }

    /** The words: he asks, the answers come up, the keys pick Yes, then No. */
    private static VisualCheck.Shot dialogueFilm() {
        Consumer<ServerLevel> setup = l -> stage(l, "witch", false);
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            ServerPlayer p = her(l);
            if (p == null) return;
            if (t == 1) {
                survive(p);
                begin(l, p);
            }
            Minecraft mc = Minecraft.getInstance();
            if (t == 150) mc.execute(() -> RecruitScene.debugPick(0));
            if (t == 185) mc.execute(() -> RecruitScene.debugPick(1));
        };
        return new VisualCheck.Shot("film_recruit_dialogue", 10, setup, STAND.add(0, 1.62, 0), 180, PITCH, false, 225, during);
    }

    private static void begin(ServerLevel l, ServerPlayer p) {
        l.getEntitiesOfClass(BrimhatEntity.class, p.getBoundingBox().inflate(20)).stream().findFirst().ifPresent(b -> Recruitment.begin(p, b));
    }

    /** The whole of a no (No, then No again) or of a yes, the yes from aside or from her eyes. */
    private static VisualCheck.Shot answerFilm(String name, boolean yes, boolean eyes) {
        Consumer<ServerLevel> setup = l -> {
            stage(l, "witch", false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> RecruitScene.debugEyes(eyes));
        };
        int first = 150, second = 340;
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            ServerPlayer p = her(l);
            if (p == null) return;
            if (t == 1) {
                survive(p);
                begin(l, p);
            }
            Minecraft mc = Minecraft.getInstance();
            if (t == first - 25) mc.execute(() -> RecruitScene.debugPick(yes ? 0 : 1));
            if (t == first) mc.execute(() -> RecruitScene.debugAnswer(yes));
            if (!yes && t == second - 25) mc.execute(() -> RecruitScene.debugPick(1));
            if (!yes && t == second) mc.execute(() -> RecruitScene.debugAnswer(false));
        };
        int length = yes ? first + Recruitment.BIND_END + 50 : second + Recruitment.REFUSE_TICKS + 50;
        return new VisualCheck.Shot(name, 10, setup, STAND.add(0, 1.62, 0), 180, PITCH, false, length, during);
    }

    /** A yes as another player sees it from a few blocks off: she is held, the Brimhat faces her in its haze, her hat changes. */
    private static VisualCheck.Shot onlookerFilm() {
        Vec3 cam = new Vec3(STAND.x + 5.0, STAND.y + 1.8, STAND.z - 1.2);
        Consumer<ServerLevel> setup = l -> {
            stage(l, "witch", false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                RecruitScene.onlooker = true;
                RecruitScene.debugCam = cam;
                RecruitScene.debugYaw = 90;
                RecruitScene.debugPitch = 14;
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            });
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            ServerPlayer p = her(l);
            if (p == null) return;
            if (t == 1) {
                survive(p);
                begin(l, p);
            }
            if (t == 70) Recruitment.answer(p, true);
        };
        return new VisualCheck.Shot("film_recruit_onlooker", 10, setup, STAND.add(0, 1.62, 0), 180, PITCH, false, 70 + Recruitment.BIND_END + 40, during);
    }
}
