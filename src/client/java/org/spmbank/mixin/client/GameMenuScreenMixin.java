package org.spmbank.mixin.client;

import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.spmbank.client.TransferScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin extends Screen {
    private static final int BUTTON_SIZE = 20;
    private static final int BUTTON_GAP = 4;
    private static final int RETURN_BUTTON_WIDTH = 204;

    protected GameMenuScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "initWidgets", at = @At("TAIL"))
    private void spmbank$addTransferButton(CallbackInfo ci) {
        int returnButtonX = width / 2 - RETURN_BUTTON_WIDTH / 2;
        int returnButtonY = height / 4 + 48;
        int buttonX = returnButtonX - BUTTON_SIZE - BUTTON_GAP;

        addDrawableChild(ButtonWidget.builder(Text.literal("SP"), button -> client.setScreen(new TransferScreen()))
                .dimensions(buttonX, returnButtonY, BUTTON_SIZE, BUTTON_SIZE)
                .build());
    }
}
