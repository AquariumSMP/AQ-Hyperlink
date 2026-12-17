package com.judamar.hyperlink.client.screen;

import com.judamar.hyperlink.client.hud.MinimapHud;
import com.judamar.hyperlink.common.config.MinimapSettings;
import com.judamar.hyperlink.common.model.Msg;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;

/** Each button cycles one setting of the HUD minimap and saves it at once. */
final class MinimapSettingsScreen extends Screen {
    private final Screen parent;

    MinimapSettingsScreen(Screen parent) {
        super(Text.translatable(Msg.GUI_MINIMAP_TITLE));
        this.parent = parent;
    }

    @Override
    protected void init() {
        MinimapSettings s = MinimapHud.settings();
        int x = width / 2 - 100;
        int y = height / 2 - 62;
        row(x, y, Text.translatable(Msg.GUI_MINIMAP_SHOW, Text.translatable(s.enabled() ? Msg.GUI_MINIMAP_ON : Msg.GUI_MINIMAP_OFF)),
                MinimapSettings::toggled);
        row(x, y + 24, Text.translatable(Msg.GUI_MINIMAP_CORNER, Text.translatable(switch (s.corner()) {
            case TOP_LEFT -> Msg.GUI_MINIMAP_TOP_LEFT;
            case TOP_RIGHT -> Msg.GUI_MINIMAP_TOP_RIGHT;
            case BOTTOM_LEFT -> Msg.GUI_MINIMAP_BOTTOM_LEFT;
            case BOTTOM_RIGHT -> Msg.GUI_MINIMAP_BOTTOM_RIGHT;
        })), MinimapSettings::nextCorner);
        row(x, y + 48, Text.translatable(Msg.GUI_MINIMAP_SIZE, s.size()), MinimapSettings::nextSize);
        row(x, y + 72, s.zoom() == 0 ? Text.translatable(Msg.GUI_MINIMAP_ZOOM_FIT)
                : Text.translatable(Msg.GUI_MINIMAP_ZOOM, s.zoom()), MinimapSettings::nextZoom);
        row(x, y + 96, Text.translatable(Msg.GUI_MINIMAP_OPACITY, s.opacity()), MinimapSettings::nextOpacity);
        addDrawableChild(ButtonWidget.builder(Text.translatable(Msg.GUI_CLOSE), b -> close())
                .dimensions(x, y + 126, 200, 20).build());
    }

    private void row(int x, int y, Text label, UnaryOperator<MinimapSettings> change) {
        addDrawableChild(ButtonWidget.builder(label, b -> {
            MinimapHud.change(change);
            clearAndInit();
        }).dimensions(x, y, 200, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, height / 2 - 82, 0xFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
