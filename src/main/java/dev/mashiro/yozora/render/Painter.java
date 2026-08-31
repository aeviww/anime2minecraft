package dev.mashiro.yozora.render;

import net.minecraft.resources.Identifier;

public interface Painter {
	void rect(int x1, int y1, int x2, int y2, int argb);

	void image(Identifier texture, int x, int y, int width, int height,
			   int textureWidth, int textureHeight);

	void label(String text, int x, int y, int argb);

	int textWidth(String text);

	default void smallLabel(String text, int x, int y, int argb) {
		label(text, x, y, argb);
	}

	default int smallTextWidth(String text) {
		return textWidth(text);
	}

	default int smallLineHeight() {
		return lineHeight();
	}

	default int lineHeight() {
		return 9;
	}

	default String ellipsize(String text, int maxWidth) {
		if (text == null || text.isEmpty() || textWidth(text) <= maxWidth) {
			return text == null ? "" : text;
		}
		String ellipsis = "...";
		int limit = Math.max(0, maxWidth - textWidth(ellipsis));
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < text.length(); i++) {
			if (textWidth(sb.toString() + text.charAt(i)) > limit) {
				break;
			}
			sb.append(text.charAt(i));
		}
		return sb + ellipsis;
	}
}
