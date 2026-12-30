package com.fimkov.witchsatelier.platform;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** What the mod adds to one of the game's registries. The loader says when it is time to fill it. */
public class Registrar<R> {
    private static final List<Registrar<?>> ALL = new ArrayList<>();

    private final ResourceKey<? extends Registry<R>> registry;
    private final List<Reg<R, ? extends R>> entries = new ArrayList<>();

    private Registrar(ResourceKey<? extends Registry<R>> registry) {
        this.registry = registry;
    }

    public static <R> Registrar<R> of(ResourceKey<? extends Registry<R>> registry) {
        return new Registrar<>(registry);
    }

    public static Blocks blocks() { return new Blocks(); }

    public static Items items() { return new Items(); }

    public static Components components() { return new Components(); }

    /** Has the loader fill it with the rest. */
    public void register() { ALL.add(this); }

    /** All that were asked for, in that order. */
    public static List<Registrar<?>> all() { return Collections.unmodifiableList(ALL); }

    public ResourceKey<? extends Registry<R>> registry() { return registry; }

    public Collection<Reg<R, ? extends R>> entries() { return Collections.unmodifiableList(entries); }

    public <T extends R> Reg<R, T> register(String name, Supplier<? extends T> maker) {
        Reg<R, T> r = new Reg<>(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, name), maker);
        entries.add(r);
        return r;
    }

    /** Puts everything into the registry; only the loaders call it. */
    public void fill(Registry<R> into) {
        for (Reg<R, ? extends R> r : entries) r.bind(Registry.registerForHolder(into, r.id(), r.make()));
    }

    public static final class Blocks extends Registrar<Block> {
        private Blocks() { super(Registries.BLOCK); }

        public <T extends Block> Reg<Block, T> registerBlock(String name, Function<BlockBehaviour.Properties, ? extends T> maker, BlockBehaviour.Properties properties) {
            return register(name, () -> maker.apply(properties));
        }

        public Reg<Block, Block> registerSimpleBlock(String name, BlockBehaviour.Properties properties) {
            return registerBlock(name, Block::new, properties);
        }
    }

    public static final class Items extends Registrar<Item> {
        private Items() { super(Registries.ITEM); }

        public <T extends Item> Reg<Item, T> registerItem(String name, Function<Item.Properties, ? extends T> maker) {
            return registerItem(name, maker, new Item.Properties());
        }

        public <T extends Item> Reg<Item, T> registerItem(String name, Function<Item.Properties, ? extends T> maker, Item.Properties properties) {
            return register(name, () -> maker.apply(properties));
        }

        public Reg<Item, Item> registerSimpleItem(String name) {
            return registerItem(name, Item::new);
        }

        public Reg<Item, Item> registerSimpleItem(String name, Item.Properties properties) {
            return registerItem(name, Item::new, properties);
        }

        public Reg<Item, BlockItem> registerSimpleBlockItem(Reg<Block, ? extends Block> block) {
            return registerItem(block.id().getPath(), p -> new BlockItem(block.get(), p));
        }
    }

    public static final class Components extends Registrar<DataComponentType<?>> {
        private Components() { super(Registries.DATA_COMPONENT_TYPE); }

        public <T> Reg<DataComponentType<?>, DataComponentType<T>> registerComponentType(String name, UnaryOperator<DataComponentType.Builder<T>> built) {
            return register(name, () -> built.apply(DataComponentType.builder()).build());
        }
    }
}
