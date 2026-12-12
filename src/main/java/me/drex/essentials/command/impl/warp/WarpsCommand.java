package me.drex.essentials.command.impl.warp;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.level.ServerPlayer;
import me.drex.essentials.command.Command;
import me.drex.essentials.command.CommandProperties;
import me.drex.essentials.storage.DataStorage;
import me.drex.essentials.util.teleportation.Warp;

import java.util.HashMap;
import java.util.Map;

import static me.drex.essentials.util.LocalizedMessage.localized;

public class WarpsCommand extends Command {

    public WarpsCommand() {
        super(CommandProperties.create("warps", 0));
    }

    @Override
    protected void registerArguments(LiteralArgumentBuilder<CommandSourceStack> literal, CommandBuildContext commandBuildContext) {
        literal.executes(this::execute);
    }

    private int execute(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Map<String, Warp> warps = DataStorage.serverData().getWarps();
        if (warps.isEmpty()) {
            ctx.getSource().sendFailure(localized("fabric-essentials.commands.warps.empty", ctx.getSource()));
        } else {
            Component warpsList = ComponentUtils.formatList(warps.entrySet(), localized("fabric-essentials.commands.warps.list.separator", ctx.getSource()), entry -> {
                return localized("fabric-essentials.commands.warps.list.element", entry.getValue().placeholders(entry.getKey()), ctx.getSource());
            });
            ctx.getSource().sendSystemMessage(localized("fabric-essentials.commands.warps", new HashMap<>(){{
                put("warp_list",warpsList);
                put("warp_count", Component.literal(String.valueOf(warps.size())));
            }}, ctx.getSource()));
        }
        return warps.size();
    }
}
