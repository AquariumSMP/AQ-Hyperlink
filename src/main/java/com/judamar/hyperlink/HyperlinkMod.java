package com.judamar.hyperlink;

import com.judamar.hyperlink.server.HyperlinkServer;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class HyperlinkMod implements ModInitializer {
    public static final String MOD_ID = "hyperlink";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        HyperlinkServer.init();
        LOGGER.info("Hyperlink loaded");
    }
}
