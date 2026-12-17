package com.judamar.hyperlink.client.xaero.mixin;

import com.judamar.hyperlink.client.xaero.XaeroMinimap;
import net.minecraft.client.gui.DrawContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Xaero's Minimap renderer, applied only for the supported version by {@code XaeroMixinPlugin}. Same approach as
 * {@link GuiMapMixin}. {@code @ModifyArgs} (which changes nothing) is used for its view of the call's arguments: the
 * render position and the dimension shown are locals of {@code renderMinimap}, and here they arrive as arguments of
 * {@code MinimapElementOverMapRendererHandler.render(matrices, renderPos, partialTicks, framebuffer, dimScale, dimension)}.
 */
@Pseudo
@Mixin(targets = "xaero.common.minimap.render.MinimapRenderer", remap = false)
public abstract class MinimapMixin {
    @ModifyArgs(
            method = "renderMinimap",
            remap = false,
            require = 0,
            at = @At(value = "INVOKE", target = "Lxaero/hud/minimap/element/render/over/MinimapElementOverMapRendererHandler;render"))
    private void hyperlink$drawRoute(Args args) {
        if (args.get(0) instanceof DrawContext context) XaeroMinimap.drawRoute(this, context.getMatrices(), args.get(1), args.get(5));
    }
}
