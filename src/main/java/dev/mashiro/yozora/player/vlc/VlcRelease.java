package dev.mashiro.yozora.player.vlc;

import dev.mashiro.yozora.config.ConfigManager;

import java.util.ArrayList;
import java.util.List;

public final class VlcRelease {
	public static final String VERSION = "3.0.21";
	public static final long MIN_ARCHIVE_BYTES = 20L * 1024L * 1024L;

	private static final List<String> MIRRORS = List.of(
			"https://mirror.yandex.ru/mirrors/videolan/vlc/" + VERSION + "/win64/vlc-" + VERSION + "-win64.zip",
			"https://get.videolan.org/vlc/" + VERSION + "/win64/vlc-" + VERSION + "-win64.zip",
			"https://download.videolan.org/pub/videolan/vlc/" + VERSION + "/win64/vlc-" + VERSION + "-win64.zip",
			"https://mirrors.tuna.tsinghua.edu.cn/videolan-ftp/vlc/" + VERSION + "/win64/vlc-" + VERSION + "-win64.zip");

	private VlcRelease() {
	}

	public static List<String> mirrors() {
		List<String> urls = new ArrayList<>();
		String configured = ConfigManager.get().vlcDownloadUrl;
		if (configured != null && !configured.isBlank()) {
			urls.add(configured.trim());
		}
		for (String mirror : MIRRORS) {
			if (!urls.contains(mirror)) {
				urls.add(mirror);
			}
		}
		return urls;
	}

	public static String hostOf(String url) {
		try {
			return java.net.URI.create(url).getHost();
		} catch (Exception ignored) {
			return url;
		}
	}
}
