package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.model.Townsfolk;
import com.fimkov.witchsatelier.entity.TownLook;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A drawing of the tailor's table to be: what it would look like, made of the real models. Nothing in it works. */
public final class TailorMock extends Screen {
    private static final String[] HATS = {"tall", "short", "bent", "bell", "fold", "slouch", "needle"}, CLOAKS = {"craft", "mantle", "robe", "ragged", "cape", "capelet", "vest"};
    private static final String[] HAT_PATTERNS = {"plain", "patched", "rings", "stars"}, CLOAK_PATTERNS = {"plain", "band", "checks", "stars"}, TIPS = {"none", "tuft", "ball", "star"};
    private static final int[] DYES = java.util.Arrays.stream(DyeColor.values()).mapToInt(d -> d.getTextureDiffuseColor() & 0xFFFFFF).toArray();

    private final boolean cloak;
    private final TownLook look;
    private final float yaw;
    private final int[] dyed;
    private final Map<String, ModelPart> models = new HashMap<>();
    private final Map<String, TownWitchEntity> figures = new HashMap<>();
    private final HintBar bar = new HintBar();
    private int part;

    public TailorMock(boolean cloak, String hat, String hatPattern, String tip, String cape, String capePattern, float yaw, int cloth, int lining, int trim, int end) {
        super(Component.literal("Tailor's Table"));
        this.cloak = cloak;
        this.yaw = yaw;
        dyed = new int[]{cloth, lining, trim, end};
        look = with(TownLook.of(25, TownLook.GROWN, 0), hat, hatPattern, tip, cape, capePattern);
        int[] c = look.colours();
        c[TownLook.CLOAK] = DYES[cloth];
        c[TownLook.CAPE] = DYES[lining];
        c[TownLook.TRIM] = DYES[trim];
        c[TownLook.TIP] = DYES[end];
    }

