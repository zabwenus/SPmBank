package org.spmbank.mixin.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spmbank.client.HandledScreenAccess;
import org.spmbank.client.InventoryOreOverlay;

@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin implements HandledScreenAccess {
    @Shadow
    protected int x;

    @Shadow
    protected int y;

    @Shadow
    protected int backgroundWidth;

    @Shadow
    protected int backgroundHeight;

    @Inject(method = "render", at = @At("TAIL"))
    private void spmbank$renderOreOverlay(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if ((Object) this instanceof InventoryScreen || (Object) this instanceof CreativeInventoryScreen) {
            return;
        }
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

    public int spmbank$getX() {
        return x;
    }

    public int spmbank$getY() {
        return y;
    }

    public int spmbank$getBackgroundWidth() {
        return backgroundWidth;
    }

    public int spmbank$getBackgroundHeight() {
        return backgroundHeight;
    }
}
