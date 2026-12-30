package com.fimkov.witchsatelier.check;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.dev.LoaderShots;
import com.fimkov.witchsatelier.client.dev.VisualCheck;
import com.fimkov.witchsatelier.config.ClientConfig;
import com.fimkov.witchsatelier.fabric.SettingsScreen;
import com.fimkov.witchsatelier.platform.Platform;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The settings screens Mod Menu's button opens. */
public final class FabricShots implements LoaderShots {
    @Override
    public List<VisualCheck.Shot> shots() {
        Vec3 eye = new Vec3(0.5, 223.6, 7.5);
        List<VisualCheck.Shot> out = new ArrayList<>();
        for (String s : List.of("modmenu", "main", "client", "world", "group")) out.add(new VisualCheck.Shot("settings_" + s, 40, l -> {}, eye, 180, 8, true));
        return out;
    }

    @Override
    public void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (!now.name().startsWith("settings_") || timer != 5) return;
        switch (now.name()) {
            case "settings_modmenu" -> { if (Platform.INSTANCE.loaded("modmenu")) mc.setScreen(Menu.list()); }
            case "settings_main" -> mc.setScreen(Platform.INSTANCE.loaded("modmenu") ? Menu.settings() : new SettingsScreen(null));
            case "settings_client" -> {
                keeps(mc);
                mc.setScreen(SettingsScreen.client(null));
            }
            case "settings_world" -> mc.setScreen(SettingsScreen.world(null));
            default -> {
                mc.setScreen(SettingsScreen.world(null));
                press(mc.screen, Button.class);
            }
        }
    }

    /** Mod Menu's list, and the page its button opens for this mod. */
    private static final class Menu {
        static Screen list() { return ModMenuApi.createModsScreen(null); }

        static Screen settings() {
            var ours = FabricLoader.getInstance().getEntrypointContainers("modmenu", ModMenuApi.class).stream()
                    .filter(e -> e.getProvider().getMetadata().getId().equals(WitchsAtelier.MODID)).findFirst().orElseThrow();
            return ours.getEntrypoint().getModConfigScreenFactory().create(null);
        }
    }

    /** A setting pressed on its page is in force once the page is closed, and not before. */
    private static void keeps(Minecraft mc) {
        for (int i = 0; i < 2; i++) {
            boolean was = ClientConfig.keyHints();
            Screen page = SettingsScreen.client(null);
            mc.setScreen(page);
            press(page, CycleButton.class);
            boolean early = ClientConfig.keyHints() != was;
            page.onClose();
            WitchsAtelier.LOGGER.info("[visualcheck] settings: {}", !early && ClientConfig.keyHints() != was ? "a change is kept when the page closes" : "FAIL, a change is not kept as it should");
        }
    }

    /** Presses the first widget of that kind, down through the lists. */
    private static boolean press(ContainerEventHandler in, Class<? extends AbstractWidget> kind) {
        for (GuiEventListener g : in.children()) {
            if (kind.isInstance(g)) {
                AbstractWidget w = kind.cast(g);
                w.onClick(w.getX() + 1, w.getY() + 1);
                return true;
            }
            if (g instanceof ContainerEventHandler c && press(c, kind)) return true;
        }
        return false;
    }
}
