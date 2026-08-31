package dev.mashiro.yozora.render;

import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.player.AnimePlayer;

public final class ProgressBar {
	public static final int COMPACT_HEIGHT = 9;
	public static final int TIME_HEIGHT = 18;

	private static final int SHADE = 0x99000000;
	private static final int BADGE = 0x99FF6699;
	private static final int TOTAL = 0xFFFFD9E8;
	private static final int NOW = 0xFFFFFFFF;
	private static final int TRACK_HEIGHT = 3;
	private static final int SIDE = 4;
	private static final int KNOB = 3;

	private ProgressBar() {
	}

	public static int height() {
		return ConfigManager.get().showProgressTime ? TIME_HEIGHT : COMPACT_HEIGHT;
	}

	public static void render(Painter painter, int x, int y, int width, int height, AnimePlayer player) {
		render(painter, x, y, width, height, player, 1f);
	}

	public static void render(Painter painter, int x, int y, int width, int height,
							  AnimePlayer player, float alpha) {
		if (alpha <= 0.02f || width < 40) {
			return;
		}
		int own = height();
		int bottom = y + height - 1;
		int top = bottom - own + 1;
		int left = x + SIDE;
		int right = x + width - SIDE;
		if (right - left < 12) {
			return;
		}

		Shapes.roundRect(painter, x + 1, top, x + width - 1, bottom, 2, Anim.fade(SHADE, alpha));

		long position = player == null ? 0L : player.positionMs();
		long duration = player == null ? 0L : player.durationMs();
		int trackTop = top + 2;

		if (ConfigManager.get().showProgressTime) {
			int textY = top + 2;
			String now = AnimePlayer.formatTime(position);
			String total = duration > 0L ? AnimePlayer.formatTime(duration) : "";
			painter.smallLabel(now, left, textY, Anim.fade(NOW, alpha));
			if (!total.isEmpty()) {
				int badgeWidth = painter.smallTextWidth(total);
				int badgeLeft = right - (badgeWidth + 6);
				if (badgeLeft > left + painter.smallTextWidth(now) + 6) {
					Shapes.roundRect(painter, badgeLeft, textY - 1, right,
							textY + painter.smallLineHeight() + 1, 2, Anim.fade(BADGE, alpha));
					painter.smallLabel(total, badgeLeft + 3, textY, Anim.fade(TOTAL, alpha));
				}
			}
			trackTop = textY + painter.smallLineHeight() + 3;
		}

		int trackBottom = Math.min(bottom - 1, trackTop + TRACK_HEIGHT);
		if (trackBottom <= trackTop) {
			return;
		}
		Shapes.roundRect(painter, left, trackTop, right, trackBottom, 1,
				Anim.fade(PlayerOverlay.TRACK, alpha));
		if (duration <= 0L) {
			return;
		}
		double ratio = Math.clamp(position / (double) duration, 0.0, 1.0);
		int filled = (int) ((right - left) * ratio);
		if (filled <= 0) {
			return;
		}
		Shapes.roundRect(painter, left, trackTop, left + filled, trackBottom, 1,
				Anim.fade(PlayerOverlay.ACCENT, alpha));
		int knobX = Math.min(right - KNOB, left + filled - KNOB / 2);
		Shapes.roundRect(painter, knobX, trackTop - 1, knobX + KNOB, trackBottom + 1, 1,
				Anim.fade(0xFFFFFFFF, alpha));
	}
}
