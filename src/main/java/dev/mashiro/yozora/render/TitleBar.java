package dev.mashiro.yozora.render;

import dev.mashiro.yozora.player.PlaybackState;

public final class TitleBar {
	public static final int HEIGHT = 12;

	private static final int SHADE = 0x99000000;
	private static final int BADGE = 0x99FF6699;
	private static final int EPISODE = 0xFFFFD9E8;
	private static final int TITLE = 0xFFFFFFFF;

	private TitleBar() {
	}

	public static void render(Painter painter, int x, int y, int width, PlaybackState state) {
		render(painter, x, y, width, state, 1f);
	}

	public static void render(Painter painter, int x, int y, int width, PlaybackState state, float alpha) {
		if (alpha <= 0.02f) {
			return;
		}
		String title = state == null ? "" : state.title();
		String badge = badge(state);
		boolean hasTitle = title != null && !title.isBlank();
		if (!hasTitle && badge.isEmpty()) {
			return;
		}

		int top = y + 1;
		int bottom = y + HEIGHT - 1;
		int textY = top + Math.max(0, ((bottom - top) - painter.smallLineHeight()) / 2);
		if (width < 40) {
			return;
		}

		Shapes.roundRect(painter, x + 1, top, x + width - 1, bottom, 2, Anim.fade(SHADE, alpha));

		int right = x + width - 3;
		int left = x + 4;
		if (!badge.isEmpty()) {
			int badgeWidth = painter.smallTextWidth(badge);
			int badgeLeft = Math.max(left + 12, right - (badgeWidth + 8));
			Shapes.roundRect(painter, badgeLeft, top, right, bottom, 2, Anim.fade(BADGE, alpha));
			painter.smallLabel(badge, badgeLeft + 4, textY, Anim.fade(EPISODE, alpha));
			right = badgeLeft - 4;
		}
		if (hasTitle && right - left > 16) {
			painter.smallLabel(cut(painter, title, right - left), left, textY, Anim.fade(TITLE, alpha));
		}
	}

	private static String cut(Painter painter, String text, int maxWidth) {
		if (painter.smallTextWidth(text) <= maxWidth) {
			return text;
		}
		String tail = "...";
		int limit = Math.max(0, maxWidth - painter.smallTextWidth(tail));
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < text.length(); i++) {
			if (painter.smallTextWidth(sb.toString() + text.charAt(i)) > limit) {
				break;
			}
			sb.append(text.charAt(i));
		}
		return sb + tail;
	}

	private static String badge(PlaybackState state) {
		if (state == null || state.anime == null || state.totalEpisodes <= 1) {
			return "";
		}
		return "эп. " + state.episode + "/" + state.totalEpisodes;
	}
}
