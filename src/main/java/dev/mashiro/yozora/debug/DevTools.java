package dev.mashiro.yozora.debug;

import dev.mashiro.yozora.About;
import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.ConfigPaths;
import dev.mashiro.yozora.player.VlcNatives;
import dev.mashiro.yozora.source.AnimeSource;
import dev.mashiro.yozora.source.HttpCache;
import dev.mashiro.yozora.render.RemoteImage;
import dev.mashiro.yozora.source.Sources;
import dev.mashiro.yozora.stats.WatchStats;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public final class DevTools {
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	private DevTools() {
	}

	public static Path gameDir() {
		try {
			return FabricLoader.getInstance().getGameDir();
		} catch (Throwable error) {
			return Path.of(".");
		}
	}

	public static Path logsDir() {
		return gameDir().resolve("logs");
	}

	public static Path logFile() {
		Path latest = logsDir().resolve("latest.log");
		if (Files.exists(latest)) {
			return latest;
		}
		return logsDir();
	}

	public static Path configFile() {
		try {
			return ConfigPaths.file();
		} catch (Throwable error) {
			return gameDir().resolve("config");
		}
	}

	public static Path configDir() {
		try {
			return FabricLoader.getInstance().getConfigDir();
		} catch (Throwable error) {
			return gameDir().resolve("config");
		}
	}

	public static Path vlcDir() {
		try {
			return VlcNatives.directory();
		} catch (Throwable error) {
			return null;
		}
	}

	public static Path reportFile() {
		return gameDir().resolve("aniyume-report.txt");
	}

	public static boolean debugEnabled() {
		try {
			return ConfigManager.get().debugLogging;
		} catch (Throwable error) {
			return false;
		}
	}

	public static void log(String message, Object... args) {
		if (!debugEnabled()) {
			return;
		}
		YozoraClient.LOGGER.info("[debug] " + message, args);
	}

	public static String report() {
		List<String> lines = new ArrayList<>();
		lines.add(About.NAME + " " + About.VERSION + " · отчёт от " + LocalDateTime.now().format(STAMP));
		lines.add("автор: " + About.AUTHOR + " (" + About.AUTHOR_URL + ")");
		lines.add("лицензия: " + About.LICENSE);
		lines.add("");
		lines.add("minecraft: " + modVersion("minecraft"));
		lines.add("fabric loader: " + modVersion("fabricloader"));
		lines.add("fabric api: " + modVersion("fabric-api"));
		lines.add("java: " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")");
		lines.add("os: " + System.getProperty("os.name") + " " + System.getProperty("os.version")
				+ " " + System.getProperty("os.arch"));
		lines.add("память: " + megabytes(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory())
				+ " из " + megabytes(Runtime.getRuntime().maxMemory()));
		lines.add("");
		lines.add("источники: " + sourceList());
		lines.add("текущий источник: " + currentSource());
		lines.add("");
		lines.add(configLines());
		lines.add("");
		lines.add("vlc: " + vlcState());
		lines.add("папка vlc: " + path(vlcDir()));
		lines.add("кэш в памяти: " + memoryEntries() + " записей");
		lines.add("");
		lines.add("кэш картинок: " + imageCache());
		lines.add("");
		lines.add("-- статистика просмотров --");
		lines.add(watchReport());
		lines.add("");
		lines.add("-- журнал событий --");
		lines.add("записей: " + DebugLog.size() + " · ошибок: " + DebugLog.errors()
				+ " · запросов: " + DebugLog.requests());
		lines.add("последняя ошибка: " + (DebugLog.lastError().isBlank() ? "нет" : DebugLog.lastError()));
		lines.add(DebugLog.block(80));
		lines.add("");
		lines.add("лог: " + path(logFile()));
		lines.add("конфиг: " + path(configFile()));
		lines.add("журнал: " + path(debugLogFile()));
		lines.add("папка игры: " + path(gameDir()));
		return String.join(System.lineSeparator(), lines);
	}

	public static Path saveReport() {
		Path target = reportFile();
		try {
			Files.writeString(target, report(), StandardCharsets.UTF_8);
			return target;
		} catch (Exception error) {
			YozoraClient.LOGGER.warn("отчёт не сохранился ({})", error.toString());
			return null;
		}
	}

	public static Path debugLogFile() {
		return gameDir().resolve("aniyume-debug.txt");
	}

	public static Path saveDebugLog() {
		Path target = debugLogFile();
		try {
			String header = About.NAME + " " + About.VERSION + " · журнал от "
					+ LocalDateTime.now().format(STAMP) + System.lineSeparator()
					+ "записей: " + DebugLog.size() + " · ошибок: " + DebugLog.errors()
					+ " · запросов: " + DebugLog.requests() + System.lineSeparator()
					+ System.lineSeparator();
			Files.writeString(target, header + DebugLog.dump(), StandardCharsets.UTF_8);
			return target;
		} catch (Exception error) {
			YozoraClient.LOGGER.warn("журнал не сохранился ({})", error.toString());
			return null;
		}
	}

	public static String imageCache() {
		try {
			return RemoteImage.cacheSummary();
		} catch (Throwable error) {
			return "неизвестно";
		}
	}

	public static String watchReport() {
		try {
			return WatchStats.report();
		} catch (Throwable error) {
			return "статистика недоступна";
		}
	}

	public static String clearCache() {
		try {
			int before = memoryEntries();
			HttpCache.clear();
			return "кэш очищен (было " + before + " записей)";
		} catch (Throwable error) {
			return "кэш не очистился: " + error;
		}
	}

	public static int memoryEntries() {
		try {
			return HttpCache.memoryEntries();
		} catch (Throwable error) {
			return 0;
		}
	}

	public static boolean open(Path target) {
		if (target == null) {
			return false;
		}
		Path path = Files.exists(target) ? target : target.getParent();
		if (path == null) {
			return false;
		}
		Object platform = platform();
		if (platform != null) {
			for (String name : new String[]{"openPath", "openFile", "openUri", "openUrl"}) {
				if (invoke(platform, name, path)) {
					return true;
				}
			}
		}
		return desktop(path) || shell(path);
	}

	public static boolean openUrl(String url) {
		if (url == null || url.isBlank()) {
			return false;
		}
		Object platform = platform();
		if (platform != null) {
			for (String name : new String[]{"openUri", "openUrl"}) {
				for (Method method : platform.getClass().getMethods()) {
					if (!method.getName().equals(name) || method.getParameterCount() != 1) {
						continue;
					}
					Class<?> type = method.getParameterTypes()[0];
					try {
						if (type == String.class) {
							method.invoke(platform, url);
							return true;
						}
						if (type == URI.class) {
							method.invoke(platform, URI.create(url));
							return true;
						}
					} catch (Throwable ignored) {
					}
				}
			}
		}
		try {
			Class<?> desktopClass = Class.forName("java.awt.Desktop");
			Object desktop = desktopClass.getMethod("getDesktop").invoke(null);
			desktopClass.getMethod("browse", URI.class).invoke(desktop, URI.create(url));
			return true;
		} catch (Throwable ignored) {
		}
		return command(url);
	}

	private static Object platform() {
		for (String name : new String[]{"net.minecraft.Util", "net.minecraft.util.Util"}) {
			try {
				Class<?> util = Class.forName(name);
				return util.getMethod("getPlatform").invoke(null);
			} catch (Throwable ignored) {
			}
		}
		return null;
	}

	private static boolean invoke(Object platform, String name, Path path) {
		for (Method method : platform.getClass().getMethods()) {
			if (!method.getName().equals(name) || method.getParameterCount() != 1) {
				continue;
			}
			Class<?> type = method.getParameterTypes()[0];
			try {
				if (type == Path.class) {
					method.invoke(platform, path);
					return true;
				}
				if (type == File.class) {
					method.invoke(platform, path.toFile());
					return true;
				}
				if (type == URI.class) {
					method.invoke(platform, path.toUri());
					return true;
				}
				if (type == String.class) {
					method.invoke(platform, path.toUri().toString());
					return true;
				}
			} catch (Throwable ignored) {
			}
		}
		return false;
	}

	private static boolean desktop(Path path) {
		try {
			Class<?> desktopClass = Class.forName("java.awt.Desktop");
			Object desktop = desktopClass.getMethod("getDesktop").invoke(null);
			desktopClass.getMethod("open", File.class).invoke(desktop, path.toFile());
			return true;
		} catch (Throwable ignored) {
			return false;
		}
	}

	private static boolean shell(Path path) {
		return command(path.toAbsolutePath().toString());
	}

	private static boolean command(String argument) {
		String os = System.getProperty("os.name", "").toLowerCase();
		List<String> command = new ArrayList<>();
		if (os.contains("win")) {
			command.add("rundll32");
			command.add("url.dll,FileProtocolHandler");
		} else if (os.contains("mac")) {
			command.add("open");
		} else {
			command.add("xdg-open");
		}
		command.add(argument);
		try {
			new ProcessBuilder(command).start();
			return true;
		} catch (Exception error) {
			YozoraClient.LOGGER.warn("не смог открыть «{}» ({})", argument, error.toString());
			return false;
		}
	}

	private static String modVersion(String id) {
		try {
			return FabricLoader.getInstance().getModContainer(id)
					.map(container -> container.getMetadata().getVersion().getFriendlyString())
					.orElse("неизвестно");
		} catch (Throwable error) {
			return "неизвестно";
		}
	}

	private static String sourceList() {
		try {
			List<String> names = new ArrayList<>();
			for (AnimeSource source : Sources.registered()) {
				names.add(source.id() + (source.supportsCatalog() ? " (каталог)" : ""));
			}
			return names.isEmpty() ? "нет" : String.join(", ", names);
		} catch (Throwable error) {
			return "ошибка: " + error;
		}
	}

	private static String currentSource() {
		try {
			return Sources.current().displayName();
		} catch (Throwable error) {
			return "неизвестно";
		}
	}

	private static String configLines() {
		try {
			var cfg = ConfigManager.get();
			List<String> parts = new ArrayList<>();
			parts.add("качество: " + cfg.quality + "p");
			parts.add("таймаут: " + cfg.httpTimeoutSeconds + " с");
			parts.add("кэш: " + (cfg.cacheEnabled ? "вкл" : "выкл"));
			parts.add("прокси: " + (cfg.proxy == null || cfg.proxy.isBlank() ? "нет" : cfg.proxy));
			parts.add("зеркало animego: " + cfg.animegoMirror);
			parts.add("локальный релей: " + (cfg.localRelay ? "вкл" : "выкл"));
			parts.add("аппаратное декодирование: " + (cfg.hardwareDecoding ? "вкл" : "выкл"));
			parts.add("путь к libvlc: " + (cfg.vlcPath == null || cfg.vlcPath.isBlank() ? "авто" : cfg.vlcPath));
			parts.add("история: " + (cfg.history == null ? 0 : cfg.history.size()) + " записей");
			return "настройки: " + String.join(" · ", parts);
		} catch (Throwable error) {
			return "настройки: недоступны (" + error + ")";
		}
	}

	private static String vlcState() {
		try {
			return VlcNatives.statusText();
		} catch (Throwable error) {
			return "неизвестно";
		}
	}

	private static String path(Path value) {
		return value == null ? "нет" : value.toAbsolutePath().toString();
	}

	private static String megabytes(long bytes) {
		return Math.max(0L, bytes / (1024L * 1024L)) + " мб";
	}
}
