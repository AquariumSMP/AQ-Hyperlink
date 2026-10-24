package com.judamar.hyperlink.common.net;

public enum ClientMode {
    /** Hello sent, no answer yet. */
    PENDING,
    /** Server has the mod with the same protocol version. */
    SYNCED,
    /** Server does not have the mod: routes are local. */
    LOCAL_NO_SERVER_MOD,
    /** Server has the mod with a different protocol version: routes are local. */
    LOCAL_INCOMPATIBLE
}
