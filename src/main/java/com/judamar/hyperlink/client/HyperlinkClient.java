package com.judamar.hyperlink.client;

import com.judamar.hyperlink.HyperlinkMod;
import com.judamar.hyperlink.client.hud.HudNotices;
import com.judamar.hyperlink.client.hud.MinimapHud;
import com.judamar.hyperlink.common.config.MinimapSettings;
import com.judamar.hyperlink.client.screen.PanelActions;
import com.judamar.hyperlink.client.screen.RouteListScreen;
import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.client.xaero.XaeroHooks;
import com.judamar.hyperlink.common.catalog.Catalog;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Msg;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.net.ClientMode;
import com.judamar.hyperlink.common.net.DraftPacket;
import com.judamar.hyperlink.common.net.Handshake;
import com.judamar.hyperlink.common.net.Protocol;
import com.judamar.hyperlink.common.query.PanelCommands;
import com.judamar.hyperlink.common.storage.RouteJson;
import java.util.Objects;
import java.util.UUID;
import java.util.OptionalInt;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

public class HyperlinkClient implements ClientModInitializer {
    private static boolean mapButtonFailed;

    @Override
    public void onInitializeClient() {
        XaeroHooks.verify();
        HudNotices.register();
        MinimapHud.register();
        registerKeys();
        registerMapButton();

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
        ClientPlayNetworking.registerGlobalReceiver(Protocol.DRAFT, (client, handler, buf, sender) -> {
            try {
                String body = buf.readString(Protocol.MAX_ROUTE_JSON);
                client.execute(() -> {
                    try {
                        ClientState.setDraft(DraftPacket.decode(body));
                    } catch (InvalidRouteException e) {
                        HyperlinkMod.LOGGER.warn("Hyperlink: ignored bad draft packet: {}", e.key());
                    }
                });
            } catch (RuntimeException e) {
                HyperlinkMod.LOGGER.warn("Hyperlink: ignored unreadable draft packet: {}", e.toString());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Protocol.REPLY, (client, handler, buf, sender) -> {
            try {
                boolean error = buf.readBoolean();
                Text reply = Objects.requireNonNull(buf.readText());
                client.execute(() -> ClientState.setReply(reply, error));
            } catch (RuntimeException e) {
                HyperlinkMod.LOGGER.warn("Hyperlink: ignored unreadable reply packet: {}", e.toString());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Protocol.OPEN_SCREEN, (client, handler, buf, sender) ->
                client.execute(() -> client.setScreen(new RouteListScreen())));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ClientState.clearSession();
            HudNotices.reset();
            MinimapHud.reset();
            ClientState.setMode(ClientMode.PENDING);
            if (ClientPlayNetworking.canSend(Protocol.HANDSHAKE)) {
                // ponytail: PENDING lasts forever if a server with the mod never answers; add a timeout if that is ever seen
                ClientPlayNetworking.send(Protocol.HANDSHAKE, PacketByteBufs.create());
            } else {
                ClientState.setMode(ClientMode.LOCAL_NO_SERVER_MOD);
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientState.clearSession();
            HudNotices.reset();
            ClientState.setMode(ClientMode.PENDING);
        });
    }

    private static void registerKeys() {
        KeyBinding open = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.hyperlink.open_panel", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.hyperlink"));
        KeyBinding point = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.hyperlink.add_point", InputUtil.Type.KEYSYM, InputUtil.UNKNOWN_KEY.getCode(), "key.categories.hyperlink"));
        KeyBinding minimap = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.hyperlink.toggle_minimap", InputUtil.Type.KEYSYM, InputUtil.UNKNOWN_KEY.getCode(), "key.categories.hyperlink"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (minimap.wasPressed()) MinimapHud.change(MinimapSettings::toggled);
            // works without the server mod too: the panel then shows its notice
            while (open.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new RouteListScreen());
            }
            while (point.wasPressed()) {
                if (client.currentScreen == null && ClientState.canModify()) PanelActions.send(client, PanelCommands.punto());
            }
        });
    }

    /** A button on Xaero's World Map, matched by class name: no compile-time dependency and no mixin. */
    private static void registerMapButton() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!screen.getClass().getName().equals("xaero.map.gui.GuiMap")) return;
            try {
                // x=24 clears Xaero's own 20 px buttons in the bottom-left column
                Screens.getButtons(screen).add(ButtonWidget.builder(Text.translatable(Msg.GUI_OPEN_PANEL),
                        b -> client.setScreen(new RouteListScreen())).dimensions(24, height - 24, 70, 20).build());
            } catch (RuntimeException | LinkageError e) {
                if (!mapButtonFailed) HyperlinkMod.LOGGER.error("Hyperlink: no button on Xaero's World Map: {}", e.toString(), e);
                mapButtonFailed = true;
            }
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
