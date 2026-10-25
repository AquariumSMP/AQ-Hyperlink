package com.judamar.hyperlink.client.xaero;

import java.util.Arrays;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Startup check that the Xaero's mixins really merged: with {@code require = 0} a moved anchor is otherwise silent. */
public final class XaeroHooks {
    private XaeroHooks() {}

    private static final Logger LOGGER = LoggerFactory.getLogger("hyperlink");

    public static void verify() {
        verify(XaeroCompat.WORLD_MAP_ID, XaeroCompat.WORLD_MAP_VERSION, "Xaero's World Map", "xaero.map.gui.GuiMap");
        verify(XaeroCompat.MINIMAP_ID, XaeroCompat.MINIMAP_VERSION, "Xaero's Minimap", "xaero.common.minimap.render.MinimapRenderer");
    }

    private static void verify(String modId, String expected, String name, String target) {
        Optional<String> version = FabricLoader.getInstance().getModContainer(modId)
                .map(c -> c.getMetadata().getVersion().getFriendlyString());
        if (XaeroCompat.verdict(version, expected) != XaeroCompat.Verdict.SUPPORTED) return;
        try {
            // Loading (not initialising) the class is enough for Mixin to transform it.
            Class<?> cls = Class.forName(target, false, XaeroHooks.class.getClassLoader());
            boolean merged = Arrays.stream(cls.getDeclaredMethods()).anyMatch(m -> m.getName().contains("hyperlink$drawRoute"));
            if (merged) {
                LOGGER.info("Hyperlink: {} hook active", name);
            } else {
                LOGGER.warn("Hyperlink: {} hook was not applied; routes will not be drawn on that map", name);
            }
        } catch (ClassNotFoundException | LinkageError e) {
            LOGGER.warn("Hyperlink: could not check the {} hook: {}", name, e.toString());
        }
    }
}
