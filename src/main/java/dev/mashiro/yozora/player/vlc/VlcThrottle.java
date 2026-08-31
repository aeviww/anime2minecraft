package dev.mashiro.yozora.player.vlc;

public final class VlcThrottle {
	private VlcThrottle() {
	}

	public static void breathe(long millis) {
		try {
			if (millis <= 0L) {
				Thread.yield();
			} else {
				Thread.sleep(millis);
			}
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
		}
	}
}
