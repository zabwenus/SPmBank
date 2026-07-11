package org.spmbank.mixin.client;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spmbank.client.InventoryOreOverlay;

@Mixin(CreativeInventoryScreen.class)
public abstract class CreativeInventoryScreenMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void spmbank$renderOreOverlay(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        InventoryOreOverlay.render((HandledScreen<?>) (Object) this, context);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void spmbank$mouseClicked(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        if (InventoryOreOverlay.mouseClicked(click)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void spmbank$mouseDragged(Click click, double offsetX, double offsetY, CallbackInfoReturnable<Boolean> cir) {
        if (InventoryOreOverlay.mouseDragged(click)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void spmbank$mouseReleased(Click click, CallbackInfoReturnable<Boolean> cir) {
        if (InventoryOreOverlay.mouseReleased()) {
            cir.setReturnValue(true);
        }
    }
}
