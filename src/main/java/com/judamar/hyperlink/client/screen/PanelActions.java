package com.judamar.hyperlink.client.screen;

import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.common.model.Msg;
import com.judamar.hyperlink.common.query.PanelCommands;
import java.util.Optional;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** What the panel's buttons have in common: sending a command and asking before destroying. */
public final class PanelActions {
    private PanelActions() {}

    /** Sends a {@code PanelCommands} result; an empty one is not sent and the player is told why. */
    public static boolean send(MinecraftClient client, Optional<String> command) {
        if (client.player == null) return false;
        if (command.isEmpty()) {
            error(client, Text.translatable(Msg.GUI_TOO_LONG));
            return false;
        }
        client.player.networkHandler.sendChatCommand(command.get());
        if (command.equals(PanelCommands.punto()) || command.equals(PanelCommands.tramo())
                || command.equals(PanelCommands.deshacer()) || command.get().startsWith("hyperlink nueva ")) {
            ClientState.setDraftFocus(true);
        }
        return true;
    }

    static void error(MinecraftClient client, Text message) {
        ClientState.setReply(message, true);
        if (client.player != null) client.player.sendMessage(message.copy().formatted(Formatting.RED), false);
    }

    /** The last answer in one line, red when it is an error. */
    static void drawReply(DrawContext context, TextRenderer text, int x, int y, int width) {
        ClientState.lastReply().ifPresent(reply -> context.drawTextWithShadow(text,
                text.trimToWidth(reply.getString().replace('\n', ' '), width), x, y,
                ClientState.lastReplyError() ? 0xFF5555 : 0xAAAAAA));
    }

    /** A yes/no screen that goes back to {@code parent} either way and, unlike vanilla's, does not pause. */
    static void confirm(MinecraftClient client, Screen parent, Text question, Runnable onYes) {
        client.setScreen(new ConfirmScreen(yes -> {
            client.setScreen(parent);
            if (yes) onYes.run();
        }, question, Text.empty()) {
            @Override
            public boolean shouldPause() {
                return false;
            }
        });
    }
}
