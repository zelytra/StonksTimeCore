package com.github.timepsilon.commands.collector;

import com.github.timepsilon.config.STCConfigServer;
import com.github.timepsilon.debt.BankruptcyAds;
import com.github.timepsilon.debt.DebtCollectorManager;
import com.github.timepsilon.time.PlayerOutData;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;

/** Admin commands for the bankruptcy ads and the Debt Collector, on online players only */
public class CollectorLogic {

    /** Shows a random ad to the players, bankrupt or not, after "Ad in X s" for the given seconds */
    public static int showAd(CommandContext<CommandSourceStack> ctx, int countdown) throws CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "player");
        for (ServerPlayer player : players) {
            BankruptcyAds.showAd(player, countdown);
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.stonkstimecore.ad_shown", player.getName()), false);
        }
        return players.size();
    }

    /**
     * Sends the Debt Collector after the players: a bankrupt player is hunted until caught, any other player like
     * on a night hunt, which gives up after {@code debtCollectorNightDuration}.
     */
    public static int hunt(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "player");
        PlayerOutData out = PlayerOutData.getPlayerOutData(ctx.getSource().getServer());
        long end = ctx.getSource().getServer().overworld().getGameTime() + STCConfigServer.CONFIG.DEBT_COLLECTOR_NIGHT_DURATION_NOT_BANKRUPT.getAsInt() * 20L;
        for (ServerPlayer player : players) {
            if (out.isOut(player.getUUID())) DebtCollectorManager.startHunt(player, DebtCollectorManager.HuntType.BANKRUPT, -1);
            else DebtCollectorManager.startHunt(player, DebtCollectorManager.HuntType.NIGHT, end);
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.stonkstimecore.collector_hunt", player.getName()), true);
        }
        return players.size();
    }

    public static int dismiss(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "player");
        int dismissed = 0;
        for (ServerPlayer player : players) {
            if (DebtCollectorManager.dismiss(ctx.getSource().getServer(), player.getUUID())) {
                dismissed++;
                ctx.getSource().sendSuccess(() -> Component.translatable("commands.stonkstimecore.collector_dismissed", player.getName()), true);
            }
        }
        return dismissed;
    }

    public static int get(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "player");
        for (ServerPlayer player : players) {
            DebtCollectorManager.HuntType hunt = DebtCollectorManager.getHunt(player.getUUID());
            long next = DebtCollectorManager.secondsBeforeNextHunt(ctx.getSource().getServer(), player.getUUID());
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.stonkstimecore.collector_get",
                    player.getName(),
                    hunt == null ? "-" : hunt.name().toLowerCase(),
                    next < 0 ? "-" : next + "s"), false);
        }
        return players.size();
    }
}
