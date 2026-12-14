package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.client.BangleHands;
import com.fimkov.witchsatelier.client.PlateLooks;
import com.fimkov.witchsatelier.client.VaporBubbleRenderer;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntConsumer;

/**
 * The looks of the Vapor Bubble, the Light Tracer Bangle and the Glyph Plate, each look held (first and third person),
 * and a film of each in use: the bubble filled into a bottle and poured on the floor, the bangle's ribbon followed, the
 * plate switched off and on. Named {@code item_gx_<item>_v<look>_<view>}, so the item shots' camera rules apply.
 */
final class GadgetShots {
    private GadgetShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        Vec3 eye = new Vec3(0.5, 222.62, 0.5);
        for (int v = 1; v <= 3; v++) {
            int k = v;
            String vb = "item_gx_vapor_v" + v, bg = "item_gx_bangle_v" + v, pl = "item_gx_plate_v" + v;
            out.add(new VisualCheck.Shot(vb + "_main", 30, l -> hold(l, k, ModItems.VAPOR_BUBBLE.get(), false), eye, 180, 10, true));
            out.add(new VisualCheck.Shot(vb + "_3p", 34, l -> hold(l, k, ModItems.VAPOR_BUBBLE.get(), false), eye, 180, 8, false));
            out.add(new VisualCheck.Shot(vb + "_film", 24, l -> hold(l, k, ModItems.VAPOR_BUBBLE.get(), false), eye, 180, 15, true, 200,
                    GadgetShots::vaporFilm));
            out.add(new VisualCheck.Shot(bg + "_main", 30, l -> hold(l, k, ModItems.LIGHT_TRACER_BANGLE.get(), false), eye, 180, 10, true));
            out.add(new VisualCheck.Shot(bg + "_3p", 34, l -> hold(l, k, ModItems.LIGHT_TRACER_BANGLE.get(), false), eye, 180, 8, false));
            out.add(new VisualCheck.Shot(bg + "_film", 24, l -> hold(l, k, ModItems.LIGHT_TRACER_BANGLE.get(), true), eye, 180, 6, true, 200,
                    GadgetShots::bangleFilm));
            out.add(new VisualCheck.Shot(pl + "_main", 30, l -> hold(l, k, ModItems.GLYPH_PLATE.get(), false), eye, 180, 10, true));
            out.add(new VisualCheck.Shot(pl + "_3p", 34, l -> hold(l, k, ModItems.GLYPH_PLATE.get(), false), eye, 180, 8, false));
            out.add(new VisualCheck.Shot(pl + "_placed", 40, l -> plates(l, k, true), new Vec3(0.5, 222.5, 1.0), 180, 30, false));
            out.add(new VisualCheck.Shot(pl + "_film", 40, l -> plates(l, k, false), new Vec3(0.5, 222.5, 1.0), 180, 30, false, 190,
                    GadgetShots::plateFilm));
        }
        return out;
    }

    private static void setLook(int v) {
        VaporBubbleRenderer.look = v;
        BangleHands.look = v;
        if (PlateLooks.look != v) {
            PlateLooks.look = v;
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> mc.levelRenderer.allChanged());
        }
    }

    private static void stage(ServerLevel l) {
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
        // a wall plate pops off when its wall is cleared away first
        l.getEntities(net.minecraft.world.entity.EntityType.ITEM, e -> e.getY() > BASE.getY() - 2).forEach(e -> e.discard());
    }

    private static void hold(ServerLevel l, int v, Item item, boolean bound) {
        stage(l);
        setLook(v);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        p.getCooldowns().removeCooldown(item);
        ItemStack stack = new ItemStack(item);
        p.setItemSlot(EquipmentSlot.MAINHAND, stack);
        p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        if (item == ModItems.VAPOR_BUBBLE.get()) p.getInventory().setItem(5, new ItemStack(Items.GLASS_BOTTLE, 4));
        if (bound) {
            // a bound pair: this one in hand, its other piece lying on the floor away to the left
            UUID bond = UUID.nameUUIDFromBytes("gadget-bond".getBytes());
            stack.set(ModComponents.BOND.get(), bond);
            ItemStack other = new ItemStack(item);
            other.set(ModComponents.BOND.get(), bond);
            ItemEntity e = new ItemEntity(l, -5.5, BASE.getY() + 1.1, -7.5, other);
            e.setNoPickUpDelay();
            e.setPickUpDelay(32767);
            e.setUnlimitedLifetime();
            l.addFreshEntity(e);
        }
    }

    private static void client(IntConsumer c, int t) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> c.accept(t));
    }

    private static void camera(CameraType type) {
        Minecraft mc = Minecraft.getInstance();
        mc.options.setCameraType(type);
        mc.options.hideGui = type != CameraType.FIRST_PERSON;
    }

    /** Fills a bottle seen from the front, then pours onto the floor in first person. */
    private static void vaporFilm(ServerLevel l, int t) {
        client(u -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            if (u == 1) camera(CameraType.THIRD_PERSON_FRONT);
            if (u == 96) camera(CameraType.FIRST_PERSON);
            mc.player.setXRot(u < 96 ? 8 : 42);
            mc.options.keyUse.setDown((u >= 14 && u < 14 + 34) || (u >= 112 && u < 112 + 34));
            if (u >= 198) mc.options.keyUse.setDown(false);
        }, t);
        if (t == 60) {
            var p = VisualCheck.player(l.getServer());
            if (p != null) p.getCooldowns().removeCooldown(ModItems.VAPOR_BUBBLE.get());
        }
    }

    /** Follows the ribbon in first person, then the same seen from the front. */
    private static void bangleFilm(ServerLevel l, int t) {
        client(u -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            if (u == 1) camera(CameraType.FIRST_PERSON);
            if (u == 104) camera(CameraType.THIRD_PERSON_FRONT);
            mc.options.keyUse.setDown((u >= 26 && u < 88) || (u >= 120 && u < 186));
            if (u >= 198) mc.options.keyUse.setDown(false);
        }, t);
    }

    /** Three plates (floor, wall, ceiling) with a Lantern drawn on each; for the still, the middle one is off. */
    private static void plates(ServerLevel l, int v, boolean still) {
        stage(l);
        setLook(v);
        var p = VisualCheck.player(l.getServer());
        if (p != null) {
            p.getInventory().clearContent();
            for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
        }
        BlockPos floorA = BASE.offset(-1, 1, -1), floorB = BASE.offset(1, 1, -1);
        l.setBlock(BASE.offset(0, 1, -3), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        l.setBlock(BASE.offset(0, 2, -3), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        BlockPos wall = BASE.offset(0, 2, -2);
        plate(l, floorA, AttachFace.FLOOR, Direction.NORTH, false);
        plate(l, floorB, AttachFace.FLOOR, Direction.NORTH, still);
        plate(l, wall, AttachFace.WALL, Direction.SOUTH, false);
    }

    private static void plate(ServerLevel l, BlockPos at, AttachFace face, Direction facing, boolean off) {
        BlockState st = ModBlocks.GLYPH_PLATE.get().defaultBlockState().setValue(GlyphPlateBlock.FACE, face).setValue(GlyphPlateBlock.FACING, facing);
        l.setBlock(at, st, 3);
        if (l.getBlockEntity(at) instanceof GlyphPlateBlockEntity be) {
            be.setPage(GlyphLibrary.draw(GlyphLibrary.byName("lantern"), RandomSource.create(5), false, InkType.CONJURING));
            if (off) be.toggle();
        }
    }

    /** Switches every plate off, on again, and off once more. */
    private static void plateFilm(ServerLevel l, int t) {
        if (t == 30 || t == 90 || t == 150) {
            for (BlockPos at : new BlockPos[]{BASE.offset(-1, 1, -1), BASE.offset(1, 1, -1), BASE.offset(0, 2, -2)}) {
                if (l.getBlockEntity(at) instanceof GlyphPlateBlockEntity be) be.toggle();
            }
        }
    }
}
