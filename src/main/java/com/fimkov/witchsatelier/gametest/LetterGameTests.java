package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.item.artifact.FluttergramItem;
import com.fimkov.witchsatelier.item.artifact.Mailroom;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** The fluttergram's letter screen as the server sees it: what it sends, and everything it refuses. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class LetterGameTests {
    private LetterGameTests() {}

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper h, String name, Vec3 rel) {
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
            @Override
            public boolean isSpectator() { return false; }

            @Override
            public boolean isCreative() { return false; }
        };
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        h.getLevel().getServer().getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(rel);
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, 0, 0);
        return p;
    }

    private static ItemStack drawn(String glyph) {
        ItemStack paper = new ItemStack(Items.PAPER);
        paper.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(1).withPage(0,
                GlyphLibrary.draw(GlyphLibrary.byName(glyph), RandomSource.create(4), false, InkType.CONJURING)));
        return paper;
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void theLetterScreenSendsTheEnclosedSheets(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        String t = String.valueOf(10000 + h.getLevel().random.nextInt(90000));
        ServerPlayer from = player(h, "wa_writer" + t, new Vec3(2.5, 1, 2.5));
        ServerPlayer to = player(h, "wa_reader" + t, new Vec3(8.5, 1, 8.5));
        Inventory inv = from.getInventory();
        inv.selected = 0;
        inv.setItem(0, new ItemStack(ModItems.FLUTTERGRAM.get(), 2));
        inv.setItem(3, drawn("lantern"));
        inv.setItem(5, new ItemStack(Items.PAPER, 10));
        inv.setItem(7, new ItemStack(Items.DIAMOND, 4));
        int before = Mailroom.inFlight(h.getLevel().getServer());

        // everything a client could send that must be refused, none of it taking a sheet or a bird
        String[] why = {
                FluttergramItem.sendFromScreen(from, InteractionHand.MAIN_HAND, "", List.of(3)).key(),
                FluttergramItem.sendFromScreen(from, InteractionHand.MAIN_HAND, "wa_reader" + t, List.of()).key(),
                FluttergramItem.sendFromScreen(from, InteractionHand.MAIN_HAND, "nobody" + t, List.of(3)).key(),
                FluttergramItem.sendFromScreen(from, InteractionHand.MAIN_HAND, "wa_reader" + t, List.of(7)).key(),
                FluttergramItem.sendFromScreen(from, InteractionHand.MAIN_HAND, "wa_reader" + t, List.of(0)).key(),
                FluttergramItem.sendFromScreen(from, InteractionHand.MAIN_HAND, "wa_reader" + t, List.of(3, 3)).key(),
                FluttergramItem.sendFromScreen(from, InteractionHand.MAIN_HAND, "wa_reader" + t, List.of(37)).key(),
                FluttergramItem.sendFromScreen(from, InteractionHand.MAIN_HAND, "wa_reader" + t, List.of(-1)).key(),
                FluttergramItem.sendFromScreen(from, InteractionHand.MAIN_HAND, "wa_reader" + t, List.of(3, 5, 8, 9)).key(),
                FluttergramItem.sendFromScreen(from, InteractionHand.OFF_HAND, "wa_reader" + t, List.of(3)).key(),
                FluttergramItem.sendFromScreen(from, InteractionHand.MAIN_HAND, "wa reader", List.of(3)).key(),
        };
        for (String w : why) if (w.equals("message.witchsatelier.fluttergram.sent")) h.fail("a bad letter should not fly");
        if (inv.getItem(0).getCount() != 2 || inv.getItem(3).isEmpty() || inv.getItem(5).getCount() != 10 || inv.getItem(7).getCount() != 4)
            h.fail("a refused letter should take nothing");
        if (Mailroom.inFlight(h.getLevel().getServer()) != before) h.fail("nothing should be in flight yet");

        var ok = FluttergramItem.sendFromScreen(from, InteractionHand.MAIN_HAND, "WA_READER" + t, List.of(3, 5));
        if (!ok.sent()) h.fail("the letter should fly: " + ok.key());
        if (inv.getItem(0).getCount() != 1) h.fail("one fluttergram should fly off");
        if (!inv.getItem(3).isEmpty() || inv.getItem(5).getCount() != 9) h.fail("one of each enclosed sheet should go with it");
        if (Mailroom.inFlight(h.getLevel().getServer()) != before + 1) h.fail("the letter should be in flight");
        h.startSequence()
                .thenWaitUntil(() -> {
                    boolean page = false, paper = false;
                    for (ItemStack s : to.getInventory().items) {
                        if (s.is(Items.PAPER) && s.has(ModComponents.GLYPH_PAGES.get())) page = true;
                        else if (s.is(Items.PAPER)) paper = true;
                    }
                    if (!page || !paper) h.fail("waiting for both sheets to land");
                })
                .thenSucceed();
    }
}
