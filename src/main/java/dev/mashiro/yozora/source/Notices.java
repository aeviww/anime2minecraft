package dev.mashiro.yozora.source;

import dev.mashiro.yozora.YozoraClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class Notices {
	private Notices() {
	}

	public static void chat(String message) {
		try {
			Minecraft client = Minecraft.getInstance();
			if (client != null) {
				client.execute(() -> {
					if (client.player != null) {
						client.player.sendSystemMessage(Component.literal(message));
					} else {
						YozoraClient.LOGGER.info(message);
					}
				});
				return;
			}
		} catch (Throwable ignored) {
		}
		YozoraClient.LOGGER.info(message);
	}
}
