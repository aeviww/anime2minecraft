package dev.mashiro.yozora.source.detail;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.AnimeSource;
import dev.mashiro.yozora.source.AnimegoSource;
import dev.mashiro.yozora.source.Sources;
import dev.mashiro.yozora.source.anilibria.AnilibriaDetails;
import dev.mashiro.yozora.source.anilibria.AnilibriaSource;
import dev.mashiro.yozora.source.animego.AnimegoDetails;
import dev.mashiro.yozora.source.shikimori.Shikimori;
import dev.mashiro.yozora.source.shikimori.ShikimoriApi;
import dev.mashiro.yozora.source.shikimori.ShikimoriCatalog;
import dev.mashiro.yozora.source.yummy.YummyAnimeSource;
import dev.mashiro.yozora.source.yummy.YummyDetails;

public final class DetailsLoader {
	private DetailsLoader() {
	}

	public static AnimeDetails load(AnimeModels.Anime anime) throws Exception {
		if (anime == null) {
			throw new IllegalStateException("нечего открывать");
		}
		String shikimoriId = shikimoriId(anime.id);
		AnimeSource source = Sources.byId(anime.provider);
		AnimeDetails details = new AnimeDetails();

		boolean animegoPage = anime.pageUrl != null && anime.pageUrl.contains("animego");
		boolean strict = source instanceof AnimegoSource || source instanceof AnilibriaSource;
		try {
			if (source instanceof AnilibriaSource anilibria) {
				JsonObject release = anilibria.release(anime);
				details = AnilibriaDetails.load(anime, release);
			} else if (source instanceof AnimegoSource animego) {
				animego.resolve(anime);
				details = AnimegoDetails.load(anime);
			} else if (source instanceof YummyAnimeSource yummy) {
				JsonObject meta = yummy.meta(anime);
				details = YummyDetails.load(anime, meta);
				String remote = YummyDetails.shikimoriId(meta);
				if (shikimoriId.isEmpty() && !remote.isBlank()) {
					shikimoriId = remote;
				}
			} else if (animegoPage) {
				details = AnimegoDetails.load(anime);
			}
		} catch (Exception error) {
			details = new AnimeDetails();
			if (strict && shikimoriId.isEmpty()) {
				throw error;
			}
		}
		fill(details, anime);
		String resolved = resolve(details, shikimoriId);
		enrich(details, resolved);
		related(details, resolved);
		details.description = Shikimori.clean(details.description);
		return details;
	}

	private static String shikimoriId(String id) {
		if (id == null || !id.startsWith("shikimori:")) {
			return "";
		}
		return id.substring("shikimori:".length());
	}

	private static void fill(AnimeDetails details, AnimeModels.Anime anime) {
		if (blank(details.title)) {
			details.title = anime.title == null ? "" : anime.title;
		}
		if (blank(details.originalTitle)) {
			details.originalTitle = anime.originalTitle == null ? "" : anime.originalTitle;
		}
		if (blank(details.year)) {
			details.year = anime.year == null ? "" : anime.year;
		}
		if (blank(details.type)) {
			details.type = anime.type == null ? "" : anime.type;
		}
		if (blank(details.status)) {
			details.status = anime.status == null ? "" : anime.status;
		}
		if (blank(details.episodesText) && anime.episodes != null && anime.episodes > 0) {
			details.episodesText = String.valueOf(anime.episodes);
		}
	}

	private static String resolve(AnimeDetails details, String shikimoriId) {
		if (!shikimoriId.isEmpty()) {
			return shikimoriId;
		}
		try {
			String query = blank(details.originalTitle) ? details.title : details.originalTitle;
			if (blank(query)) {
				return "";
			}
			JsonObject found = Shikimori.find(query);
			if (found != null) {
				return Shikimori.value(found, "id");
			}
		} catch (Exception ignored) {
		}
		return "";
	}

