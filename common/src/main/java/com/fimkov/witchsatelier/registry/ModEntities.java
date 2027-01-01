package com.fimkov.witchsatelier.registry;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.BrimhatEntity;
import com.fimkov.witchsatelier.entity.GlyphArrow;
import com.fimkov.witchsatelier.entity.KnightMoralisEntity;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.platform.Reg;
import com.fimkov.witchsatelier.platform.Registrar;
import com.fimkov.witchsatelier.platform.event.EntityAttributeCreationEvent;
import com.fimkov.witchsatelier.platform.event.RegisterSpawnPlacementsEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.levelgen.Heightmap;

public final class ModEntities {
    public static final Registrar<EntityType<?>> ENTITIES = Registrar.of(Registries.ENTITY_TYPE);

    public static final Reg<EntityType<?>, EntityType<StrangerEntity>> STRANGER = ENTITIES.register("stranger",
            () -> EntityType.Builder.<StrangerEntity>of(StrangerEntity::new, MobCategory.CREATURE).sized(0.5f, 1.65f)
                    .clientTrackingRange(10).build("witchsatelier:stranger"));

    public static final Reg<EntityType<?>, EntityType<com.fimkov.witchsatelier.entity.TownWitchEntity>> TOWN_WITCH = ENTITIES.register("town_witch",
            () -> EntityType.Builder.<com.fimkov.witchsatelier.entity.TownWitchEntity>of(com.fimkov.witchsatelier.entity.TownWitchEntity::new, MobCategory.MISC).sized(0.5f, 1.9f)
                    .clientTrackingRange(10).build("witchsatelier:town_witch"));

    public static final Reg<EntityType<?>, EntityType<com.fimkov.witchsatelier.entity.FerryEntity>> FERRY = ENTITIES.register("ferry",
            () -> EntityType.Builder.<com.fimkov.witchsatelier.entity.FerryEntity>of(com.fimkov.witchsatelier.entity.FerryEntity::new, MobCategory.MISC).sized(7, 1.5f)
                    .fireImmune().clientTrackingRange(12).updateInterval(10).build("witchsatelier:ferry"));

    public static final Reg<EntityType<?>, EntityType<com.fimkov.witchsatelier.entity.SeatEntity>> SEAT = ENTITIES.register("seat",
            () -> EntityType.Builder.<com.fimkov.witchsatelier.entity.SeatEntity>of(com.fimkov.witchsatelier.entity.SeatEntity::new, MobCategory.MISC).sized(0.1f, 0.05f)
                    .passengerAttachments(0).noSave().noSummon().fireImmune().clientTrackingRange(8).build("witchsatelier:seat"));

    public static final Reg<EntityType<?>, EntityType<BrimhatEntity>> BRIMHAT = ENTITIES.register("brimhat",
            () -> EntityType.Builder.<BrimhatEntity>of(BrimhatEntity::new, MobCategory.MONSTER).sized(0.6f, 1.95f)
                    .clientTrackingRange(8).build("witchsatelier:brimhat"));
    public static final Reg<EntityType<?>, EntityType<KnightMoralisEntity>> KNIGHT_MORALIS = ENTITIES.register("knight_moralis",
            () -> EntityType.Builder.<KnightMoralisEntity>of(KnightMoralisEntity::new, MobCategory.CREATURE).sized(0.6f, 1.95f)
                    .clientTrackingRange(10).build("witchsatelier:knight_moralis"));

    public static final Reg<EntityType<?>, EntityType<GlyphArrow>> GLYPH_ARROW = ENTITIES.register("glyph_arrow",
            () -> EntityType.Builder.<GlyphArrow>of(GlyphArrow::new, MobCategory.MISC).sized(0.5f, 0.5f)
                    .eyeHeight(0.13f).clientTrackingRange(4).updateInterval(20).build("witchsatelier:glyph_arrow"));

    public static final Reg<EntityType<?>, EntityType<com.fimkov.witchsatelier.entity.WaterHorseEntity>> WATER_HORSE = ENTITIES.register("water_horse",
            () -> EntityType.Builder.<com.fimkov.witchsatelier.entity.WaterHorseEntity>of(com.fimkov.witchsatelier.entity.WaterHorseEntity::new, MobCategory.MISC)
                    .sized(1.3965f, 1.6f).clientTrackingRange(10).noSave().build("witchsatelier:water_horse"));

    public static final Reg<EntityType<?>, EntityType<com.fimkov.witchsatelier.entity.BrushbuddyEntity>> BRUSHBUDDY = ENTITIES.register("brushbuddy",
            () -> EntityType.Builder.<com.fimkov.witchsatelier.entity.BrushbuddyEntity>of(com.fimkov.witchsatelier.entity.BrushbuddyEntity::new, MobCategory.CREATURE)
                    .sized(0.45f, 0.5f).eyeHeight(0.34f).clientTrackingRange(8).build("witchsatelier:brushbuddy"));