    private static TownLook with(TownLook l, String hat, String hatPattern, String tip, String cape, String capePattern) {
        return new TownLook(l.child(), l.woman(), l.old(), l.scale(), l.face(), l.hair(), l.beard(), l.outfit(), hat, hatPattern, tip, cape, capePattern, false, l.mark(), l.colours());
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float t) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float dt) {
        for (int y = 0; y < height; y += 32) for (int x = 0; x < width; x += 32) g.blit(PenBenchScreen.PLANKS, x, y, 0, 0, 32, 32, 32, 32);
        g.drawString(font, title, 8, 9, PenBenchScreen.GOLD, true);
        tabs(g);
        shapes(g);
        choices(g);
        figure(g);
        bar.render(g, font, width, height, true, Component.literal(cloak ? "Cloak" : "Hat"), List.of(
                new HintBar.Hint(HintBar.key("lmb"), Component.literal("Pick")), new HintBar.Hint(HintBar.key("rmb"), Component.literal("Turn")),
                new HintBar.Hint(HintBar.key("scroll"), Component.literal(cloak ? "Length" : "Height")), new HintBar.Hint(HintBar.key("tab"), Component.literal(cloak ? "Hat" : "Cloak"))),
                (gg, at) -> gg.renderItem(new ItemStack(Items.SHEARS), at[0] - 8, at[1] - 8));
    }

    private void tabs(GuiGraphics g) {
        for (int i = 0; i < 2; i++) {
            boolean on = cloak == (i == 1);
            int x = width / 2 - 62 + i * 64;
            PenBenchScreen.button(g, x, 6, 60, 15, on ? 0xFF7A5430 : 0xFF3A2A1C, on);
            Component t = Component.literal(i == 0 ? "Hat" : "Cloak");
            g.drawString(font, t, x + 30 - font.width(t) / 2, 10 + (on ? 1 : 0), on ? PenBenchScreen.CREAM : PenBenchScreen.MUTED, on);
        }
    }

    /** On the left the shapes, each a small one of its own in the cloth that is chosen. */
    private void shapes(GuiGraphics g) {
        String[] all = cloak ? CLOAKS : HATS;
        int s = 36, x0 = 14, y0 = 40;
        PenBenchScreen.panel(g, 6, 24, 14 + 2 * (s + 2) + 6, y0 + 4 * (s + 2) + 6);
        g.drawString(font, "Shape", 14, 30, PenBenchScreen.MUTED, false);
        for (int i = 0; i < all.length; i++) {
            int x = x0 + i % 2 * (s + 2), y = y0 + i / 2 * (s + 2);
            PenBenchScreen.slot(g, x, y, s, s);
            boolean on = all[i].equals(cloak ? look.cloak() : look.hat());
            TownLook l = cloak ? with(look, look.hat(), look.hatPattern(), look.hatTip(), all[i], look.cloakPattern()) : with(look, all[i], look.hatPattern(), look.hatTip(), look.cloak(), look.cloakPattern());
            if (cloak) person(g, l, x, y, s, 17, 29); else mini(g, l, x + s / 2, y + s / 2 + 1, 1.42f);
            if (on) PenBenchScreen.frame(g, x - 1, y - 1, s + 2, s + 2, PenBenchScreen.GOLD);
        }
        // in the last place what it costs, and the button
        int x = x0 + s + 2, y = y0 + 3 * (s + 2);
        ItemStack[] cost = {new ItemStack(Items.WHITE_WOOL, cloak ? 4 : 2), new ItemStack(Items.STRING, cloak ? 3 : 2)};
        for (int i = 0; i < 2; i++) { g.renderItem(cost[i], x + i * 19, y); g.renderItemDecorations(font, cost[i], x + i * 19, y); }
        PenBenchScreen.button(g, x, y + 19, s, 17, 0xFF3F6B34, false);
        g.drawString(font, "Sew", x + s / 2 - font.width("Sew") / 2, y + 24, PenBenchScreen.CREAM, true);
    }

    /** On the right the pattern, the end of the hat or the clasp, and the dye of each part. */
    private void choices(GuiGraphics g) {
        int s = 26, x0 = width - 14 - 4 * (s + 2) + 2, y = 30;
        PenBenchScreen.panel(g, x0 - 8, 24, width - 6, 40 + 4 * 38 + 6);
        String[] patterns = cloak ? CLOAK_PATTERNS : HAT_PATTERNS;
        g.drawString(font, "Pattern", x0, y, PenBenchScreen.MUTED, false);
        for (int i = 0; i < 4; i++) {
            int x = x0 + i * (s + 2);
            PenBenchScreen.slot(g, x, y + 11, s, s);
            TownLook l = cloak ? with(look, look.hat(), look.hatPattern(), look.hatTip(), look.cloak(), patterns[i]) : with(look, look.hat(), patterns[i], look.hatTip(), look.cloak(), look.cloakPattern());
            if (cloak) person(g, l, x, y + 11, s, 15, 24); else mini(g, l, x + s / 2, y + 12 + s / 2, 1.05f);
            if (patterns[i].equals(cloak ? look.cloakPattern() : look.hatPattern())) PenBenchScreen.frame(g, x - 1, y + 10, s + 2, s + 2, PenBenchScreen.GOLD);
        }
        y += 11 + s + 8;
        if (!cloak) {
            g.drawString(font, "Tip", x0, y, PenBenchScreen.MUTED, false);
            for (int i = 0; i < 4; i++) {
                int x = x0 + i * (s + 2);
                PenBenchScreen.slot(g, x, y + 11, s, s);
                mini(g, with(look, look.hat(), look.hatPattern(), TIPS[i], look.cloak(), look.cloakPattern()), x + s / 2, y + 12 + s / 2, 1.05f);
                if (TIPS[i].equals(look.hatTip())) PenBenchScreen.frame(g, x - 1, y + 10, s + 2, s + 2, PenBenchScreen.GOLD);
            }
            y += 11 + s + 8;
        }
        String[] parts = cloak ? new String[]{"Cloth", "Collar", "Trim"} : new String[]{"Cloth", "Trim", "Tip"};
        int[] of = cloak ? new int[]{0, 1, 2} : new int[]{0, 2, 3};
        // one part after another is dyed: the buttons show the colour each has now
        for (int p = 0; p < 3; p++) {
            int w = 36, x = x0 + p * (w + 1);
            boolean on = p == part;
            PenBenchScreen.button(g, x, y, w, 24, on ? 0xFF7A5430 : 0xFF3A2A1C, on);
            Component t = Component.literal(parts[p]);
            int d = on ? 1 : 0;
            g.drawString(font, t, x + w / 2 - font.width(t) / 2, y + 3 + d, on ? PenBenchScreen.CREAM : PenBenchScreen.MUTED, on);
            g.fill(x + 6, y + 14 + d, x + w - 6, y + 20 + d, 0xFF140C07);
            g.fill(x + 7, y + 15 + d, x + w - 7, y + 19 + d, 0xFF000000 | DYES[dyed[of[p]]]);
        }
        y += 30;
        for (int i = 0; i < 16; i++) {
            int x = x0 + i % 8 * 14, yy = y + i / 8 * 14;
            PenBenchScreen.slot(g, x, yy, 12, 12);
            g.fill(x + 1, yy + 1, x + 11, yy + 11, 0xFF000000 | DYES[i]);
            g.fill(x + 1, yy + 1, x + 10, yy + 2, 0x38FFFFFF);
            if (dyed[of[part]] == i) PenBenchScreen.frame(g, x - 1, yy - 1, 14, 14, PenBenchScreen.GOLD);
        }
    }

    private TownWitchEntity one(TownLook l) {
        return figures.computeIfAbsent(l.hat() + l.hatPattern() + l.hatTip() + l.cloak() + l.cloakPattern(), k -> {
            Minecraft mc = Minecraft.getInstance();
            TownWitchEntity e = ModEntities.TOWN_WITCH.get().create(mc.level);
            e.setPos(mc.player.position());
            e.look();
            try {
                var f = TownWitchEntity.class.getDeclaredField("look");
                f.setAccessible(true);
                f.set(e, l);
            } catch (ReflectiveOperationException x) { throw new IllegalStateException(x); }
            return e;
        });
    }

    private void stand(GuiGraphics g, TownLook l, float yaw, float x, float y, float k) {
        TownWitchEntity e = one(l);
        e.yBodyRot = e.yBodyRotO = e.yHeadRot = e.yHeadRotO = e.yRotO = 180 + yaw;
        e.setYRot(180 + yaw);
        InventoryScreen.renderEntityInInventory(g, x, y, k, new Vector3f(), new Quaternionf().rotateZ((float) Math.PI).rotateX(-0.12f), null, e);
    }

    /** A cloak on somebody's back, cut off at the edge of its place. */
    private void person(GuiGraphics g, TownLook l, int x, int y, int s, float k, int foot) {
        g.enableScissor(x + 1, y + 1, x + s - 1, y + s - 1);
        stand(g, l, 205, x + s / 2f, y + foot + 6, k);
        g.disableScissor();
    }

    private void figure(GuiGraphics g) { stand(g, look, yaw, width / 2f - 2, height - 44, (height - 78) / 2.6f); }

    /** Only the hat, small, a little from the side. */
    private void mini(GuiGraphics g, TownLook l, float x, float y, float size) {
        String key = l.hat() + l.hatTip();
        ModelPart m = models.computeIfAbsent(key, q -> Townsfolk.hat(l));
        ResourceLocation t = Townsfolk.dress(l).hat();
        var ps = g.pose();
        ps.pushPose();
        ps.translate(x, y, 120);
        ps.scale(size * 16, size * 16, -size * 16);
        ps.mulPose(Axis.XP.rotationDegrees(-10));
        ps.mulPose(Axis.YP.rotationDegrees(28));
        ps.translate(0, 0.86f, 0);
        Lighting.setupForEntityInInventory();
        m.render(ps, g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(t)), 0xF000F0, OverlayTexture.NO_OVERLAY);
        g.flush();
        Lighting.setupFor3DItems();
        ps.popPose();
    }
}
