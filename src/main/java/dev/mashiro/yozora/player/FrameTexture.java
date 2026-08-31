package dev.mashiro.yozora.player;

import com.mojang.blaze3d.platform.NativeImage;
import dev.mashiro.yozora.YozoraClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class FrameTexture implements AutoCloseable {
	private static final AtomicInteger COUNTER = new AtomicInteger();

	private final Identifier textureId = Identifier.fromNamespaceAndPath(
			YozoraClient.MOD_ID, "video/frame_" + COUNTER.incrementAndGet());

	private final AtomicBoolean dirty = new AtomicBoolean(false);
	private final Object lock = new Object();
	private volatile boolean closed;

	private ByteBuffer staging;
	private int stagingWidth;
	private int stagingHeight;

	private NativeImage image;
	private DynamicTexture texture;
	private boolean registered;
	private int textureWidth;
	private int textureHeight;
	private boolean hasFrame;
	private volatile long lastUploadMs;
	private boolean announced;
	private boolean uploadWarned;
	private boolean strideWarned;
	private boolean strideNoted;

	private static Field pixelsField;
	private static boolean pixelsFieldChecked;
	private static Method perPixelSetter;
	private static boolean perPixelChecked;

	public Identifier textureId() {
		return hasFrame && !closed ? textureId : null;
	}

	public int width() {
		return textureWidth;
	}

	public int height() {
		return textureHeight;
	}

	public void submit(ByteBuffer source, int width, int height) {
		submit(source, width, height, width * 4);
	}

	public void submit(ByteBuffer source, int width, int height, int pitch) {
		if (source == null || width <= 0 || height <= 0) {
			return;
		}
		int rowBytes = width * 4;
		int stride = pitch >= rowBytes ? pitch : rowBytes;
		long available = source.capacity();
		if (available < (long) stride * height) {
			if (!strideWarned) {
				strideWarned = true;
				YozoraClient.LOGGER.warn("кадр {}x{}: буфер {} байт при шаге строки {} - пропускаю",
						width, height, available, stride);
			}
			return;
		}
		int bytes = rowBytes * height;
		synchronized (lock) {
			if (closed) {
				return;
			}
			if (staging == null || stagingWidth != width || stagingHeight != height) {
				if (staging != null) {
					MemoryUtil.memFree(staging);
				}
				staging = MemoryUtil.memAlloc(bytes);
				stagingWidth = width;
				stagingHeight = height;
			}
			long from = MemoryUtil.memAddress(source);
			long to = MemoryUtil.memAddress(staging);
			if (stride == rowBytes) {
				MemoryUtil.memCopy(from, to, bytes);
			} else {
				if (!strideNoted) {
					strideNoted = true;
					YozoraClient.LOGGER.info("кадр {}x{}: шаг строки {} вместо {} - копирую построчно",
							width, height, stride, rowBytes);
				}
				for (int y = 0; y < height; y++) {
					MemoryUtil.memCopy(from + (long) y * stride, to + (long) y * rowBytes, rowBytes);
				}
			}
		}
		dirty.set(true);
	}

	public void uploadIfDirty() {
		if (closed || !dirty.get()) {
			return;
		}

		int fps = 30;
		try {
			fps = dev.mashiro.yozora.config.ConfigManager.get().maxTextureFps;
		} catch (Exception ignored) {
		}
		long now = System.currentTimeMillis();
		if (fps >= 5) {
			long minGap = Math.max(1L, 1000L / Math.min(120, fps));
			if (now - lastUploadMs < minGap) {
				return;
			}
		}
		if (!dirty.getAndSet(false)) {
			return;
		}
		lastUploadMs = now;
		try {
			synchronized (lock) {
				if (closed || staging == null) {
					return;
				}
				ensureTexture(stagingWidth, stagingHeight);
				copyIntoImage(staging, stagingWidth, stagingHeight);
			}
			texture.upload();
			hasFrame = true;
			if (!announced) {
				announced = true;
				YozoraClient.LOGGER.info("видео пошло: первый кадр {}x{}", textureWidth, textureHeight);
			}
		} catch (Throwable error) {
			if (!uploadWarned) {
				uploadWarned = true;
				YozoraClient.LOGGER.error("не смог загрузить кадр в текстуру: {}", error.toString());
			}
		}
	}

	private void ensureTexture(int width, int height) {
		if (image != null && textureWidth == width && textureHeight == height) {
			return;
		}
		releaseTexture();
		image = new NativeImage(NativeImage.Format.RGBA, width, height, false);
		texture = new DynamicTexture(textureId::toString, image);
		textureWidth = width;
		textureHeight = height;
		Minecraft.getInstance().getTextureManager().register(textureId, texture);
		registered = true;
	}

	private void copyIntoImage(ByteBuffer source, int width, int height) throws Exception {
		long destination = imagePointer(image);
		if (destination != 0L) {
			MemoryUtil.memCopy(MemoryUtil.memAddress(source), destination, (long) width * height * 4);
			if (dev.mashiro.yozora.config.ConfigManager.get().swapRedBlue) {
				swapChannels(destination, width * height);
			}
			return;
		}

		Method setter = perPixelSetter();
		if (setter == null) {
			throw new IllegalStateException("nativeimage: не нашёл способ записать пиксели в этой версии игры");
		}
		long address = MemoryUtil.memAddress(source);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int packed = MemoryUtil.memGetInt(address + ((long) y * width + x) * 4L);
				setter.invoke(image, x, y, packed);
			}
		}
	}

	private static void swapChannels(long address, int pixels) {
		for (int i = 0; i < pixels; i++) {
			long at = address + (long) i * 4L;
			int value = MemoryUtil.memGetInt(at);
			int red = value & 0xFF;
			int blue = (value >>> 16) & 0xFF;
			MemoryUtil.memPutInt(at, (value & 0xFF00FF00) | (blue) | (red << 16));
		}
	}

	private static synchronized long imagePointer(NativeImage image) {
		if (!pixelsFieldChecked) {
			pixelsFieldChecked = true;
			for (Field field : NativeImage.class.getDeclaredFields()) {
				if (field.getType() == long.class) {
					String name = field.getName().toLowerCase();
					if (name.contains("pixel") || name.equals("a") || name.contains("ptr")) {
						try {
							field.setAccessible(true);
							pixelsField = field;
							break;
						} catch (Exception ignored) {
						}
					}
				}
			}
			if (pixelsField == null) {
				YozoraClient.LOGGER.warn("nativeimage: быстрый доступ к памяти недоступен, кадры будут грузиться медленнее");
			}
		}
		if (pixelsField == null) {
			return 0L;
		}
		try {
			return pixelsField.getLong(image);
		} catch (Exception error) {
			return 0L;
		}
	}

	private static synchronized Method perPixelSetter() {
		if (perPixelChecked) {
			return perPixelSetter;
		}
		perPixelChecked = true;
		for (String name : new String[]{"setPixelABGR", "setPixel", "setPixelRGBA"}) {
			try {
				perPixelSetter = NativeImage.class.getMethod(name, int.class, int.class, int.class);
				return perPixelSetter;
			} catch (NoSuchMethodException ignored) {
			}
		}
		return null;
	}

	private void releaseTexture() {
		if (registered) {
			try {
				Minecraft.getInstance().getTextureManager().release(textureId);
			} catch (Exception ignored) {
			}
			registered = false;
		}
		if (texture != null) {
			try {
				texture.close();
			} catch (Exception ignored) {
			}
			texture = null;
		}
		image = null;
		textureWidth = 0;
		textureHeight = 0;
		hasFrame = false;
	}

	@Override
	public void close() {
		synchronized (lock) {
			if (closed) {
				return;
			}
			closed = true;
			hasFrame = false;
		}
		dirty.set(false);
		Minecraft client = Minecraft.getInstance();
		if (client != null && !client.isSameThread()) {
			client.execute(this::freeResources);
			return;
		}
		freeResources();
	}

	private void freeResources() {
		releaseTexture();
		synchronized (lock) {
			if (staging != null) {
				MemoryUtil.memFree(staging);
				staging = null;
			}
			stagingWidth = 0;
			stagingHeight = 0;
		}
	}
}
