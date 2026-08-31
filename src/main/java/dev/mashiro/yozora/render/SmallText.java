package dev.mashiro.yozora.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.lang.reflect.Method;

public final class SmallText {
	public static final float SCALE = 0.7f;

	private static Method poseMethod;
	private static boolean poseChecked;
	private static Method pushMethod;
	private static Method popMethod;
	private static Method scaleMethod;
	private static Method translateMethod;
	private static boolean stackChecked;
	private static boolean unsupported;

	private SmallText() {
	}

	public static int width(String text) {
		int plain = Minecraft.getInstance().font.width(text);
		return unsupported ? plain : Math.round(plain * SCALE);
	}

	public static int lineHeight() {
		int plain = Minecraft.getInstance().font.lineHeight;
		return unsupported ? plain : Math.round(plain * SCALE);
	}

	public static void draw(GuiGraphicsExtractor graphics, String text, int x, int y, int argb) {
		if (text == null || text.isEmpty()) {
			return;
		}
		if (unsupported || !drawScaled(graphics, text, x, y, argb)) {
			unsupported = true;
			graphics.text(Minecraft.getInstance().font, text, x, y, argb, true);
		}
	}

	private static boolean drawScaled(GuiGraphicsExtractor graphics, String text, int x, int y, int argb) {
		Object stack = poseStack(graphics);
		if (stack == null) {
			return false;
		}
		prepare(stack);
		if (pushMethod == null || popMethod == null || scaleMethod == null || translateMethod == null) {
			return false;
		}
		try {
			pushMethod.invoke(stack);
			try {
				invokeTranslate(stack, x, y);
				invokeScale(stack);
				graphics.text(Minecraft.getInstance().font, text, 0, 0, argb, true);
			} finally {
				popMethod.invoke(stack);
			}
			return true;
		} catch (Throwable error) {
			return false;
		}
	}

	private static void invokeTranslate(Object stack, int x, int y) throws Exception {
		if (translateMethod.getParameterCount() == 2) {
			translateMethod.invoke(stack, (float) x, (float) y);
		} else {
			translateMethod.invoke(stack, (float) x, (float) y, 0f);
		}
	}

	private static void invokeScale(Object stack) throws Exception {
		if (scaleMethod.getParameterCount() == 2) {
			scaleMethod.invoke(stack, SCALE, SCALE);
		} else {
			scaleMethod.invoke(stack, SCALE, SCALE, 1f);
		}
	}

	private static Object poseStack(GuiGraphicsExtractor graphics) {
		if (!poseChecked) {
			poseChecked = true;
			for (String name : new String[]{"pose", "getMatrices", "matrices"}) {
				try {
					Method method = graphics.getClass().getMethod(name);
					method.setAccessible(true);
					poseMethod = method;
					break;
				} catch (Throwable ignored) {
				}
			}
		}
		if (poseMethod == null) {
			return null;
		}
		try {
			return poseMethod.invoke(graphics);
		} catch (Throwable error) {
			return null;
		}
	}

	private static void prepare(Object stack) {
		if (stackChecked) {
			return;
		}
		stackChecked = true;
		Class<?> type = stack.getClass();
		pushMethod = zeroArg(type, "pushMatrix", "pushPose", "push");
		popMethod = zeroArg(type, "popMatrix", "popPose", "pop");
		scaleMethod = numeric(type, "scale");
		translateMethod = numeric(type, "translate");
	}

	private static Method zeroArg(Class<?> type, String... names) {
		for (String name : names) {
			try {
				Method method = type.getMethod(name);
				method.setAccessible(true);
				return method;
			} catch (Throwable ignored) {
			}
		}
		return null;
	}

	private static Method numeric(Class<?> type, String name) {
		Method best = null;
		for (Method method : type.getMethods()) {
			if (!method.getName().equals(name)) {
				continue;
			}
			Class<?>[] params = method.getParameterTypes();
			if (params.length < 2 || params.length > 3) {
				continue;
			}
			boolean floats = true;
			for (Class<?> param : params) {
				if (param != float.class) {
					floats = false;
					break;
				}
			}
			if (!floats) {
				continue;
			}
			if (best == null || params.length < best.getParameterCount()) {
				best = method;
			}
		}
		if (best != null) {
			best.setAccessible(true);
		}
		return best;
	}
}
