package dev.mashiro.yozora.render;

import dev.mashiro.yozora.player.AnimePlayer;
import dev.mashiro.yozora.player.PlaybackState;
import dev.mashiro.yozora.player.VlcNatives;

public final class StatusPanel {
	private StatusPanel() {
	}

	public static void render(Painter painter, int x, int top, int width, int areaHeight,
							 PlaybackState state, AnimePlayer player, boolean editMode) {
		boolean installing = VlcNatives.busy();
		boolean waiting = installing || state.loading;
		String text = message(state, player, editMode, installing);
		if (waiting) {
			text = Kaomoji.spinner() + " " + text + Kaomoji.dots();
		}
		String clipped = painter.ellipsize(text, width - 8);
		String face = face(state, player, installing);

		int lineHeight = painter.lineHeight();
		boolean showFace = areaHeight > lineHeight * 2 + 8;
		int block = showFace ? lineHeight * 2 + 3 : lineHeight;
		int blockTop = top + Math.max(0, (areaHeight - block) / 2) - (installing ? 5 : 0);

		int textY = blockTop;
		if (showFace) {
			String clippedFace = painter.ellipsize(face, width - 8);
			int faceY = blockTop + (waiting ? Kaomoji.bounce(2) : 0);
			painter.label(clippedFace, x + Math.max(4, (width - painter.textWidth(clippedFace)) / 2),
					faceY, PlayerOverlay.ACCENT);
			textY = blockTop + lineHeight + 3;
		}
		painter.label(clipped, x + Math.max(4, (width - painter.textWidth(clipped)) / 2), textY,
				PlayerOverlay.DIM);

		if (installing) {
			bar(painter, x, width, textY + lineHeight + 3);
			String wave = painter.ellipsize(Kaomoji.bar(12) + " " + Kaomoji.wave(), width - 8);
			painter.label(wave, x + Math.max(4, (width - painter.textWidth(wave)) / 2),
					textY + lineHeight * 2 + 5, PlayerOverlay.DIM);
		}
	}

	private static String face(PlaybackState state, AnimePlayer player, boolean installing) {
		if (installing || state.loading) {
			return Kaomoji.loading();
		}
		if (!state.statusMessage.isBlank() && player == null) {
			return Kaomoji.error();
		}
		if (player == null) {
			return Kaomoji.idle();
		}
		return Kaomoji.happy();
	}

	private static String message(PlaybackState state, AnimePlayer player, boolean editMode,
								  boolean installing) {
		if (installing) {
			return VlcNatives.statusText();
		}
		if (state.loading) {
			return state.statusMessage.isBlank() ? "гружу серию" : state.statusMessage;
		}
		if (!state.statusMessage.isBlank()) {
			return state.statusMessage;
		}
		if (player != null) {
			return "звук идёт через " + player.backendName();
		}
		return editMode ? "режим перемещения" : "ничего не играет";
	}

	private static void bar(Painter painter, int x, int width, int top) {
		int left = x + Math.max(6, width / 6);
		int right = x + width - Math.max(6, width / 6);
		if (right - left <= 8) {
			return;
		}
		painter.rect(left, top, right, top + 3, PlayerOverlay.TRACK);
		float value = Math.clamp(VlcNatives.progress(), 0f, 1f);
		int filled = Math.round((right - left) * value);
		if (filled > 0) {
			painter.rect(left, top, left + filled, top + 3, PlayerOverlay.ACCENT);
		}
	}
}
