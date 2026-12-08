package me.drex.essentials.command.util;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import me.drex.essentials.config.teleportation.WaitingPeriodConfig;
import me.drex.essentials.mixin.async.IServerChunkCache;
import me.drex.essentials.util.AsyncChunkLoadUtil;
import me.drex.essentials.util.AsyncTeleportPlayer;
import me.drex.essentials.util.ComponentPlaceholderUtil;
import me.drex.essentials.util.TeleportCancelException;

import java.util.Collection;
import java.util.concurrent.CompletableFuture;

import static me.drex.essentials.util.LocalizedMessage.localized;
import static net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles;
import static me.drex.essentials.EssentialsMod.LOGGER;
import static me.drex.essentials.util.AsyncChunkLoadUtil.ASYNC_CHUNK_LOAD;

public class CommandUtil {

    private static final SimpleCommandExceptionType ERROR_NOT_SINGLE_PLAYER = new SimpleCommandExceptionType(Component.translatable("argument.player.toomany"));
    private static final SimpleCommandExceptionType NO_PLAYERS_FOUND = new SimpleCommandExceptionType(Component.translatable("argument.entity.notfound.player"));

    public static GameProfile getGameProfile(CommandContext<CommandSourceStack> context, String argument) throws CommandSyntaxException {
        Collection<NameAndId> profiles = getGameProfiles(context, argument);
        if (profiles.isEmpty()) {
            throw NO_PLAYERS_FOUND.create();
        } else {
            if (profiles.size() != 1) {
                throw ERROR_NOT_SINGLE_PLAYER.create();
            } else {
                var profile = profiles.iterator().next();
                return new GameProfile(profile.id(), profile.name());
            }
        }
    }

    public static final SuggestionProvider<CommandSourceStack> PROFILES_PROVIDER = SuggestionProviders.serverOnly((_, ctx, builder) -> SuggestionContext.suggest(ctx.getSource().onlinePlayerNames(), builder));

    public static CompletableFuture<ChunkAccess> asyncTeleport(CommandSourceStack src, ServerLevel level, ChunkPos pos, WaitingPeriodConfig config) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        AsyncTeleportPlayer asyncTeleportPlayer = (AsyncTeleportPlayer) player;
        if (asyncTeleportPlayer.isAsyncLoadingChunks()) {
            src.sendFailure(localized("fabric-essentials.async.active", src));
            return CompletableFuture.completedFuture(null);
        }
        final int RADIUS = 2;
        CompletableFuture<ChunkAccess> result = new CompletableFuture<>();
        asyncTeleportPlayer.setAsyncLoadingChunks(true);
        final ServerChunkCache chunkCache = level.getChunkSource();
        CompletableFuture<Void> waitFuture = asyncTeleportPlayer.delayedTeleport(src, config);
        CompletableFuture<ChunkResult<ChunkAccess>> chunkAccessFuture = AsyncChunkLoadUtil.scheduleChunkLoadWithRadius(level, pos, RADIUS);
        chunkAccessFuture.whenCompleteAsync((chunkResult, throwable) -> {
            asyncTeleportPlayer.setAsyncLoadingChunks(false);
        }, src.getServer());
        waitFuture.whenCompleteAsync((unused, waitingThrowable) -> {
            if (waitingThrowable != null) {
                asyncTeleportPlayer.setAsyncLoadingChunks(false);
                if (waitingThrowable instanceof TeleportCancelException exception) {
                    src.sendFailure(exception.getRawMessage());
                } else {
                    src.sendFailure(localized("fabric-essentials.teleport.wait.error", ComponentPlaceholderUtil.exceptionPlaceholders(waitingThrowable), src));
                    LOGGER.error("An unknown error occurred, during waiting period", waitingThrowable);
                }
                result.cancel(false);
                chunkCache.removeTicketWithRadius(ASYNC_CHUNK_LOAD, pos, RADIUS);
                ((IServerChunkCache) chunkCache).invokeRunDistanceManagerUpdates();
            } else {
                chunkAccessFuture.whenCompleteAsync((chunkResult, chunkThrowable) -> {
                    if (chunkThrowable != null) {
                        src.sendFailure(localized("fabric-essentials.async.error", ComponentPlaceholderUtil.exceptionPlaceholders(chunkThrowable), src));
                        LOGGER.error("An unknown error occurred, while loading the chunks", chunkThrowable);
                        result.cancel(false);
                    } else {
                        if (chunkResult.isSuccess()) {
                            result.complete(chunkResult.orElse(null));
                        } else {
                            src.sendFailure(localized("fabric-essentials.async.not_loaded", src));
                            LOGGER.error("Chunk not there when requested: {}", chunkResult.getError());
                        }
                    }
                    chunkCache.removeTicketWithRadius(ASYNC_CHUNK_LOAD, pos, RADIUS);
                }, src.getServer());
            }
        }, src.getServer());
        return result;
    }
}
