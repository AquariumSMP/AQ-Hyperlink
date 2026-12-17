package com.judamar.hyperlink.server;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

import com.judamar.hyperlink.HyperlinkMod;
import com.judamar.hyperlink.common.edit.RouteService;
import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Msg;
import com.judamar.hyperlink.common.model.Point;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.net.Protocol;
import com.judamar.hyperlink.common.query.RouteQuery;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.context.CommandContext;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.command.CommandSource;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * The {@code /hyperlink} command tree (names are the analyst's proposal, ERS P-15). No logic of its own:
 * every command reads the player's position, calls {@link RouteService} and translates the result.
 */
final class HyperlinkCommands {
    private HyperlinkCommands() {}

    /** What a command needs from the calling player. */
    record Caller(CommandContext<ServerCommandSource> ctx, ServerPlayerEntity player) {
        UUID id() {
            return player.getUuid();
        }

        Dimension dimension() {
            String world = player.getWorld().getRegistryKey().getValue().toString();
            return Dimension.fromWorldId(world).orElseThrow(() -> new InvalidRouteException(Errors.DIMENSION_UNSUPPORTED));
        }

        Point point() {
            BlockPos pos = player.getBlockPos();
            return new Point(pos.getX(), pos.getY(), pos.getZ());
        }
    }

    @FunctionalInterface
    interface Op {
        /** The reply for the player, or null when the client prints its own. */
        Text apply(RouteService service, Caller caller) throws IOException;
    }

    /** Commands that change routes: only ops (level 2); everyone else can list, activate and view. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<ServerCommandSource> gated(String name) {
        return literal(name).requires(src -> src.hasPermissionLevel(2));
    }

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                literal("hyperlink")
                        .executes(c -> run(c, (svc, who) -> relay(who, Protocol.OPEN_SCREEN, PacketByteBufs.create())))
                        .then(literal("activar").then(routeArg().executes(c -> run(c, (svc, who) -> {
                            PacketByteBuf buf = PacketByteBufs.create();
                            buf.writeBoolean(true);
                            buf.writeUuid(svc.closedByName(route(c)).id());
                            return relay(who, Protocol.ACTIVE, buf);
                        }))))
                        .then(literal("desactivar").executes(c -> run(c, (svc, who) -> {
                            PacketByteBuf buf = PacketByteBufs.create();
                            buf.writeBoolean(false);
                            return relay(who, Protocol.ACTIVE, buf);
                        })))
                        .then(gated("nueva").then(argument("nombre", StringArgumentType.greedyString())
                                .executes(c -> run(c, (svc, who) -> {
                                    Route r = svc.startDraft(who.id(), StringArgumentType.getString(c, "nombre"), who.dimension());
                                    return Text.translatable(Msg.DRAFT_STARTED, r.name());
                                }))))
                        .then(gated("punto")
                                .executes(c -> run(c, (svc, who) -> {
                                    Point p = who.point();
                                    Route r = svc.addPoint(who.id(), who.dimension(), p);
                                    return Text.translatable(Msg.POINT_ADDED, currentPoints(r), r.segments().size(), p.x(), p.y(), p.z());
                                }))
                                .then(literal("editar").then(routeSegmentPoint(n -> n
                                        .executes(c -> run(c, (svc, who) -> {
                                            Point p = who.point();
                                            svc.replacePoint(who.id(), route(c), segment(c), index(c), p, Optional.of(who.dimension()));
                                            return Text.translatable(Msg.POINT_EDITED, index(c), segment(c), p.x(), p.y(), p.z());
                                        }))
                                        .then(argument("x", IntegerArgumentType.integer())
                                                .then(argument("y", IntegerArgumentType.integer())
                                                        .then(argument("z", IntegerArgumentType.integer())
                                                                .executes(c -> run(c, (svc, who) -> {
                                                                    Point p = new Point(IntegerArgumentType.getInteger(c, "x"),
                                                                            IntegerArgumentType.getInteger(c, "y"),
                                                                            IntegerArgumentType.getInteger(c, "z"));
                                                                    svc.replacePoint(who.id(), route(c), segment(c), index(c), p, Optional.empty());
                                                                    return Text.translatable(Msg.POINT_EDITED, index(c), segment(c), p.x(), p.y(), p.z());
                                                                }))))))))
                                .then(literal("borrar").then(routeSegmentPoint(n -> n.executes(c -> run(c, (svc, who) -> {
                                    svc.deletePoint(who.id(), route(c), segment(c), index(c));
                                    return Text.translatable(Msg.POINT_DELETED, index(c), segment(c));
                                })))))
                                .then(literal("insertar").then(routeSegmentPoint(n -> n.executes(c -> run(c, (svc, who) -> {
                                    Point p = who.point();
                                    svc.insertPoint(who.id(), route(c), segment(c), index(c), who.dimension(), p);
                                    return Text.translatable(Msg.POINT_INSERTED, index(c), segment(c), p.x(), p.y(), p.z());
                                }))))))
                        .then(gated("tramo")
                                .executes(c -> run(c, (svc, who) -> {
                                    Route r = svc.closeSegment(who.id(), who.dimension());
                                    return Text.translatable(Msg.SEGMENT_CLOSED, r.segments().size(), who.dimension().id());
                                }))
                                .then(literal("borrar").then(routeArg()
                                        .then(argument("tramo", IntegerArgumentType.integer(1)).executes(c -> run(c, (svc, who) -> {
                                            Route r = svc.deleteSegment(who.id(), route(c), segment(c));
                                            return Text.translatable(Msg.SEGMENT_DELETED, segment(c), r.segments().size());
                                        }))))))
                        .then(literal("listar")
                                .executes(c -> run(c, (svc, who) -> list(svc, who, "", 1)))
                                .then(argument("pagina", IntegerArgumentType.integer(1)).executes(c -> run(c, (svc, who) ->
                                        list(svc, who, "", IntegerArgumentType.getInteger(c, "pagina")))))
                                .then(argument("texto", StringArgumentType.string())
                                        .executes(c -> run(c, (svc, who) -> list(svc, who, StringArgumentType.getString(c, "texto"), 1)))
                                        .then(argument("pagina", IntegerArgumentType.integer(1)).executes(c -> run(c, (svc, who) ->
                                                list(svc, who, StringArgumentType.getString(c, "texto"), IntegerArgumentType.getInteger(c, "pagina")))))))
                        .then(literal("exportar").then(routeArg().executes(c -> run(c, (svc, who) -> {
                            Path out = svc.exportRoute(who.id(), route(c), HyperlinkServer.exportDir());
                            return Text.translatable(Msg.EXPORTED, route(c), out.getFileName().toString());
                        }))))
                        .then(gated("importar").then(argument("archivo", StringArgumentType.string()).suggests(IMPORT_FILES)
                                .executes(c -> run(c, (svc, who) -> imported(svc.importRoute(who.id(),
                                        HyperlinkServer.importDir(), StringArgumentType.getString(c, "archivo"), Optional.empty()))))
                                .then(argument("nuevo", StringArgumentType.greedyString()).executes(c -> run(c, (svc, who) ->
                                        imported(svc.importRoute(who.id(), HyperlinkServer.importDir(),
                                                StringArgumentType.getString(c, "archivo"),
                                                Optional.of(StringArgumentType.getString(c, "nuevo")))))))))
                        .then(gated("deshacer").executes(c -> run(c, (svc, who) -> {
                            Route r = svc.undo(who.id());
                            return Text.translatable(Msg.UNDONE, currentPoints(r));
                        })))
                        .then(gated("terminar").executes(c -> run(c, (svc, who) -> {
                            Route r = svc.finish(who.id());
                            return Text.translatable(Msg.ROUTE_FINISHED, r.name(), r.segments().size());
                        })))
                        .then(gated("renombrar").then(routeArg()
                                .then(argument("nuevo", StringArgumentType.greedyString()).executes(c -> run(c, (svc, who) -> {
                                    Route r = svc.rename(who.id(), route(c), StringArgumentType.getString(c, "nuevo"));
                                    return Text.translatable(Msg.ROUTE_RENAMED, r.name());
                                })))))
                        .then(gated("borrar").then(routeArg()
                                .executes(c -> run(c, (svc, who) -> Text.translatable(Msg.CONFIRM_REQUIRED)))
                                .then(literal("confirmar").executes(c -> run(c, (svc, who) ->
                                        Text.translatable(Msg.ROUTE_DELETED, svc.delete(who.id(), route(c)).name()))))))
                        .then(gated("cancelar")
                                .executes(c -> run(c, (svc, who) -> Text.translatable(Msg.CONFIRM_REQUIRED)))
                                .then(literal("confirmar").executes(c -> run(c, (svc, who) ->
                                        Text.translatable(Msg.DRAFT_CANCELLED, svc.cancelDraft(who.id()).name())))))));
    }

    /**
     * {@code <ruta> <tramo> <n>}: route name (quoted if it has spaces), then 1-based segment and point.
     * {@code leaf} adds the executor and any extra arguments to the last node.
     */
    private static RequiredArgumentBuilder<ServerCommandSource, String> routeSegmentPoint(
            UnaryOperator<RequiredArgumentBuilder<ServerCommandSource, Integer>> leaf) {
        return routeArg().then(
                argument("tramo", IntegerArgumentType.integer(1)).then(leaf.apply(argument("n", IntegerArgumentType.integer(1)))));
    }

    private static String route(CommandContext<ServerCommandSource> c) {
        return StringArgumentType.getString(c, "ruta");
    }

    private static int segment(CommandContext<ServerCommandSource> c) {
        return IntegerArgumentType.getInteger(c, "tramo");
    }

    private static int index(CommandContext<ServerCommandSource> c) {
        return IntegerArgumentType.getInteger(c, "n");
    }

    /** The visible routes (closed ones and the caller's own draft) as completions, quoted when needed. */
    private static final SuggestionProvider<ServerCommandSource> ROUTE_NAMES = (ctx, builder) -> {
        ServerPlayerEntity player = ctx.getSource().getPlayer();
        Optional<RouteService> service = HyperlinkServer.service();
        if (player == null || service.isEmpty()) return builder.buildFuture();
        return CommandSource.suggestMatching(
                service.get().visibleRoutes(player.getUuid()).stream().map(r -> RouteQuery.quote(r.name())).toList(), builder);
    };

    /** The {@code *.json} files waiting in the import folder. */
    private static final SuggestionProvider<ServerCommandSource> IMPORT_FILES = (ctx, builder) -> {
        Path dir = HyperlinkServer.importDir();
        List<String> names = new ArrayList<>();
        if (dir != null && Files.isDirectory(dir)) {
            try (Stream<Path> files = Files.list(dir)) {
                files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".json")).sorted()
                        .forEach(n -> names.add(RouteQuery.quote(n)));
            } catch (IOException e) {
                HyperlinkMod.LOGGER.warn("Hyperlink: could not list {}: {}", dir, e.toString());
            }
        }
        return CommandSource.suggestMatching(names, builder);
    };

    private static Text imported(Route r) {
        return Text.translatable(Msg.IMPORTED, r.name(), r.segments().size());
    }

    private static RequiredArgumentBuilder<ServerCommandSource, String> routeArg() {
        return argument("ruta", StringArgumentType.string()).suggests(ROUTE_NAMES);
    }

    private static Text list(RouteService svc, Caller who, String text, int page) {
        List<Route> found = RouteQuery.search(svc.visibleRoutes(who.id()), text);
        if (found.isEmpty()) {
            return text.isBlank() ? Text.translatable(Msg.LIST_EMPTY) : Text.translatable(Msg.SEARCH_EMPTY, text.strip());
        }
        RouteQuery.Page<Route> p = RouteQuery.page(found, page);
        MutableText out = Text.translatable(Msg.LIST_HEADER, p.page(), p.pages(), p.total());
        for (Route r : p.items()) {
            out.append(Text.literal("\n")).append(Text.translatable(Msg.LIST_ENTRY, r.name(), r.segments().size()));
        }
        return out;
    }

    /** Sends a packet to the caller's client; the client prints the reply, so there is no server text (null). */
    private static Text relay(Caller who, Identifier channel, PacketByteBuf buf) {
        ServerPlayNetworking.send(who.player(), channel, buf);
        return null;
    }

    /** Points in the segment being drawn, the last one of a draft. */
    private static int currentPoints(Route draft) {
        List<?> points = draft.segments().get(draft.segments().size() - 1).points();
        return points.size();
    }

    /**
     * Needs a player (position and dimension), then runs the operation. Any player may manage routes;
     * a draft is only ever reachable by its author. Returns 1 on success and 0 after replying with an error.
     */
    static int run(CommandContext<ServerCommandSource> ctx, Op op) {
        ServerCommandSource source = ctx.getSource();
        ServerPlayerEntity player = source.getPlayer(); // null for the console and command blocks
        if (player == null) {
            source.sendError(Text.translatable(Errors.PLAYER_ONLY));
            return 0;
        }
        Optional<RouteService> service = HyperlinkServer.service();
        if (service.isEmpty()) {
            source.sendError(Text.translatable(Errors.IO_ERROR));
            return 0;
        }
        try {
            Text reply = op.apply(service.get(), new Caller(ctx, player));
            HyperlinkMod.LOGGER.info("Hyperlink: {} ran \"{}\"", player.getName().getString(), ctx.getInput());
            if (reply != null) {
                source.sendFeedback(() -> reply, false);
                sendReply(player, false, reply);
            }
            return 1;
        } catch (InvalidRouteException e) {
            fail(source, player, Text.translatable(e.key(), e.args()));
        } catch (IOException e) {
            HyperlinkMod.LOGGER.error("Hyperlink: could not save a route", e);
            fail(source, player, Text.translatable(Errors.IO_ERROR));
        }
        return 0;
    }

    private static void fail(ServerCommandSource source, ServerPlayerEntity player, Text error) {
        source.sendError(error);
        sendReply(player, true, error);
    }

    /** The same answer the chat gets, for the panel of a player with the mod. */
    private static void sendReply(ServerPlayerEntity player, boolean error, Text text) {
        if (!HyperlinkServer.isSynced(player.getUuid())) return;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBoolean(error);
        buf.writeText(text);
        ServerPlayNetworking.send(player, Protocol.REPLY, buf);
    }
}
