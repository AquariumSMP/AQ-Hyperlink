package com.judamar.hyperlink.common.net;

import java.util.OptionalInt;

public final class Handshake {
    private Handshake() {}

    /** Never returns {@link ClientMode#PENDING}. */
    public static ClientMode decide(int clientVersion, OptionalInt serverVersion) {
        if (serverVersion.isEmpty()) return ClientMode.LOCAL_NO_SERVER_MOD;
        return serverVersion.getAsInt() == clientVersion ? ClientMode.SYNCED : ClientMode.LOCAL_INCOMPATIBLE;
    }
}
