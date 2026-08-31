package dev.mashiro.yozora.player;

import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.YozoraConfig;
import net.minecraft.client.Minecraft;

public final class FocusRules {
	private boolean pausedByFocus;

	public void apply(Minecraft client, AnimePlayer player) {
		YozoraConfig cfg = ConfigManager.get();
		boolean focused = client.isWindowActive();

		if (cfg.lowerVolumeWhenUnfocused) {
			player.setVolume(focused ? cfg.volume : quietVolume(cfg));
		}

		if (cfg.pauseWhenUnfocused && !focused) {
			if (player.isPlaying()) {
				player.pause();
				pausedByFocus = true;
			}
		} else if (pausedByFocus && focused) {
			pausedByFocus = false;
			if (!player.isPlaying()) {
				player.play();
			}
		}

		if (cfg.pauseWhenGameMenuOpen && player.isPlaying() && pausingScreen(client)) {
			player.pause();
		}
	}

	public static int quietVolume(YozoraConfig cfg) {
		int percent = Math.clamp(cfg.unfocusedVolumePercent, 10, 100);
		int level = Math.round(cfg.volume * percent / 100f);
		if (cfg.volume > 0) {
			level = Math.max(level, 5);
		}
		return Math.clamp(level, 0, 100);
	}

	private static boolean pausingScreen(Minecraft client) {
		Object screen = client.gui.screen();
		return screen != null && !(screen instanceof KeepPlayingScreen);
	}
}
