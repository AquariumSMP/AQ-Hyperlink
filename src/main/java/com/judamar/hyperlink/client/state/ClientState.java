package com.judamar.hyperlink.client.state;

import com.judamar.hyperlink.HyperlinkMod;
import com.judamar.hyperlink.common.catalog.Catalog;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.net.ClientMode;
import java.util.Optional;
import net.minecraft.text.Text;

public final class ClientState {
    private ClientState() {}

    private static volatile ClientMode mode = ClientMode.PENDING;
    private static final Catalog catalog = new Catalog();

    private static Optional<Route> draft = Optional.empty();
    private static Text lastReply;
    private static boolean lastReplyError;
    private static boolean draftFocus;

    /** This player's route in creation, as the server last sent it; render thread only, like the two below. */
    public static Optional<Route> draft() {
        return draft;
    }

    public static void setDraft(Optional<Route> next) {
        draft = next;
    }

    /** The server's (or the panel's own) last answer, for the panel to show. */
    public static Optional<Text> lastReply() {
        return Optional.ofNullable(lastReply);
    }

    public static boolean lastReplyError() {
        return lastReplyError;
    }

    public static void setReply(Text reply, boolean error) {
        lastReply = reply;
        lastReplyError = error;
    }

    /** True while the last thing the player did was work on the draft, so the panel map shows it. */
    public static boolean draftFocus() {
        return draftFocus;
    }

    public static void setDraftFocus(boolean focus) {
        draftFocus = focus;
    }

    /** Forgets what one server sent; on join and disconnect. */
    public static void clearSession() {
        catalog.clear();
        draft = Optional.empty();
        lastReply = null;
        draftFocus = false;
    }

    /** The closed routes the server sent; render thread only. Cleared on join and disconnect. */
    public static Catalog catalog() {
        return catalog;
    }

    public static ClientMode mode() {
        return mode;
    }

    /** Whether the server runs a compatible Hyperlink and this player is an op, so commands that change routes can work. */
    public static boolean canModify() {
        var player = net.minecraft.client.MinecraftClient.getInstance().player;
        return mode == ClientMode.SYNCED && player != null && player.hasPermissionLevel(2);
    }

    public static void setMode(ClientMode next) {
        if (next != mode) HyperlinkMod.LOGGER.info("Hyperlink: client mode = {}", next);
        mode = next;
    }
}
