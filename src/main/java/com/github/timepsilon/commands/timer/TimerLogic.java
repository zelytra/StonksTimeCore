package com.github.timepsilon.commands.timer;

import com.github.timepsilon.config.STCConfigServer;
import com.github.timepsilon.time.TimerHandler;
import com.github.timepsilon.utils.TimeUtils;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.ithundxr.createnumismatics.Numismatics;
import dev.ithundxr.createnumismatics.content.backend.BankAccount;
import dev.ithundxr.createnumismatics.content.backend.ReasonHolder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;

import static com.github.timepsilon.commands.isout.OutLogic.tryGettingPlayer;

public class TimerLogic {

    public static boolean shouldTimerRun = true;

    public static int getTime(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<GameProfile> players = GameProfileArgument.getGameProfiles(ctx, "player");
        int seconds = players.stream()
                .map(player -> Numismatics.BANK.getOrCreateAccount(player.getId(), BankAccount.Type.PLAYER))
                .mapToInt(account -> account.getBalance() /  STCConfigServer.CONFIG.TIME_TO_MONEY.getAsInt())
                .sum();

        ctx.getSource().sendSuccess(() -> Component.literal(TimeUtils.secondsToTime(seconds)), false);
        return seconds;
    }

    public static int setTime(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<GameProfile> players = GameProfileArgument.getGameProfiles(ctx, "player");
        int seconds = IntegerArgumentType.getInteger(ctx, "value");

        for (GameProfile player : players) {
            BankAccount account = Numismatics.BANK.getOrCreateAccount(player.getId(), BankAccount.Type.PLAYER);
            account.setBalance(seconds* STCConfigServer.CONFIG.TIME_TO_MONEY.getAsInt());
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.stonkstimecore.set_time",player.getName(), TimeUtils.secondsToTime(seconds)), false);
        }
        return seconds;
    }

    public static int addTime(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<GameProfile> players = GameProfileArgument.getGameProfiles(ctx, "player");
        int seconds = IntegerArgumentType.getInteger(ctx, "value");

        for (GameProfile player : players) {
            BankAccount account = Numismatics.BANK.getOrCreateAccount(player.getId(), BankAccount.Type.PLAYER);
            ServerPlayer sPlayer = tryGettingPlayer(ctx.getSource().getServer(), player.getId());
            if (seconds > 0) {
                account.deposit(seconds* STCConfigServer.CONFIG.TIME_TO_MONEY.getAsInt());
                // sPlayer is null for offline players: the time is still added, there is just nobody to notify
                if (sPlayer != null) TimerHandler.sendInfoPacket(sPlayer, "+"+(seconds*STCConfigServer.CONFIG.TIME_TO_MONEY.getAsInt())+"\u9000");
            } else {
                account.deduct(-seconds* STCConfigServer.CONFIG.TIME_TO_MONEY.getAsInt(), true);
                if (sPlayer != null) TimerHandler.sendInfoPacket(sPlayer, (seconds*STCConfigServer.CONFIG.TIME_TO_MONEY.getAsInt())+"\u9000");
            }
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.stonkstimecore.add_time",seconds,player.getName()), false);
        }
        return seconds;
    }

    public static int toggleTimer(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        boolean toggle = BoolArgumentType.getBool(ctx, "boolean");
        shouldTimerRun = toggle;

        ctx.getSource().sendSuccess(() -> Component.translatable("commands.stonkstimecore.toggle_timer", String.valueOf(toggle)), true);

        return toggle ? 1 : 0;
    }
}
