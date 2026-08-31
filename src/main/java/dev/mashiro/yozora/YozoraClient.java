package dev.mashiro.yozora;

import dev.mashiro.yozora.command.YozoraCommand;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.player.PlayerManager;
import dev.mashiro.yozora.player.VlcNatives;
import dev.mashiro.yozora.render.GuiPainter;
import dev.mashiro.yozora.render.PlayerOverlay;
import dev.mashiro.yozora.render.controls.HoverControls;
import dev.mashiro.yozora.source.Sources;
import dev.mashiro.yozora.source.StreamRelay;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class YozoraClient implements ClientModInitializer {
	public static final String MOD_ID = "aniyume";
	public static final Logger LOGGER = LoggerFactory.getLogger("Aniyume");

	private static final Identifier HUD_ELEMENT_ID =
			Identifier.fromNamespaceAndPath(MOD_ID, "player_overlay");

	private static PlayerManager playerManager;

	public static PlayerManager playerManager() {
		if (playerManager == null) {
			playerManager = new PlayerManager();
		}
		return playerManager;
	}

	@Override
	public void onInitializeClient() {
		ConfigManager.load();
		Sources.bootstrap();
		playerManager = new PlayerManager();

		if (ConfigManager.get().autoDownloadVlc) {
			VlcNatives.ensureAsync();
		}
		YozoraKeys.register();
		YozoraCommand.register();

		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, HUD_ELEMENT_ID,
				(graphics, tickCounter) -> renderOverlay((Object) graphics));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			YozoraKeys.handle(client);
			HoverControls.tick(client);
			playerManager().tick();
		});

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			playerManager().stop();
			ConfigManager.save();
			StreamRelay.stop();
			Sources.shutdown();
		});

		LOGGER.info("aniyume готова. клавиши меняются в настройки → управление.");
	}

	private static void renderOverlay(Object graphicsObject) {
		if (!(graphicsObject instanceof GuiGraphicsExtractor graphics)) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (!ConfigManager.get().overlayVisible) {
			return;
		}
		if (ConfigManager.get().hideWhenHudHidden && hudHidden(client)) {
			return;
		}
		if (!playerManager().isActive() && !playerManager().isLoading() && !VlcNatives.busy()) {
			return;
		}
		playerManager().tickRender();
		HoverControls.update(client);
		PlayerOverlay.renderHud(new GuiPainter(graphics),
				client.getWindow().getGuiScaledWidth(),
				client.getWindow().getGuiScaledHeight());
	}

	private static boolean hudHidden(Minecraft client) {
		Object options = client.options;
		for (String name : new String[]{"hideGui", "hideHud"}) {
			try {
				Object value = options.getClass().getField(name).get(options);
				if (value instanceof Boolean flag) {
					return flag;
				}
			} catch (Throwable ignored) {
			}
		}
		return false;
	}
}
