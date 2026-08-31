package dev.mashiro.yozora.render.controls;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.YozoraConfig;
import dev.mashiro.yozora.player.PlayerManager;
import dev.mashiro.yozora.render.PlayerOverlay;
import net.minecraft.client.Minecraft;

public final class HoverControls {
	public static final long HOLD_MS = 300L;

	private static boolean pressed;
	private static boolean dragging;
	private static long holdStart;
	private static long dragStart;
	private static double grabX;
	private static double grabY;
	private static double holdX;
	private static double holdY;
	private static ControlAction pressedAction;
	private static boolean pressedProgress;

	private static boolean menuOpen;

	private HoverControls() {
	}

	public static boolean menuOpen() {
		return menuOpen;
	}

	public static void menuOpen(boolean value) {
		if (menuOpen != value) {
			menuOpen = value;
			cancel();
		}
	}

	public static boolean dragging() {
		return dragging;
	}

	public static boolean holding() {
		return holdStart != 0L && !dragging;
	}

	public static float holdProgress() {
		if (dragging) {
			return 1f;
		}
		if (holdStart == 0L) {
			return 0f;
		}
		long elapsed = System.currentTimeMillis() - holdStart;
		return Math.clamp(elapsed / (float) HOLD_MS, 0f, 1f);
	}

	public static float dragProgress() {
		if (!dragging || dragStart == 0L) {
			return 0f;
		}
		return Math.clamp((System.currentTimeMillis() - dragStart) / 220f, 0f, 1f);
	}

	public static double holdPointX() {
		return holdX;
	}

	public static double holdPointY() {
		return holdY;
	}

	public static ControlAction pressedAction() {
		return pressedAction;
	}

	public static boolean chatOpen(Minecraft client) {
		Object screen = screen(client);
		if (screen == null) {
			return false;
		}
		if (screen instanceof dev.mashiro.yozora.player.KeepPlayingScreen) {
			return false;
		}
		Class<?> type = screen.getClass();
		while (type != null && type != Object.class) {
			String name = type.getSimpleName().toLowerCase();
			if (name.contains("chat")) {
				return true;
			}
			type = type.getSuperclass();
		}
		return screen.getClass().getName().toLowerCase().contains("chatscreen");
	}

	private static Object screen(Minecraft client) {
		try {
			return client == null || client.gui == null ? null : client.gui.screen();
		} catch (Throwable ignored) {
			return null;
		}
	}

	private static boolean blocked(Minecraft client) {
		if (menuOpen) {
			return true;
		}
		Object screen = screen(client);
		return screen != null && !chatOpen(client);
	}

	public static int[] hoverRect(Minecraft client) {
		if (client == null || client.getWindow() == null) {
			return null;
		}
		if (!ConfigManager.get().overlayVisible || !Pointer.cursorFree() || blocked(client)) {
			return null;
		}
		PlayerManager manager = YozoraClient.playerManager();
		if (!manager.isActive() && !manager.isLoading()) {
			return null;
		}
		double[] mouse = Pointer.gui(client);
		if (mouse == null) {
			return null;
		}
		int[] rect = bounds(client);
		if (dragging || holdStart != 0L) {
			return rect;
		}

		int padding = chatOpen(client) ? 6 : 0;
		int[] padded = {rect[0] - padding, rect[1] - padding, rect[2] + padding * 2, rect[3] + padding * 2};
		return PlayerOverlay.inside(mouse[0], mouse[1], padded) ? rect : null;
	}

	private static int[] bounds(Minecraft client) {
		return PlayerOverlay.bounds(client.getWindow().getGuiScaledWidth(),
				client.getWindow().getGuiScaledHeight());
	}

	public static void tick(Minecraft client) {
		update(client);
	}

