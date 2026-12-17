package com.judamar.hyperlink.common.net;

import net.minecraft.util.Identifier;

public final class Protocol {
    private Protocol() {}

    /** Bump on any incompatible change to the packets. */
    public static final int VERSION = 2;

    /** Client -> server: empty hello. Server -> client: varint {@link #VERSION}. */
    public static final Identifier HANDSHAKE = new Identifier("hyperlink", "handshake");

    /** Longest route JSON a packet may carry, in characters. */
    public static final int MAX_ROUTE_JSON = 1_000_000;

    /** Server -> client: one closed route as a JSON string ({@code RouteJson}); sent after the handshake and on every change. */
    public static final Identifier ROUTE = new Identifier("hyperlink", "route");

    /** Server -> client: UUID of a closed route that no longer exists. */
    public static final Identifier ROUTE_REMOVED = new Identifier("hyperlink", "route_removed");

    /**
     * Server -> client: set (boolean true + UUID) or clear (boolean false) the player's active route. Activation
     * lives on the client (RN-009); the server only relays the command, so that {@code /hyperlink} keeps one
     * command tree (client commands with the same root would hide the server's subcommands).
     */
    public static final Identifier ACTIVE = new Identifier("hyperlink", "active");

    /** Server -> client, empty: open the route list screen. */
    public static final Identifier OPEN_SCREEN = new Identifier("hyperlink", "open_screen");

    /** Server -> author only: their draft as route JSON, or "" for none; after the handshake and on every change. */
    public static final Identifier DRAFT = new Identifier("hyperlink", "draft");

    /** Server -> player: boolean error, then the {@code Text} a command answered with. */
    public static final Identifier REPLY = new Identifier("hyperlink", "reply");
}
