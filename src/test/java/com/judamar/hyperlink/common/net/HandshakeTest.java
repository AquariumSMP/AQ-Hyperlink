package com.judamar.hyperlink.common.net;

import static com.judamar.hyperlink.common.net.ClientMode.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class HandshakeTest {
    @Test
    void same_version_is_synced() {
        assertEquals(SYNCED, Handshake.decide(1, OptionalInt.of(1)));
    }

    @Test
    void no_reply_is_local_without_server_mod() {
        assertEquals(LOCAL_NO_SERVER_MOD, Handshake.decide(1, OptionalInt.empty()));
    }

    @Test
    void older_and_newer_server_are_incompatible() {
        assertEquals(LOCAL_INCOMPATIBLE, Handshake.decide(2, OptionalInt.of(1)));
        assertEquals(LOCAL_INCOMPATIBLE, Handshake.decide(1, OptionalInt.of(2)));
    }

    @Test
    void never_pending() {
        for (int client : new int[] {0, 1, 2, Integer.MAX_VALUE}) {
            assertNotEquals(PENDING, Handshake.decide(client, OptionalInt.empty()));
            for (int server : new int[] {0, 1, 2, Integer.MAX_VALUE, -1}) {
                assertNotEquals(PENDING, Handshake.decide(client, OptionalInt.of(server)));
            }
        }
    }

    @Test
    void this_build_speaks_protocol_2() {
        assertEquals(2, Protocol.VERSION);
        assertEquals("hyperlink:draft", Protocol.DRAFT.toString());
        assertEquals("hyperlink:reply", Protocol.REPLY.toString());
        assertEquals("hyperlink:handshake", Protocol.HANDSHAKE.toString());
    }
}
