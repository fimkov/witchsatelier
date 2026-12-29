package com.fimkov.witchsatelier.platform;

import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.platform.event.BlockDropsEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;
import java.util.function.Supplier;

/** What the mod asks of the loader it runs on. */
public interface Platform {
    Platform INSTANCE = load(Platform.class);

    /** The loader's own part of {@code type}, named in {@code META-INF/services}. */
    static <T> T load(Class<T> type) {
        return ServiceLoader.load(type, Platform.class.getClassLoader()).findFirst()
                .orElseThrow(() -> new IllegalStateException("No " + type.getName() + " for this loader"));
    }

    /** Whether this is a game with a window, not a dedicated server. */
    boolean client();

    boolean loaded(String mod);

    /** Whether the game runs outside a development environment. */
    boolean production();

    Path gameDir();

    /** The server that runs in this game now, or null. */
    @Nullable MinecraftServer server();

    /** Whether protection mods let {@code player} break that block. */
    boolean mayBreak(ServerLevel level, BlockPos pos, BlockState state, Player player);

    /** Whether protection mods let {@code by} place a block there, against {@code against}. */
    boolean mayPlace(ServerLevel level, BlockPos pos, BlockState against, Entity by);

    /** Whether {@code mob} may change blocks here. */
    boolean mayGrief(ServerLevel level, Entity mob);

    /** Whether {@code mob} may destroy that block. */
    boolean mayDestroy(LivingEntity mob, BlockPos pos, BlockState state);

    /** What lies in an item only its own mod can open, or null. */
    @Nullable ItemBox box(ItemStack holder);

    /** Pours up to {@code most} millibuckets of water into the tank at that place; how much went in, or -1 where there is no tank. */
    int pourWater(ServerLevel level, BlockPos pos, Direction side, int most);

    /** The drops of a block taken with {@code tool}, once other mods have had their say. */
    BlockDropsEvent drops(ServerLevel level, BlockPos pos, BlockState state, List<ItemEntity> items, @Nullable Entity by, ItemStack tool);

    /** Tells other mods that a drawing was read: on a block, or on a page. */
    void glyphRead(ServerPlayer who, boolean onBlock, List<List<Pt>> strokes, double inkWidth, double upAngle, GlyphReading reading, int version);

    /** A tab of the creative inventory. */
    CreativeModeTab.Builder creativeTab();

    /** An egg for a creature that may not be registered yet. */
    SpawnEggItem spawnEgg(Supplier<? extends EntityType<? extends Mob>> creature, int ground, int spots, Item.Properties properties);
}
