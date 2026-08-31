package dev.mashiro.yozora.player;

import dev.mashiro.yozora.source.AnimeModels;
import net.minecraft.resources.Identifier;

public interface AnimePlayer extends AutoCloseable {
	void open(AnimeModels.Stream stream, long startMs);

	void play();

	void pause();

	default void togglePause() {
		if (isPlaying()) {
			pause();
		} else {
			play();
		}
	}

	void stop();

	boolean isPlaying();

	boolean isFinished();

	long positionMs();

	long durationMs();

	void seekTo(long positionMs);

	default void seekBy(long deltaMs) {
		long duration = durationMs();
		long target = Math.max(0L, positionMs() + deltaMs);
		if (duration > 0L) {
			target = Math.min(target, duration - 1000L);
		}
		seekTo(target);
	}

	void setVolume(int volume);

	default void setSpeed(float speed) {
	}

	default float speed() {
		return 1.0f;
	}

	default Identifier frameTexture() {
		return null;
	}

	default int frameWidth() {
		return 0;
	}

	default int frameHeight() {
		return 0;
	}

	default void tickRender() {
	}

	default boolean videoStalled() {
		return false;
	}

	String backendName();

	@Override
	void close();

	static String formatTime(long ms) {
		if (ms < 0L) {
			ms = 0L;
		}
		long totalSeconds = ms / 1000L;
		long hours = totalSeconds / 3600L;
		long minutes = (totalSeconds % 3600L) / 60L;
		long seconds = totalSeconds % 60L;
		return hours > 0L
				? String.format("%d:%02d:%02d", hours, minutes, seconds)
				: String.format("%d:%02d", minutes, seconds);
	}
}
