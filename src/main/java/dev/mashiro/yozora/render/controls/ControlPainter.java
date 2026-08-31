package dev.mashiro.yozora.render.controls;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.player.AnimePlayer;
import dev.mashiro.yozora.player.PlaybackState;
import dev.mashiro.yozora.player.PlayerManager;
import dev.mashiro.yozora.render.Anim;
import dev.mashiro.yozora.render.Painter;
import dev.mashiro.yozora.render.PlayerOverlay;
import dev.mashiro.yozora.render.Shapes;
import dev.mashiro.yozora.render.icon.IconTexture;

public final class ControlPainter {
	private static final int PANEL = 0xA80E0E13;
	private static final int PANEL_EDGE = 0x33FFFFFF;
	private static final int HOVER = 0xFFFF6699;
	private static final int IDLE = 0x4C1E1E26;
	private static final int PRESSED = 0xFFC94F7C;

	private ControlPainter() {
	}

	public static void render(Painter painter, int[] rect, double mouseX, double mouseY) {
		render(painter, rect, mouseX, mouseY, 1f);
	}

	public static void render(Painter painter, int[] rect, double mouseX, double mouseY, float alpha) {
		if (alpha <= 0.02f) {
			return;
		}
		PlayerManager manager = YozoraClient.playerManager();
		AnimePlayer player = manager.player();
		PlaybackState state = manager.state();

		float show = Anim.ease(alpha);
		int[][] boxes = ControlLayout.buttons(rect);
		int buttonWidth = ControlLayout.buttonWidth(rect);
		int barHeight = ControlLayout.barHeight(rect);
		int iconSize = ControlLayout.iconSize(rect);

		int slide = Math.round((1f - show) * 4f);
		int inset = Math.round((1f - show) * 3f);
		int top = ControlLayout.barTop(rect) + slide;
		int left = boxes[0][0] - 4 + inset;
		int right = boxes[boxes.length - 1][0] + buttonWidth + 4 - inset;

		Shapes.roundRect(painter, left, top - 3, right, top + barHeight + 3, 4, Anim.fade(PANEL, show));
		Shapes.border(painter, left, top - 3, right, top + barHeight + 3, 1,
				Anim.fade(PANEL_EDGE, show * 0.8f));

		ControlAction hovered = null;
		for (int index = 0; index < boxes.length; index++) {
			ControlAction action = ControlAction.ORDER[index];

			float appear = Anim.ease(Math.clamp(show * 1.32f - index * 0.04f, 0f, 1f));
			int rise = Math.round((1f - appear) * 3f);
			int[] box = {boxes[index][0], top + rise, boxes[index][2], boxes[index][3]};
			if (ControlLayout.inBox(mouseX, mouseY, box)) {
				hovered = action;
			}
			drawButton(painter, action, box, mouseX, mouseY, player, state, appear, iconSize);
		}
		drawInfo(painter, rect, top, hovered, player, state, show);
	}

	private static void drawButton(Painter painter, ControlAction action, int[] box,
									   double mouseX, double mouseY, AnimePlayer player,
									   PlaybackState state, float alpha, int iconSize) {
		if (alpha <= 0.02f) {
			return;
		}
		boolean over = ControlLayout.inBox(mouseX, mouseY, box);
		boolean enabled = ControlLabels.enabled(action, player, state);
		boolean held = HoverControls.pressedAction() == action;

		float glow = Anim.ease(Anim.towards("btn." + action.name(), over && enabled ? 1f : 0f, 11f));
		float press = Anim.ease(Anim.towards("press." + action.name(), held ? 1f : 0f, 19f));
		int base = Anim.mix(IDLE, Anim.fade(HOVER, 0.85f), glow);
		int color = Anim.mix(base, PRESSED, press);
		int shrink = Math.round(press);
		int lift = Math.round(glow * 1.2f) - shrink;

		int x1 = box[0] + shrink;
		int y1 = box[1] + shrink - lift;
		int x2 = box[0] + box[2] - shrink;
		int y2 = box[1] + box[3] - shrink - lift;
		Shapes.roundRect(painter, x1, y1, x2, y2, 3, Anim.fade(color, alpha));
		if (glow > 0.05f) {
			Shapes.border(painter, x1, y1, x2, y2, 1, Anim.fade(0x59FFFFFF, alpha * glow));
		}

		int size = iconSize;
		int iconX = x1 + Math.max(0, (x2 - x1 - size) / 2);
		int iconY = y1 + Math.max(0, (y2 - y1 - size) / 2);
		IconTexture.draw(painter, ControlLabels.icon(action, player), iconX, iconY, size);
		if (!enabled) {
			Shapes.roundRect(painter, x1, y1, x2, y2, 3, Anim.fade(0x8C0E0E13, alpha));
		}
	}

	private static void drawInfo(Painter painter, int[] rect, int top, ControlAction hovered,
								 AnimePlayer player, PlaybackState state, float alpha) {
		String info = hovered == null ? ControlLabels.info(player, state) : ControlLabels.hint(hovered);
		if (info == null || info.isBlank()) {
			return;
		}
		int textWidth = painter.smallTextWidth(info);
		if (textWidth > rect[2] - 8) {
			return;
		}
		int rise = Math.round((1f - alpha) * 2f);
		int textX = rect[0] + Math.max(3, (rect[2] - textWidth) / 2);
		int textY = Math.max(rect[1] + 1, top - painter.smallLineHeight() - 6) + rise;
		Shapes.roundRect(painter, textX - 4, textY - 2, textX + textWidth + 4,
				textY + painter.smallLineHeight() + 2, 3, Anim.fade(0x8C0E0E13, alpha));
		painter.smallLabel(info, textX, textY,
				Anim.fade(hovered == null ? PlayerOverlay.DIM : 0xFFFFD9E8, alpha));
	}
}
