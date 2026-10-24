package com.judamar.hyperlink.server;

import com.judamar.hyperlink.HyperlinkMod;
import com.judamar.hyperlink.common.edit.RouteListener;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.net.Protocol;
import com.judamar.hyperlink.common.storage.RouteJson;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Keeps the clients that did the mod handshake up to date with the closed routes: the whole catalog once,
 * then one packet per change. Drafts never leave the server (RN-003). Server thread only.
 */
final class RouteSync implements RouteListener {
    private final MinecraftServer server;
    private final Set<UUID> synced = new HashSet<>();

    RouteSync(MinecraftServer server) {
        this.server = server;
    }

    void add(ServerPlayerEntity player, Collection<Route> routes) {
        synced.add(player.getUuid());
        int sent = 0;
        for (Route r : routes) {
            if (r.status() != Route.Status.CLOSED) continue;
            sendRoute(player, r);
            sent++;
        }
        HyperlinkMod.LOGGER.info("Hyperlink: sent {} route(s) to {}", sent, player.getName().getString());
    }

    void remove(UUID player) {
        synced.remove(player);
    }

    @Override
    public void saved(Route route) {
        if (route.status() != Route.Status.CLOSED) return;
        forEachSynced(p -> sendRoute(p, route));
    }

    @Override
    public void deleted(Route route) {
        if (route.status() != Route.Status.CLOSED) return;
        forEachSynced(p -> {
            PacketByteBuf buf = PacketByteBufs.create();
            buf.writeUuid(route.id());
            ServerPlayNetworking.send(p, Protocol.ROUTE_REMOVED, buf);
        });
    }

    private void forEachSynced(java.util.function.Consumer<ServerPlayerEntity> action) {
        for (UUID id : synced) {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
            if (p != null) action.accept(p);
        }
    }

    private static void sendRoute(ServerPlayerEntity player, Route route) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(RouteJson.toJson(route), Protocol.MAX_ROUTE_JSON);
        ServerPlayNetworking.send(player, Protocol.ROUTE, buf);
    }
}
