package dev.mashiro.yozora.source.anilibria;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.Http;
import dev.mashiro.yozora.source.detail.AnimeDetails;

public final class AnilibriaDetails {
	private AnilibriaDetails() {
	}

	public static AnimeDetails load(AnimeModels.Anime anime, JsonObject release) {
		AnimeDetails details = new AnimeDetails();
		JsonObject name = AnilibriaJson.object(release, "name");
		details.title = AnilibriaJson.text(name, "main");
		if (details.title.isBlank() && anime != null) {
			details.title = anime.title;
		}
		details.originalTitle = AnilibriaJson.text(name, "english");
		details.description = AnilibriaJson.text(release, "description");
		details.posterUrl = AnilibriaMapper.poster(release);
		int year = AnilibriaJson.integer(release, "year");
		details.year = year > 0 ? String.valueOf(year) : "";
		details.type = AnilibriaJson.text(AnilibriaJson.object(release, "type"), "description");
		details.status = AnilibriaJson.flag(release, "is_ongoing")
				? "онгоинг" : "вышел";
		details.ageRating = AnilibriaJson.text(AnilibriaJson.object(release, "age_rating"), "label");
		int total = AnilibriaJson.integer(release, "episodes_total");
		int listed = AnilibriaJson.array(release, "episodes").size();
		if (listed > 0 || total > 0) {
			details.episodesText = (listed > 0 ? String.valueOf(listed) : "?")
					+ " / " + (total > 0 ? String.valueOf(total) : "?");
		}

		for (JsonElement element : AnilibriaJson.array(release, "genres")) {
			if (element != null && element.isJsonObject()) {
				details.genre(AnilibriaJson.text(element.getAsJsonObject(), "name"));
			}
		}

		int favorites = AnilibriaJson.integer(release, "added_in_users_favorites");
		if (favorites > 0) {
			details.rating("AniLibria", favorites + " в избранном");
		}
		int watching = AnilibriaJson.integer(release, "added_in_watching_collection");
		if (watching > 0) {
			details.rating("смотрят", String.valueOf(watching));
		}

		franchise(details, release);
		return details;
	}

	private static void franchise(AnimeDetails details, JsonObject release) {
		String releaseId = AnilibriaJson.text(release, "id");
		if (releaseId.isBlank()) {
			return;
		}
		String selfAlias = AnilibriaJson.text(release, "alias");
		String selfTitle = details.title == null ? "" : details.title.trim();
		try {
			String body = Http.get(AnilibriaApi.HOST + "/api/v1/anime/franchises/release/" + releaseId,
					AnilibriaApi.headers());
			JsonElement parsed = com.google.gson.JsonParser.parseString(body);
			if (!parsed.isJsonArray()) {
				return;
			}
			for (JsonElement element : parsed.getAsJsonArray()) {
				if (element == null || !element.isJsonObject()) {
					continue;
				}
				JsonObject franchise = element.getAsJsonObject();
				String label = AnilibriaJson.text(franchise, "name");
				JsonArray items = AnilibriaJson.array(franchise, "franchise_releases");
				for (JsonElement entry : items) {
					if (entry == null || !entry.isJsonObject()) {
						continue;
					}
					JsonObject item = entry.getAsJsonObject();
					JsonObject inner = AnilibriaJson.object(item, "release");
					JsonObject target = inner.size() > 0 ? inner : item;
					String alias = AnilibriaJson.text(target, "alias");
					JsonObject names = AnilibriaJson.object(target, "name");
					String title = AnilibriaJson.text(names, "main");
					if (title.isBlank()) {
						title = AnilibriaJson.text(item, "name");
					}
					if (alias.isBlank() || title.isBlank()) {
						continue;
					}

					String innerId = AnilibriaJson.text(target, "id");
					if (alias.equalsIgnoreCase(selfAlias) || innerId.equals(releaseId)
							|| title.equalsIgnoreCase(selfTitle)) {
						continue;
					}

					String relation = label.isBlank() || label.equalsIgnoreCase(selfTitle)
							|| label.equalsIgnoreCase(title)
							? "франшиза" : label;
					details.relate("anilibria", relation,
							title, AnilibriaApi.HOST + "/anime/releases/release/" + alias, alias);
				}
			}
		} catch (Exception ignored) {
		}
	}
}
