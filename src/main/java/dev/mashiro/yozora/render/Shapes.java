package dev.mashiro.yozora.render;

public final class Shapes {
	private Shapes() {
	}

	public static void roundRect(Painter painter, int x1, int y1, int x2, int y2, int argb) {
		roundRect(painter, x1, y1, x2, y2, 2, argb);
	}

	public static void roundRect(Painter painter, int x1, int y1, int x2, int y2, int radius, int argb) {
		if (painter == null || x2 <= x1 || y2 <= y1) {
			return;
		}
		int half = Math.min((x2 - x1) / 2, (y2 - y1) / 2);
		int r = Math.clamp(radius, 0, Math.max(0, half));
		if (r == 0) {
			painter.rect(x1, y1, x2, y2, argb);
			return;
		}
		painter.rect(x1, y1 + r, x2, y2 - r, argb);
		for (int i = 0; i < r; i++) {
			double dy = r - i - 0.5;
			int dx = r - (int) Math.round(Math.sqrt(Math.max(0.0, r * (double) r - dy * dy)));
			painter.rect(x1 + dx, y1 + i, x2 - dx, y1 + i + 1, argb);
			painter.rect(x1 + dx, y2 - i - 1, x2 - dx, y2 - i, argb);
		}
	}

	public static void border(Painter painter, int x1, int y1, int x2, int y2, int thickness, int argb) {
		if (painter == null || x2 <= x1 || y2 <= y1) {
			return;
		}
		int t = Math.max(1, thickness);
		painter.rect(x1 + 1, y1, x2 - 1, y1 + t, argb);
		painter.rect(x1 + 1, y2 - t, x2 - 1, y2, argb);
		painter.rect(x1, y1 + 1, x1 + t, y2 - 1, argb);
		painter.rect(x2 - t, y1 + 1, x2, y2 - 1, argb);
	}

	public static void corners(Painter painter, int x1, int y1, int x2, int y2, int length, int argb) {
		if (painter == null) {
			return;
		}
		int len = Math.max(2, length);
		painter.rect(x1, y1, x1 + len, y1 + 1, argb);
		painter.rect(x1, y1, x1 + 1, y1 + len, argb);
		painter.rect(x2 - len, y1, x2, y1 + 1, argb);
		painter.rect(x2 - 1, y1, x2, y1 + len, argb);
		painter.rect(x1, y2 - 1, x1 + len, y2, argb);
		painter.rect(x1, y2 - len, x1 + 1, y2, argb);
		painter.rect(x2 - len, y2 - 1, x2, y2, argb);
		painter.rect(x2 - 1, y2 - len, x2, y2, argb);
	}

	public static void ring(Painter painter, int centerX, int centerY, int radius,
							float progress, int track, int fill) {
		if (painter == null || radius <= 1) {
			return;
		}
		int segments = 28;
		int lit = Math.round(segments * Math.clamp(progress, 0f, 1f));
		for (int i = 0; i < segments; i++) {
			double angle = -Math.PI / 2.0 + i * 2.0 * Math.PI / segments;
			int px = centerX + (int) Math.round(Math.cos(angle) * radius);
			int py = centerY + (int) Math.round(Math.sin(angle) * radius);
			int color = i < lit ? fill : track;
			painter.rect(px - 1, py - 1, px + 1, py + 1, color);
		}
	}

	public static void glow(Painter painter, int x1, int y1, int x2, int y2, int layers, int argb) {
		for (int i = 1; i <= Math.max(1, layers); i++) {
			int alpha = ((argb >>> 24) & 0xFF) / (i + 1);
			int color = (argb & 0x00FFFFFF) | (alpha << 24);
			border(painter, x1 - i, y1 - i, x2 + i, y2 + i, 1, color);
		}
	}
}
