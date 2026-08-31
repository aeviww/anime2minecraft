package dev.mashiro.yozora.stats;

import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.YozoraConfig;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class WatchStats {
	private static final long MAX_STEP_MS = 15_000L;
	private static final long SAVE_INTERVAL_MS = 30_000L;
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
			.withZone(ZoneId.systemDefault());

	private static String currentKey = "";
	private static long lastPositionMs = -1L;
	private static long lastSaveMs;

	private WatchStats() {
	}

	public static synchronized void startEpisode(String provider, String title, int episode) {
		currentKey = key(provider, title, episode);
		lastPositionMs = -1L;
		YozoraConfig cfg = ConfigManager.get();
		cfg.statsStarts++;
		if (cfg.statsFirstAt == 0L) {
			cfg.statsFirstAt = System.currentTimeMillis();
		}
		cfg.statsLastAt = System.currentTimeMillis();
	}

	public static synchronized void tick(String provider, String title, int episode, long positionMs) {
		String key = key(provider, title, episode);
		if (!key.equals(currentKey)) {
			currentKey = key;
			lastPositionMs = positionMs;
			return;
		}
		if (lastPositionMs < 0L) {
			lastPositionMs = positionMs;
			return;
		}
		long delta = positionMs - lastPositionMs;
		lastPositionMs = positionMs;
		if (delta <= 0L || delta > MAX_STEP_MS) {
			return;
		}
		YozoraConfig cfg = ConfigManager.get();
		cfg.statsWatchedMs += delta;
		cfg.statsLastAt = System.currentTimeMillis();
		add(cfg.statsByProvider, provider, delta);
		add(cfg.statsByTitle, title, delta);
		long now = System.currentTimeMillis();
		if (now - lastSaveMs > SAVE_INTERVAL_MS) {
			lastSaveMs = now;
			ConfigManager.save();
		}
	}

	public static synchronized void episodeFinished(String provider, String title) {
		YozoraConfig cfg = ConfigManager.get();
		cfg.statsEpisodes++;
		cfg.statsLastAt = System.currentTimeMillis();
		add(cfg.statsEpisodesByTitle, title, 1L);
		ConfigManager.save();
	}

	public static synchronized void flush() {
		ConfigManager.save();
	}

	public static synchronized void reset() {
		YozoraConfig cfg = ConfigManager.get();
		cfg.statsWatchedMs = 0L;
		cfg.statsEpisodes = 0;
		cfg.statsStarts = 0;
		cfg.statsFirstAt = 0L;
		cfg.statsLastAt = 0L;
		cfg.statsByProvider.clear();
		cfg.statsByTitle.clear();
		cfg.statsEpisodesByTitle.clear();
		currentKey = "";
		lastPositionMs = -1L;
		ConfigManager.save();
	}

	public static List<String> summary() {
		YozoraConfig cfg = ConfigManager.get();
		List<String> out = new ArrayList<>();
		out.add("всего за экраном · " + duration(cfg.statsWatchedMs));
		out.add("серий досмотрено · " + cfg.statsEpisodes);
		out.add("запусков серий · " + cfg.statsStarts);
		out.add("в среднем на серию · " + duration(average(cfg)));
		out.add("тайтлов в истории · " + (cfg.history == null ? 0 : cfg.history.size()));
		out.add("первый запуск · " + stamp(cfg.statsFirstAt));
		out.add("последний просмотр · " + stamp(cfg.statsLastAt));
		return out;
	}

	public static List<String> providerLines() {
		YozoraConfig cfg = ConfigManager.get();
		List<String> out = new ArrayList<>();
		for (Map.Entry<String, Long> entry : top(cfg.statsByProvider, 6)) {
			out.add(entry.getKey() + " · " + duration(entry.getValue()) + " · " + percent(entry.getValue(), cfg.statsWatchedMs));
		}
		return out;
	}

	public static List<String> titleLines(int limit) {
		YozoraConfig cfg = ConfigManager.get();
		List<String> out = new ArrayList<>();
		for (Map.Entry<String, Long> entry : top(cfg.statsByTitle, limit)) {
			long episodes = cfg.statsEpisodesByTitle.getOrDefault(entry.getKey(), 0L);
			String tail = episodes > 0L ? " · серий " + episodes : "";
			out.add(entry.getKey() + " · " + duration(entry.getValue()) + tail);
		}
		return out;
	}

	public static String shortLine() {
		YozoraConfig cfg = ConfigManager.get();
		return duration(cfg.statsWatchedMs) + " · серий " + cfg.statsEpisodes;
	}

	public static String report() {
		List<String> lines = new ArrayList<>(summary());
		List<String> providers = providerLines();
		if (!providers.isEmpty()) {
			lines.add("");
			lines.add("по источникам:");
			lines.addAll(providers);
		}
		List<String> titles = titleLines(10);
		if (!titles.isEmpty()) {
			lines.add("");
			lines.add("топ тайтлов:");
			lines.addAll(titles);
		}
		return String.join(System.lineSeparator(), lines);
	}

	public static String duration(long millis) {
		long total = Math.max(0L, millis) / 1000L;
		long hours = total / 3600L;
		long minutes = (total % 3600L) / 60L;
		long seconds = total % 60L;
		if (hours > 0L) {
			return hours + " ч " + minutes + " мин";
		}
		if (minutes > 0L) {
			return minutes + " мин " + seconds + " с";
		}
		return seconds + " с";
	}

	private static long average(YozoraConfig cfg) {
		return cfg.statsEpisodes > 0 ? cfg.statsWatchedMs / cfg.statsEpisodes : 0L;
	}

	private static String percent(long part, long total) {
		if (total <= 0L) {
			return "0%";
		}
		return Math.round(part * 100.0 / total) + "%";
	}

	private static String stamp(long millis) {
		if (millis <= 0L) {
			return "пока ничего";
		}
		try {
			return STAMP.format(Instant.ofEpochMilli(millis));
		} catch (Throwable error) {
			return "-";
		}
	}

	private static List<Map.Entry<String, Long>> top(Map<String, Long> source, int limit) {
		List<Map.Entry<String, Long>> entries = new ArrayList<>();
		if (source == null) {
			return entries;
		}
		entries.addAll(source.entrySet());
		entries.sort(Comparator.comparingLong((Map.Entry<String, Long> entry) -> entry.getValue()).reversed());
		return entries.size() <= limit ? entries : new ArrayList<>(entries.subList(0, limit));
	}

	private static void add(Map<String, Long> target, String key, long delta) {
		if (target == null) {
			return;
		}
		String clean = key == null || key.isBlank() ? "без названия" : key.trim();
		target.merge(clean, delta, Long::sum);
		if (target.size() > 400) {
			List<Map.Entry<String, Long>> kept = top(target, 200);
			target.clear();
			for (Map.Entry<String, Long> entry : kept) {
				target.put(entry.getKey(), entry.getValue());
			}
		}
	}

	private static String key(String provider, String title, int episode) {
		return (provider == null ? "" : provider) + "|" + (title == null ? "" : title) + "|" + episode;
	}
}