	private static void related(AnimeDetails details, String shikimoriId) {
		if (!details.related.isEmpty() || shikimoriId == null || shikimoriId.isBlank()) {
			return;
		}
		try {
			String body = dev.mashiro.yozora.source.Http.get(
					ShikimoriApi.HOST + "/api/animes/" + shikimoriId + "/related", ShikimoriApi.headers());
			JsonElement parsed = com.google.gson.JsonParser.parseString(body);
			if (!parsed.isJsonArray()) {
				return;
			}
			for (JsonElement element : parsed.getAsJsonArray()) {
				if (!element.isJsonObject()) {
					continue;
				}
				JsonObject item = element.getAsJsonObject();
				if (!item.has("anime") || !item.get("anime").isJsonObject()) {
					continue;
				}
				JsonObject target = item.getAsJsonObject("anime");
				String id = Shikimori.value(target, "id");
				if (id.isBlank()) {
					continue;
				}
				String title = Shikimori.value(target, "russian");
				if (blank(title)) {
					title = Shikimori.value(target, "name");
				}
				if (blank(title)) {
					continue;
				}
				String relation = Shikimori.value(item, "relation_russian");
				if (blank(relation)) {
					relation = Shikimori.value(item, "relation");
				}
				String path = Shikimori.value(target, "url");
				String url = path.startsWith("http") ? path : ShikimoriApi.HOST + path;

				details.relate("animego", relation, title, url, "shikimori:" + id);
			}
		} catch (Exception ignored) {
		}
	}

	private static void enrich(AnimeDetails details, String shikimoriId) {
		JsonObject json = null;
		try {
			if (!shikimoriId.isEmpty()) {
				json = ShikimoriApi.anime(shikimoriId);
			} else {
				String query = blank(details.originalTitle) ? details.title : details.originalTitle;
				JsonObject found = Shikimori.find(query);
				if (found != null) {
					json = ShikimoriApi.anime(Shikimori.value(found, "id"));
				}
			}
		} catch (Exception ignored) {
			return;
		}
		if (json == null) {
			return;
		}
		details.rating("shikimori", Shikimori.score(json));
		String poster = ShikimoriApi.poster(json);
		if (blank(details.posterUrl) && !poster.isBlank()) {
			details.posterUrl = poster;
		}
		String description = Shikimori.clean(Shikimori.value(json, "description"));
		if (description.length() > details.description.length()) {
			details.description = description;
		}
		if (blank(details.originalTitle)) {
			details.originalTitle = Shikimori.value(json, "name");
		}
		if (blank(details.type)) {
			details.type = ShikimoriCatalog.kind(Shikimori.value(json, "kind"));
		}
		if (blank(details.status)) {
			details.status = ShikimoriCatalog.status(Shikimori.value(json, "status"));
		}
		if (blank(details.ageRating)) {
			details.ageRating = Shikimori.value(json, "rating").toUpperCase();
		}
		if (blank(details.episodesText)) {
			String episodes = Shikimori.value(json, "episodes");
			if (!episodes.isBlank() && !episodes.equals("0")) {
				details.episodesText = episodes;
			}
		}
		names(details, json, "genres");
		studios(details, json);
	}

	private static void names(AnimeDetails details, JsonObject json, String key) {
		if (!details.genres.isEmpty() || !json.has(key) || !json.get(key).isJsonArray()) {
			return;
		}
		for (JsonElement element : json.getAsJsonArray(key)) {
			if (!element.isJsonObject()) {
				continue;
			}
			JsonObject item = element.getAsJsonObject();
			String name = Shikimori.value(item, "russian");
			if (name.isBlank()) {
				name = Shikimori.value(item, "name");
			}
			details.genre(name.toLowerCase());
		}
	}

	private static void studios(AnimeDetails details, JsonObject json) {
		if (!blank(details.studio) || !json.has("studios") || !json.get("studios").isJsonArray()) {
			return;
		}
		for (JsonElement element : json.getAsJsonArray("studios")) {
			if (element.isJsonObject()) {
				details.studio = Shikimori.value(element.getAsJsonObject(), "name");
				return;
			}
		}
	}

	private static boolean blank(String value) {
		return value == null || value.isBlank();
	}
}