    public static final Reg<EntityType<?>, EntityType<com.fimkov.witchsatelier.entity.LabyrinthDragonEntity>> LABYRINTH_DRAGON = ENTITIES.register("labyrinth_dragon",
            () -> EntityType.Builder.<com.fimkov.witchsatelier.entity.LabyrinthDragonEntity>of(com.fimkov.witchsatelier.entity.LabyrinthDragonEntity::new, MobCategory.MISC)
                    .sized(com.fimkov.witchsatelier.entity.DragonBody.WIDTH, com.fimkov.witchsatelier.entity.DragonBody.HEIGHT).eyeHeight(5.6f).fireImmune().clientTrackingRange(12).updateInterval(2)
                    .build("witchsatelier:labyrinth_dragon"));

    public static final Reg<EntityType<?>, EntityType<com.fimkov.witchsatelier.entity.WaterDragonEntity>> WATER_DRAGON = ENTITIES.register("water_dragon",
            () -> EntityType.Builder.<com.fimkov.witchsatelier.entity.WaterDragonEntity>of(com.fimkov.witchsatelier.entity.WaterDragonEntity::new, MobCategory.MISC).sized(0.1f, 0.1f)
                    .noSave().noSummon().fireImmune().clientTrackingRange(16).updateInterval(1).build("witchsatelier:water_dragon"));
    public static final Reg<EntityType<?>, EntityType<com.fimkov.witchsatelier.entity.FireHorseEntity>> FIRE_HORSE = ENTITIES.register("fire_horse",
            () -> EntityType.Builder.<com.fimkov.witchsatelier.entity.FireHorseEntity>of(com.fimkov.witchsatelier.entity.FireHorseEntity::new, MobCategory.MISC)
                    .sized(1.3965f, 1.6f).fireImmune().clientTrackingRange(10).noSave().build("witchsatelier:fire_horse"));
    public static final Reg<EntityType<?>, EntityType<com.fimkov.witchsatelier.entity.WindHorseEntity>> WIND_HORSE = ENTITIES.register("wind_horse",
            () -> EntityType.Builder.<com.fimkov.witchsatelier.entity.WindHorseEntity>of(com.fimkov.witchsatelier.entity.WindHorseEntity::new, MobCategory.MISC)
                    .sized(1.3965f, 1.6f).clientTrackingRange(10).noSave().build("witchsatelier:wind_horse"));
    public static final Reg<EntityType<?>, EntityType<com.fimkov.witchsatelier.entity.EarthHorseEntity>> EARTH_HORSE = ENTITIES.register("earth_horse",
            () -> EntityType.Builder.<com.fimkov.witchsatelier.entity.EarthHorseEntity>of(com.fimkov.witchsatelier.entity.EarthHorseEntity::new, MobCategory.MISC)
                    .sized(1.3965f, 1.6f).clientTrackingRange(10).noSave().build("witchsatelier:earth_horse"));
    public static final Reg<EntityType<?>, EntityType<com.fimkov.witchsatelier.entity.LightHorseEntity>> LIGHT_HORSE = ENTITIES.register("light_horse",
            () -> EntityType.Builder.<com.fimkov.witchsatelier.entity.LightHorseEntity>of(com.fimkov.witchsatelier.entity.LightHorseEntity::new, MobCategory.MISC)
                    .sized(1.3965f, 1.6f).clientTrackingRange(10).noSave().build("witchsatelier:light_horse"));

    public static void spawnPlacements(RegisterSpawnPlacementsEvent e) {
        e.register(BRUSHBUDDY.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                com.fimkov.witchsatelier.entity.BrushbuddyEntity::canSpawn);
        e.register(BRIMHAT.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Monster::checkMonsterSpawnRules);
    }

    private ModEntities() {}

    public static void attributes(EntityAttributeCreationEvent e) {
        e.put(LABYRINTH_DRAGON.get(), com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.attributes().build());
        e.put(BRUSHBUDDY.get(), com.fimkov.witchsatelier.entity.BrushbuddyEntity.attributes().build());
        e.put(STRANGER.get(), StrangerEntity.attributes().build());
        e.put(TOWN_WITCH.get(), com.fimkov.witchsatelier.entity.TownWitchEntity.attributes().build());
        e.put(BRIMHAT.get(), BrimhatEntity.attributes().build());
        e.put(KNIGHT_MORALIS.get(), KnightMoralisEntity.attributes().build());
        for (var kind : com.fimkov.witchsatelier.entity.HorseKind.values()) e.put(kind.type(), kind.attributes().build());
    }
}
