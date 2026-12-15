package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;

/**
 * Dev films only: dresses the harness player in a skin from a file ({@code -Pskin=<png>}, slim arms), so a film can show
 * a real player's look. Nothing of this runs outside the visual check.
 */
final class FilmSkin {
    private FilmSkin() {}

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "dev/film_skin");
    private static boolean done;
    /** The skin once applied, for stand-in players that should look alike. */
    static PlayerSkin skin;

    static void apply(Minecraft mc) {
        if (done || mc.player == null || mc.getConnection() == null) return;
        String file = System.getProperty("witchsatelier.filmskin", "");
        if (file.isEmpty()) return;
        PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        if (info == null) return;
        try (InputStream in = Files.newInputStream(Path.of(file))) {
            mc.getTextureManager().register(TEXTURE, new DynamicTexture(NativeImage.read(in)));
            PlayerSkin skin = new PlayerSkin(TEXTURE, null, null, null, PlayerSkin.Model.SLIM, true);
            var field = PlayerInfo.class.getDeclaredField("skinLookup");
            field.setAccessible(true);
            FilmSkin.skin = skin;
            field.set(info, (Supplier<PlayerSkin>) () -> skin);
            done = true;
            WitchsAtelier.LOGGER.info("[visualcheck] film skin from {}", file);
        } catch (Exception e) {
            done = true;
            WitchsAtelier.LOGGER.warn("[visualcheck] film skin from {} failed", file, e);
        }
    }
}
