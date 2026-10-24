package com.judamar.hyperlink.client;

import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.common.net.ClientMode;
import com.judamar.hyperlink.common.net.Handshake;
import com.judamar.hyperlink.common.net.Protocol;
import java.util.OptionalInt;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

public class HyperlinkClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(Protocol.HANDSHAKE, (client, handler, buf, sender) -> {
            try {
                ClientState.setMode(Handshake.decide(Protocol.VERSION, OptionalInt.of(buf.readVarInt())));
            } catch (RuntimeException e) { // unreadable reply: a server speaking something we don't understand
                ClientState.setMode(ClientMode.LOCAL_INCOMPATIBLE);
            }
        });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ClientState.setMode(ClientMode.PENDING);
            if (ClientPlayNetworking.canSend(Protocol.HANDSHAKE)) {
                // ponytail: PENDING lasts forever if the server never answers; timeout/retry is T-040 (F6)
                ClientPlayNetworking.send(Protocol.HANDSHAKE, PacketByteBufs.create());
            } else {
                ClientState.setMode(ClientMode.LOCAL_NO_SERVER_MOD);
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientState.setMode(ClientMode.PENDING));
    }
}
