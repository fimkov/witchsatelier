package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.world.kalhn.KalhnHome.Seats;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Kind;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Spot;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.IntFunction;

import static com.fimkov.witchsatelier.world.kalhn.KalhnHome.*;
import static com.fimkov.witchsatelier.world.kalhn.KalhnRooms.*;

/**
 * The ground floor of families and of old people: where they cook, eat and sit by the fire. There are six households of the first and five of the others, told
 * apart by what they do all day; each is planned from its fire outward, and has more in it the larger the room is.
 */
final class KalhnFamily {
    private KalhnFamily() {}

    static void furnish(KalhnRooms r) {
        boolean old = r.kind == Kind.ELDER;
        r.floor(r.one(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS));
        KalhnHome h = new KalhnHome(r);
        r.beams();
        int n = 0;
        for (KalhnTown.H o : r.town.houses()) { if (o == r.h) break; n++; }
        // of two small houses with the same plan one has a bench round the corner instead of the settles
        if (old && h.small() && n % 20 == 0) corner(r, h);
        else if (old) switch (n % 5) {
            case 0 -> inglenook(r, h);
            case 1 -> library(r, h);
            case 2 -> herbs(r, h);
            case 3 -> weaver(r, h);
            default -> keepsakes(r, h);
        } else switch (n % 6) {
            case 0 -> cooks(r, h);
            case 1 -> bakers(r, h);
            case 2 -> children(r, h);
            case 3 -> corner(r, h);
            case 4 -> weavers(r, h);
            default -> gardeners(r, h);
        }
        if (h.large()) h.screen();
        // the wide open floor first, then what else goes along the walls
        for (int k = 0; k < (r.wide * r.deep >= 80 ? 2 : 1); k++) h.gather((old ? 1 : 0) + k);
        more(h, old);
        h.rugs();
        h.curtains();
        h.panels(Blocks.SPRUCE_TRAPDOOR, old && n % 2 == 0 ? 2 : 1);
        h.hang();
        r.light(10);
    }

    /** What else there is in a house with much room, till the floor is no longer bare. */
    private static void more(KalhnHome h, boolean old) {
        for (int n = 0; n < 5 && h.empty(); n++) switch (old ? n : 5 + n) {
            case 0, 5 -> h.plants(3, s -> s.off());
            case 1, 7 -> h.library(3, 2, s -> s.off());
            case 2, 6 -> h.reading(near(h.ti, h.tj));
            case 3, 9 -> h.desk(s -> s.off(), true);
            case 8 -> h.washing(s -> s.off());
            default -> h.dresser(3, s -> s.off());
        }
    }

    private static IntFunction<BlockState> laid(BlockState... on) { return n -> n < on.length ? on[n] : null; }

    private static BlockState cup() { return Blocks.FLOWER_POT.defaultBlockState(); }

    // ------------------------------------------------------------------------------------------------ families

    /** A pot over the fire the whole day, and one long table with benches for whoever comes. */
    private static void cooks(KalhnRooms r, KalhnHome h) {
        Spot fire = h.fire(true, near(h.fi, h.fj));
        if (fire != null) { h.kitchen(4, near(fire)); h.wood(fire); }
        h.table(h.large() ? 4 : 3, 1, Seats.BENCHES, h.ti, h.tj, true, laid(candles(4), cup(), r.plant(), candles(2)));
        if (h.large()) { h.fireside(fire, 1); h.children(s -> from(s, h.far, 0)); }
        h.dresser(3, s -> s.off());
        h.hats(2);
        r.dry(0.5);
    }

    /** A great oven with bread in it, dough on the table before it, and flour in casks. */
    private static void bakers(KalhnRooms r, KalhnHome h) {
        Spot oven = h.oven(near(h.fi, h.fj));
        if (oven == null) oven = h.fire(true, near(h.fi, h.fj));
        h.table(2, 2, Seats.CHAIRS, h.ti, h.tj, true, laid(Blocks.CAKE.defaultBlockState(), null, candles(4), cup()));
        if (oven != null) { h.kitchen(4, near(oven)); h.wood(oven); }
        if (h.large()) h.fireside(oven, 2);
        h.windowseat(s -> s.off());
        h.dresser(3, s -> s.off());
        h.hats(1);
        if (h.large()) h.children(s -> s.off());
        r.dry(0.2);
    }

    /** The children have the best of the room, before the fire; the others eat at the side. */
    private static void children(KalhnRooms r, KalhnHome h) {
        Spot fire = h.fire(false, near(h.fi, h.fj));
        h.children(fire == null ? s -> s.off() : near(fire));
        h.table(h.large() ? 3 : 2, 1, Seats.CHAIRS, h.ti, h.tj, h.large(), laid(cup(), candles(4), r.plant()));
        h.kitchen(3, s -> s.off());
        h.dresser(3, s -> s.off());
        if (h.large()) h.fireside(fire, 1);
        if (fire != null) h.wood(fire);
        h.windowseat(s -> s.off());
        r.dry(0.2);
    }

    /** A bench round the corner where all sit together, the kitchen across from it. */
    private static void corner(KalhnRooms r, KalhnHome h) {
        boolean nook = h.nook(h.far, r.deep - 1);
        Spot fire = h.fire(true, s -> s.off());
        if (!nook) h.table(3, 1, Seats.BENCHES, h.ti, h.tj, true, laid(cup(), candles(4), r.plant()));
        if (fire != null) h.kitchen(4, near(fire));
        if (h.large()) { h.fireside(fire, 2); }
        h.children(s -> s.off());
        h.dresser(2, s -> s.off());
        h.hats(2);
        r.dry(0.35);
    }

