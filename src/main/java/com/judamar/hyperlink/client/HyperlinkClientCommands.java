package com.judamar.hyperlink.client;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

import com.judamar.hyperlink.client.screen.RouteListScreen;
import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Msg;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.query.RouteQuery;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.MinecraftClient;
import net.minecraft.command.CommandSource;
import net.minecraft.text.Text;

/**
 * Activation lives only on the client (RN-009), so these commands are client commands. Fabric forwards
 * every {@code /hyperlink ...} the client tree does not know to the server.
 */
final class HyperlinkClientCommands {
    private HyperlinkClientCommands() {}

    private static final SuggestionProvider<FabricClientCommandSource> ROUTE_NAMES = (ctx, builder) ->
            CommandSource.suggestMatching(
                    ClientState.catalog().all().stream().map(r -> RouteQuery.quote(r.name())).toList(), builder);

    static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
                literal("hyperlink")
                        .executes(c -> {
                            // opened on the next tick: the chat screen that ran the command closes itself afterwards
                            MinecraftClient mc = c.getSource().getClient();
                            mc.send(() -> mc.setScreen(new RouteListScreen()));
                            return 1;
                        })
                        .then(literal("activar").then(argument("ruta", StringArgumentType.string())
                                .suggests(ROUTE_NAMES)
                                .executes(c -> {
                                    try {
                                        Route r = ClientState.catalog().activate(StringArgumentType.getString(c, "ruta"));
                                        c.getSource().sendFeedback(Text.translatable(Msg.ACTIVATED, r.name()));
                                        return 1;
                                    } catch (InvalidRouteException e) {
                                        c.getSource().sendError(Text.translatable(e.key(), e.args()));
                                        return 0;
                                    }
                                })))
                        .then(literal("desactivar").executes(c -> {
                            boolean was = ClientState.catalog().deactivate();
                            c.getSource().sendFeedback(Text.translatable(was ? Msg.DEACTIVATED : Msg.NOTHING_ACTIVE));
                            return 1;
                        }))));
    }
}
