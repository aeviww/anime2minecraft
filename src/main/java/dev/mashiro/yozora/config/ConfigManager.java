package dev.mashiro.yozora.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.mashiro.yozora.YozoraClient;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static YozoraConfig config = new YozoraConfig();

	private ConfigManager() {
	}

	public static YozoraConfig get() {
		return config;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("yozora.json");
	}

	public static void load() {
		Path path = file();
		if (!Files.exists(path)) {
			config = new YozoraConfig();
			config.clamp();
			save();
			return;
		}
		try {
			String json = Files.readString(path, StandardCharsets.UTF_8);
			YozoraConfig loaded = GSON.fromJson(json, YozoraConfig.class);
			config = loaded == null ? new YozoraConfig() : loaded;
		} catch (Exception error) {
			YozoraClient.LOGGER.error("не смог прочитать конфиг, беру значения по умолчанию: {}", error.toString());
			config = new YozoraConfig();
		}
		config.clamp();
	}

	public static synchronized void save() {
		config.clamp();
		try {
			Path path = file();
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(config), StandardCharsets.UTF_8);
		} catch (IOException error) {
			YozoraClient.LOGGER.error("не смог сохранить конфиг: {}", error.toString());
		}
	}

	public static synchronized void touchHistory(YozoraConfig.HistoryEntry entry) {
		if (entry == null || entry.mediaId.isBlank()) {
			return;
		}
		entry.updatedAt = System.currentTimeMillis();
		config.history.removeIf(existing -> existing.sameMedia(entry.provider, entry.mediaId));
		config.history.add(0, entry);
		save();
	}

	public static YozoraConfig.HistoryEntry findHistory(String provider, String mediaId) {
		for (YozoraConfig.HistoryEntry entry : config.history) {
			if (entry.sameMedia(provider, mediaId)) {
				return entry;
			}
		}
		return null;
	}
}
