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
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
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
        Text apply(RouteService service, Caller caller) throws IOException;
    }

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                literal("hyperlink")
                        .then(literal("nueva").then(argument("nombre", StringArgumentType.greedyString())
                                .executes(c -> run(c, (svc, who) -> {
                                    Route r = svc.startDraft(who.id(), StringArgumentType.getString(c, "nombre"), who.dimension());
                                    return Text.translatable(Msg.DRAFT_STARTED, r.name());
                                }))))
                        .then(literal("punto").executes(c -> run(c, (svc, who) -> {
                            Point p = who.point();
                            Route r = svc.addPoint(who.id(), who.dimension(), p);
                            return Text.translatable(Msg.POINT_ADDED, currentPoints(r), r.segments().size(), p.x(), p.y(), p.z());
                        })))
                        .then(literal("tramo").executes(c -> run(c, (svc, who) -> {
                            Route r = svc.closeSegment(who.id(), who.dimension());
                            return Text.translatable(Msg.SEGMENT_CLOSED, r.segments().size(), who.dimension().id());
                        })))
                        .then(literal("deshacer").executes(c -> run(c, (svc, who) -> {
                            Route r = svc.undo(who.id());
                            return Text.translatable(Msg.UNDONE, currentPoints(r));
                        })))
                        .then(literal("terminar").executes(c -> run(c, (svc, who) -> {
                            Route r = svc.finish(who.id());
                            return Text.translatable(Msg.ROUTE_FINISHED, r.name(), r.segments().size());
                        })))
                        .then(literal("cancelar")
                                .executes(c -> run(c, (svc, who) -> Text.translatable(Msg.CONFIRM_REQUIRED)))
                                .then(literal("confirmar").executes(c -> run(c, (svc, who) ->
                                        Text.translatable(Msg.DRAFT_CANCELLED, svc.cancelDraft(who.id()).name())))))));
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
            source.sendFeedback(op.apply(service.get(), new Caller(ctx, player)), false);
            return 1;
        } catch (InvalidRouteException e) {
            source.sendError(Text.translatable(e.key(), e.args()));
        } catch (IOException e) {
            HyperlinkMod.LOGGER.error("Hyperlink: could not save a route", e);
            source.sendError(Text.translatable(Errors.IO_ERROR));
        }
        return 0;
    }
}
