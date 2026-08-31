package dev.mashiro.yozora.render;

import com.mojang.blaze3d.platform.NativeImage;
import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.debug.DebugLog;
import dev.mashiro.yozora.source.Http;
import dev.mashiro.yozora.source.HttpCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class RemoteImage {
	private static final Map<String, RemoteImage> CACHE = new ConcurrentHashMap<>();
	private static final AtomicInteger COUNTER = new AtomicInteger();
	private static final int MAX_LIVE = 256;

	private final String url;
	private volatile byte[] payload;
	private volatile boolean failed;
	private Identifier textureId;
	private DynamicTexture texture;
	private int width;
	private int height;

	private RemoteImage(String url) {
		this.url = url;
		Thread worker = new Thread(this::download, "a2m-image");
		worker.setDaemon(true);
		worker.start();
	}

	public static RemoteImage of(String url) {
		if (url == null || url.isBlank()) {
			return null;
		}
		final String key = normalize(url);
		if (key.isBlank()) {
			return null;
		}
		if (CACHE.size() > MAX_LIVE) {
			sweep();
		}
		return CACHE.computeIfAbsent(key, RemoteImage::new);
	}

	private static void sweep() {
		CACHE.entrySet().removeIf(entry -> entry.getValue().failed);
		if (CACHE.size() > MAX_LIVE) {
			CACHE.entrySet().removeIf(entry -> !entry.getValue().ready());
		}
	}

	public static int liveEntries() {
		return CACHE.size();
	}

	public static int diskEntries() {
		return HttpCache.diskFiles();
	}

	public static long diskBytes() {
		return HttpCache.diskBytes();
	}

	public static String cacheSummary() {
		long megabytes = Math.max(0L, diskBytes()) / (1024L * 1024L);
		return diskEntries() + " файлов · " + megabytes + " мб · в памяти " + liveEntries();
	}

	public static String clearDisk() {
		int removed = HttpCache.clearDisk();
		CACHE.clear();
		return "кэш картинок очищен: удалено " + removed + " файлов";
	}

	private static String normalize(String url) {
		String clean = url.trim().replace(" ", "%20");
		if (clean.startsWith("//")) {
			clean = "https:" + clean;
		}
		if (clean.startsWith("/")) {
			clean = "https://animego.me" + clean;
		}
		if (!clean.startsWith("http")) {
			return "";
		}
		if (clean.startsWith("http://")) {
			clean = "https://" + clean.substring(7);
		}
		int fragment = clean.indexOf('#');
		if (fragment > 0) {
			clean = clean.substring(0, fragment);
		}
		String lower = clean.toLowerCase();
		if (lower.endsWith(".webp")) {
			clean = clean.substring(0, clean.length() - 5) + ".jpg";
		}
		return clean;
	}

	private void download() {
		try {
			payload = Http.bytes(url);
		} catch (Throwable error) {
			failed = true;
			DebugLog.error("картинки", "обложка не скачалась: " + url, error);
			YozoraClient.LOGGER.warn("обложка не скачалась: {}", error.toString());
		}
	}

	public boolean failed() {
		return failed;
	}

	public boolean ready() {
		return textureId != null;
	}

	public int width() {
		return width;
	}

	public int height() {
		return height;
	}

	public Identifier texture() {
		if (textureId != null) {
			return textureId;
		}
		byte[] data = payload;
		if (data == null || failed) {
			return null;
		}
		payload = null;
		try (InputStream input = new ByteArrayInputStream(data)) {
			NativeImage image = decode(input);
			width = dimension(image, "getWidth", "width");
			height = dimension(image, "getHeight", "height");
			if (width <= 0 || height <= 0) {
				throw new IllegalStateException("пустая картинка");
			}
			Identifier id = Identifier.fromNamespaceAndPath(YozoraClient.MOD_ID,
					"poster/" + COUNTER.incrementAndGet());
			texture = new DynamicTexture(id::toString, image);
			Minecraft.getInstance().getTextureManager().register(id, texture);
			textureId = id;
		} catch (Throwable error) {
			failed = true;
			YozoraClient.LOGGER.warn("обложку не открыть: {}", error.toString());
		}
		return textureId;
	}

	private static NativeImage decode(InputStream input) throws Exception {
		Method read = NativeImage.class.getMethod("read", InputStream.class);
		Object value = read.invoke(null, input);
		if (value instanceof NativeImage image) {
			return image;
		}
		throw new IllegalStateException("nativeimage вернул не картинку");
	}

	private static int dimension(NativeImage image, String methodName, String fieldName) {
		try {
			Method method = NativeImage.class.getMethod(methodName);
			Object value = method.invoke(image);
			if (value instanceof Integer number) {
				return number;
			}
		} catch (Throwable ignored) {
		}
		try {
			Field field = NativeImage.class.getField(fieldName);
			return field.getInt(image);
		} catch (Throwable ignored) {
		}
		return 0;
	}
}
