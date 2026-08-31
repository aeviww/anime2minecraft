package dev.mashiro.yozora.gui.controls;

import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.player.PlayerManager;
import org.lwjgl.glfw.GLFW;

public final class ControlKeys {
	private ControlKeys() {
	}

	public static boolean handle(int keyCode, PlayerManager manager) {
		long step = ConfigManager.get().seekStepSeconds * 1000L;
		switch (keyCode) {
			case GLFW.GLFW_KEY_SPACE -> manager.togglePause();
			case GLFW.GLFW_KEY_LEFT -> manager.seekBy(-step);
			case GLFW.GLFW_KEY_RIGHT -> manager.seekBy(step);
			case GLFW.GLFW_KEY_UP -> manager.adjustVolume(10);
			case GLFW.GLFW_KEY_DOWN -> manager.adjustVolume(-10);
			case GLFW.GLFW_KEY_COMMA -> manager.previousEpisode();
			case GLFW.GLFW_KEY_PERIOD -> manager.nextEpisode();
			case GLFW.GLFW_KEY_I -> manager.skipIntro();
			default -> {
				return false;
			}
		}
		return true;
	}
}
