package dev.mashiro.yozora.source;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class AnimeModels {
	private AnimeModels() {
	}

	public static class CatalogFilter {
		public String title = "";

		public String path = "";

		public String kind = "";

		public CatalogFilter() {
		}

		public CatalogFilter(String title, String path, String kind) {
			this.title = title;
			this.path = path;
			this.kind = kind;
		}
	}

	public static class CatalogQuery {
		public String search = "";

		public String status = "";

		public String kind = "";

		public String order = "";

		public CatalogQuery() {
		}

		public CatalogQuery(String search, String status, String kind, String order) {
			this.search = clean(search);
			this.status = clean(status);
			this.kind = clean(kind);
			this.order = clean(order);
		}

		private static String clean(String value) {
			return value == null ? "" : value.trim();
		}

		public boolean hasSearch() {
			return !search.isEmpty();
		}

		public boolean isEmpty() {
			return search.isEmpty() && status.isEmpty() && kind.isEmpty() && order.isEmpty();
		}

		public String describe() {
			List<String> parts = new ArrayList<>();
			if (hasSearch()) {
				parts.add("«" + search + "»");
			}
			if (!status.isEmpty()) {
				parts.add(statusName(status));
			}
			if (!kind.isEmpty()) {
				parts.add(kind);
			}
			if (!order.isEmpty()) {
				parts.add(orderName(order));
			}
			return String.join(" · ", parts);
		}

		public List<Anime> apply(List<Anime> input) {
			List<Anime> out = new ArrayList<>();
			if (input == null) {
				return out;
			}
			for (Anime anime : input) {
				if (anime == null) {
					continue;
				}
				if (!statusMatches(anime.status)) {
					continue;
				}
				if (!kindMatches(anime.type)) {
					continue;
				}
				if (!searchMatches(anime)) {
					continue;
				}
				out.add(anime);
			}
			sort(out);
			return out;
		}

		private boolean searchMatches(Anime anime) {
			if (!hasSearch()) {
				return true;
			}
			String needle = search.toLowerCase();
			String title = anime.title == null ? "" : anime.title.toLowerCase();
			String original = anime.originalTitle == null ? "" : anime.originalTitle.toLowerCase();
			return title.contains(needle) || original.contains(needle);
		}

		private boolean statusMatches(String value) {
			if (status.isEmpty()) {
				return true;
			}
			String text = value == null ? "" : value.toLowerCase();
			if (text.isEmpty()) {
				return false;
			}
			for (String marker : statusMarkers(status)) {
				if (text.contains(marker)) {
					return true;
				}
			}
			return false;
		}

		private boolean kindMatches(String value) {
			if (kind.isEmpty()) {
				return true;
			}
			String text = value == null ? "" : value.toLowerCase();
			if (text.isEmpty()) {
				return false;
			}
			for (String marker : kindMarkers(kind)) {
				if (text.contains(marker)) {
					return true;
				}
			}
			return false;
		}

		private void sort(List<Anime> items) {
			switch (order) {
				case "ranked" -> items.sort((left, right) -> Double.compare(score(right), score(left)));
				case "aired_on" -> items.sort((left, right) -> Integer.compare(year(right), year(left)));
				case "name" -> items.sort((left, right) -> name(left).compareToIgnoreCase(name(right)));
				default -> {
				}
			}
		}

		private static double score(Anime anime) {
			try {
				return anime.score == null || anime.score.isBlank()
						? 0.0 : Double.parseDouble(anime.score.replace(',', '.'));
			} catch (Exception error) {
				return 0.0;
			}
		}

		private static int year(Anime anime) {
			try {
				return anime.year == null || anime.year.length() < 4
						? 0 : Integer.parseInt(anime.year.substring(0, 4));
			} catch (Exception error) {
				return 0;
			}
		}

		private static String name(Anime anime) {
			return anime.title == null ? "" : anime.title;
		}

		private static List<String> statusMarkers(String key) {
			return switch (key) {
				case "ongoing" -> List.of("онгоинг", "ongoing", "выходит", "в эфире");
				case "released" -> List.of("вышло", "вышел", "released", "заверш", "полный");
				case "anons" -> List.of("анонс", "anons", "announce", "скоро");
				default -> List.of();
			};
		}

		private static List<String> kindMarkers(String key) {
			return switch (key) {
				case "tv" -> List.of("тв", "tv", "сериал");
				case "movie" -> List.of("фильм", "movie", "полнометр");
				case "ova" -> List.of("ova", "ова");
				case "ona" -> List.of("ona", "она");
				case "special" -> List.of("спец", "special", "спешл");
				default -> List.of();
			};
		}

		private static String statusName(String key) {
			return switch (key) {
				case "ongoing" -> "онгоинги";
				case "released" -> "вышедшее";
				case "anons" -> "анонсы";
				default -> key;
			};
		}

		private static String orderName(String key) {
			return switch (key) {
				case "popularity" -> "популярное";
				case "ranked" -> "рейтинг";
				case "aired_on" -> "свежее";
				case "name" -> "по алфавиту";
				default -> key;
			};
		}
	}

	public static class Anime {
		public String provider = "";

		public String id = "";
		public String title = "";
		public String originalTitle;
		public String year;
		public String type;
		public String status;
		public String score;
		public Integer episodes;
		public String pageUrl;

		public Anime() {
		}

		public Anime(String provider, String id, String title) {
			this.provider = provider;
			this.id = id;
			this.title = title;
		}

		public String displayTitle() {
			StringBuilder sb = new StringBuilder(title == null ? "?" : title);
			if (year != null && !year.isBlank()) {
				sb.append(" (").append(year).append(')');
			}
			return sb.toString();
		}

		public String subtitle() {
			List<String> parts = new ArrayList<>();
			if (originalTitle != null && !originalTitle.isBlank()) {
				parts.add(originalTitle);
			}
			if (score != null && !score.isBlank()) {
				parts.add("★ " + score);
			}
			if (episodes != null && episodes > 0) {
				parts.add(episodes + " эп.");
			}
			if (type != null && !type.isBlank()) {
				parts.add(type);
			}
			if (status != null && !status.isBlank()) {
				parts.add(status);
			}
			return String.join("  ·  ", parts);
		}
	}

	public static class Translation {
		public String id = "0";
		public String name = "?";

		public String kind = "";

		public String player = "";

		public String embed = "";
		public String provider = "";
		public String episodeId = "";
		public int episodes = 0;

		public Translation() {
		}

		public Translation(String id, String name, String kind, String player) {
			this.id = id;
			this.name = name;
			this.kind = kind;
			this.player = player;
		}

		public String label() {
			StringBuilder sb = new StringBuilder(name);
			if (kind != null && !kind.isBlank()) {
				sb.append(" [").append(kind).append(']');
			}
			if (episodes > 0) {
				sb.append(" · ").append(episodes).append(" эп.");
			}
			return sb.toString();
		}
	}

	public static class EpisodeTitle {
		public Integer number;
		public String title;
		public String airDate;
		public boolean released = true;
	}

	public static class Episodes {
		public int total = 1;
		public List<Translation> translations = new ArrayList<>();
		public List<EpisodeTitle> titles = new ArrayList<>();
	}

	public static class Stream {
		public String url = "";
		public String alternateUrl = "";
		public String alternateKind = "";

		public String kind = "MP4";
		public int quality;
		public Integer maxQuality;

		public List<List<Integer>> timecodes = new ArrayList<>();
		public Map<String, String> headers = new HashMap<>();

		public boolean forceRelay;

		public boolean localFile;

		public String referer() {
			return headers == null ? "" : headers.getOrDefault("Referer", "");
		}

		public String userAgent() {
			return headers == null ? "" : headers.getOrDefault("User-Agent", "");
		}

		public long skipTargetMs(long currentMs) {
			if (timecodes == null) {
				return -1L;
			}
			long seconds = currentMs / 1000L;
			for (List<Integer> range : timecodes) {
				if (range != null && range.size() == 2) {
					int from = range.get(0);
					int to = range.get(1);
					if (to > from && seconds >= from && seconds < to) {
						return to * 1000L;
					}
				}
			}
			return -1L;
		}
	}
}
