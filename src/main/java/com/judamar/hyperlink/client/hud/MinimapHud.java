package com.judamar.hyperlink.client.hud;

import com.judamar.hyperlink.client.screen.RouteListScreen;
import com.judamar.hyperlink.client.screen.RouteMapWidget;
import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.common.config.MinimapSettings;
import com.judamar.hyperlink.common.model.Dimension;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The active route drawn in a corner of the HUD, on its own: it needs no Xaero's. */
public final class MinimapHud {
    private MinimapHud() {}

    private static final Logger LOGGER = LoggerFactory.getLogger("hyperlink");
    private static final int MARGIN = 6;

    private static net.minecraft.registry.RegistryKey<?> lastKey;
    private static Dimension lastDim;
    private static MinimapSettings settings = MinimapSettings.DEFAULTS;
    private static final RouteMapWidget MAP = new RouteMapWidget(0, 0, 0, 0);

    public static void register() {
        settings = MinimapSettings.load(file(), message -> LOGGER.warn("Hyperlink: {}: {}", file().getFileName(), message));
        HudRenderCallback.EVENT.register(MinimapHud::render);
    }

    /** Forgets the route held for drawing: on joining and leaving a world. */
    public static void reset() {
        MAP.clear();
        lastKey = null;
    }

    public static MinimapSettings settings() {
        return settings;
    }

    /** Applies and saves a change; the screen and the key both go through here. */
    public static void change(UnaryOperator<MinimapSettings> change) {
        settings = change.apply(settings);
        settings.save(file(), message -> LOGGER.warn("Hyperlink: {}", message));
    }

    private static java.nio.file.Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("hyperlink-minimap.json");
    }

    private static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!settings.enabled() || client.options.hudHidden || client.player == null || client.world == null
                || client.currentScreen instanceof RouteListScreen) return;
        var active = ClientState.catalog().active();
        var key = client.world.getRegistryKey();
        if (key != lastKey) { // the string and the lookup only when the dimension changes, not every frame
            lastDim = Dimension.fromWorldId(key.getValue().toString()).orElse(null);
            lastKey = key;
        }
        Dimension dim = lastDim;
        if (active.isEmpty() || dim == null) return;

        int screenW = client.getWindow().getScaledWidth();
        int screenH = client.getWindow().getScaledHeight();
        int size = settings.size();
        boolean right = settings.corner() == MinimapSettings.Corner.TOP_RIGHT
                || settings.corner() == MinimapSettings.Corner.BOTTOM_RIGHT;
        boolean bottom = settings.corner() == MinimapSettings.Corner.BOTTOM_LEFT
                || settings.corner() == MinimapSettings.Corner.BOTTOM_RIGHT;
        MAP.placeOnHud(right ? screenW - size - MARGIN : MARGIN, bottom ? screenH - size - MARGIN : MARGIN,
                size, settings.zoom(), settings.opacity());
        MAP.show(active, dim);
        MAP.render(context, client.textRenderer, tickDelta);
    }
}
