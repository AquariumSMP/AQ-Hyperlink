package com.judamar.hyperlink.server;

import com.judamar.hyperlink.HyperlinkMod;
import com.judamar.hyperlink.common.edit.RouteService;
import com.judamar.hyperlink.common.net.Protocol;
import com.judamar.hyperlink.common.storage.RouteStore;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Optional;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.WorldSavePath;

/** Server-side wiring. Runs on dedicated servers and on the integrated server (single player / LAN). */
public final class HyperlinkServer {
    private HyperlinkServer() {}

    private static volatile RouteStore store;
    private static volatile RouteService service;
    private static volatile RouteSync sync;

    public static Optional<RouteStore> store() {
        return Optional.ofNullable(store);
    }

    public static Optional<RouteService> service() {
        return Optional.ofNullable(service);
    }

    public static void init() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            Path dir = server.getSavePath(WorldSavePath.ROOT).normalize().resolve("hyperlink").resolve("routes");
            RouteStore s = new RouteStore(dir);
            int loaded = s.load().loaded();
            store = s;
            RouteSync routeSync = new RouteSync(server);
            sync = routeSync;
            service = new RouteService(s, Clock.systemUTC(), routeSync);
            HyperlinkMod.LOGGER.info("Hyperlink: {} route(s) loaded from {}", loaded, dir);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            store = null;
            service = null;
            sync = null;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            RouteSync current = sync;
            if (current != null) current.remove(handler.getPlayer().getUuid());
        });
        HyperlinkCommands.register();

        // The request body is ignored on purpose: a malformed hello must not be able to throw here.
        ServerPlayNetworking.registerGlobalReceiver(Protocol.HANDSHAKE, (server, player, handler, buf, sender) -> {
            PacketByteBuf reply = PacketByteBufs.create();
            reply.writeVarInt(Protocol.VERSION);
            sender.sendPacket(Protocol.HANDSHAKE, reply);
            if (sync != null && store != null) sync.add(player, store.all());
        });
    }
}
