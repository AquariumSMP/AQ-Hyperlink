package com.judamar.hyperlink.client.screen;

import com.judamar.hyperlink.common.model.Msg;
import java.util.Optional;
import net.minecraft.client.MinecraftClient;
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
        return true;
    }

    static void error(MinecraftClient client, Text message) {
        if (client.player != null) client.player.sendMessage(message.copy().formatted(Formatting.RED), false);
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
