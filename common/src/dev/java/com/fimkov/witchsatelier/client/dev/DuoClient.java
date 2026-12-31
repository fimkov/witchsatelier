package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.fx.DropScene;
import com.fimkov.witchsatelier.client.fx.LabyrinthFall;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.Events;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** One of the two players of the check on a dedicated server: does what the server's side of it writes into her file. */
final class DuoClient {
    private DuoClient() {}

    private static final Path DIR = Path.of(System.getProperty("witchsatelier.duo", "."));
    private static String last = "", doing = "idle";
    private static int t, use;
    private static long back;

    static void init() {
        Events.on(ClientTickEvent.Post.class, e -> tick(Minecraft.getInstance()));
    }

    private static void say(String s, Object... a) {
        WitchsAtelier.LOGGER.info("[duo] " + String.format(s, a));
    }

    private static void tick(Minecraft mc) {
        t++;
        if (t % 4 == 0) orders(mc);
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            if (t % 60 == 0 && System.currentTimeMillis() > back && !(mc.screen instanceof ConnectScreen) && mc.getOverlay() == null) {
                say("connects, from %s", mc.screen == null ? "nothing" : mc.screen.getClass().getSimpleName() + " " + mc.screen.getTitle().getString());
                ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString("127.0.0.1:25570"), new ServerData("duo", "127.0.0.1:25570", ServerData.Type.OTHER), false, null);
            }
            return;
        }
        if (mc.screen instanceof DeathScreen && t % 30 == 0) p.respawn();
        var o = mc.options;
        boolean inside = p.level().dimension() == LabyrinthDragonEntity.LABYRINTH;
        Entity to = null;
        if (doing.equals("chase") && !inside) for (Entity e : mc.level.entitiesForRendering()) if (e instanceof StrangerEntity) to = e;
        if (doing.equals("find") || doing.equals("look") || doing.equals("watch")) for (Entity e : mc.level.players()) if (e != p) to = e;
        if (to != null) {
            Vec3 d = (doing.equals("look") || to instanceof StrangerEntity ? to.getEyePosition() : to.position().add(0, 0.5, 0)).subtract(p.getEyePosition());
            p.setYRot(p.getYRot() + Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-d.x, d.z)) - p.getYRot()) * 0.35f);
            p.setXRot(p.getXRot() + ((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())) - p.getXRot()) * 0.35f);
        }
        // through an alley: to its mouth first, then along it
        boolean along = doing.startsWith("along:") && !inside;
        if (along) {
            String[] n = doing.substring(6).split(",");
            Vec3 mouth = new Vec3(Double.parseDouble(n[0]), p.getY(), Double.parseDouble(n[1])), end = new Vec3(Double.parseDouble(n[2]), p.getY(), Double.parseDouble(n[3]));
            if (p.position().distanceTo(mouth) < 1.6) entered = true;
            Vec3 d = (entered ? end : mouth).subtract(p.position());
            p.setYRot(p.getYRot() + Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-d.x, d.z)) - p.getYRot()) * 0.5f);
            p.setXRot(0);
        } else entered = false;
        boolean goes = along || doing.equals("chase") && !inside && t % 1200 > 1 || doing.equals("find") && to != null && p.distanceTo(to) > 1.9 || doing.equals("watch") && to != null && p.distanceTo(to) > 4;
        o.keyUp.setDown(goes);
        o.keySprint.setDown(goes);
        o.keyJump.setDown(goes && p.horizontalCollision);
        if (use > 0) {
            if (--use == 30) o.keyUse.setDown(true);
            if (use == 26) o.keyUse.setDown(false);
            if (use == 20) KeyMapping.click(o.keyAttack.getKey());
        }
        // on the ferry: how this client sees both of them stand on it
        if (t % 40 == 20) for (Entity e : mc.level.entitiesForRendering()) if (e instanceof com.fimkov.witchsatelier.entity.FerryEntity f && e.distanceTo(p) < 40) {
            StringBuilder on = new StringBuilder();
            for (var one : mc.level.players()) { Vec3 at = f.local(one.position()); on.append(String.format("%s %.1f %.2f %.1f%s; ", one.getGameProfile().getName(), at.x, at.y, at.z, one.getVehicle() == f ? " sits" : "")); }
            say("ferry %s %.0f: %s", f.underway() ? "goes" : "lies", f.getZ(), on);
        }
        if (t % 40 == 0) {
            StringBuilder seen = new StringBuilder();
            for (var one : mc.level.players()) if (one != p) seen.append(String.format("%s at %.0f; ", one.getGameProfile().getName(), one.distanceTo(p)));
            say("%s in %s at %.0f %.0f %.0f, %d fps, screen %s, sees %sshow %s directing %s", doing, p.level().dimension().location().getPath(), p.getX(), p.getY(), p.getZ(), mc.getFps(),
                    mc.screen == null ? "none" : mc.screen.getClass().getSimpleName(), seen.isEmpty() ? "nobody; " : seen, LabyrinthFall.debugState(), DropScene.directing());
        }
    }

    private static boolean entered;

    private static void orders(Minecraft mc) {
        String name = mc.getUser().getName(), s;
        try {
            Path f = DIR.resolve("orders-" + name);
            if (!Files.exists(f)) return;
            s = Files.readString(f);
        } catch (IOException e) {
            return;
        }
        if (s.equals(last)) return;
        last = s;
        String what = s.substring(s.indexOf(' ') + 1);
        say("told: %s", what);
        if (what.startsWith("shot:")) Screenshot.grab(DIR.toFile(), name + "_" + what.substring(5) + ".png", mc.getMainRenderTarget(), c -> {});
        else if (what.startsWith("leave:")) {
            back = System.currentTimeMillis() + Long.parseLong(what.substring(6));
            if (mc.level != null) mc.level.disconnect();
            mc.disconnect(new TitleScreen());
        } else if (what.startsWith("tap:")) {
            Entity e = mc.level == null ? null : mc.level.getEntity(Integer.parseInt(what.substring(4)));
            say("taps %s", e);
            if (e != null) mc.gameMode.interact(mc.player, e, net.minecraft.world.InteractionHand.MAIN_HAND);
        } else if (what.startsWith("buy:")) {
            if (mc.screen instanceof com.fimkov.witchsatelier.client.StallScreen q) q.press(Integer.parseInt(what.substring(4)));
            else say("FAIL no counter is open but %s", mc.screen);
        } else if (what.equals("close")) mc.setScreen(null);
        else if (what.equals("use")) use = 31;
        else if (what.equals("quit")) mc.stop();
        else doing = what;
    }
}
