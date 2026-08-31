package dev.mashiro.yozora.source.yummy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.AnimeSource;
import dev.mashiro.yozora.source.AnimegoCdnExtractor;
import dev.mashiro.yozora.source.CdnVideoHubExtractor;
import dev.mashiro.yozora.source.Http;
import dev.mashiro.yozora.source.KodikExtractor;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class YummyAnimeSource implements AnimeSource {
	private static final String API = "https://api.yani.tv";
	private static final String SITE = "https://yummyani.me";

	private static final Pattern SCRIPT_SRC = Pattern.compile(
			"<script[^>]+src\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

	private final Map<String, List<Video>> videos = new ConcurrentHashMap<>();

	private final Map<String, JsonObject> meta = new ConcurrentHashMap<>();

	private record Video(int number, String dubbing, String iframe) {
	}

	@Override
	public String id() {
		return "yummy";
	}

	@Override
	public String displayName() {
		return "Yummy Anime";
	}

	private static Map<String, String> headers() {
		return Http.headers(
				"Accept", "application/json, text/plain, */*",
				"X-Requested-With", "XMLHttpRequest",
				"Referer", SITE + "/",
				"Accept-Language", "ru-RU,ru;q=0.9");
	}

	@Override
	public List<AnimeModels.Anime> search(String query) throws Exception {
		String url = API + "/anime?q=" + Http.encode(query == null ? "" : query.trim()) + "&offset=0&limit=20";
		return list(Http.getJson(url, headers()));
	}

	@Override
	public boolean supportsCatalog() {
		return true;
	}

	@Override
	public List<AnimeModels.CatalogFilter> catalog() {
		List<AnimeModels.CatalogFilter> filters = new ArrayList<>();
		filters.add(new AnimeModels.CatalogFilter("всё подряд", "", "all"));
		filters.add(new AnimeModels.CatalogFilter("онгоинги (расписание)", "schedule", "ongoing"));
		return filters;
	}

	@Override
	public List<AnimeModels.Anime> browse(AnimeModels.CatalogFilter filter, int page) throws Exception {
		if (filter != null && "schedule".equals(filter.path)) {
			return list(Http.getJson(API + "/anime/schedule", headers()));
		}
		int offset = Math.max(0, page - 1) * 20;
		return list(Http.getJson(API + "/anime?offset=" + offset + "&limit=20", headers()));
	}

	private List<AnimeModels.Anime> list(JsonObject body) {
		List<AnimeModels.Anime> result = new ArrayList<>();
		if (body == null || !body.has("response") || !body.get("response").isJsonArray()) {
			return result;
		}
		for (JsonElement element : body.getAsJsonArray("response")) {
			if (!element.isJsonObject()) {
				continue;
			}
			JsonObject item = element.getAsJsonObject();
			String animeId = text(item, "anime_id");
			if (animeId.isBlank()) {
				animeId = text(item, "id");
			}
			String title = text(item, "title");
			if (animeId.isBlank() || title.isBlank()) {
				continue;
			}
			AnimeModels.Anime anime = new AnimeModels.Anime("yummy", animeId, title);

			meta.put(animeId, item);
			anime.pageUrl = SITE + "/catalog/item/" + text(item, "anime_url");
			anime.year = text(item, "year");
			anime.type = nested(item, "type", "name");
			anime.status = nested(item, "anime_status", "title");
			String count = nested(item, "episodes", "count");
			if (!count.isBlank()) {
				try {
					anime.episodes = Integer.parseInt(count);
				} catch (Exception ignored) {
				}
			}
			result.add(anime);
		}
		return result;
	}

	@Override
	public AnimeModels.Episodes episodes(AnimeModels.Anime anime) throws Exception {
		List<Video> items = videoList(anime);

		Map<String, java.util.TreeSet<Integer>> byDubbing = new LinkedHashMap<>();
		for (Video video : items) {
			if (video.number() < 1) {
				continue;
			}
			byDubbing.computeIfAbsent(video.dubbing(), key -> new java.util.TreeSet<>()).add(video.number());
		}

		int total = 1;
		for (java.util.TreeSet<Integer> numbers : byDubbing.values()) {
			total = Math.max(total, numbers.size());
		}

		AnimeModels.Episodes episodes = new AnimeModels.Episodes();
		episodes.total = total;
		for (Map.Entry<String, java.util.TreeSet<Integer>> entry : byDubbing.entrySet()) {
			String player = "unknown";
			for (Video video : items) {
				if (entry.getKey().equals(video.dubbing())) {
					player = playerKind(video.iframe());
					break;
				}
			}
			AnimeModels.Translation translation =
					new AnimeModels.Translation(entry.getKey(), entry.getKey(), "озвучка", player);
			translation.episodes = entry.getValue().size();
			episodes.translations.add(translation);
		}
		if (episodes.translations.isEmpty()) {
			episodes.translations.add(new AnimeModels.Translation("yummy", "Yummy", "озвучка", "cvh"));
		}
		return episodes;
	}

	public JsonObject meta(AnimeModels.Anime anime) {
		String animeId = anime == null || anime.id == null ? "" : anime.id.trim();
		if (animeId.isBlank()) {
			return null;
		}
		JsonObject cached = meta.get(animeId);
		if (cached != null) {
			return cached;
		}
		try {
			JsonObject body = Http.getJson(API + "/anime?ids=" + Http.encode(animeId), headers());
			if (body != null && body.has("response") && body.get("response").isJsonArray()) {
				for (JsonElement element : body.getAsJsonArray("response")) {
					if (element.isJsonObject()) {
						JsonObject item = element.getAsJsonObject();
						meta.put(animeId, item);
						return item;
					}
				}
			}
		} catch (Exception error) {
			YozoraClient.LOGGER.warn("yummy: не смог взять инфо о тайтле {} ({})", animeId, error.toString());
		}
		return null;
	}

	private List<Video> videoList(AnimeModels.Anime anime) throws Exception {
		String animeId = anime == null ? "" : anime.id;
		if (animeId == null || animeId.isBlank()) {
			throw new IllegalStateException("yummy: нет id тайтла");
		}
		List<Video> cached = videos.get(animeId);
		if (cached != null && !cached.isEmpty()) {
			return cached;
		}

		JsonObject body = Http.getJson(API + "/anime/" + animeId + "/videos", headers());
		JsonArray array = body != null && body.has("response") && body.get("response").isJsonArray()
				? body.getAsJsonArray("response")
				: new JsonArray();

		List<Video> items = new ArrayList<>();
		for (JsonElement element : array) {
			if (!element.isJsonObject()) {
				continue;
			}
			JsonObject json = element.getAsJsonObject();
			String iframe = text(json, "iframe_url");
			if (iframe.isBlank() || iframe.contains("alloha")) {
				continue;
			}
			if (iframe.startsWith("//")) {
				iframe = "https:" + iframe;
			}
			int number;
			try {
				number = Integer.parseInt(text(json, "number"));
			} catch (Exception error) {
				number = items.size() + 1;
			}
			String dubbing = nested(json, "data", "dubbing");
			items.add(new Video(number, dubbing.isBlank() ? "Yummy" : dubbing, iframe));
		}
		if (items.isEmpty()) {
			throw new IllegalStateException("yummy: нет доступных плееров для «" + anime.displayTitle() + "»");
		}
		videos.put(animeId, items);
		return items;
	}

	@Override
	public AnimeModels.Stream stream(AnimeModels.Anime anime, AnimeModels.Translation translation,
									 int episode, int quality) throws Exception {
		List<Video> items = videoList(anime);
		int wanted = Math.max(1, episode);
		String dubbing = translation == null || translation.id == null ? "" : translation.id;

		Video picked = null;
		Video sameEpisode = null;
		for (Video video : items) {
			if (video.number() != wanted) {
				continue;
			}
			if (sameEpisode == null) {
				sameEpisode = video;
			}
			if (!dubbing.isBlank() && dubbing.equalsIgnoreCase(video.dubbing())) {
				picked = video;
				break;
			}
		}
		if (picked == null) {
			picked = sameEpisode;
		}
		if (picked == null) {
			throw new IllegalStateException("yummy: серии " + wanted + " нет в списке");
		}

		List<Video> candidates = new ArrayList<>();
		candidates.add(picked);
		for (Video video : items) {
			if (video.number() == wanted && video != picked) {
				candidates.add(video);
			}
		}
		Exception first = null;
		for (Video candidate : candidates) {
			try {
				return streamFrom(candidate.iframe(), wanted, quality);
			} catch (Exception error) {
				if (first == null) {
					first = error;
				}
				YozoraClient.LOGGER.warn("yummy: плеер {} / {} не сработал ({}), пробую следующий",
						candidate.dubbing(), playerKind(candidate.iframe()), error.toString());
			}
		}
		throw first == null ? new IllegalStateException("yummy: нет рабочего плеера для серии " + wanted) : first;
	}

	private static AnimeModels.Stream streamFrom(String iframe, int wanted, int quality) throws Exception {
		if (iframe.contains("/iframeCVH.html")) {
			return viaCdnVideoHub(iframe, wanted, quality);
		}
		if (KodikExtractor.handles(iframe)) {
			return KodikExtractor.extract(iframe, SITE + "/", quality);
		}
		if (CdnVideoHubExtractor.handles(iframe)) {
			return CdnVideoHubExtractor.extract(iframe, SITE + "/", quality);
		}
		return AnimegoCdnExtractor.extract(iframe, SITE + "/", wanted, quality);
	}

	private static String playerKind(String iframe) {
		String value = iframe == null ? "" : iframe.toLowerCase();
		if (value.contains("iframecvh") || value.contains("cdnvideohub") || value.contains("/cdn-iframe/")) {
			return "cvh";
		}
		if (KodikExtractor.handles(iframe)) {
			return "kodik";
		}
		if (value.contains("aksor")) {
			return "aksor";
		}
		return "web";
	}

	private static AnimeModels.Stream viaCdnVideoHub(String iframe, int episode, int quality) throws Exception {
		Map<String, String> query = queryParams(iframe);
		String titleId = query.getOrDefault("anime_id", "");
		String dubbingCode = query.getOrDefault("dubbing_code", "");
		int episodeNumber = episode;
		try {
			episodeNumber = Integer.parseInt(query.getOrDefault("episode", String.valueOf(episode)));
		} catch (Exception ignored) {
		}

		String html = Http.get(iframe, Http.headers(
				"Referer", SITE + "/",
				"Accept", "text/html,application/xhtml+xml,*/*;q=0.8",
				"Accept-Language", "ru-RU,ru;q=0.9"));

		String[] params = CdnVideoHubExtractor.paramsFrom(html);
		int tried = 0;
		if (params == null) {
			String origin = origin(iframe);
			Matcher scripts = SCRIPT_SRC.matcher(html);
			while (scripts.find() && tried < 8 && params == null) {
				String src = Http.unescapeHtml(scripts.group(1)).trim();
				if (src.isBlank() || !src.toLowerCase().contains(".js")) {
					continue;
				}
				String scriptUrl = src.startsWith("http")
						? src
						: origin + (src.startsWith("/") ? src : "/" + src);
				tried++;
				try {
					params = CdnVideoHubExtractor.paramsFrom(Http.get(scriptUrl, Http.headers(
							"Referer", iframe,
							"Accept", "*/*",
							"Accept-Encoding", "identity")));
				} catch (Exception error) {
					YozoraClient.LOGGER.warn("yummy: скрипт {} не скачался ({})", scriptUrl, error.toString());
				}
			}
		}
		if (params == null) {
			YozoraClient.LOGGER.warn("yummy: параметров нет ни в iframe ({} байт), ни в {} скриптах: {}",
					html.length(), tried, iframe);
			throw new IllegalStateException("yummy: плеер не отдал параметры cdnvideohub - возьми другую озвучку");
		}
		if (titleId.isBlank()) {
			titleId = params[2];
		}
		return CdnVideoHubExtractor.fromParams(params[0], params[1], titleId,
				1, episodeNumber, dubbingCode, iframe, quality);
	}

	private static Map<String, String> queryParams(String url) {
		Map<String, String> params = new LinkedHashMap<>();
		int mark = url.indexOf('?');
		if (mark < 0) {
			return params;
		}
		String query = url.substring(mark + 1);
		int hash = query.indexOf('#');
		if (hash >= 0) {
			query = query.substring(0, hash);
		}
		for (String pair : query.split("&")) {
			if (pair.isBlank()) {
				continue;
			}
			int eq = pair.indexOf('=');
			String key = eq < 0 ? pair : pair.substring(0, eq);
			String value = eq < 0 ? "" : pair.substring(eq + 1);
			try {
				params.put(URLDecoder.decode(key, StandardCharsets.UTF_8),
						URLDecoder.decode(value, StandardCharsets.UTF_8));
			} catch (Exception error) {
				params.put(key, value);
			}
		}
		return params;
	}

	private static String origin(String url) {
		String host = Http.host(url);
		return host == null || host.isBlank() ? SITE : "https://" + host;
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
