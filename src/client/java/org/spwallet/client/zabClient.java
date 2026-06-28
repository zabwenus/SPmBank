package org.spwallet.client;

import net.fabricmc.api.ClientModInitializer;
import org.spwallet.spapi.OnlineWallet;

public class zabClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        OnlineWallet.initCommand();
    }
}
