package dev.mashiro.yozora.source;

import dev.mashiro.yozora.YozoraClient;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

public final class HttpCache {
	private static final int MAX_ENTRIES = 192;
	private static final int MAX_TEXT_LENGTH = 4_000_000;
	private static final Map<String, Entry> MEMORY = new ConcurrentHashMap<>();

	private static volatile Path directory;
	private static volatile boolean directoryFailed;

	private record Entry(String body, long expiresAt) {
	}

	private HttpCache() {
	}

	public static String text(String key) {
		Entry entry = MEMORY.get(key);
		if (entry == null) {
			return null;
		}
		if (entry.expiresAt() < System.currentTimeMillis()) {
			MEMORY.remove(key);
			return null;
		}
		return entry.body();
	}

	public static void putText(String key, String body, long ttlMs) {
		if (body == null || ttlMs <= 0L || body.length() > MAX_TEXT_LENGTH) {
			return;
		}
		if (MEMORY.size() >= MAX_ENTRIES) {
			sweep();
		}
		MEMORY.put(key, new Entry(body, System.currentTimeMillis() + ttlMs));
	}

	private static void sweep() {
		long now = System.currentTimeMillis();
		MEMORY.entrySet().removeIf(entry -> entry.getValue().expiresAt() < now);
		if (MEMORY.size() >= MAX_ENTRIES) {
			MEMORY.clear();
		}
	}

	public static byte[] bytes(String key, long maxAgeMs) {
		Path file = file(key);
		if (file == null || maxAgeMs <= 0L) {
			return null;
		}
		try {
			if (!Files.isRegularFile(file)) {
				return null;
			}
			long age = System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis();
			if (age > maxAgeMs) {
				return null;
			}
			return Files.readAllBytes(file);
		} catch (Exception ignored) {
			return null;
		}
	}

	public static void putBytes(String key, byte[] data) {
		Path file = file(key);
		if (file == null || data == null || data.length == 0 || data.length > 8_000_000) {
			return;
		}
		try {
			Files.write(file, data);
		} catch (Exception ignored) {
		}
	}

	public static void clear() {
		MEMORY.clear();
		Path dir = directory();
		if (dir == null) {
			return;
		}
		try (Stream<Path> files = Files.list(dir)) {
			files.forEach(path -> {
				try {
					Files.deleteIfExists(path);
				} catch (Exception ignored) {
				}
			});
		} catch (Exception ignored) {
		}
	}

	public static int memoryEntries() {
		return MEMORY.size();
	}

	public static int diskFiles() {
		Path dir = directory();
		if (dir == null) {
			return 0;
		}
		try (Stream<Path> files = Files.list(dir)) {
			return (int) files.filter(Files::isRegularFile).count();
		} catch (Exception ignored) {
			return 0;
		}
	}

	public static long diskBytes() {
		Path dir = directory();
		if (dir == null) {
			return 0L;
		}
		try (Stream<Path> files = Files.list(dir)) {
			return files.filter(Files::isRegularFile).mapToLong(path -> {
				try {
					return Files.size(path);
				} catch (Exception ignored) {
					return 0L;
				}
			}).sum();
		} catch (Exception ignored) {
			return 0L;
		}
	}

	public static Path cacheDirectory() {
		return directory();
	}

	public static int clearDisk() {
		Path dir = directory();
		if (dir == null) {
			return 0;
		}
		int removed = 0;
		try (Stream<Path> files = Files.list(dir)) {
			for (Path path : files.toList()) {
				try {
					if (Files.deleteIfExists(path)) {
						removed++;
					}
				} catch (Exception ignored) {
				}
			}
		} catch (Exception ignored) {
		}
		return removed;
	}

	private static Path file(String key) {
		Path dir = directory();
		return dir == null ? null : dir.resolve(hash(key) + ".bin");
	}

	private static Path directory() {
		Path known = directory;
		if (known != null || directoryFailed) {
			return known;
		}
		synchronized (HttpCache.class) {
			if (directory == null && !directoryFailed) {
				try {
					Path dir = FabricLoader.getInstance().getConfigDir().resolve("aniyume-cache");
					Files.createDirectories(dir);
					directory = dir;
				} catch (Exception error) {
					directoryFailed = true;
					YozoraClient.LOGGER.warn("кеш на диске недоступен: {}", error.toString());
				}
			}
		}
		return directory;
	}

	private static String hash(String key) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-1");
			byte[] raw = digest.digest(key.getBytes(StandardCharsets.UTF_8));
			StringBuilder builder = new StringBuilder(raw.length * 2);
			for (byte value : raw) {
				builder.append(String.format("%02x", value & 0xFF));
			}
			return builder.toString();
		} catch (Exception ignored) {
			return Integer.toHexString(key.hashCode()) + "_" + key.length();
		}
	}
}
