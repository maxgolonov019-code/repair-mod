package com.example.repair.badwars.nms;

import com.example.repair.BadWarsBot;
import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.UUID;

@SuppressWarnings("UnstableApiUsage")
final class PaperFakePlayer implements BadWarsBot {
    private final ServerPlayer handle;
    private final BotConnection connection;

    private PaperFakePlayer(ServerPlayer handle, BotConnection connection) {
        this.handle = handle;
        this.connection = connection;
    }

    static PaperFakePlayer spawn(Location location, String name, Player skinSource) {
        ServerLevel level = ((CraftWorld) location.getWorld()).getHandle();
        MinecraftServer server = level.getServer();
        ServerPlayer sourceHandle = ((CraftPlayer) skinSource).getHandle();
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        profile.getProperties().putAll(sourceHandle.getGameProfile().getProperties());

        ServerPlayer handle = new StationaryServerPlayer(
                server, level, profile, sourceHandle.clientInformation());
        handle.getAdvancements().stopListening();

        BotConnection connection = new BotConnection();
        handle.connection = new ServerGamePacketListenerImpl(
                server, connection, handle, CommonListenerCookie.createInitial(profile, false));
        handle.snapTo(location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
        handle.setYHeadRot(location.getYaw());
        handle.setNoGravity(true);
        handle.setInvulnerable(true);

        PaperFakePlayer bot = new PaperFakePlayer(handle, connection);
        bot.showToAllViewers();
        if (!level.addFreshEntity(handle, CreatureSpawnEvent.SpawnReason.CUSTOM)) {
            bot.remove();
            throw new IllegalStateException("The server cancelled spawning the BadWars test bot.");
        }
        level.players().remove(handle);
        return bot;
    }

    @Override
    public Player player() {
        return handle.getBukkitEntity();
    }

    @Override
    public boolean isValid() {
        return !handle.isRemoved() && handle.isAlive();
    }

    @Override
    public void teleport(Location location) {
        if (((CraftWorld) location.getWorld()).getHandle() != handle.level()) {
            throw new IllegalArgumentException("The BadWars bot cannot move between worlds.");
        }
        handle.snapTo(location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
        handle.setYHeadRot(location.getYaw());
        handle.setDeltaMovement(Vec3.ZERO);
        handle.setFallDistance(0.0f);
    }

    @Override
    public void showTo(Player viewer) {
        ((CraftPlayer) viewer).getHandle().connection.send(
                ClientboundPlayerInfoUpdatePacket.createSinglePlayerInitializing(handle, false));
    }

    @Override
    public void remove() {
        if (!handle.isRemoved()) {
            handle.discard();
        }
        if (handle.level() instanceof ServerLevel level) {
            level.players().remove(handle);
        }
        handle.getAdvancements().stopListening();
        ClientboundPlayerInfoRemovePacket packet = new ClientboundPlayerInfoRemovePacket(List.of(handle.getUUID()));
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            ((CraftPlayer) viewer).getHandle().connection.send(packet);
        }
        connection.close();
    }

    private void showToAllViewers() {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            showTo(viewer);
        }
    }

    private static final class StationaryServerPlayer extends ServerPlayer {
        private StationaryServerPlayer(MinecraftServer server, ServerLevel level, GameProfile profile,
                                       ClientInformation clientInformation) {
            super(server, level, profile, clientInformation);
        }

        @Override
        public boolean isClientAuthoritative() {
            return false;
        }

        @Override
        public Vec3 getKnownMovement() {
            return getDeltaMovement();
        }

        @Override
        public Vec3 getKnownSpeed() {
            return getDeltaMovement();
        }
    }

    private static final class BotConnection extends Connection {
        private final EmbeddedChannel embeddedChannel;

        private BotConnection() {
            super(PacketFlow.SERVERBOUND);
            embeddedChannel = new EmbeddedChannel();
            channel = embeddedChannel;
            address = new InetSocketAddress("127.0.0.1", 0);
        }

        @Override
        public void send(Packet<?> packet) {
        }

        @Override
        public void send(Packet<?> packet, ChannelFutureListener listener) {
        }

        @Override
        public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
        }

        @Override
        public void flushChannel() {
        }

        @Override
        public boolean isConnected() {
            return true;
        }

        private void close() {
            embeddedChannel.close();
        }
    }
}
