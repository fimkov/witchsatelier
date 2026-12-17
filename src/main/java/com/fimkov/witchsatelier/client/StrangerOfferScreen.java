package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.fx.RecruitScene;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.network.StrangerPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** A dialogue over the held-out book. Escape closes it without recording a refusal. */
public final class StrangerOfferScreen extends Screen {
    private static final Component QUESTION = Component.translatable("screen.witchsatelier.stranger_offer.question");
    private static StrangerPayloads.Offer pending;
    private final StrangerPayloads.Offer offer;
    private boolean answered;
    private int age;
    private int picked = -1;
    private int hovered = -1;
    private final float[] lit = new float[2];
    private float choiceY;
    private static final float CHOICE_GAP = 46;

    private StrangerOfferScreen(StrangerPayloads.Offer offer) {
        super(Component.translatable("screen.witchsatelier.stranger_offer"));
        this.offer = offer;
    }

    static void receive(StrangerPayloads.Offer offer) {
        Minecraft mc = Minecraft.getInstance();
        if (!offer.open()) {
            if (pending != null && pending.token() == offer.token()) pending = null;
            if (mc.screen instanceof StrangerOfferScreen screen && screen.offer.token() == offer.token()) mc.setScreen(null);
        } else if (!(mc.screen instanceof StrangerOfferScreen)) {
            pending = offer;
            tickPending();
        }
    }

    static void tickPending() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            pending = null;
            return;
        }
        if (mc.screen != null || pending == null) return;
        if (!(mc.level.getEntity(pending.entity()) instanceof StrangerEntity stranger) || stranger.isRemoved()
                || mc.player.distanceToSqr(stranger) > 144) {
            pending = null;
            return;
        }
        StrangerPayloads.Offer offer = pending;
        pending = null;
        mc.setScreen(new StrangerOfferScreen(offer));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float clock = (age + partialTick) / 20;
        String line = QUESTION.getString();
        float since = clock - 0.20f;
        float top = Math.min(height * 0.77f, height - 57);
        choiceY = RecruitScene.blockLine(graphics, font, line, width / 2f, top, since, 1, clock) + 14;
        hovered = -1;
        if (!choicesReady()) return;
        hovered = hit(mouseX, mouseY);
        for (int i = 0; i < 2; i++) {
            boolean focused = (hovered < 0 ? picked : hovered) == i;
            float focus = Mth.lerp(partialTick, lit[i], focused ? Math.min(1, lit[i] + 0.28f) : Math.max(0, lit[i] - 0.28f));
            RecruitScene.choice(graphics, font, label(i), choiceX(i), choiceY,
                    since - RecruitScene.choiceDelay(line.length()) - i * 0.12f, 1, focus, i, clock);
        }
    }

    private static String label(int choice) {
        return Component.translatable(choice == 0 ? "gui.yes" : "gui.no").getString();
    }

    private boolean choicesReady() {
        return age / 20f >= 0.20f + RecruitScene.choiceDelay(QUESTION.getString().length()) + 0.18f;
    }

    private float choiceX(int choice) {
        return width / 2f + (choice == 0 ? -CHOICE_GAP : CHOICE_GAP);
    }

    private int hit(double x, double y) {
        for (int i = 0; i < 2; i++) {
            float half = font.width(label(i)) * 0.85f + 8;
            if (Math.abs(x - choiceX(i)) <= half && y >= choiceY - 4 && y <= choiceY + 20) return i;
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0 || !choicesReady()) return false;
        int choice = hit(x, y);
        if (choice < 0) return false;
        pick(choice);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(key, scan, mods);
        if (!choicesReady()) return true;
        switch (key) {
            case GLFW.GLFW_KEY_Y, GLFW.GLFW_KEY_1 -> pick(0);
            case GLFW.GLFW_KEY_N, GLFW.GLFW_KEY_2 -> pick(1);
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> picked = 0;
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> picked = 1;
            case GLFW.GLFW_KEY_TAB -> picked = picked == 0 ? 1 : 0;
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                if (picked >= 0) pick(picked);
            }
            default -> { }
        }
        return true;
    }

    private void pick(int choice) {
        answer(choice == 0 ? StrangerPayloads.TAKE : StrangerPayloads.REFUSE);
    }

    @Override
    public void tick() {
        age++;
        int focused = hovered < 0 ? picked : hovered;
        for (int i = 0; i < lit.length; i++) lit[i] = Mth.approach(lit[i], i == focused ? 1 : 0, 0.28f);
        if (minecraft == null || minecraft.player == null || minecraft.level == null) return;
        if (!(minecraft.level.getEntity(offer.entity()) instanceof StrangerEntity stranger) || !stranger.isAlive()
                || !minecraft.player.isAlive() || minecraft.player.distanceToSqr(stranger) > 144)
            minecraft.setScreen(null);
    }

    @Override
    public void onClose() { answer(StrangerPayloads.CLOSE); }

    private void answer(byte choice) {
        if (answered) return;
        answered = true;
        if (minecraft != null && minecraft.getConnection() != null)
            PacketDistributor.sendToServer(new StrangerPayloads.Answer(offer.entity(), offer.token(), choice));
        if (minecraft != null && minecraft.screen == this) minecraft.setScreen(null);
    }
}
