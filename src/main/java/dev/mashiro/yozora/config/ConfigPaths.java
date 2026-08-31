package dev.mashiro.yozora.config;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

public final class ConfigPaths {
	private static final String CURRENT = "aniyume.json";
	private static final String LEGACY = "yozora.json";

	private ConfigPaths() {
	}

	public static Path file() {
		Path directory = FabricLoader.getInstance().getConfigDir();
		Path current = directory.resolve(CURRENT);
		if (Files.exists(current)) {
			return current;
		}
		Path legacy = directory.resolve(LEGACY);
		if (Files.exists(legacy)) {
			try {
				Files.copy(legacy, current);
			} catch (Exception ignored) {
				return legacy;
			}
		}
		return current;
	}
}
