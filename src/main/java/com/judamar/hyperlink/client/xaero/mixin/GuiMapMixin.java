package com.judamar.hyperlink.client.xaero.mixin;

import com.judamar.hyperlink.client.xaero.XaeroWorldMap;
import net.minecraft.client.gui.DrawContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Xaero's World Map screen ({@code @Pseudo}: the class is not on our classpath), applied only for the supported version by {@code XaeroMixinPlugin}. The target is
 * named by string (Xaero's is not a dependency), so its members are read by reflection in {@link XaeroWorldMap}
 * instead of with {@code @Shadow}, whose absence would fail the class load. {@code require = 0}: if the anchor
 * ever moves the route simply isn't drawn.
 */
@Pseudo
@Mixin(targets = "xaero.map.gui.GuiMap", remap = false)
public abstract class GuiMapMixin {
    @Inject(
            method = {"method_25394", "render"}, // intermediary in production, named in the dev environment
            remap = false,
            require = 0,
            at = @At(value = "INVOKE", target = "Lxaero/map/element/MapElementRenderHandler;render", shift = At.Shift.BEFORE))
    private void hyperlink$drawRoute(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        XaeroWorldMap.drawRoute(this, context.getMatrices());
    }
}
