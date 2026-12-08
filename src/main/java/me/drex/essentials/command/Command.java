package me.drex.essentials.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.PermissionLevel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import me.drex.essentials.EssentialsMod;
import me.drex.essentials.config.Config;
import me.drex.essentials.config.ConfigManager;
import org.slf4j.Logger;

import java.util.function.Predicate;

import static me.drex.essentials.util.LocalizedMessage.localized;

public abstract class Command {

    protected final CommandProperties commandProperties;
    protected static final Logger LOGGER = EssentialsMod.LOGGER;

    public Command(@NotNull CommandProperties commandProperties) {
        this.commandProperties = commandProperties;
    }

    public void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context) {
        String[] aliasLiterals = commandProperties.alias();
        LiteralArgumentBuilder<CommandSourceStack> builder = Commands.literal(commandProperties.literal())
                .requires(require(null, PermissionLevel.byId(commandProperties.defaultRequiredLevel())));
        registerArguments(builder, context);
        LiteralCommandNode<CommandSourceStack> root = dispatcher.register(builder);
        for (String aliasLiteral : aliasLiterals) {
            dispatcher.register(
                    Commands.literal(aliasLiteral)
                            .requires(builder.getRequirement())
                            .executes(builder.getCommand())
                            .redirect(root)
            );
        }
    }

    protected abstract void registerArguments(LiteralArgumentBuilder<CommandSourceStack> literal, CommandBuildContext commandBuildContext);

    public Predicate<CommandSourceStack> require(@Nullable String permission) {
        return require(permission, PermissionLevel.GAMEMASTERS);
    }

    public Predicate<CommandSourceStack> require(@Nullable String permission, PermissionLevel defaultRequiredLevel) {
        return PermissionPredicates.require(permission(permission), defaultRequiredLevel);
    }

    public boolean check(CommandSourceStack src, String permission) {
        return require(permission).test(src);
    }

    public Identifier permission(@Nullable String permission) {
        if (permission == null) {
            return EssentialsMod.id("command/" + commandProperties.literal());
        } else {
            return EssentialsMod.id("command/" + commandProperties.literal() + "/" + permission);
        }
    }

    public CommandProperties defaultProperties() {
        return this.commandProperties;
    }

    public static Config config() {
        return ConfigManager.config();
    }

    public static final DynamicCommandExceptionType WORLD_UNKNOWN = new DynamicCommandExceptionType(src -> localized("fabric-essentials.location.world.unknown", (CommandSourceStack) src));
    public static final int SUCCESS = 1;
    public static final int FAILURE = 0;

}
