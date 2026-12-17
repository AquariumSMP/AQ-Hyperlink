package com.judamar.hyperlink.client.screen;

import com.judamar.hyperlink.common.model.Msg;
import java.util.function.Consumer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** One text field with OK and Cancel; Enter is OK. */
final class TextPromptScreen extends Screen {
    private final Screen parent;
    private final int maxLength;
    private final Consumer<String> onOk;
    private String value;
    private TextFieldWidget field;

    TextPromptScreen(Screen parent, Text title, String initial, int maxLength, Consumer<String> onOk) {
        super(title);
        this.parent = parent;
        this.value = initial;
        this.maxLength = maxLength;
        this.onOk = onOk;
    }

    @Override
    protected void init() {
        field = new TextFieldWidget(textRenderer, width / 2 - 100, height / 2 - 20, 200, 20, title);
        field.setMaxLength(maxLength);
        field.setText(value);
        field.setChangedListener(text -> value = text); // survives a window resize
        addDrawableChild(field);
        setInitialFocus(field);
        addDrawableChild(ButtonWidget.builder(Text.translatable(Msg.GUI_OK), b -> ok())
                .dimensions(width / 2 - 102, height / 2 + 8, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable(Msg.GUI_CANCEL), b -> close())
                .dimensions(width / 2 + 2, height / 2 + 8, 100, 20).build());
    }

    private void ok() {
        client.setScreen(parent); // first: onOk may open another screen
        onOk.accept(value);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && getFocused() == field) {
            ok();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void tick() {
        field.tick();
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, height / 2 - 36, 0xFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }
}
