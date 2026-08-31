package dev.mashiro.yozora.render.controls;

import dev.mashiro.yozora.render.PlayerOverlay;

public final class ControlLayout {
	public static final int BAR_HEIGHT = 12;
	public static final int BUTTON_WIDTH = 13;
	public static final int MIN_BUTTON = 8;
	public static final int GAP = 1;

	private ControlLayout() {
	}

	public static boolean hovered(double mouseX, double mouseY, int[] rect) {
		return PlayerOverlay.inside(mouseX, mouseY, rect);
	}

	public static int buttonWidth(int[] rect) {
		int count = ControlAction.ORDER.length;
		int available = rect[2] - 10 - (count - 1) * GAP;
		return Math.clamp(available / Math.max(1, count), MIN_BUTTON, BUTTON_WIDTH);
	}

	public static int barHeight(int[] rect) {
		return Math.clamp(buttonWidth(rect) - 1, 9, BAR_HEIGHT);
	}

	public static int iconSize(int[] rect) {
		int width = buttonWidth(rect);
		if (width >= 13) {
			return 9;
		}
		if (width >= 11) {
			return 8;
		}
		if (width >= 9) {
			return 7;
		}
		return 6;
	}

	public static int barTop(int[] rect) {
		int bottom = rect[1] + rect[3]
				- (PlayerOverlay.progressVisible() ? PlayerOverlay.progressHeight() : 0);
		return Math.max(rect[1] + 1, bottom - barHeight(rect) - 2);
	}

	public static int[][] buttons(int[] rect) {
		int count = ControlAction.ORDER.length;
		int buttonWidth = buttonWidth(rect);
		int barHeight = barHeight(rect);
		int total = count * buttonWidth + (count - 1) * GAP;
		int startX = rect[0] + Math.max(2, (rect[2] - total) / 2);
		int top = barTop(rect);
		int[][] boxes = new int[count][];
		for (int index = 0; index < count; index++) {
			boxes[index] = new int[]{startX + index * (buttonWidth + GAP), top, buttonWidth, barHeight};
		}
		return boxes;
	}

	public static ControlAction hit(double mouseX, double mouseY, int[] rect) {
		int[][] boxes = buttons(rect);
		for (int index = 0; index < boxes.length; index++) {
			if (inBox(mouseX, mouseY, boxes[index])) {
				return ControlAction.ORDER[index];
			}
		}
		return null;
	}

	public static boolean onProgress(double mouseX, double mouseY, int[] rect) {
		if (!PlayerOverlay.progressVisible()) {
			return false;
		}
		int top = rect[1] + rect[3] - PlayerOverlay.progressHeight();
		return mouseX >= rect[0] && mouseX <= rect[0] + rect[2]
				&& mouseY >= top && mouseY <= rect[1] + rect[3];
	}

	public static double fraction(double mouseX, int[] rect) {
		double left = rect[0] + 3.0;
		double right = rect[0] + rect[2] - 3.0;
		if (right - left <= 1.0) {
			return 0.0;
		}
		return Math.clamp((mouseX - left) / (right - left), 0.0, 1.0);
	}

	public static boolean inBox(double mouseX, double mouseY, int[] box) {
		return mouseX >= box[0] && mouseX <= box[0] + box[2]
				&& mouseY >= box[1] && mouseY <= box[1] + box[3];
	}
}
