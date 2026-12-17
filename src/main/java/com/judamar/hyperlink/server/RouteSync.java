package com.judamar.hyperlink.server;

import com.judamar.hyperlink.HyperlinkMod;
import com.judamar.hyperlink.common.edit.RouteListener;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.net.DraftPacket;
import com.judamar.hyperlink.common.net.Protocol;
import com.judamar.hyperlink.common.storage.RouteJson;
import com.judamar.hyperlink.common.storage.RouteStore;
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
 * then one packet per change. A draft goes to its author and nobody else (RN-003). Server thread only.
 */
final class RouteSync implements RouteListener {
    private final MinecraftServer server;
    private final RouteStore store;
    private final Set<UUID> synced = new HashSet<>();

    RouteSync(MinecraftServer server, RouteStore store) {
        this.server = server;
        this.store = store;
    }

    void add(ServerPlayerEntity player, Collection<Route> routes) {
        synced.add(player.getUuid());
        int sent = 0;
        for (Route r : routes) {
            if (r.status() != Route.Status.CLOSED) continue;
            sendRoute(player, r);
            sent++;
        }
        sendDraft(player);
        HyperlinkMod.LOGGER.info("Hyperlink: sent {} route(s) to {}", sent, player.getName().getString());
    }

    void remove(UUID player) {
        synced.remove(player);
    }

    boolean isSynced(UUID player) {
        return synced.contains(player);
    }

    @Override
    public void saved(Route route) {
        updateAuthor(route);
        if (route.status() != Route.Status.CLOSED) return;
        forEachSynced(p -> sendRoute(p, route));
    }

    @Override
    public void deleted(Route route) {
        updateAuthor(route);
        if (route.status() != Route.Status.CLOSED) return;
        forEachSynced(p -> {
            PacketByteBuf buf = PacketByteBufs.create();
            buf.writeUuid(route.id());
            ServerPlayNetworking.send(p, Protocol.ROUTE_REMOVED, buf);
        });
    }

    /** The store already holds the change, so it says what the author's draft is now: finished and cancelled included. */
    private void updateAuthor(Route changed) {
        if (!synced.contains(changed.authorUuid())) return;
        ServerPlayerEntity author = server.getPlayerManager().getPlayer(changed.authorUuid());
        if (author != null) sendDraft(author);
    }

    private void sendDraft(ServerPlayerEntity player) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(DraftPacket.encode(store.draftOf(player.getUuid())), Protocol.MAX_ROUTE_JSON);
        ServerPlayNetworking.send(player, Protocol.DRAFT, buf);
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
