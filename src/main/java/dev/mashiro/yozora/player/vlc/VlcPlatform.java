package dev.mashiro.yozora.player.vlc;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;
import java.util.Locale;

public final class VlcPlatform {
	private VlcPlatform() {
	}

	public static String osName() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
	}

	public static String arch() {
		return System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
	}

	public static boolean isWindows() {
		return osName().contains("win");
	}

	public static boolean isMac() {
		return osName().contains("mac") || osName().contains("darwin");
	}

	public static boolean isArm() {
		String arch = arch();
		return arch.contains("aarch") || arch.startsWith("arm");
	}

	public static boolean is64Bit() {
		return arch().contains("64");
	}

	public static boolean supported() {
		return isWindows() && is64Bit() && !isArm();
	}

	public static String unsupportedHint() {
		if (!isWindows()) {
			return isMac()
					? "автозагрузка работает только на windows, на macos поставь vlc вручную"
					: "автозагрузка работает только на windows, на linux поставь пакет vlc через менеджер пакетов";
		}
		if (isArm()) {
			return "для windows на arm готовой сборки vlc нет, укажи vlcpath вручную";
		}
		return "нужна 64-битная java и windows";
	}

	public static Path home() {
		return FabricLoader.getInstance().getGameDir().resolve("yozora");
	}

	public static Path root() {
		return home().resolve("vlc");
	}

	public static Path staging() {
		return home().resolve("vlc-unpacking");
	}

	public static Path archive() {
		return home().resolve("vlc-download.zip");
	}
}
