package com.judamar.hyperlink.client.xaero;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Applies each Xaero's mixin only when that mod is installed in exactly the supported version (RNF-004),
 * so any other version or its absence leaves Xaero's untouched and Hyperlink running (RNF-005).
 */
public final class XaeroMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("hyperlink");

    private static Optional<String> installed(String modId) {
        return FabricLoader.getInstance().getModContainer(modId).map(c -> c.getMetadata().getVersion().getFriendlyString());
    }

    private static XaeroCompat.Verdict check(String modId, String name, String expected, boolean log) {
        Optional<String> version = installed(modId);
        XaeroCompat.Verdict verdict = XaeroCompat.verdict(version, expected);
        if (log && verdict == XaeroCompat.Verdict.UNSUPPORTED) LOGGER.warn(XaeroCompat.warning(name, version.get(), expected));
        return verdict;
    }

    @Override
    public void onLoad(String mixinPackage) {
        check(XaeroCompat.WORLD_MAP_ID, "Xaero's World Map", XaeroCompat.WORLD_MAP_VERSION, true);
        check(XaeroCompat.MINIMAP_ID, "Xaero's Minimap", XaeroCompat.MINIMAP_VERSION, true);
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith("GuiMapMixin")) {
            return check(XaeroCompat.WORLD_MAP_ID, "Xaero's World Map", XaeroCompat.WORLD_MAP_VERSION, false) == XaeroCompat.Verdict.SUPPORTED;
        }
        if (mixinClassName.endsWith("MinimapMixin")) {
            return check(XaeroCompat.MINIMAP_ID, "Xaero's Minimap", XaeroCompat.MINIMAP_VERSION, false) == XaeroCompat.Verdict.SUPPORTED;
        }
        return false;
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
