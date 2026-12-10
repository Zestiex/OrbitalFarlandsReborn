package com.zestiex.templatemod.command;

import com.zestiex.templatemod.TemplateMod;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * Registers the example {@code /templatemod} server command.
 */
public final class TemplateCommand {
	private TemplateCommand() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				dispatcher.register(
						Commands.literal("templatemod")
								.executes(context -> {
									context.getSource().sendSuccess(
											() -> Component.literal("[" + TemplateMod.MOD_ID + "] Server-side mod is active!"),
											false
									);
									return 1;
								})
				)
		);
	}
}