	public static void update(Minecraft client) {
		if (menuOpen && screen(client) == null) {
			menuOpen = false;
		}
		if (client == null || client.getWindow() == null || blocked(client)) {
			cancel();
			pressed = Pointer.leftDown();
			return;
		}
		boolean down = Pointer.leftDown();
		double[] mouse = Pointer.gui(client);
		if (mouse == null) {
			cancel();
			pressed = down;
			return;
		}
		if (down && !pressed) {
			begin(client, mouse);
		} else if (down) {
			hold(client, mouse);
		} else if (pressed) {
			release(client, mouse);
		}
		pressed = down;
	}

	private static void begin(Minecraft client, double[] mouse) {
		cancel();
		int[] rect = hoverRect(client);
		if (rect == null) {
			return;
		}
		ControlAction action = ControlLayout.hit(mouse[0], mouse[1], rect);
		if (action != null) {
			pressedAction = action;
			return;
		}
		if (ControlLayout.onProgress(mouse[0], mouse[1], rect)) {
			pressedProgress = true;
			return;
		}
		if (!PlayerOverlay.inside(mouse[0], mouse[1], rect)) {
			return;
		}
		holdStart = System.currentTimeMillis();
		holdX = mouse[0];
		holdY = mouse[1];
		grabX = mouse[0] - rect[0];
		grabY = mouse[1] - rect[1];
	}

	private static void hold(Minecraft client, double[] mouse) {
		if (holdStart == 0L) {
			return;
		}
		if (!dragging && System.currentTimeMillis() - holdStart >= HOLD_MS) {
			dragging = true;
			dragStart = System.currentTimeMillis();
		}
		if (dragging) {
			move(client, mouse);
		}
	}

	private static void move(Minecraft client, double[] mouse) {
		int screenWidth = client.getWindow().getGuiScaledWidth();
		int screenHeight = client.getWindow().getGuiScaledHeight();
		int[] rect = bounds(client);
		double targetX = mouse[0] - grabX;
		double targetY = mouse[1] - grabY;
		YozoraConfig cfg = ConfigManager.get();
		if (cfg.snapToEdges) {
			targetX = snap(targetX, rect[2], screenWidth);
			targetY = snap(targetY, rect[3], screenHeight);
		}
		float maxX = Math.max(0f, (screenWidth - rect[2]) / (float) screenWidth);
		float maxY = Math.max(0f, (screenHeight - rect[3]) / (float) screenHeight);
		cfg.overlayX = Math.clamp((float) (targetX / screenWidth), 0f, maxX);
		cfg.overlayY = Math.clamp((float) (targetY / screenHeight), 0f, maxY);
	}

	private static double snap(double value, int size, int limit) {
		double threshold = 8.0;
		if (Math.abs(value - 2.0) <= threshold) {
			return 2.0;
		}
		double far = limit - size - 2.0;
		if (Math.abs(value - far) <= threshold) {
			return far;
		}
		double center = (limit - size) / 2.0;
		if (Math.abs(value - center) <= threshold) {
			return center;
		}
		return value;
	}

	private static void release(Minecraft client, double[] mouse) {
		PlayerManager manager = YozoraClient.playerManager();
		if (dragging) {
			ConfigManager.save();
			cancel();
			return;
		}
		int[] rect = hoverRect(client);
		if (rect == null) {
			cancel();
			return;
		}
		if (pressedAction != null) {
			if (pressedAction == ControlLayout.hit(mouse[0], mouse[1], rect)) {
				ControlCommands.apply(pressedAction, manager);
			}
			cancel();
			return;
		}
		if (pressedProgress) {
			if (ControlLayout.onProgress(mouse[0], mouse[1], rect)) {
				ControlCommands.seekToFraction(manager, ControlLayout.fraction(mouse[0], rect));
			}
			cancel();
			return;
		}
		if (holdStart != 0L && PlayerOverlay.inside(mouse[0], mouse[1], rect)) {
			manager.togglePause();
		}
		cancel();
	}

	private static void cancel() {
		dragging = false;
		holdStart = 0L;
		dragStart = 0L;
		pressedAction = null;
		pressedProgress = false;
	}
}
