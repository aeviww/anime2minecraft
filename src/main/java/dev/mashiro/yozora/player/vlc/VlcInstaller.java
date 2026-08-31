package dev.mashiro.yozora.player.vlc;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class VlcInstaller {
	private static final VlcState STATE = new VlcState();

	private static volatile Thread worker;
	private static volatile Path found;

	private VlcInstaller() {
	}

	public static VlcState state() {
		return STATE;
	}

	public static Path installedFolder() {
		Path known = found;
		if (known != null && VlcInstallation.installedAt(known)) {
			return known;
		}
		Path detected = VlcInstallation.detect();
		if (detected != null) {
			remember(detected);
		}
		return detected;
	}

	public static void applyPaths() {
		Path folder = installedFolder();
		if (folder != null) {
			VlcEnvironment.apply(folder);
		}
	}

	public static boolean canInstall() {
		return VlcPlatform.supported();
	}

	public static synchronized void ensureAsync() {
		if (STATE.busy()) {
			return;
		}
		Path folder = installedFolder();
		if (folder != null) {
			VlcEnvironment.apply(folder);
			STATE.progress(1f);
			STATE.set(VlcStatus.READY, folder.toString());
			return;
		}
		if (!ConfigManager.get().autoDownloadVlc) {
			STATE.set(VlcStatus.IDLE, "автозагрузка выключена в настройках");
			return;
		}
		if (!canInstall()) {
			STATE.set(VlcStatus.UNSUPPORTED, VlcPlatform.unsupportedHint());
			return;
		}
		if (STATE.status() == VlcStatus.FAILED) {
			return;
		}
		start();
	}

	public static synchronized void retry() {
		if (STATE.busy()) {
			return;
		}
		found = null;
		STATE.reset();
		ensureAsync();
	}

	private static void start() {
		STATE.progress(0f);
		STATE.set(VlcStatus.CHECKING, "");
		Thread thread = new Thread(VlcInstaller::run, "yozora-vlc-installer");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		worker = thread;
		thread.start();
	}

	private static void run() {
		try {
			Path archive = VlcPlatform.archive();
			Files.createDirectories(VlcPlatform.home());
			download(archive);

			STATE.progress(0f);
			STATE.set(VlcStatus.EXTRACTING, "");
			Path staging = VlcArchive.unpack(archive, STATE);
			Path installed = VlcArchive.publish(staging);
			VlcFiles.deleteQuietly(archive);
			finish(installed);
		} catch (Throwable error) {
			YozoraClient.LOGGER.error("vlc: установка не удалась: {}", error.toString());
			STATE.set(VlcStatus.FAILED, error.getMessage() == null ? error.toString() : error.getMessage());
		} finally {
			worker = null;
		}
	}

	private static void download(Path archive) throws Exception {
		STATE.progress(0f);
		STATE.set(VlcStatus.DOWNLOADING, "");
		List<String> problems = new ArrayList<>();
		for (String mirror : VlcRelease.mirrors()) {
			try {
				VlcDownloader.fetch(mirror, archive, STATE);
				return;
			} catch (Throwable error) {
				problems.add(VlcRelease.hostOf(mirror) + ": "
						+ (error.getMessage() == null ? error.toString() : error.getMessage()));
				YozoraClient.LOGGER.warn("vlc: зеркало {} не сработало ({})", mirror, error.toString());
			}
		}
		throw new IllegalStateException("ни одно зеркало не ответило (" + String.join("; ", problems) + ")");
	}

	private static void finish(Path installed) {
		remember(installed);
		VlcEnvironment.apply(installed);
		STATE.progress(1f);
		STATE.set(VlcStatus.READY, installed.toString());
		YozoraClient.LOGGER.info("vlc: библиотека готова в {}", installed);
	}

	private static void remember(Path folder) {
		found = folder;
		String value = folder.toAbsolutePath().toString();
		if (!value.equals(ConfigManager.get().vlcPath)) {
			ConfigManager.get().vlcPath = value;
			ConfigManager.save();
		}
	}
}
