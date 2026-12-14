package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;

/**
 * The looks the books and the lens can take in the hand while one is being chosen. Look 1 is the item's own model;
 * look n reads {@code models/item/<id>_v<n>.json}, if the mod has one. The look is picked when the item is drawn, so the
 * review harness can set it between shots.
 */
public final class BookLooks {
    private BookLooks() {}

    public static int palmQuire = 1, witchGrimoire = 1, grimoire = 1, arcaneLens = 1;

    private static final int MAX = 6;

    private record Book(String id, IntSupplier look) {}

    private static final Book[] BOOKS = {
            new Book("palm_quire", () -> palmQuire),
            new Book("witch_grimoire", () -> witchGrimoire),
            new Book("grimoire", () -> grimoire),
            new Book("arcane_lens", () -> arcaneLens),
    };

    private static ResourceLocation variant(String id, int n) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "item/" + id + "_v" + n);
    }

    private static boolean exists(String id, int n) {
        return Minecraft.getInstance().getResourceManager()
                .getResource(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "models/item/" + id + "_v" + n + ".json")).isPresent();
    }

    public static void register(ModelEvent.RegisterAdditional e) {
        for (Book b : BOOKS)
            for (int n = 2; n <= MAX; n++)
                if (exists(b.id(), n)) e.register(ModelResourceLocation.standalone(variant(b.id(), n)));
    }

    public static void wrap(ModelEvent.ModifyBakingResult e) {
        var models = e.getModels();
        for (Book b : BOOKS) {
            var key = ModelResourceLocation.inventory(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, b.id()));
            BakedModel base = models.get(key);
            if (base == null) continue;
            BakedModel[] looks = new BakedModel[MAX + 1];
            looks[1] = base;
            boolean any = false;
            for (int n = 2; n <= MAX; n++) {
                looks[n] = models.get(ModelResourceLocation.standalone(variant(b.id(), n)));
                any |= looks[n] != null;
            }
            if (any) models.put(key, new Switch(base, looks, b.look()));
        }
    }

    /** Hands the item's drawing to the model of the current look. */
    private static final class Switch extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides pick;

        Switch(BakedModel base, BakedModel[] looks, IntSupplier look) {
            super(base);
            this.pick = new ItemOverrides() {
                @Override
                public @Nullable BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
                    int n = look.getAsInt();
                    BakedModel m = n >= 1 && n < looks.length && looks[n] != null ? looks[n] : base;
                    return m.getOverrides().resolve(m, stack, level, entity, seed);
                }
            };
        }

        @Override
        public ItemOverrides getOverrides() {
            return pick;
        }
    }
}
