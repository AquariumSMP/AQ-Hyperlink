package com.judamar.hyperlink.client.xaero;

import java.util.Arrays;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Startup check that the World Map mixin really merged: with {@code require = 0} a moved anchor is otherwise silent. */
public final class XaeroHooks {
    private XaeroHooks() {}

    private static final Logger LOGGER = LoggerFactory.getLogger("hyperlink");
    private static final String GUI_MAP = "xaero.map.gui.GuiMap";

    public static void verify() {
        Optional<String> version = FabricLoader.getInstance().getModContainer(XaeroCompat.WORLD_MAP_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString());
        if (XaeroCompat.verdict(version, XaeroCompat.WORLD_MAP_VERSION) != XaeroCompat.Verdict.SUPPORTED) return;
        try {
            // Loading (not initialising) the class is enough for Mixin to transform it.
            Class<?> guiMap = Class.forName(GUI_MAP, false, XaeroHooks.class.getClassLoader());
            boolean merged = Arrays.stream(guiMap.getDeclaredMethods()).anyMatch(m -> m.getName().contains("hyperlink$drawRoute"));
            if (merged) {
                LOGGER.info("Hyperlink: Xaero's World Map hook active");
            } else {
                LOGGER.warn("Hyperlink: Xaero's World Map hook was not applied; routes will not be drawn on that map");
            }
        } catch (ClassNotFoundException | LinkageError e) {
            LOGGER.warn("Hyperlink: could not check the Xaero's World Map hook: {}", e.toString());
        }
    }
}