    /** Two looms at the light and cloth to dry, a stove to keep the fingers warm. */
    private static void weavers(KalhnRooms r, KalhnHome h) {
        Spot fire = h.large() ? h.fire(false, near(h.fi, h.fj)) : h.stove(near(h.fi, h.fj));
        h.looms(s -> (s.glass(0) || s.glass(1) ? 0 : 4) + s.off());
        h.table(h.large() ? 3 : 2, 1, Seats.CHAIRS, h.ti, h.tj, true, laid(candles(4), cup(), r.plant()));
        h.washing(s -> s.off());
        if (h.large()) h.fireside(fire, 2);
        h.kitchen(3, fire == null ? s -> s.off() : near(fire));
        h.dresser(3, s -> s.off());
        h.hats(1);
    }

    /** Green things in every window, seeds and tools, a table where pots are filled and meals are eaten. */
    private static void gardeners(KalhnRooms r, KalhnHome h) {
        Spot fire = h.fire(true, near(h.fi, h.fj));
        h.plants(4, s -> s.off());
        h.table(h.large() ? 3 : 2, h.large() ? 2 : 1, Seats.STOOLS, h.ti, h.tj, true, laid(r.plant(), null, candles(4), cup(), r.plant(), null));
        h.kitchen(3, fire == null ? s -> s.off() : near(fire));
        if (h.large()) { h.fireside(fire, 2); h.plants(3, s -> s.off()); }
        h.children(s -> s.off());
        h.hats(1);
        r.dry(0.8);
    }

    // ------------------------------------------------------------------------------------------------ old people

    /** Two settles by the fire, where one has sat for forty years. */
    private static void inglenook(KalhnRooms r, KalhnHome h) {
        Spot fire = h.inglenook(near(h.fi, h.fj));
        if (fire == null) { fire = h.fire(false, near(h.fi, h.fj)); h.fireside(fire, 2); }
        // where there is little room the settles are seats enough
        if (!h.small()) h.table(2, 1, Seats.CHAIRS, h.ti, h.tj, true, laid(candles(4), r.plant()));
        h.kitchen(3, s -> s.off());
        h.library(3, 2, s -> s.off());
        h.windowseat(s -> s.off());
        h.hats(1);
        r.dry(0.2);
    }

    /** Books to the ceiling, a chair to read them in, and one more on the table. */
    private static void library(KalhnRooms r, KalhnHome h) {
        Spot fire = h.fire(false, near(h.fi, h.fj));
        h.library(h.large() ? 5 : 4, 3, s -> s.off());
        if (!h.small()) { h.fireside(fire, h.large() ? 2 : 1); h.desk(s -> s.off(), true); }
        h.reading(fire == null ? s -> 0 : near(fire));
        h.table(2, 1, Seats.CHAIRS, h.ti, h.tj, true, laid(cup(), candles(4)));
        if (h.large()) h.library(3, 2, s -> s.off());
        h.kitchen(2, s -> s.off());
        h.hats(1);
    }

    /** Herbs under every beam, a kettle that is never cold, and pots of what will be hung up next year. */
    private static void herbs(KalhnRooms r, KalhnHome h) {
        Spot fire = h.fire(true, near(h.fi, h.fj));
        h.table(h.large() ? 3 : 2, 1, Seats.STOOLS, h.ti, h.tj, true, laid(r.plant(), Blocks.BREWING_STAND.defaultBlockState(), candles(3)));
        h.plants(4, s -> s.off());
        h.kitchen(3, fire == null ? s -> s.off() : near(fire));
        if (h.large()) h.fireside(fire, 2);
        h.reading(s -> 0);
        h.dresser(3, s -> s.off());
        r.dry(1);
    }

    /** One loom, one good chair at the window, and tea for two. */
    private static void weaver(KalhnRooms r, KalhnHome h) {
        Spot fire = h.large() ? h.fire(false, near(h.fi, h.fj)) : h.stove(near(h.fi, h.fj));
        // in a narrow room there is either the loom and tea by the fire, or a table
        boolean narrow = Math.min(r.wide, r.deep) < 7;
        h.looms(s -> s.off());
        if (h.large()) h.fireside(fire, narrow ? 1 : 2);
        if (!narrow) h.reading(fire == null ? s -> 0 : near(fire));
        if (!narrow || !h.large()) h.table(2, 1, Seats.CHAIRS, h.ti, h.tj, true, laid(cup(), candles(4)));
        h.dresser(3, s -> s.off());
        h.kitchen(3, s -> s.off());
        h.windowseat(s -> s.off());
        h.hats(1);
    }

    /** What one brings home in a long life of witchcraft: hats, inks, jugs, all on show. */
    private static void keepsakes(KalhnRooms r, KalhnHome h) {
        Spot fire = h.fire(false, near(h.fi, h.fj));
        h.fireside(fire, 2);
        h.hats(3);
        h.desk(s -> s.off(), true);
        h.dresser(4, s -> s.off());
        h.library(3, 2, s -> s.off());
        h.table(2, 1, Seats.CHAIRS, h.ti, h.tj, true, laid(candles(4), r.vial()));
        h.kitchen(2, s -> s.off());
    }
}
