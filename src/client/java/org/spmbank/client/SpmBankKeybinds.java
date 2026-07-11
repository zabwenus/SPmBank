package org.spmbank.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.spmbank.mixin.client.GameOptionsAccessor;

import java.util.Arrays;

public final class SpmBankKeybinds {
    private static KeyBinding transferMenuKey;

    private SpmBankKeybinds() {
    }

    public static void init() {
        transferMenuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.spmbank.open_transfer",
                InputUtil.Type.KEYSYM,
                InputUtil.GLFW_KEY_END,
                KeyBinding.Category.create(Identifier.of("spmbank", "controls"))
        ));
        ensureKeyInOptions(MinecraftClient.getInstance().options);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (transferMenuKey.wasPressed()) {
                openTransferScreen(client);
            }
        });
    }

    private static void openTransferScreen(MinecraftClient client) {
        if (client.currentScreen == null) {
            client.setScreen(new TransferScreen());
        }
    }

    private static void ensureKeyInOptions(GameOptions options) {
        if (options == null || Arrays.asList(options.allKeys).contains(transferMenuKey)) {
            return;
        }

        KeyBinding[] allKeys = Arrays.copyOf(options.allKeys, options.allKeys.length + 1);
        allKeys[allKeys.length - 1] = transferMenuKey;

        ((GameOptionsAccessor) options).spmbank$setAllKeys(allKeys);
        KeyBinding.updateKeysByCode();
    }
}
