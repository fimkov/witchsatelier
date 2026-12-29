package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.page.DrawingPoses;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.platform.EventPriority;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.ClientPlayerNetworkEvent;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.EntityLeaveLevelEvent;
import com.fimkov.witchsatelier.platform.event.EntityRenderersEvent;
import com.fimkov.witchsatelier.platform.event.RenderHandEvent;
import com.fimkov.witchsatelier.platform.event.ScreenEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.LecternScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.WritableBookItem;
import net.minecraft.world.item.WrittenBookItem;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Reading and drawing in a book held in the hands: the book comes up and opens with a spring, its leaves turn over with a
 * curl, it sways with her breath, the free hand rests on the page or carries the pen along the stroke, and it shuts with a
 * clap and follow-through when she is done. This class keeps the state and its springs, per player; {@link BookPoses}
 * poses the arms and draws the book in the world, {@link BookHands} in first person.
 * <p>
 * The local player's state comes from the open screen: the mod's page screen on a held quire or grimoire, the vanilla book
 * screens, or another mod's screen opened with a book in hand. Others are told through {@link DrawingPoses}.
 */
public final class BookAnim {
    private BookAnim() {}

    /** A value pulled towards a target by a damped spring: {@code omega} its quickness, {@code zeta} its damping. */
    static final class Spring {
        float x, v, px;

        void step(float target, float omega, float zeta, float dt) {
            int n = 4;
            float h = dt / n;
            for (int i = 0; i < n; i++) {
                float a = omega * omega * (target - x) - 2 * zeta * omega * v;
                v += a * h;
                x += v * h;
            }
        }

        float at(float pt) {
            return Mth.lerp(pt, px, x);
        }

        void snap(float to) {
            x = px = to;
            v = 0;
        }
    }

    /** One player's book. */
    public static final class Anim {
        InteractionHand hand = InteractionHand.OFF_HAND;
        ItemStack book = ItemStack.EMPTY;
        ItemStack pen = ItemStack.EMPTY;
        boolean on, writable, stroking, cursorOnPage, scripted, remote;
        float tu, tv = -0.2f;
        int age, onAt = -100, offAt = -100, turnAt = -100, turnDir = 1, lastStroke = -1000, lastMove = -1000;
        /** Ticks the drawing pose is kept after a stroke, or after the cursor last moved over the page. */
        int drawLinger = 50;
        final Spring open = new Spring(), hold = new Spring(), lift = new Spring(), draw = new Spring(), press = new Spring(),
                pu = new Spring(), pv = new Spring();
        /** The last third-person pose worked out for this player, for its render layer. */
        org.joml.Matrix4f frame3p;
        org.joml.Vector3f hand3p;
        BookPoses.Rig rig3p;
        /** A grimoire's bookmark: taken out of the page and tucked behind the book, and the shutting it is laid back for. */
        boolean markOut;
        int markLay = Integer.MIN_VALUE;

        private void start() {
            if (on) return;
            on = true;
            onAt = age;
            markOut = false;
        }

        private void stop() {
            if (!on) return;
            on = false;
            offAt = age;
            if (markOut && open.x > 0.5f) markLay = offAt;
            else markOut = false;
        }

        /** How long the shutting waits: for the bookmark to be laid back in the page first. */
        private int shutDelay() {
            return markLay == offAt ? BookMark.SHUT : 0;
        }

        void turn(int dir) {
            turnAt = age;
            turnDir = dir >= 0 ? 1 : -1;
        }

        void cursor(float u, float v, boolean down) {
            if (Math.abs(u - tu) > 0.004f || Math.abs(v - tv) > 0.004f) lastMove = age;
            tu = u;
            tv = v;
            cursorOnPage = Math.abs(u) <= 1.05f && Math.abs(v) <= 1.05f;
            stroking = down;
            if (down) lastStroke = age;
        }

        boolean finished() {
            return !on && age - offAt > 12 + shutDelay() && Math.abs(hold.x) < 0.004f && Math.abs(hold.v) < 0.02f;
        }

