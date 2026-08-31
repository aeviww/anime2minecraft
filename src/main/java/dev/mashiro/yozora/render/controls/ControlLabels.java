package dev.mashiro.yozora.render.controls;

import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.player.AnimePlayer;
import dev.mashiro.yozora.player.PlaybackState;
import dev.mashiro.yozora.render.icon.IconTexture;

public final class ControlLabels {
	private ControlLabels() {
	}

	public static String icon(ControlAction action, AnimePlayer player) {
		return switch (action) {
			case PREVIOUS -> IconTexture.PREV;
			case BACK -> IconTexture.BACKWARD;
			case PLAY -> player != null && player.isPlaying() ? IconTexture.PAUSE : IconTexture.PLAY;
			case FORWARD -> IconTexture.FORWARD;
			case NEXT -> IconTexture.NEXT;
			case VOLUME_DOWN -> IconTexture.MUTE;
			case VOLUME_UP -> IconTexture.VOLUME;
			case STOP -> IconTexture.STOP;
		};
	}

	public static String hint(ControlAction action) {
		return switch (action) {
			case PREVIOUS -> "предыдущая серия";
			case BACK -> "назад";
			case PLAY -> "пауза / играть";
			case FORWARD -> "вперёд";
			case NEXT -> "следующая серия";
			case VOLUME_DOWN -> "тише";
			case VOLUME_UP -> "громче";
			case STOP -> "стоп";
		};
	}

	public static boolean enabled(ControlAction action, AnimePlayer player, PlaybackState state) {
		return switch (action) {
			case PREVIOUS -> state.hasPrevious();
			case NEXT -> state.hasNext();
			case VOLUME_DOWN, VOLUME_UP, STOP -> true;
			default -> player != null;
		};
	}

	public static String info(AnimePlayer player, PlaybackState state) {
		StringBuilder sb = new StringBuilder();
		if (player != null) {
			sb.append(AnimePlayer.formatTime(player.positionMs()));
			if (player.durationMs() > 0L) {
				sb.append(" / ").append(AnimePlayer.formatTime(player.durationMs()));
			}
		}
		appendSeparator(sb);
		sb.append("громкость ").append(ConfigManager.get().volume).append('%');
		return sb.toString();
	}

	private static void appendSeparator(StringBuilder sb) {
		if (!sb.isEmpty()) {
			sb.append("  ·  ");
		}
	}
}
