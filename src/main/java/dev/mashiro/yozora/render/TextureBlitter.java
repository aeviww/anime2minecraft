package dev.mashiro.yozora.render;

import dev.mashiro.yozora.YozoraClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Method;

public final class TextureBlitter {
	private static final String[] PIPELINE_CLASSES = {
			"net.minecraft.client.renderer.RenderPipelines",
			"net.minecraft.client.gui.render.state.pip.RenderPipelines",
	};
	private static final String[] PIPELINE_FIELDS = {"GUI_TEXTURED", "GUI_TEXTURED_PREMULTIPLIED_ALPHA"};

	private static Method stretchBlit;

	private static Method fallbackBlit;
	private static Object pipeline;
	private static boolean resolved;
	private static boolean warned;

	private TextureBlitter() {
	}

	public static void blit(GuiGraphicsExtractor graphics, Identifier texture,
							int x, int y, int width, int height,
							int textureWidth, int textureHeight) {
		if (texture == null || width <= 0 || height <= 0) {
			return;
		}
		resolve();
		try {
			if (stretchBlit != null) {
				stretchBlit.invoke(graphics, texture,
						x, y, x + width, y + height,
						0f, 1f, 0f, 1f);
				return;
			}
			if (fallbackBlit == null) {
				return;
			}
			Class<?>[] types = fallbackBlit.getParameterTypes();
			Object[] args = new Object[types.length];

			int[] numbers = {x, y, 0, 0, width, height, width, height, textureWidth, textureHeight};
			int numberIndex = 0;
			for (int i = 0; i < types.length; i++) {
				Class<?> type = types[i];
				if (type.isAssignableFrom(Identifier.class)) {
					args[i] = texture;
				} else if (type == int.class) {
					args[i] = numberIndex < numbers.length ? numbers[numberIndex++] : 0xFFFFFFFF;
				} else if (type == float.class) {
					args[i] = numberIndex < numbers.length ? (float) numbers[numberIndex++] : 0f;
				} else if (type == boolean.class) {
					args[i] = false;
				} else {
					args[i] = pipeline != null && type.isInstance(pipeline) ? pipeline : null;
				}
			}
			fallbackBlit.invoke(graphics, args);
		} catch (Throwable error) {
			if (!warned) {
				warned = true;
				YozoraClient.LOGGER.error("не смог отрисовать кадр (blit): {}", error.toString());
			}
		}
	}

	private static synchronized void resolve() {
		if (resolved) {
			return;
		}
		resolved = true;

		for (String className : PIPELINE_CLASSES) {
			try {
				Class<?> clazz = Class.forName(className);
				for (String fieldName : PIPELINE_FIELDS) {
					try {
						pipeline = clazz.getField(fieldName).get(null);
						break;
					} catch (NoSuchFieldException ignored) {
					}
				}
				if (pipeline != null) {
					break;
				}
			} catch (Throwable ignored) {
			}
		}

		Method widest = null;
		for (Method method : GuiGraphicsExtractor.class.getMethods()) {
			if (!method.getName().equals("blit")) {
				continue;
			}
			Class<?>[] types = method.getParameterTypes();

			if (types.length == 9
					&& types[0].isAssignableFrom(Identifier.class)
					&& types[1] == int.class && types[2] == int.class
					&& types[3] == int.class && types[4] == int.class
					&& types[5] == float.class && types[6] == float.class
					&& types[7] == float.class && types[8] == float.class) {
				stretchBlit = method;
				break;
			}

			boolean hasTexture = false;
			for (Class<?> type : types) {
				if (type.isAssignableFrom(Identifier.class)) {
					hasTexture = true;
				}
			}
			if (!hasTexture) {
				continue;
			}
			if (widest == null || types.length > widest.getParameterTypes().length) {
				widest = method;
			}
		}
		fallbackBlit = widest;

		if (stretchBlit != null) {
			YozoraClient.LOGGER.debug("рисую кадры через blit(identifier, x0, y0, x1, y1, u/v)");
		} else if (fallbackBlit != null) {
			YozoraClient.LOGGER.debug("рисую кадры через blit ({} арг.)", fallbackBlit.getParameterCount());
		} else {
			YozoraClient.LOGGER.error("не нашёл guigraphicsextractor#blit - видео рисоваться не будет");
		}
	}
}
