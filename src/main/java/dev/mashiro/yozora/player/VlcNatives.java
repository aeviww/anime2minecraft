package dev.mashiro.yozora.player;

import dev.mashiro.yozora.player.vlc.VlcInstaller;
import dev.mashiro.yozora.player.vlc.VlcStatus;

import java.nio.file.Path;

public final class VlcNatives {
	private VlcNatives() {
	}

	public static VlcStatus status() {
		return VlcInstaller.state().status();
	}

	public static String message() {
		return VlcInstaller.state().message();
	}

	public static float progress() {
		return VlcInstaller.state().progress();
	}

	public static boolean busy() {
		return VlcInstaller.state().busy();
	}

	public static boolean ready() {
		return VlcInstaller.state().ready();
	}

	public static String statusText() {
		return VlcInstaller.state().text();
	}

	public static Path directory() {
		return dev.mashiro.yozora.player.vlc.VlcPlatform.root();
	}

	public static Path installedFolder() {
		return VlcInstaller.installedFolder();
	}

	public static boolean canInstall() {
		return VlcInstaller.canInstall();
	}

	public static void applyPaths() {
		VlcInstaller.applyPaths();
	}

	public static void ensureAsync() {
		VlcInstaller.ensureAsync();
	}

	public static void retry() {
		VlcInstaller.retry();
	}
}
