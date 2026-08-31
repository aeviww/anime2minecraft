package dev.mashiro.yozora.source.shikimori;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mashiro.yozora.source.AnimeModels;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ShikimoriCatalog {
	public static final int PAGE_SIZE = 30;

	private ShikimoriCatalog() {
	}

	public static List<AnimeModels.CatalogFilter> filters() {
		List<AnimeModels.CatalogFilter> filters = new ArrayList<>();
		filters.add(new AnimeModels.CatalogFilter("популярное", "order=popularity", "топ"));
		filters.add(new AnimeModels.CatalogFilter("высокий рейтинг", "order=ranked", "топ"));
		filters.add(new AnimeModels.CatalogFilter("онгоинги", "status=ongoing&order=popularity", "статус"));
		filters.add(new AnimeModels.CatalogFilter("новинки", "order=aired_on&status=released", "статус"));
		filters.add(new AnimeModels.CatalogFilter("анонсы", "status=anons&order=popularity", "статус"));
		filters.add(new AnimeModels.CatalogFilter("онгоинги по рейтингу", "status=ongoing&order=ranked", "статус"));
		filters.add(new AnimeModels.CatalogFilter("онгоинги-тв", "status=ongoing&kind=tv&order=popularity", "статус"));
		filters.add(new AnimeModels.CatalogFilter("высокий балл (8+)", "score=8&order=ranked", "топ"));
		filters.add(new AnimeModels.CatalogFilter("по алфавиту", "order=name", "топ"));

		filters.add(new AnimeModels.CatalogFilter("тв-сериалы", "kind=tv&order=popularity", "тип"));
		filters.add(new AnimeModels.CatalogFilter("фильмы", "kind=movie&order=popularity", "тип"));
		filters.add(new AnimeModels.CatalogFilter("ova", "kind=ova&order=popularity", "тип"));
		filters.add(new AnimeModels.CatalogFilter("ona", "kind=ona&order=popularity", "тип"));
		filters.add(new AnimeModels.CatalogFilter("спецвыпуски", "kind=special&order=popularity", "тип"));

		int year = LocalDate.now().getYear();
		for (int value = year; value > year - 8; value--) {
			filters.add(new AnimeModels.CatalogFilter("сезон " + value,
					"season=" + value + "&order=popularity", "год"));
		}

		filters.addAll(genres());
		return filters;
	}

	private static List<AnimeModels.CatalogFilter> genres() {
		List<AnimeModels.CatalogFilter> filters = new ArrayList<>();
		try {
			for (JsonElement element : ShikimoriApi.genres()) {
				if (!element.isJsonObject()) {
					continue;
				}
				JsonObject genre = element.getAsJsonObject();
				if (!"Anime".equalsIgnoreCase(Shikimori.value(genre, "entry_type"))) {
					continue;
				}
				String id = Shikimori.value(genre, "id");
				String name = Shikimori.value(genre, "russian");
				if (name.isBlank()) {
					name = Shikimori.value(genre, "name");
				}
				if (id.isBlank() || name.isBlank()) {
					continue;
				}
				filters.add(new AnimeModels.CatalogFilter(name.toLowerCase(),
						"genre=" + id + "&order=popularity", "жанр"));
			}
		} catch (Exception ignored) {
			return filters;
		}
		return filters;
	}

	public static List<AnimeModels.Anime> browse(String provider, AnimeModels.CatalogFilter filter, int page)
			throws Exception {
		return browse(provider, filter, page, null);
	}

	public static List<AnimeModels.Anime> browse(String provider, AnimeModels.CatalogFilter filter, int page,
												 AnimeModels.CatalogQuery request) throws Exception {
		Map<String, String> params = new LinkedHashMap<>();
		if (filter != null && filter.path != null) {
			parse(filter.path, params);
		}
		if (request != null) {
			if (request.hasSearch()) {
				params.put("search", URLEncoder.encode(request.search, StandardCharsets.UTF_8));
			}
			if (!request.status.isEmpty()) {
				params.put("status", request.status);
			}
			if (!request.kind.isEmpty()) {
				params.put("kind", request.kind);
			}
			if (!request.order.isEmpty()) {
				params.put("order", request.order);
			}
		}
		params.putIfAbsent("order", "popularity");
		params.put("limit", String.valueOf(PAGE_SIZE));
		params.put("page", String.valueOf(Math.max(1, page)));
		params.put("censored", "true");

		List<String> pairs = new ArrayList<>();
		for (Map.Entry<String, String> entry : params.entrySet()) {
			pairs.add(entry.getKey() + "=" + entry.getValue());
		}
		return list(provider, ShikimoriApi.animes(String.join("&", pairs)));
	}

	private static void parse(String path, Map<String, String> params) {
		String clean = path.trim();
		int mark = clean.indexOf('?');
		if (mark >= 0) {
			clean = clean.substring(mark + 1);
		}
		for (String pair : clean.split("&")) {
			if (pair.isBlank()) {
				continue;
			}
			int equals = pair.indexOf('=');
			if (equals <= 0) {
				continue;
			}
			params.put(pair.substring(0, equals), pair.substring(equals + 1));
		}
	}

	public static List<AnimeModels.Anime> list(String provider, JsonArray array) {
		List<AnimeModels.Anime> result = new ArrayList<>();
		if (array == null) {
			return result;
		}
		for (JsonElement element : array) {
			if (!element.isJsonObject()) {
				continue;
			}
			AnimeModels.Anime anime = anime(provider, element.getAsJsonObject());
			if (anime != null) {
				result.add(anime);
			}
		}
		return result;
	}

	public static AnimeModels.Anime anime(String provider, JsonObject json) {
		String id = Shikimori.value(json, "id");
		String russian = Shikimori.value(json, "russian");
		String name = Shikimori.value(json, "name");
		String title = russian.isBlank() ? name : russian;
		if (id.isBlank() || title.isBlank()) {
			return null;
		}
		AnimeModels.Anime anime = new AnimeModels.Anime(provider, "shikimori:" + id, title);
		if (!name.isBlank() && !name.equals(title)) {
			anime.originalTitle = name;
		}
		String aired = Shikimori.value(json, "aired_on");
		if (aired.length() >= 4) {
			anime.year = aired.substring(0, 4);
		}
		anime.type = kind(Shikimori.value(json, "kind"));
		anime.status = status(Shikimori.value(json, "status"));
		anime.score = Shikimori.score(json);
		int episodes = number(json, "episodes");
		if (episodes <= 0) {
			episodes = number(json, "episodes_aired");
		}
		if (episodes > 0) {
			anime.episodes = episodes;
		}
		return anime;
	}

	public static String kind(String value) {
		return switch (value) {
			case "tv" -> "тв";
			case "movie" -> "фильм";
			case "ova" -> "ova";
			case "ona" -> "ona";
			case "special" -> "спецвыпуск";
			case "music" -> "клип";
			default -> value;
		};
	}

	public static String status(String value) {
		return switch (value) {
			case "ongoing" -> "онгоинг";
			case "released" -> "вышло";
			case "anons" -> "анонс";
			default -> value;
		};
	}

	private static int number(JsonObject json, String key) {
		try {
			if (json.has(key) && json.get(key).isJsonPrimitive()) {
				return json.get(key).getAsInt();
			}
		} catch (Exception ignored) {
			return 0;
		}
		return 0;
	}
}
