package dev.mashiro.yozora.source.yummy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.detail.AnimeDetails;

public final class YummyDetails {
	private static final String SITE = "https://yummyani.me";

	private static final String[] POSTERS = {"fullsize", "mega", "big", "medium", "small"};
	private static final String[] RATINGS = {"average", "value", "rating", "score"};

	private YummyDetails() {
	}

	public static AnimeDetails load(AnimeModels.Anime anime, JsonObject json) {
		AnimeDetails details = new AnimeDetails();
		if (json == null) {
			if (anime != null) {
				details.title = anime.title == null ? "" : anime.title;
			}
			return details;
		}
		details.title = text(json, "title");
		details.originalTitle = original(json);
		details.description = text(json, "description");
		details.posterUrl = poster(json);
		details.year = text(json, "year");
		details.type = nested(json, "type", "name");
		details.status = nested(json, "anime_status", "title");
		details.ageRating = age(json);
		details.episodesText = episodes(json);
		details.rating("yummy", rating(json));
		genres(details, json);
		if (details.title.isBlank() && anime != null) {
			details.title = anime.title == null ? "" : anime.title;
		}
		return details;
	}

	public static String shikimoriId(JsonObject json) {
		String id = nested(json, "remote_ids", "shikimori_id");
		return id.isBlank() || "0".equals(id) ? "" : id;
	}

	private static String original(JsonObject json) {
		String value = text(json, "original_title");
		if (!value.isBlank()) {
			return value;
		}
		value = text(json, "title_en");
		if (!value.isBlank()) {
			return value;
		}
		if (json.has("other_titles") && json.get("other_titles").isJsonArray()) {
			for (JsonElement element : json.getAsJsonArray("other_titles")) {
				if (element.isJsonPrimitive()) {
					return element.getAsString().trim();
				}
			}
		}
		return "";
	}

	private static String poster(JsonObject json) {
		if (!json.has("poster") || !json.get("poster").isJsonObject()) {
			return "";
		}
		JsonObject poster = json.getAsJsonObject("poster");
		for (String key : POSTERS) {
			String link = text(poster, key);
			if (!link.isBlank()) {
				return absolute(link);
			}
		}
		return "";
	}

	private static String age(JsonObject json) {
		String value = nested(json, "min_age", "title");
		if (value.isBlank()) {
			value = nested(json, "min_age", "name");
		}
		if (value.isBlank()) {
			String age = nested(json, "min_age", "age");
			if (!age.isBlank() && !"0".equals(age)) {
				value = age + "+";
			}
		}
		return value;
	}

	private static String episodes(JsonObject json) {
		String count = nested(json, "episodes", "count");
		String aired = nested(json, "episodes", "aired");
		boolean hasCount = !count.isBlank() && !"0".equals(count);
		boolean hasAired = !aired.isBlank() && !"0".equals(aired);
		if (hasCount && hasAired && !aired.equals(count)) {
			return aired + " из " + count;
		}
		if (hasCount) {
			return count;
		}
		return hasAired ? aired : "";
	}

	private static String rating(JsonObject json) {
		if (!json.has("rating") || !json.get("rating").isJsonObject()) {
			return "";
		}
		JsonObject rating = json.getAsJsonObject("rating");
		for (String key : RATINGS) {
			String value = text(rating, key);
			if (value.isBlank() || "0".equals(value)) {
				continue;
			}
			try {
				double number = Double.parseDouble(value);
				if (number <= 0) {
					continue;
				}
				return String.format(java.util.Locale.ROOT, "%.2f", number);
			} catch (Exception error) {
				return value;
			}
		}
		return "";
	}

	private static void genres(AnimeDetails details, JsonObject json) {
		if (!json.has("genres") || !json.get("genres").isJsonArray()) {
			return;
		}
		for (JsonElement element : json.getAsJsonArray("genres")) {
			if (element.isJsonPrimitive()) {
				details.genre(element.getAsString().toLowerCase());
				continue;
			}
			if (!element.isJsonObject()) {
				continue;
			}
			JsonObject item = element.getAsJsonObject();
			String name = text(item, "title");
			if (name.isBlank()) {
				name = text(item, "name");
			}
			if (name.isBlank()) {
				name = text(item, "russian");
			}
			details.genre(name.toLowerCase());
		}
	}

	private static String absolute(String link) {
		if (link.startsWith("//")) {
			return "https:" + link;
		}
		if (link.startsWith("/")) {
			return SITE + link;
		}
		return link;
	}

	private static String text(JsonObject json, String key) {
		if (json == null || !json.has(key) || json.get(key).isJsonNull()) {
			return "";
		}
		JsonElement element = json.get(key);
		return element.isJsonPrimitive() ? element.getAsString().trim() : "";
	}

	private static String nested(JsonObject json, String key, String field) {
		if (json == null || !json.has(key) || !json.get(key).isJsonObject()) {
			return "";
		}
		return text(json.getAsJsonObject(key), field);
	}
}