        void tick() {
            for (Spring s : new Spring[]{open, hold, lift, draw, press, pu, pv}) s.px = s.x;
            age++;
            float dt = 0.05f;
            int since = age - onAt, off = age - offAt;
            if (on) {
                // a wind-up: the book dips towards her and stays shut a moment, then springs open past flat and settles
                lift.step(since < 4 ? -1 : 0, 11, 0.55f, dt);
                open.step(since < 4 ? 0 : 1, 12.5f, 0.5f, dt);
                hold.step(1, 9, 0.85f, dt);
            } else {
                // it claps shut, the clap jolts it, and only then do the arms come down, swinging a little past rest
                int shut = shutDelay();
                float before = open.x;
                open.step(off < shut ? 1 : 0, 15, 0.8f, dt);
                if (before > 0.05f && open.x <= 0.05f) lift.v += 9;
                lift.step(0, 10, 0.45f, dt);
                hold.step(off < 6 + shut ? 1 : 0, 7.5f, 0.6f, dt);
                if (hold.x < -0.18f) hold.x = -0.18f;
            }
            boolean drawing = writable && (stroking || age - lastStroke < drawLinger || (cursorOnPage && age - lastMove < 30 && !pen.isEmpty()));
            if (remote && writable && !stroking) drawing = age - lastStroke < drawLinger;
            draw.step(on && drawing ? 1 : 0, 6.5f, 0.85f, dt);
            press.step(stroking ? 1 : 0, 16, 0.75f, dt);
            float u = tu, v = tv;
            if (remote && stroking) {
                // others are not told where the pen is: it writes calm loops across the page
                float t = age;
                u = 0.45f * Mth.sin(t * 0.21f) + 0.25f * Mth.sin(t * 0.53f + 1);
                v = 0.5f * Mth.sin(t * 0.13f + 0.4f) + 0.12f * Mth.sin(t * 0.47f);
            }
            pu.step(u, 20, 0.9f, dt);
            pv.step(v, 20, 0.9f, dt);
            if (on && !markOut && age - onAt >= BookMark.TAKE && BookMark.has(OpenBookMesh.spec(book))) markOut = true;
            if (!on && markOut && markLay == offAt && age - offAt >= BookMark.LAY) markOut = false;
        }

        /** How far a page turn has gone, 0..1 over its whole course, or -1 when none is under way. */
        float turnT(float pt) {
            float t = (age - turnAt + pt) / TURN_TICKS;
            return t >= 0 && t <= 1 ? t : -1;
        }

        public boolean writing() {
            return draw.x > 0.5f;
        }
    }

    /** A page turn's whole course in ticks: the hand reaching for the corner, the leaf going over, the hand coming back. */
    static final float TURN_TICKS = 16;

    private static final Map<Integer, Anim> ANIMS = new HashMap<>();

    /** The open book of that player, while there is one to show. */
    public static Anim of(LivingEntity e) {
        if (!(e instanceof Player) || ANIMS.isEmpty()) return null;
        Anim a = ANIMS.get(e.getId());
        if (a == null || (!a.on && Math.abs(a.hold.x) < 0.005f && Math.abs(a.hold.v) < 0.05f)) return null;
        if (OpenBookMesh.spec(book(e, a)) == null) return null;
        return a;
    }

    /** The book shown: what the hand holds now, or what it held when the state came. */
    static ItemStack book(LivingEntity e, Anim a) {
        ItemStack now = e.getItemInHand(a.hand);
        return OpenBookMesh.spec(now) != null ? now : a.book;
    }

    /** The arm that bears the book. */
    static HumanoidArm bookArm(LivingEntity e, Anim a) {
        return a.hand == InteractionHand.MAIN_HAND ? e.getMainArm() : e.getMainArm().getOpposite();
    }

    /** Whether the item in that arm is the book drawn open in its place. */
    public static boolean hides(LivingEntity e, HumanoidArm arm) {
        Anim a = of(e);
        return a != null && bookArm(e, a) == arm;
    }

    private static Anim anim(int id) {
        return ANIMS.computeIfAbsent(id, k -> new Anim());
    }

    // ---- the local player -----------------------------------------------------------------------------------------

    private static byte sent = DrawingPoses.NONE;
    private static Screen lastScreen;
    private static int lastVanillaPage = -1;
    private static float typeU = -0.8f, typeV = 0.8f;
    private static int typedAt = -1000;

