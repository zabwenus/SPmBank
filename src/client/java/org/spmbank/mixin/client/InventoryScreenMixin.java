package org.spmbank.mixin.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spmbank.client.InventoryOreOverlay;

@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void spmbank$renderOreOverlay(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        InventoryOreOverlay.render((HandledScreen<?>) (Object) this, context);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void spmbank$mouseReleased(Click click, CallbackInfoReturnable<Boolean> cir) {
        if (InventoryOreOverlay.mouseReleased()) {
            cir.setReturnValue(true);
        }
    }
}
