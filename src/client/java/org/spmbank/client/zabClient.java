package org.spmbank.client;

import net.fabricmc.api.ClientModInitializer;
import org.spmbank.spapi.OnlineWallet;

public class zabClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        OnlineWallet.initCommand();
        SpmBankKeybinds.init();
    }
}
