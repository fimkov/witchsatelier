package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.entity.StrangerRun;
import com.fimkov.witchsatelier.platform.event.RegisterCommandsEvent;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * For operators, should anybody ever be stuck: {@code /witchsatelier labyrinth home <players>} brings them home, {@code end} ends
 * every labyrinth, and {@code run <player>} has the Stranger turn up near somebody now.
 */
public final class LabyrinthCommand {
    private LabyrinthCommand() {}

    public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("witchsatelier").requires(s -> s.hasPermission(2)).then(Commands.literal("labyrinth")
                .then(Commands.literal("home").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    int n = 0;
                    for (ServerPlayer p : EntityArgument.getPlayers(c, "players")) if (LabyrinthLives.of(p.server).leave(p)) n++;
                    int brought = n;
                    if (n == 0) c.getSource().sendFailure(Component.translatable("commands.witchsatelier.labyrinth.nobody"));
                    else c.getSource().sendSuccess(() -> Component.translatable("commands.witchsatelier.labyrinth.home", brought), true);
                    return n;
                })))
                .then(Commands.literal("end").executes(c -> {
                    LabyrinthLives lives = LabyrinthLives.of(c.getSource().getServer());
                    var all = lives.all();
                    all.forEach(l -> lives.end(l, LabyrinthLives.Cause.COMMAND));
                    c.getSource().sendSuccess(() -> Component.translatable("commands.witchsatelier.labyrinth.end", all.size()), true);
                    return all.size();
                }))
                .then(Commands.literal("run").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                    ServerPlayer p = EntityArgument.getPlayer(c, "player");
                    boolean there = StrangerRun.appear(p) != null;
                    if (there) c.getSource().sendSuccess(() -> Component.translatable("commands.witchsatelier.labyrinth.run", p.getDisplayName()), true);
                    else c.getSource().sendFailure(Component.translatable("commands.witchsatelier.labyrinth.nowhere", p.getDisplayName()));
                    return there ? 1 : 0;
                })))));
    }
}
