package com.judamar.hyperlink.client;

import com.judamar.hyperlink.HyperlinkMod;
import com.judamar.hyperlink.client.hud.HudNotices;
import com.judamar.hyperlink.client.screen.RouteListScreen;
import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.client.xaero.XaeroHooks;
import com.judamar.hyperlink.common.catalog.Catalog;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Msg;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.net.ClientMode;
import com.judamar.hyperlink.common.net.Handshake;
import com.judamar.hyperlink.common.net.Protocol;
import com.judamar.hyperlink.common.storage.RouteJson;
import java.util.UUID;
import java.util.OptionalInt;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public class HyperlinkClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        XaeroHooks.verify();
        HudNotices.register();

        ClientPlayNetworking.registerGlobalReceiver(Protocol.HANDSHAKE, (client, handler, buf, sender) -> {
            ClientMode mode;
            try {
                mode = Handshake.decide(Protocol.VERSION, OptionalInt.of(buf.readVarInt()));
            } catch (RuntimeException e) { // unreadable reply: a server speaking something we don't understand
                mode = ClientMode.LOCAL_INCOMPATIBLE;
            }
            ClientState.setMode(mode);
            if (mode == ClientMode.LOCAL_INCOMPATIBLE) {
                HyperlinkMod.LOGGER.warn("Hyperlink: the server speaks another protocol version (this client: {})", Protocol.VERSION);
                // once per connection: the handshake is answered once
                client.execute(() -> {
                    if (client.player != null) {
                        client.player.sendMessage(Text.translatable(Msg.SYNC_INCOMPATIBLE).formatted(Formatting.RED));
                    }
                });
            }
        });

        // Read on the network thread, apply on the render thread. A bad packet is logged and ignored, never fatal.
        ClientPlayNetworking.registerGlobalReceiver(Protocol.ROUTE, (client, handler, buf, sender) -> {
            try {
                String json = buf.readString(Protocol.MAX_ROUTE_JSON);
                client.execute(() -> {
                    try {
                        ClientState.catalog().put(RouteJson.fromJson(json));
                    } catch (InvalidRouteException e) {
                        HyperlinkMod.LOGGER.warn("Hyperlink: ignored bad route packet: {}", e.key());
                    }
                });
            } catch (RuntimeException e) {
                HyperlinkMod.LOGGER.warn("Hyperlink: ignored unreadable route packet: {}", e.toString());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Protocol.ROUTE_REMOVED, (client, handler, buf, sender) -> {
            try {
                UUID id = buf.readUuid();
                client.execute(() -> ClientState.catalog().remove(id));
            } catch (RuntimeException e) {
                HyperlinkMod.LOGGER.warn("Hyperlink: ignored unreadable route_removed packet: {}", e.toString());
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(Protocol.ACTIVE, (client, handler, buf, sender) -> {
            try {
                UUID id = buf.readBoolean() ? buf.readUuid() : null;
                client.execute(() -> setActive(client, id));
            } catch (RuntimeException e) {
                HyperlinkMod.LOGGER.warn("Hyperlink: ignored unreadable active packet: {}", e.toString());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Protocol.OPEN_SCREEN, (client, handler, buf, sender) ->
                client.execute(() -> client.setScreen(new RouteListScreen())));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ClientState.catalog().clear();
            HudNotices.reset();
            ClientState.setMode(ClientMode.PENDING);
            if (ClientPlayNetworking.canSend(Protocol.HANDSHAKE)) {
                // ponytail: PENDING lasts forever if a server with the mod never answers; add a timeout if that is ever seen
                ClientPlayNetworking.send(Protocol.HANDSHAKE, PacketByteBufs.create());
            } else {
                ClientState.setMode(ClientMode.LOCAL_NO_SERVER_MOD);
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientState.catalog().clear();
            HudNotices.reset();
            ClientState.setMode(ClientMode.PENDING);
        });
    }

    /** Activation is local to this client (RN-009): the server only relays the command. */
    private static void setActive(MinecraftClient client, UUID id) {
        HudNotices.reset(); // a fresh activation starts from scratch, destination included
        Catalog catalog = ClientState.catalog();
        Text reply;
        if (id == null) {
            reply = Text.translatable(catalog.deactivate() ? Msg.DEACTIVATED : Msg.NOTHING_ACTIVE);
        } else {
            try {
                Route route = catalog.get(id).orElseThrow(() -> new InvalidRouteException(Errors.ROUTE_NOT_FOUND));
                catalog.activate(route.name());
                reply = Text.translatable(Msg.ACTIVATED, route.name());
            } catch (InvalidRouteException e) {
                reply = Text.translatable(e.key(), e.args()).formatted(Formatting.RED);
            }
        }
        if (client.player != null) client.player.sendMessage(reply, false);
    }
}
