package dev.mashiro.yozora.player.vlc;

import dev.mashiro.yozora.config.ConfigManager;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class VlcInstallation {
	private static final List<String> WINDOWS_LIBRARIES = List.of("libvlc.dll", "libvlccore.dll");

	private VlcInstallation() {
	}

	public static Path detect() {
		for (Path candidate : candidates()) {
			if (installedAt(candidate)) {
				return candidate;
			}
		}
		return null;
	}

	public static boolean installedAt(Path folder) {
		if (folder == null || !Files.isDirectory(folder)) {
			return false;
		}
		if (!VlcPlatform.isWindows()) {
			return Files.exists(folder.resolve("libvlc.so"))
					|| Files.exists(folder.resolve("libvlc.dylib"));
		}
		for (String library : WINDOWS_LIBRARIES) {
			if (!Files.exists(folder.resolve(library))) {
				return false;
			}
		}
		return Files.isDirectory(folder.resolve("plugins"));
	}

	public static List<Path> candidates() {
		List<Path> result = new ArrayList<>();
		String configured = ConfigManager.get().vlcPath;
		if (configured != null && !configured.isBlank()) {
			addIfPresent(result, Path.of(configured.trim()));
		}
		Path root = VlcPlatform.root();
		addIfPresent(result, root);
		if (Files.isDirectory(root)) {
			try (Stream<Path> children = Files.list(root)) {
				children.filter(Files::isDirectory).forEach(child -> addIfPresent(result, child));
			} catch (Exception ignored) {
				return result;
			}
		}
		return result;
	}

	private static void addIfPresent(List<Path> target, Path folder) {
		if (folder != null && Files.isDirectory(folder) && !target.contains(folder)) {
			target.add(folder);
		}
	}
}
