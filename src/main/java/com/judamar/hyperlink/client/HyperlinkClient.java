package com.judamar.hyperlink.client;

import com.judamar.hyperlink.HyperlinkMod;
import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.client.xaero.XaeroHooks;
import com.judamar.hyperlink.common.model.InvalidRouteException;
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

public class HyperlinkClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HyperlinkClientCommands.register();
        XaeroHooks.verify();

        ClientPlayNetworking.registerGlobalReceiver(Protocol.HANDSHAKE, (client, handler, buf, sender) -> {
            try {
                ClientState.setMode(Handshake.decide(Protocol.VERSION, OptionalInt.of(buf.readVarInt())));
            } catch (RuntimeException e) { // unreadable reply: a server speaking something we don't understand
                ClientState.setMode(ClientMode.LOCAL_INCOMPATIBLE);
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

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ClientState.catalog().clear();
            ClientState.setMode(ClientMode.PENDING);
            if (ClientPlayNetworking.canSend(Protocol.HANDSHAKE)) {
                // ponytail: PENDING lasts forever if the server never answers; timeout/retry is T-040 (F6)
                ClientPlayNetworking.send(Protocol.HANDSHAKE, PacketByteBufs.create());
            } else {
                ClientState.setMode(ClientMode.LOCAL_NO_SERVER_MOD);
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientState.catalog().clear();
            ClientState.setMode(ClientMode.PENDING);
        });
    }
}
