package dev.mashiro.yozora.player.vlc;

import com.sun.jna.NativeLibrary;
import com.sun.jna.platform.win32.Kernel32;
import dev.mashiro.yozora.YozoraClient;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

public final class VlcEnvironment {
	private VlcEnvironment() {
	}

	public static void apply(Path folder) {
		if (folder == null || !Files.isDirectory(folder)) {
			return;
		}
		String path = folder.toAbsolutePath().toString();
		appendProperty("jna.library.path", path);
		System.setProperty("vlcj.library.path", path);
		try {
			NativeLibrary.addSearchPath("libvlc", path);
			NativeLibrary.addSearchPath("vlc", path);
		} catch (Throwable error) {
			YozoraClient.LOGGER.warn("не вышло добавить путь поиска библиотеки: {}", error.toString());
		}
		Path plugins = folder.resolve("plugins");
		if (Files.isDirectory(plugins)) {
			String value = plugins.toAbsolutePath().toString();
			System.setProperty("VLC_PLUGIN_PATH", value);
			if (VlcPlatform.isWindows()) {
				try {
					Kernel32.INSTANCE.SetEnvironmentVariable("VLC_PLUGIN_PATH", value);
				} catch (Throwable error) {
					YozoraClient.LOGGER.warn("не вышло выставить vlc_plugin_path: {}", error.toString());
				}
			}
		}
	}

	private static void appendProperty(String key, String value) {
		String current = System.getProperty(key, "");
		if (current.isBlank()) {
			System.setProperty(key, value);
			return;
		}
		for (String part : current.split(File.pathSeparator)) {
			if (part.equalsIgnoreCase(value)) {
				return;
			}
		}
		System.setProperty(key, value + File.pathSeparator + current);
	}
}
