package com.zestiex.templatemod;

import com.zestiex.templatemod.command.TemplateCommand;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dedicated server entrypoint for Template Mod (Minecraft 26.3).
 */
public class TemplateMod implements DedicatedServerModInitializer {
	public static final String MOD_ID = "template_mod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitializeServer() {
		TemplateCommand.register();

		ServerLifecycleEvents.SERVER_STARTED.register(server ->
				LOGGER.info("{} ready on dedicated server", MOD_ID)
		);

		LOGGER.info("{} initialized", MOD_ID);
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
