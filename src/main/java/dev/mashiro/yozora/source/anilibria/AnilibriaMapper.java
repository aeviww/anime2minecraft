package dev.mashiro.yozora.source.anilibria;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mashiro.yozora.source.AnimeModels;

import java.util.ArrayList;
import java.util.List;

public final class AnilibriaMapper {
	private AnilibriaMapper() {
	}

	public static List<AnimeModels.Anime> list(JsonArray array) {
		List<AnimeModels.Anime> result = new ArrayList<>();
		if (array == null) {
			return result;
		}
		for (JsonElement element : array) {
			if (element != null && element.isJsonObject()) {
				AnimeModels.Anime anime = anime(element.getAsJsonObject());
				if (!anime.title.isBlank()) {
					result.add(anime);
				}
			}
		}
		return result;
	}

	public static AnimeModels.Anime anime(JsonObject json) {
		AnimeModels.Anime anime = new AnimeModels.Anime();
		anime.provider = "anilibria";
		JsonObject name = AnilibriaJson.object(json, "name");
		anime.title = AnilibriaJson.text(name, "main");
		if (anime.title.isBlank()) {
			anime.title = AnilibriaJson.text(name, "english");
		}
		anime.originalTitle = AnilibriaJson.text(name, "english");
		anime.id = AnilibriaJson.text(json, "alias");
		if (anime.id.isBlank()) {
			anime.id = AnilibriaJson.text(json, "id");
		}
		anime.pageUrl = AnilibriaApi.HOST + "/anime/releases/release/" + anime.id;
		int year = AnilibriaJson.integer(json, "year");
		if (year > 0) {
			anime.year = String.valueOf(year);
		}
		anime.type = AnilibriaJson.text(AnilibriaJson.object(json, "type"), "description");
		int total = AnilibriaJson.integer(json, "episodes_total");
		if (total > 0) {
			anime.episodes = total;
		}
		anime.status = AnilibriaJson.flag(json, "is_ongoing") ? "онгоинг" : "вышел";
		int favorites = AnilibriaJson.integer(json, "added_in_users_favorites");
		if (favorites > 0) {
			anime.score = String.valueOf(favorites);
		}
		return anime;
	}

	public static String poster(JsonObject json) {
		JsonObject poster = AnilibriaJson.object(json, "poster");
		String src = AnilibriaJson.text(poster, "src");
		if (src.isBlank()) {
			src = AnilibriaJson.text(poster, "preview");
		}
		if (src.isBlank()) {
			src = AnilibriaJson.text(poster, "thumbnail");
		}
		return AnilibriaApi.media(src);
	}

	public static AnimeModels.Episodes episodes(JsonObject release) {
		AnimeModels.Episodes episodes = new AnimeModels.Episodes();
		JsonArray list = AnilibriaJson.array(release, "episodes");
		int total = list.size();
		if (total <= 0) {
			total = Math.max(1, AnilibriaJson.integer(release, "episodes_total"));
		}
		episodes.total = Math.max(1, total);

		AnimeModels.Translation translation = new AnimeModels.Translation(
				"anilibria", "AniLibria", "озвучка", "anilibria");
		translation.episodes = episodes.total;
		episodes.translations.add(translation);

		for (int index = 0; index < list.size(); index++) {
			JsonElement element = list.get(index);
			if (element == null || !element.isJsonObject()) {
				continue;
			}
			JsonObject item = element.getAsJsonObject();
			AnimeModels.EpisodeTitle title = new AnimeModels.EpisodeTitle();
			int ordinal = AnilibriaJson.integer(item, "ordinal");
			title.number = ordinal > 0 ? ordinal : index + 1;
			title.title = AnilibriaJson.text(item, "name");
			episodes.titles.add(title);
		}
		return episodes;
	}

	public static AnimeModels.Stream stream(JsonObject release, int episode, int quality) {
		JsonObject target = episodeAt(release, episode);
		if (target == null) {
			throw new IllegalStateException("anilibria: серия " + episode + " не найдена");
		}
		String url = quality(target, quality);
		if (url.isBlank()) {
			throw new IllegalStateException("anilibria: нет ссылки на видео");
		}
		AnimeModels.Stream stream = new AnimeModels.Stream();
		stream.url = AnilibriaApi.media(url);
		stream.kind = "HLS";
		stream.quality = quality;
		stream.maxQuality = 1080;
		stream.headers.put("Referer", AnilibriaApi.HOST + "/");
		stream.headers.put("User-Agent", dev.mashiro.yozora.source.Http.USER_AGENT);
		addRange(stream, AnilibriaJson.object(target, "opening"));
		addRange(stream, AnilibriaJson.object(target, "ending"));
		return stream;
	}

	private static JsonObject episodeAt(JsonObject release, int episode) {
		JsonArray list = AnilibriaJson.array(release, "episodes");
		for (JsonElement element : list) {
			if (element != null && element.isJsonObject()) {
				JsonObject item = element.getAsJsonObject();
				if (AnilibriaJson.integer(item, "ordinal") == episode) {
					return item;
				}
			}
		}
		int index = episode - 1;
		if (index >= 0 && index < list.size() && list.get(index).isJsonObject()) {
			return list.get(index).getAsJsonObject();
		}
		return null;
	}

	private static String quality(JsonObject episode, int quality) {
		String[] order;
		if (quality >= 1080) {
			order = new String[]{"hls_1080", "hls_720", "hls_480"};
		} else if (quality >= 720) {
			order = new String[]{"hls_720", "hls_1080", "hls_480"};
		} else {
			order = new String[]{"hls_480", "hls_720", "hls_1080"};
		}
		for (String key : order) {
			String value = AnilibriaJson.text(episode, key);
			if (!value.isBlank()) {
				return value;
			}
		}
		return "";
	}

	private static void addRange(AnimeModels.Stream stream, JsonObject range) {
		int start = AnilibriaJson.integer(range, "start");
		int stop = AnilibriaJson.integer(range, "stop");
		if (stop > start && stop > 0) {
			List<Integer> pair = new ArrayList<>();
			pair.add(start);
			pair.add(stop);
			stream.timecodes.add(pair);
		}
	}
}
