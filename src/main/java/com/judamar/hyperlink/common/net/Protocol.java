package com.judamar.hyperlink.common.net;

import net.minecraft.util.Identifier;

public final class Protocol {
    private Protocol() {}

    /** Bump on any incompatible change to the packets. */
    public static final int VERSION = 1;

    /** Client -> server: empty hello. Server -> client: varint {@link #VERSION}. */
    public static final Identifier HANDSHAKE = new Identifier("hyperlink", "handshake");
}
