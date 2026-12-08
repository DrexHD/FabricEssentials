package me.drex.essentials.mixin.async;

import com.mojang.authlib.GameProfile;
import me.drex.essentials.EssentialsMod;
import me.drex.essentials.config.teleportation.WaitingPeriodConfig;
import me.drex.essentials.util.AsyncTeleportPlayer;
import me.drex.essentials.util.TeleportCancelException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.concurrent.CompletableFuture;

import static me.drex.essentials.config.teleportation.WaitingPeriodConfig.WaitingResult.*;
import static me.drex.essentials.util.LocalizedMessage.localized;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin extends Player implements AsyncTeleportPlayer {
    public ServerPlayerMixin(Level level, GameProfile gameProfile) {
        super(level, gameProfile);
    }


    @Shadow
    public abstract void sendSystemMessage(Component component);

    @Shadow
    @Final
    MinecraftServer server;

    @Shadow
    public abstract void sendSystemMessage(Component component, boolean bl);

    private CompletableFuture<Void> waitingPeriodFuture = CompletableFuture.completedFuture(null);
    private int waitingPeriodTicks = 0;
    @Nullable
    private WaitingPeriodConfig waitingPeriodConfig = null;
    private boolean asyncLoadingChunks = false;
    private CommandSourceStack waitingPeriodSource = null;

    @Override
    public CompletableFuture<Void> delayedTeleport(@NotNull CommandSourceStack originalSource, @NotNull WaitingPeriodConfig context) {
        return delayedTeleport(originalSource, context.period * 20, context);
    }

    @Override
    public CompletableFuture<Void> delayedTeleport(@NotNull CommandSourceStack originalSource, int waitingTicks, @Nullable WaitingPeriodConfig context) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        waitingPeriodFuture = future;
        waitingPeriodTicks = waitingTicks;
        waitingPeriodConfig = context;
        waitingPeriodSource = originalSource;
        return future;
    }

    @Override
    public void cancelDelayedTeleport(TeleportCancelException cancelException) {
        waitingPeriodTicks = -1;
        waitingPeriodSource = null;
        waitingPeriodFuture.completeExceptionally(cancelException);
    }

    @Override
    public boolean isAsyncLoadingChunks() {
        return asyncLoadingChunks;
    }

    @Override
    public void setAsyncLoadingChunks(boolean loadingChunks) {
        asyncLoadingChunks = loadingChunks;
        if (!loadingChunks) {
            ServerPlayer player = (ServerPlayer) (Object) this;
            this.sendSystemMessage(Component.empty(), true);
            this.sendSystemMessage(localized("fabric-essentials.async.loading_chunks.done", player.createCommandSourceStack()), true);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    public void onTick(CallbackInfo ci) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (isAsyncLoadingChunks()) {
            String key = String.valueOf((this.server.getTickCount() / 6) % 3);
            this.sendSystemMessage(localized("fabric-essentials.async.loading_chunks." + key, player.createCommandSourceStack()), true);
        }
        if (waitingPeriodTicks >= 0) {
            if (waitingPeriodTicks == 0) {
                waitingPeriodFuture.complete(null);
            } else {
                if (waitingPeriodConfig != null) {
                    WaitingPeriodConfig.CancellationConfig cancellation = waitingPeriodConfig.cancellation;
                    double distance = waitingPeriodSource.getPosition().distanceTo(this.position());
                    if (cancellation.maxMoveDistance >= 0 && distance > cancellation.maxMoveDistance && !player.checkPermission(EssentialsMod.id("teleport/cancel/bypass/move"), PermissionLevel.GAMEMASTERS)) {
                        cancelDelayedTeleport(new TeleportCancelException(MOVE.component(player)));
                        return;
                    }
                    if (cancellation.damage && this.getLastDamageSource() != null && !player.checkPermission(EssentialsMod.id("teleport/cancel/bypass/damage"), PermissionLevel.GAMEMASTERS)) {
                        cancelDelayedTeleport(new TeleportCancelException(DAMAGE.component(player)));
                        return;
                    }
                    if (this.server.getPlayerList().getPlayer(this.getUUID()) == null) {
                        cancelDelayedTeleport(new TeleportCancelException(UNKNOWN.component(player)));
                        return;
                    }
                }
                if (waitingPeriodTicks % 20 == 0) {
                    int ceilDiv = -Math.floorDiv(-waitingPeriodTicks, 20);
                    this.sendSystemMessage(localized("fabric-essentials.teleport.wait", new HashMap<>() {{
                        put("time", Component.literal(String.valueOf(ceilDiv)));
                    }}, player.createCommandSourceStack()));
                }
            }
            waitingPeriodTicks--;
        }
    }

}
