package dev.mashiro.yozora.render;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.YozoraConfig;
import dev.mashiro.yozora.player.AnimePlayer;
import dev.mashiro.yozora.player.PlaybackState;
import dev.mashiro.yozora.player.VlcNatives;
import dev.mashiro.yozora.render.controls.ControlPainter;
import dev.mashiro.yozora.render.controls.HoverControls;
import dev.mashiro.yozora.render.controls.Pointer;
import dev.mashiro.yozora.render.icon.IconTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class PlayerOverlay {
	public static final int BACKGROUND = 0xC0101014;
	public static final int BORDER = 0xFF3A3A45;
	public static final int ACCENT = 0xFFFF6699;
	public static final int TEXT = 0xFFFFFFFF;
	public static final int DIM = 0xFFB9B9C6;
	public static final int TRACK = 0xFF2A2A33;

	public static final int TITLE_BAR_HEIGHT = TitleBar.HEIGHT;
	public static final int HANDLE_SIZE = 8;
	public static final int MIN_WIDTH = 120;

	private PlayerOverlay() {
	}

	public static int progressHeight() {
		return ProgressBar.height();
	}

	public static boolean pointerOver() {
		return HoverControls.hoverRect(Minecraft.getInstance()) != null;
	}

	public static boolean progressVisible() {
		return visible(ConfigManager.get().progressMode, pointerOver());
	}

	private static boolean visible(String mode, boolean hovering) {
		if ("off".equals(mode)) {
			return false;
		}
		return "always".equals(mode) || hovering;
	}

	public static int[] bounds(int screenWidth, int screenHeight) {
		YozoraConfig cfg = ConfigManager.get();
		int width = Math.max(MIN_WIDTH, Math.round(cfg.overlayWidth * screenWidth));
		width = Math.min(width, screenWidth - 4);
		int height = totalHeight(width);
		int x = Math.round(cfg.overlayX * screenWidth);
		int y = Math.round(cfg.overlayY * screenHeight);
		x = Math.clamp(x, 2, Math.max(2, screenWidth - width - 2));
		y = Math.clamp(y, 2, Math.max(2, screenHeight - height - 2));
		return new int[]{x, y, width, height};
	}

	public static int totalHeight(int width) {
		return Math.max(24, Math.round(width * aspect()));
	}

	public static float aspect() {
		try {
			AnimePlayer player = YozoraClient.playerManager().player();
			if (player != null && player.frameWidth() > 0 && player.frameHeight() > 0) {
				return Math.clamp(player.frameHeight() / (float) player.frameWidth(), 0.4f, 1.5f);
			}
		} catch (Exception ignored) {
		}
		return 9f / 16f;
	}

	public static boolean inResizeHandle(double mouseX, double mouseY, int[] rect) {
		int handleX = rect[0] + rect[2] - HANDLE_SIZE;
		int handleY = rect[1] + rect[3] - HANDLE_SIZE;
		return mouseX >= handleX && mouseX <= rect[0] + rect[2]
				&& mouseY >= handleY && mouseY <= rect[1] + rect[3];
	}

	public static boolean inside(double mouseX, double mouseY, int[] rect) {
		return mouseX >= rect[0] && mouseX <= rect[0] + rect[2]
				&& mouseY >= rect[1] && mouseY <= rect[1] + rect[3];
	}

	public static void renderHud(Painter painter, int screenWidth, int screenHeight) {
		renderHud(painter, screenWidth, screenHeight, false);
	}

	public static void renderHud(Painter painter, int screenWidth, int screenHeight, boolean editMode) {
		PlaybackState state = YozoraClient.playerManager().state();
		AnimePlayer player = YozoraClient.playerManager().player();

		if (!editMode && player == null && !state.loading && state.statusMessage.isBlank()
				&& !VlcNatives.busy()) {
			return;
		}

		Anim.beginFrame();
		YozoraConfig cfg = ConfigManager.get();
		int[] rect = bounds(screenWidth, screenHeight);

		float hold = Anim.ease(Anim.towards("overlay.hold", HoverControls.holdProgress(), 13f));
		float drag = Anim.easeOut(Anim.towards("overlay.drag", HoverControls.dragging() ? 1f : 0f, 12f));

		float follow = HoverControls.dragging() || editMode ? 42f : 20f;
		int x = Math.round(Anim.towards("overlay.x", rect[0], follow));
		int y = Math.round(Anim.towards("overlay.y", rect[1], follow));
		int width = Math.max(40, Math.round(Anim.towards("overlay.w", rect[2], 16f)));
		int height = Math.max(24, Math.round(Anim.towards("overlay.h", rect[3], 16f)));

		int squeeze = Math.round(hold * 2f * (1f - drag));
		int lift = Math.round(drag * 2f);
		x += squeeze;
		y += squeeze - lift;
		width = Math.max(40, width - squeeze * 2);
		height = Math.max(24, height - squeeze * 2);
		int[] shifted = {x, y, width, height};

		if (drag > 0.02f) {
			Shapes.glow(painter, x, y, x + width, y + height, 3, Anim.fade(ACCENT, drag * 0.8f));
		}

		frame(painter, shifted, cfg, editMode, hold, drag);

		Identifier texture = player == null ? null : player.frameTexture();
		if (texture != null && player.frameWidth() > 0 && player.frameHeight() > 0) {
			video(painter, player, texture, x, y, width, height);
		} else {
			StatusPanel.render(painter, x, y, width, height, state, player, editMode);
		}

		boolean hovering = editMode || pointerOver();
		float titleAlpha = Anim.ease(Anim.towards("title.alpha",
				visible(cfg.titleMode, hovering) ? 1f : 0f, 9f));
		float barAlpha = Anim.ease(Anim.towards("bar.alpha",
				visible(cfg.progressMode, hovering) ? 1f : 0f, 9f));
		if (titleAlpha > 0.02f) {
			TitleBar.render(painter, x, y, width, state, titleAlpha);
		}
		if (barAlpha > 0.02f) {
			ProgressBar.render(painter, x, y, width, height, player, barAlpha);
		}
		ActionFlash.render(painter, shifted);

		handle(painter, shifted, editMode);
		lockShade(painter, shifted);
		dragOverlay(painter, shifted, hold, drag);

		if (editMode) {
			String hint = "перетащи окно · уголок или колёсико - размер · esc - готово";
			painter.label(hint, Math.max(4, (screenWidth - painter.textWidth(hint)) / 2),
					screenHeight - 18, TEXT);
			return;
		}
		hoverControls(painter, shifted);
		chatHint(painter, shifted, screenHeight);
	}

	private static void frame(Painter painter, int[] rect, YozoraConfig cfg, boolean editMode,
							  float hold, float drag) {
		int x = rect[0];
		int y = rect[1];
		int width = rect[2];
		int height = rect[3];
		int alpha = Math.round(Math.clamp(cfg.opacity, 0.15f, 1f) * 255f);
		int background = (BACKGROUND & 0x00FFFFFF) | (Math.min(alpha, 0xC0) << 24);

		Shapes.roundRect(painter, x, y, x + width, y + height, 3, background);
		float accent = Math.max(hold, drag);
		int border = Anim.mix(editMode ? ACCENT : BORDER, ACCENT, accent);
		int thickness = 1 + Math.round(accent);
		Shapes.border(painter, x, y, x + width, y + height, thickness, border);
	}

	private static void video(Painter painter, AnimePlayer player, Identifier texture,
							  int x, int top, int width, int areaHeight) {
		int frameWidth = player.frameWidth();
		int frameHeight = player.frameHeight();
		int areaWidth = Math.max(1, width - 2);
		int areaTop = top + 1;
		int usableHeight = Math.max(1, areaHeight - 2);
		float scale = Math.min(areaWidth / (float) frameWidth, usableHeight / (float) frameHeight);
		int drawWidth = Math.max(1, Math.round(frameWidth * scale));
		int drawHeight = Math.max(1, Math.round(frameHeight * scale));

		if (areaWidth - drawWidth <= 4) {
			drawWidth = areaWidth;
		}
		if (usableHeight - drawHeight <= 4) {
			drawHeight = usableHeight;
		}
		int drawX = x + 1 + (areaWidth - drawWidth) / 2;
		int drawY = areaTop + (usableHeight - drawHeight) / 2;
		painter.image(texture, drawX, drawY, drawWidth, drawHeight, frameWidth, frameHeight);
	}

	private static void handle(Painter painter, int[] rect, boolean editMode) {
		int x = rect[0];
		int y = rect[1];
		int width = rect[2];
		int height = rect[3];
		int color = editMode ? ACCENT : 0x4DFFFFFF;
		for (int i = 1; i <= 3; i++) {
			int offset = i * 3;
			painter.rect(x + width - offset - 1, y + height - 2, x + width - offset + 1, y + height - 1, color);
			painter.rect(x + width - 2, y + height - offset - 1, x + width - 1, y + height - offset + 1, color);
		}
	}

	private static void lockShade(Painter painter, int[] rect) {
		float lock = Anim.ease(Anim.towards("overlay.lock", HoverControls.menuOpen() ? 1f : 0f, 9f));
		if (lock <= 0.02f) {
			return;
		}
		Shapes.roundRect(painter, rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], 3,
				Anim.fade(0x99080810, lock));
		Shapes.border(painter, rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], 1,
				Anim.fade(ACCENT, lock * 0.55f));
	}

	private static void dragOverlay(Painter painter, int[] rect, float hold, float drag) {
		float amount = Math.max(hold, drag);
		if (amount <= 0.03f) {
			return;
		}
		Shapes.roundRect(painter, rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], 3,
				Anim.fade(0x33FF6699, amount));

		int centerX = rect[0] + rect[2] / 2;
		int centerY = rect[1] + rect[3] / 2;
		int size = 10 + Math.round(amount * 6f);
		int plate = size / 2 + 7;
		Shapes.roundRect(painter, centerX - plate, centerY - plate, centerX + plate, centerY + plate, 5,
				Anim.fade(0xB3101014, amount));
		IconTexture.draw(painter, IconTexture.MOVE, centerX - size / 2, centerY - size / 2, size);

		if (drag > 0.03f) {
			float pulse = 0.55f + 0.45f * Anim.pulse(1200L);
			Shapes.corners(painter, rect[0] + 1, rect[1] + 1, rect[0] + rect[2] - 1, rect[1] + rect[3] - 1,
					6, Anim.fade(ACCENT, drag * pulse));
			String hint = "режим перемещения";
			int textWidth = painter.smallTextWidth(hint);
			int textX = rect[0] + Math.max(3, (rect[2] - textWidth) / 2);
			int textY = centerY + plate + 4;
			Shapes.roundRect(painter, textX - 4, textY - 2, textX + textWidth + 4,
					textY + painter.smallLineHeight() + 2, 3, Anim.fade(0xB3101014, drag));
			painter.smallLabel(hint, textX, textY, Anim.fade(0xFFFFD9E8, drag));
			return;
		}

		Shapes.ring(painter, centerX, centerY, plate + 4, hold,
				Anim.fade(TRACK, hold * 0.8f), Anim.fade(ACCENT, hold));
		String hint = "держи - переместить";
		int textWidth = painter.smallTextWidth(hint);
		if (textWidth + 10 < rect[2]) {
			int textX = rect[0] + (rect[2] - textWidth) / 2;
			int textY = centerY + plate + 8;
			painter.smallLabel(hint, textX, textY, Anim.fade(TEXT, hold));
		}
	}

	private static void hoverControls(Painter painter, int[] rect) {
		Minecraft client = Minecraft.getInstance();
		boolean visible = HoverControls.hoverRect(client) != null
				&& !HoverControls.dragging() && !HoverControls.holding();
		float alpha = Anim.ease(Anim.towards("controls.alpha", visible ? 1f : 0f, 10f));
		if (alpha <= 0.02f) {
			return;
		}
		double[] mouse = Pointer.gui(client);
		double mouseX = mouse == null ? -9999 : mouse[0];
		double mouseY = mouse == null ? -9999 : mouse[1];
		ControlPainter.render(painter, rect, mouseX, mouseY, alpha);
	}

	private static void chatHint(Painter painter, int[] rect, int screenHeight) {
		Minecraft client = Minecraft.getInstance();
		boolean chat = HoverControls.chatOpen(client);
		boolean hovering = HoverControls.hoverRect(client) != null;
		float alpha = Anim.ease(Anim.towards("chat.hint", chat && !hovering ? 1f : 0f, 8f));
		if (alpha <= 0.02f) {
			return;
		}
		String text = "наведись на плеер, чтобы появились кнопки";
		int textWidth = painter.smallTextWidth(text);
		int boxWidth = textWidth + 22;
		int left = rect[0] + Math.max(0, (rect[2] - boxWidth) / 2);
		int top = rect[1] + rect[3] + 3;
		if (top + 14 > screenHeight) {
			top = Math.max(1, rect[1] - 15);
		}
		int bottom = top + painter.smallLineHeight() + 5;
		Shapes.roundRect(painter, left, top, left + boxWidth, bottom, 3, Anim.fade(0xB3101014, alpha));
		IconTexture.draw(painter, IconTexture.CHAT, left + 4, top + 2, 9);
		painter.smallLabel(text, left + 16, top + 3, Anim.fade(DIM, alpha));
	}
}
