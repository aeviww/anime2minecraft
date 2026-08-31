package dev.mashiro.yozora.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.YozoraConfig;
import dev.mashiro.yozora.gui.MainPanelScreen;
import dev.mashiro.yozora.gui.OverlayEditScreen;
import dev.mashiro.yozora.gui.controls.PlayerControlScreen;
import dev.mashiro.yozora.player.VlcNatives;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class YozoraCommand {
	private YozoraCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			var root = dispatcher.register(
				ClientCommands.literal("aniyume")
						.executes(context -> {
							openPanel();
							return 1;
						})
						.then(ClientCommands.literal("panel").executes(context -> {
							openPanel();
							return 1;
						}))
						.then(ClientCommands.literal("controls").executes(context -> {
							ConfigManager.get().overlayVisible = true;
							Minecraft.getInstance().execute(() ->
									Minecraft.getInstance().gui.setScreen(new PlayerControlScreen(null)));
							return 1;
						}))
						.then(ClientCommands.literal("move").executes(context -> {
							Minecraft.getInstance().execute(() ->
									Minecraft.getInstance().gui.setScreen(new OverlayEditScreen(null)));
							return 1;
						}))
						.then(ClientCommands.literal("stop").executes(context -> {
							YozoraClient.playerManager().stop();
							reply("плеер закрыт");
							return 1;
						}))
						.then(ClientCommands.literal("vlc").executes(context -> {
							VlcNatives.retry();
							reply("библиотека видео: " + VlcNatives.statusText());
							return 1;
						}))
						.then(ClientCommands.literal("overlay").executes(context -> {
							YozoraConfig cfg = ConfigManager.get();
							cfg.overlayVisible = !cfg.overlayVisible;
							ConfigManager.save();
							reply("окно плеера: " + (cfg.overlayVisible ? "вкл" : "выкл"));
							return 1;
						}))
						.then(ClientCommands.literal("quality")
								.then(ClientCommands.argument("value", IntegerArgumentType.integer(144, 2160))
										.executes(context -> {
											int value = IntegerArgumentType.getInteger(context, "value");
											ConfigManager.get().quality = value;
											ConfigManager.save();
											reply("качество: " + value + "p");
											return 1;
										})))
						.then(ClientCommands.literal("provider")
								.then(ClientCommands.argument("id", StringArgumentType.word())
										.executes(context -> {
											String id = StringArgumentType.getString(context, "id");
											ConfigManager.get().defaultProvider = id;
											ConfigManager.save();
											reply("источник: " + id);
											if (dev.mashiro.yozora.source.SourceNotice.needed(id)) {
												dev.mashiro.yozora.source.SourceNotice.markShown(id);
												dev.mashiro.yozora.source.Notices.chat(
														dev.mashiro.yozora.source.SourceNotice.chatText(id));
											}
											return 1;
										})))
						.then(ClientCommands.literal("mirror")
								.then(ClientCommands.argument("url", StringArgumentType.greedyString())
										.executes(context -> {
											String url = StringArgumentType.getString(context, "url").trim();
											ConfigManager.get().animegoMirror = url;
											ConfigManager.save();
											reply("зеркало animego: " + url);
											return 1;
										})))
						.then(ClientCommands.literal("proxy")
								.then(ClientCommands.argument("value", StringArgumentType.greedyString())
										.executes(context -> {
											String value = StringArgumentType.getString(context, "value").trim();
											ConfigManager.get().proxy = "off".equals(value) ? "" : value;
											ConfigManager.save();
											reply("прокси: " + (ConfigManager.get().proxy.isBlank()
													? "выкл" : ConfigManager.get().proxy));
											return 1;
										}))));
			dispatcher.register(ClientCommands.literal("a2m").redirect(root));
			dispatcher.register(ClientCommands.literal("yozora").redirect(root));
		});
	}

	private static void openPanel() {
		Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(new MainPanelScreen()));
	}

	private static void reply(String message) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			client.player.sendSystemMessage(Component.literal("§d[Aniyume]§r " + message));
		} else {
			YozoraClient.LOGGER.info(message);
		}
	}
}
