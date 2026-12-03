package com.summy.threat.client.config;

import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

public final class ThreatConfigClient {
	private ThreatConfigClient() {
	}

	public static void register(FMLJavaModLoadingContext context) {
		context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
				() -> new ConfigScreenHandler.ConfigScreenFactory(ThreatConfigScreen::open));
	}
}
