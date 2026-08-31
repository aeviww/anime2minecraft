package dev.mashiro.yozora.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class YozoraConfig {
	private static final List<String> PROVIDERS = List.of(
			"animego", "anilibria", "yummy");

	public String defaultProvider = "anilibria";

	public String animegoMirror = "https://animego.me";

	public String proxy = "";
	public int quality = 720;
	public int httpTimeoutSeconds = 12;

	public boolean debugLogging = false;
	public boolean extendedDebug = false;
	public boolean animegoNoticeDisabled = false;

	public long statsWatchedMs = 0L;
	public int statsEpisodes = 0;
	public int statsStarts = 0;
	public long statsFirstAt = 0L;
	public long statsLastAt = 0L;
	public Map<String, Long> statsByProvider = new LinkedHashMap<>();
	public Map<String, Long> statsByTitle = new LinkedHashMap<>();
	public Map<String, Long> statsEpisodesByTitle = new LinkedHashMap<>();

	public boolean cacheEnabled = true;
	public int cacheMinutes = 10;
	public int imageCacheDays = 14;

	public String vlcPath = "";

	public boolean autoDownloadVlc = true;

	public String vlcDownloadUrl = "";
	public String chroma = "RGBA";

	public boolean swapRedBlue = false;
	public int maxFrameWidth = 1280;
	public int maxTextureFps = 30;

	public boolean hardwareDecoding = false;

	public int networkCachingMs = 5000;

	public boolean localRelay = true;
	public boolean rememberVlcProfile = true;
	public int vlcLevel = 0;
	public boolean vlcSafeMode = false;
	public boolean hidePlayerInMenus = true;
	public float playbackSpeed = 1.0f;
	public List<String> vlcArgs = new ArrayList<>(List.of(
			"--no-metadata-network-access",
			"--network-caching=1500",
			"--no-sub-autodetect-file"
	));

	public int volume = 60;
	public boolean lowerVolumeWhenUnfocused = true;
	public int unfocusedVolumePercent = 60;
	public boolean pauseWhenUnfocused = false;
	public boolean pauseWhenGameMenuOpen = false;

	public boolean overlayVisible = true;

	public float overlayWidth = 0.30f;

	public float overlayX = 0.685f;
	public float overlayY = 0.60f;
	public float opacity = 1.0f;
	public String titleMode = "always";
	public String progressMode = "hover";
	public boolean showProgressTime = true;
	public boolean hideWhenHudHidden = true;

	public boolean snapToEdges = true;

	public int seekStepSeconds = 10;
	public boolean autoNextEpisode = true;
	public boolean resumeFromHistory = true;

	public List<HistoryEntry> history = new ArrayList<>();

	public static class HistoryEntry {
		public String provider = "";
		public String mediaId = "";
		public String title = "";
		public String pageUrl = "";
		public String translationId = "0";
		public String translationName = "";
		public String translationPlayer = "";
		public int episode = 1;
		public int totalEpisodes = 1;
		public long positionMs = 0L;
		public long updatedAt = 0L;

		public HistoryEntry() {
		}

		public boolean sameMedia(String provider, String mediaId) {
			return this.provider.equals(provider) && this.mediaId.equals(mediaId);
		}
	}

	public void snapBottomRight(float overlayHeightFraction) {
		overlayX = Math.clamp(1.0f - overlayWidth - 0.012f, 0f, 1f);
		overlayY = Math.clamp(1.0f - overlayHeightFraction - 0.02f, 0f, 1f);
	}

	private static String mode(String value, String fallback) {
		if ("always".equals(value) || "hover".equals(value) || "off".equals(value)) {
			return value;
		}
		return fallback;
	}

	public void clamp() {
		if (defaultProvider == null || !PROVIDERS.contains(defaultProvider)) {
			defaultProvider = "anilibria";
		}
		if (statsByProvider == null) {
			statsByProvider = new LinkedHashMap<>();
		}
		if (statsByTitle == null) {
			statsByTitle = new LinkedHashMap<>();
		}
		if (statsEpisodesByTitle == null) {
			statsEpisodesByTitle = new LinkedHashMap<>();
		}
		statsWatchedMs = Math.max(0L, statsWatchedMs);
		statsEpisodes = Math.max(0, statsEpisodes);
		statsStarts = Math.max(0, statsStarts);
		if (animegoMirror == null || animegoMirror.isBlank()) {
			animegoMirror = "https://animego.me";
		}
		while (animegoMirror.endsWith("/")) {
			animegoMirror = animegoMirror.substring(0, animegoMirror.length() - 1);
		}
		quality = switch (quality) {
			case 240, 360, 480, 720, 1080 -> quality;
			default -> 720;
		};
		httpTimeoutSeconds = Math.clamp(httpTimeoutSeconds, 5, 120);
		cacheMinutes = Math.clamp(cacheMinutes, 0, 720);
		imageCacheDays = Math.clamp(imageCacheDays, 0, 180);
		networkCachingMs = Math.clamp(networkCachingMs, 1000, 20000);
		volume = Math.clamp(volume, 0, 100);
		unfocusedVolumePercent = Math.clamp(unfocusedVolumePercent, 10, 100);
		overlayWidth = Math.clamp(overlayWidth, 0.12f, 1.0f);
		overlayX = Math.clamp(overlayX, 0f, 1f);
		overlayY = Math.clamp(overlayY, 0f, 1f);
		opacity = Math.clamp(opacity, 0.15f, 1.0f);
		maxFrameWidth = Math.clamp(maxFrameWidth, 320, 1920);
		maxTextureFps = Math.clamp(maxTextureFps, 0, 120);
		seekStepSeconds = Math.clamp(seekStepSeconds, 1, 120);
		vlcLevel = Math.clamp(vlcLevel, 0, 2);
		playbackSpeed = Math.clamp(playbackSpeed, 0.25f, 3.0f);
		titleMode = mode(titleMode, "always");
		progressMode = mode(progressMode, "hover");
		if (vlcArgs == null) {
			vlcArgs = new ArrayList<>();
		}
		if (proxy == null) {
			proxy = "";
		}
		if (vlcPath == null) {
			vlcPath = "";
		}
		if (vlcDownloadUrl == null) {
			vlcDownloadUrl = "";
		}
		if (history == null) {
			history = new ArrayList<>();
		}
		while (history.size() > 60) {
			history.remove(history.size() - 1);
		}
	}
}
