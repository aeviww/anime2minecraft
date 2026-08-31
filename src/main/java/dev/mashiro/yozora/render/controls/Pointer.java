package dev.mashiro.yozora.render.controls;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public final class Pointer {
	private static long cachedWindow;

	private Pointer() {
	}

	private static long window() {
		if (cachedWindow != 0L) {
			return cachedWindow;
		}
		try {
			cachedWindow = GLFW.glfwGetCurrentContext();
		} catch (Throwable ignored) {
			cachedWindow = 0L;
		}
		return cachedWindow;
	}

	public static boolean cursorFree() {
		long handle = window();
		if (handle == 0L) {
			return false;
		}
		try {
			return GLFW.glfwGetInputMode(handle, GLFW.GLFW_CURSOR) == GLFW.GLFW_CURSOR_NORMAL;
		} catch (Throwable ignored) {
			return false;
		}
	}

	public static boolean leftDown() {
		long handle = window();
		if (handle == 0L) {
			return false;
		}
		try {
			return GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		} catch (Throwable ignored) {
			return false;
		}
	}

	public static double[] gui(Minecraft client) {
		long handle = window();
		if (handle == 0L || client == null || client.getWindow() == null) {
			return null;
		}
		try {
			double[] mouseX = new double[1];
			double[] mouseY = new double[1];
			GLFW.glfwGetCursorPos(handle, mouseX, mouseY);
			int[] rawWidth = new int[1];
			int[] rawHeight = new int[1];
			GLFW.glfwGetWindowSize(handle, rawWidth, rawHeight);
			if (rawWidth[0] <= 0 || rawHeight[0] <= 0) {
				return null;
			}
			double scaledX = mouseX[0] * client.getWindow().getGuiScaledWidth() / rawWidth[0];
			double scaledY = mouseY[0] * client.getWindow().getGuiScaledHeight() / rawHeight[0];
			return new double[]{scaledX, scaledY};
		} catch (Throwable ignored) {
			return null;
		}
	}
}
