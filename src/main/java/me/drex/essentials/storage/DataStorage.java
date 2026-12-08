package me.drex.essentials.storage;

import com.google.gson.Gson;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import eu.pb4.playerdata.api.PlayerDataApi;
import eu.pb4.playerdata.api.storage.JsonDataStorage;
import eu.pb4.playerdata.impl.BaseGson;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import me.drex.essentials.EssentialsMod;
import me.drex.essentials.storage.adapter.Vec3Adapter;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Objects;
import java.util.UUID;

public class DataStorage {

    public static final Gson GSON = BaseGson.createBuilder()
        .registerTypeAdapter(Vec3.class, new Vec3Adapter()) // legacy file structure
        .create();
    public static final File FABRIC_ESSENTIALS_DATA = new File("fabric-essentials.json");

    public static final JsonDataStorage<PlayerData> USER_DATA_STORAGE = new JsonDataStorage<>("fabric-essentials", PlayerData.class, GSON);
    private static ServerData serverData = new ServerData();

    private DataStorage() {
    }

    @ApiStatus.Internal
    public static void init() {
        PlayerDataApi.register(USER_DATA_STORAGE);
        ServerLifecycleEvents.SERVER_STARTING.register(DataStorage::load);
        ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> save());
    }

    @NotNull
    public static ServerData serverData() {
        return serverData;
    }

    private static void load(MinecraftServer server) {
        if (FABRIC_ESSENTIALS_DATA.exists()) {
            try {
                String json = Files.readString(FABRIC_ESSENTIALS_DATA.toPath());
                ServerData essentialsData = GSON.fromJson(json, ServerData.class);
                serverData = Objects.requireNonNullElseGet(essentialsData, ServerData::new);
            } catch (IOException e) {
                EssentialsMod.LOGGER.error("Couldn't load server data", e);
            }
        }
    }

    @ApiStatus.Internal
    public static void save() {
        try {
            Files.writeString(FABRIC_ESSENTIALS_DATA.toPath(), GSON.toJson(serverData));
        } catch (IOException e) {
            EssentialsMod.LOGGER.error("Couldn't save server data", e);
        }
    }

    @NotNull
    public static PlayerData getPlayerData(ServerPlayer player) {
        PlayerData playerData = PlayerDataApi.getCustomDataFor(player, USER_DATA_STORAGE);
        if (playerData == null) playerData = new PlayerData();
        return playerData;
    }

    @NotNull
    public static PlayerData updatePlayerData(ServerPlayer player) {
        PlayerData playerData = PlayerDataApi.getCustomDataFor(player, USER_DATA_STORAGE);
        if (playerData == null) {
            playerData = new PlayerData();
            PlayerDataApi.setCustomDataFor(player, USER_DATA_STORAGE, playerData);
        }
        return playerData;
    }

    @NotNull
    public static PlayerData getPlayerData(CommandContext<? extends SuggestionContext> ctx) throws CommandSyntaxException {
        Entity entity = ctx.getSource().entity();
        if (entity == null) {
            return new PlayerData();
        }
        return getOfflinePlayerData(ctx.getSource().server(), entity.getUUID());
    }

    @NotNull
    public static PlayerData getOfflinePlayerData(MinecraftServer server, GameProfile profile) {
        PlayerData playerData = PlayerDataApi.getCustomDataFor(server, profile.id(), USER_DATA_STORAGE);
        if (playerData == null) {
            playerData = new PlayerData();
        }
        return playerData;
    }

    @NotNull
    public static PlayerData getOfflinePlayerData(MinecraftServer server, UUID uuid) {
        PlayerData playerData = PlayerDataApi.getCustomDataFor(server, uuid, USER_DATA_STORAGE);
        if (playerData == null) {
            playerData = new PlayerData();
        }
        return playerData;
    }

    public static void updateOfflinePlayerData(MinecraftServer server, GameProfile profile, PlayerData playerData) {
        PlayerDataApi.setCustomDataFor(server, profile.id(), USER_DATA_STORAGE, playerData);
    }

    public static void updateOfflinePlayerData(MinecraftServer server, UUID uuid, PlayerData playerData) {
        PlayerDataApi.setCustomDataFor(server, uuid, USER_DATA_STORAGE, playerData);
    }

}