    /** The page screen turned a leaf ({@code d} 1 on, -1 back). */
    static void turned(int d) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        Anim a = ANIMS.get(p.getId());
        if (a == null || !a.on || a.scripted) return;
        a.turn(d);
        send(a.hand, d > 0 ? DrawingPoses.TURN_ON : DrawingPoses.TURN_BACK);
    }

    private static void localTick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        Anim a = ANIMS.get(p.getId());
        if (a != null && a.scripted) return;
        Screen s = mc.screen;
        InteractionHand hand = null;
        boolean writable = false, fromPageScreen = false;
        float[] cursor = null;
        boolean down = false;
        if (s instanceof PageScreen ps) {
            InteractionHand h = ps.heldHand();
            PageKind k = h == null ? null : PageKind.of(p.getItemInHand(h));
            if (k == PageKind.PALM_QUIRE || k == PageKind.GRIMOIRE || k == PageKind.WITCH_GRIMOIRE) {
                hand = h;
                writable = !k.readOnly();
                fromPageScreen = true;
                cursor = ps.cursorPage();
                down = ps.strokeDown();
            }
        } else if (s instanceof BookEditScreen) {
            hand = heldWhere(p, st -> st.getItem() instanceof WritableBookItem);
            writable = true;
            if (s != lastScreen) { typeU = -0.8f; typeV = 0.8f; }
            cursor = new float[]{typeU, typeV};
            down = p.tickCount - typedAt < 3;
        } else if (s instanceof BookViewScreen && !(s instanceof LecternScreen)) {
            hand = heldWhere(p, st -> st.getItem() instanceof WrittenBookItem || st.getItem() instanceof WritableBookItem);
        } else if (s != null && !(s instanceof AbstractContainerScreen<?>) && !(s instanceof ChatScreen) && !(s instanceof PauseScreen)
                && !s.getClass().getName().startsWith("net.minecraft.")) {
            // another mod's book: a guide opened by using it shows its own screen
            hand = heldWhere(p, OpenBookMesh::bookish);
        }
        if (s instanceof BookViewScreen || s instanceof BookEditScreen) vanillaTurns(s, a);
        lastScreen = s;

        if (hand == null) {
            if (a != null) a.stop();
            if (sent != DrawingPoses.NONE) send(InteractionHand.MAIN_HAND, DrawingPoses.NONE);
            sent = DrawingPoses.NONE;
            return;
        }
        if (a == null) a = anim(p.getId());
        if (!a.on) {
            a.hand = hand;
            a.book = p.getItemInHand(hand).copyWithCount(1);
        }
        a.writable = writable;
        a.start();
        ItemStack other = p.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        a.pen = !writable ? ItemStack.EMPTY : other.getItem() instanceof InkPenItem ? other : InkPenItem.pagePen(p);
        if (cursor != null) a.cursor(cursor[0], cursor[1], down);
        // the page screen tells of drawing itself (PenPoses); a book read, or one drawn in without a pen, is told here
        boolean penPose = fromPageScreen && writable && !InkPenItem.pagePen(p).isEmpty();
        if (!penPose && sent != DrawingPoses.READING) {
            send(hand, DrawingPoses.READING);
            sent = DrawingPoses.READING;
        } else if (penPose) sent = DrawingPoses.OPEN;
    }

    private static InteractionHand heldWhere(Player p, java.util.function.Predicate<ItemStack> ok) {
        if (ok.test(p.getMainHandItem())) return InteractionHand.MAIN_HAND;
        if (ok.test(p.getOffhandItem())) return InteractionHand.OFF_HAND;
        return null;
    }

    private static Field viewPage, editPage;

    private static int vanillaPage(Screen s) {
        try {
            if (s instanceof BookViewScreen) {
                if (viewPage == null) { viewPage = BookViewScreen.class.getDeclaredField("currentPage"); viewPage.setAccessible(true); }
                return viewPage.getInt(s);
            }
            if (editPage == null) { editPage = BookEditScreen.class.getDeclaredField("currentPage"); editPage.setAccessible(true); }
            return editPage.getInt(s);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }

    private static void vanillaTurns(Screen s, Anim a) {
        int page = vanillaPage(s);
        if (s == lastScreen && a != null && a.on && page >= 0 && lastVanillaPage >= 0 && page != lastVanillaPage) {
            a.turn(page > lastVanillaPage ? 1 : -1);
            send(a.hand, page > lastVanillaPage ? DrawingPoses.TURN_ON : DrawingPoses.TURN_BACK);
            if (s instanceof BookEditScreen) { typeU = -0.8f; typeV = 0.8f; }
        }
        lastVanillaPage = page;
    }

    /** A letter typed into a book and quill: the hand writes on along the line. */
    private static void typed(ScreenEvent.Typed e) {
        if (!(e.getScreen() instanceof BookEditScreen)) return;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        typedAt = p.tickCount;
        typeU += 0.085f;
        if (typeU > 0.8f) { typeU = -0.8f; typeV -= 0.14f; }
        if (typeV < -0.85f) typeV = 0.8f;
    }

    private static void send(InteractionHand hand, byte state) {
        var conn = Minecraft.getInstance().getConnection();
        if (conn != null && conn.hasChannel(Payloads.PageDrawing.TYPE)) Net.toServer(new Payloads.PageDrawing(hand, state));
    }

    // ---- others ---------------------------------------------------------------------------------------------------

    /** What the server told of another player: reading, drawing (OPEN, STROKING), a page turned, or the book put away. */
    static void remote(Payloads.DrawingPose p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && p.entity() == mc.player.getId()) return;
        byte s = p.state();
        if (s == DrawingPoses.NONE) {
            Anim a = ANIMS.get(p.entity());
            if (a != null) a.stop();
            return;
        }
        Anim a = anim(p.entity());
        a.remote = true;
        if (s == DrawingPoses.TURN_ON || s == DrawingPoses.TURN_BACK) {
            if (a.on) a.turn(s == DrawingPoses.TURN_ON ? 1 : -1);
            return;
        }
        a.hand = p.pageHand();
        Entity e = mc.level == null ? null : mc.level.getEntity(p.entity());
        if (e instanceof LivingEntity le) a.book = le.getItemInHand(a.hand).copyWithCount(1);
        a.writable = s != DrawingPoses.READING;
        a.pen = p.pen();
        a.stroking = s == DrawingPoses.STROKING;
        if (a.stroking) a.lastStroke = a.age;
        a.start();
    }

    static void forget(int entity) {
        ANIMS.remove(entity);
    }

    // ---- the visual check -----------------------------------------------------------------------------------------

    /** Takes over that player's book for the visual check: from now on only these calls move it. */
    public static Anim script(LivingEntity e, InteractionHand hand) {
        Anim a = anim(e.getId());
        a.scripted = true;
        a.hand = hand;
        a.book = e.getItemInHand(hand).copyWithCount(1);
        a.markOut = false;
        a.markLay = Integer.MIN_VALUE;
        return a;
    }

    public static void scriptOpen(Anim a, boolean on) {
        if (on) a.start();
        else a.stop();
    }

    public static void scriptWrite(Anim a, boolean writable, ItemStack pen) {
        a.writable = writable;
        a.pen = pen;
    }

    public static void scriptCursor(Anim a, float u, float v, boolean down) {
        a.cursor(u, v, down);
    }

    public static void scriptTurn(Anim a, int dir) {
        a.turn(dir);
    }

    /** Lets go of every scripted book at once, as if they had never been. */
    public static void unscript() {
        ANIMS.values().removeIf(a -> a.scripted);
    }

    /** Sets every spring at rest where it ends up, so a still shot shows the settled pose (open or not). */
    public static void settle(Anim a) {
        a.open.snap(a.on ? 1 : 0);
        a.hold.snap(a.on ? 1 : 0);
        a.lift.snap(0);
        a.draw.snap(a.on && a.writable && (a.stroking || a.age - a.lastStroke < a.drawLinger || a.cursorOnPage) ? 1 : 0);
        a.press.snap(a.stroking ? 1 : 0);
        a.pu.snap(a.tu);
        a.pv.snap(a.tv);
        a.onAt = a.age - 100;
    }

    /**
     * The partial tick for the books, from the clock since their last tick: it keeps running under a screen that pauses
     * the game (a book's screen does, in a world of one's own), as the books' own ticks go on then too.
     */
    static float partialTick() {
        return Mth.clamp((System.nanoTime() - tickNanos) / 5e7f, 0, 1);
    }

    private static long tickNanos;

    // ---- wiring ---------------------------------------------------------------------------------------------------

    private static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ANIMS.clear();
            return;
        }
        tickNanos = System.nanoTime();
        localTick(mc);
        for (Iterator<Map.Entry<Integer, Anim>> it = ANIMS.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Anim a = en.getValue();
            a.tick();
            if (a.finished() && !a.scripted) it.remove();
        }
    }

    public static void init() {
        Events.on(ClientTickEvent.Post.class, BookAnim::onTick);
        Events.on(ScreenEvent.Typed.class, BookAnim::typed);
        Events.on(EventPriority.HIGH, RenderHandEvent.class, e -> BookHands.onRenderHand(e));
        Events.on(ClientPlayerNetworkEvent.LoggingOut.class, e -> { ANIMS.clear(); sent = DrawingPoses.NONE; });
        Events.on(EntityLeaveLevelEvent.class, e -> {
            if (e.getLevel().isClientSide()) forget(e.getEntity().getId());
        });
        Events.on(EntityRenderersEvent.AddLayers.class, e -> {
            for (var skin : e.getSkins()) {
                if (e.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer pr) pr.addLayer(new BookPoses.Layer(pr));
            }
        });
    }
}
