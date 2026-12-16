package com.judamar.hyperlink.client.state;

import com.judamar.hyperlink.HyperlinkMod;
import com.judamar.hyperlink.common.catalog.Catalog;
import com.judamar.hyperlink.common.net.ClientMode;

public final class ClientState {
    private ClientState() {}

    private static volatile ClientMode mode = ClientMode.PENDING;
    private static final Catalog catalog = new Catalog();

    /** The closed routes the server sent; render thread only. Cleared on join and disconnect. */
    public static Catalog catalog() {
        return catalog;
    }

    public static ClientMode mode() {
        return mode;
    }

    /** Whether the server runs a compatible Hyperlink, so commands that change routes can work. */
    public static boolean canModify() {
        return mode == ClientMode.SYNCED;
    }

    public static void setMode(ClientMode next) {
        if (next != mode) HyperlinkMod.LOGGER.info("Hyperlink: client mode = {}", next);
        mode = next;
    }
}
