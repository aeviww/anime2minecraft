package dev.mashiro.yozora.render;

import dev.mashiro.yozora.render.icon.IconTexture;

public final class ActionFlash {
	private static final long LIFE_MS = 620L;

	private static String icon = "";
	private static String label = "";
	private static long startedAt;

	private ActionFlash() {
	}

	public static void show(String iconName, String text) {
		icon = iconName == null ? "" : iconName;
		label = text == null ? "" : text;
		startedAt = System.currentTimeMillis();
	}

	public static void clear() {
		startedAt = 0L;
		icon = "";
		label = "";
	}

	public static void render(Painter painter, int[] rect) {
		if (painter == null || startedAt == 0L || icon.isEmpty() || rect == null) {
			return;
		}
		float life = (System.currentTimeMillis() - startedAt) / (float) LIFE_MS;
		if (life >= 1f) {
			clear();
			return;
		}
		float grow = Anim.easeOut(Math.clamp(life * 2.4f, 0f, 1f));
		float alpha = 1f - Anim.ease(Math.clamp((life - 0.35f) / 0.65f, 0f, 1f));
		if (alpha <= 0.02f) {
			return;
		}

		int centerX = rect[0] + rect[2] / 2;
		int centerY = rect[1] + rect[3] / 2;
		int base = Math.clamp(Math.min(rect[2], rect[3]) / 9, 7, 15);
		int plate = base + Math.round(grow * base * 0.35f);
		Shapes.roundRect(painter, centerX - plate, centerY - plate, centerX + plate, centerY + plate,
				plate / 2, Anim.fade(0xB3101014, alpha * 0.9f));
		Shapes.border(painter, centerX - plate, centerY - plate, centerX + plate, centerY + plate, 1,
				Anim.fade(PlayerOverlay.ACCENT, alpha * 0.55f));

		int size = Math.max(6, Math.round(base * (0.85f + grow * 0.15f)));
		IconTexture.draw(painter, icon, centerX - size / 2, centerY - size / 2, size);

		if (label.isEmpty()) {
			return;
		}
		int textWidth = painter.smallTextWidth(label);
		if (textWidth + 12 > rect[2]) {
			return;
		}
		int textX = centerX - textWidth / 2;
		int textY = centerY + plate + 3;
		int limit = rect[1] + rect[3] - painter.smallLineHeight() - 3;
		if (textY > limit) {
			textY = Math.max(rect[1] + 2, limit);
		}
		Shapes.roundRect(painter, textX - 4, textY - 2, textX + textWidth + 4,
				textY + painter.smallLineHeight() + 2, 3, Anim.fade(0xB3101014, alpha));
		painter.smallLabel(label, textX, textY, Anim.fade(0xFFFFD9E8, alpha));
	}
}
