package dev.mashiro.yozora;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.YozoraConfig;
import dev.mashiro.yozora.gui.MainPanelScreen;
import dev.mashiro.yozora.gui.OverlayEditScreen;
import dev.mashiro.yozora.gui.controls.PlayerControlScreen;
import dev.mashiro.yozora.player.PlayerManager;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public final class YozoraKeys {
	private static final float[] WIDTH_PRESETS = {0.22f, 0.30f, 0.42f, 0.58f};

	public static KeyMapping openPanel;
	public static KeyMapping togglePlay;
	public static KeyMapping toggleOverlay;
	public static KeyMapping movePlayer;
	public static KeyMapping cycleSize;
	public static KeyMapping volumeUp;
	public static KeyMapping volumeDown;
	public static KeyMapping seekBack;
	public static KeyMapping seekForward;
	public static KeyMapping previousEpisode;
	public static KeyMapping nextEpisode;
	public static KeyMapping skipIntro;
	public static KeyMapping playerControls;
	public static KeyMapping playbackSpeed;

	private YozoraKeys() {
	}

	public static void register() {
		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath(YozoraClient.MOD_ID, "main"));

		openPanel = bind("open_panel", GLFW.GLFW_KEY_O, category);
		togglePlay = bind("toggle_play", GLFW.GLFW_KEY_P, category);
		toggleOverlay = bind("toggle_overlay", GLFW.GLFW_KEY_GRAVE_ACCENT, category);
		movePlayer = bind("move_player", GLFW.GLFW_KEY_M, category);
		cycleSize = bind("cycle_size", GLFW.GLFW_KEY_HOME, category);
		volumeUp = bind("volume_up", GLFW.GLFW_KEY_EQUAL, category);
		volumeDown = bind("volume_down", GLFW.GLFW_KEY_MINUS, category);
		seekBack = bind("seek_back", GLFW.GLFW_KEY_LEFT_BRACKET, category);
		seekForward = bind("seek_forward", GLFW.GLFW_KEY_RIGHT_BRACKET, category);
		previousEpisode = bind("previous_episode", GLFW.GLFW_KEY_COMMA, category);
		nextEpisode = bind("next_episode", GLFW.GLFW_KEY_PERIOD, category);
		skipIntro = bind("skip_intro", GLFW.GLFW_KEY_INSERT, category);
		playerControls = bind("player_controls", GLFW.GLFW_KEY_K, category);
		playbackSpeed = bind("playback_speed", GLFW.GLFW_KEY_SEMICOLON, category);
	}

	private static KeyMapping bind(String name, int defaultKey, KeyMapping.Category category) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key." + YozoraClient.MOD_ID + "." + name,
				InputConstants.Type.KEYSYM,
				defaultKey,
				category));
	}

	public static void handle(Minecraft client) {
		if (openPanel == null) {
			return;
		}
		PlayerManager manager = YozoraClient.playerManager();
		YozoraConfig cfg = ConfigManager.get();

		while (openPanel.consumeClick()) {
			client.gui.setScreen(new MainPanelScreen());
		}
		while (movePlayer.consumeClick()) {
			cfg.overlayVisible = true;
			client.gui.setScreen(new OverlayEditScreen(null));
		}
		while (togglePlay.consumeClick()) {
			manager.togglePause();
		}
		while (toggleOverlay.consumeClick()) {
			cfg.overlayVisible = !cfg.overlayVisible;
			ConfigManager.save();
		}
		while (cycleSize.consumeClick()) {
			cfg.overlayWidth = nextWidth(cfg.overlayWidth);
			ConfigManager.save();
		}
		while (volumeUp.consumeClick()) {
			manager.adjustVolume(10);
		}
		while (volumeDown.consumeClick()) {
			manager.adjustVolume(-10);
		}
		while (seekBack.consumeClick()) {
			manager.seekBy(-cfg.seekStepSeconds * 1000L);
		}
		while (seekForward.consumeClick()) {
			manager.seekBy(cfg.seekStepSeconds * 1000L);
		}
		while (previousEpisode.consumeClick()) {
			manager.previousEpisode();
		}
		while (nextEpisode.consumeClick()) {
			manager.nextEpisode();
		}
		while (skipIntro.consumeClick()) {
			manager.skipIntro();
		}
		while (playbackSpeed.consumeClick()) {
			manager.adjustSpeed(1);
		}
		while (playerControls.consumeClick()) {
			cfg.overlayVisible = true;
			client.gui.setScreen(new PlayerControlScreen(null));
		}
	}

	private static float nextWidth(float current) {
		for (float preset : WIDTH_PRESETS) {
			if (current < preset - 0.005f) {
				return preset;
			}
		}
		return WIDTH_PRESETS[0];
	}
}
