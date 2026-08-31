package dev.mashiro.yozora.render.controls;

import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.YozoraConfig;
import dev.mashiro.yozora.player.AnimePlayer;
import dev.mashiro.yozora.player.PlayerManager;

public final class ControlCommands {
	private ControlCommands() {
	}

	public static void apply(ControlAction action, PlayerManager manager) {
		YozoraConfig cfg = ConfigManager.get();
		long step = cfg.seekStepSeconds * 1000L;
		switch (action) {
			case PREVIOUS -> manager.previousEpisode();
			case BACK -> manager.seekBy(-step);
			case PLAY -> manager.togglePause();
			case FORWARD -> manager.seekBy(step);
			case NEXT -> manager.nextEpisode();
			case VOLUME_DOWN -> manager.adjustVolume(-10);
			case VOLUME_UP -> manager.adjustVolume(10);
			case STOP -> manager.stop();
		}
	}

	public static void seekToFraction(PlayerManager manager, double value) {
		AnimePlayer player = manager.player();
		if (player == null) {
			return;
		}
		long duration = player.durationMs();
		if (duration <= 0L) {
			return;
		}
		player.seekTo(Math.round(duration * Math.clamp(value, 0.0, 1.0)));
	}
}
