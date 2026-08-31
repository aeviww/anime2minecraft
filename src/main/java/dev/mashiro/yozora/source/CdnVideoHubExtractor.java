package dev.mashiro.yozora.source;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mashiro.yozora.YozoraClient;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CdnVideoHubExtractor {
	private static final String API = "https://plapi.cdnvideohub.com/api/v1/player/sv";

	private static final Pattern IFRAME_PATH = Pattern.compile(
			"/cdn-iframe/(\\d+)/([^/?#]+)/(\\d+)/(\\d+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern PUBLISHER = attribute("publisher-id", "publisher_id");
	private static final Pattern AGGREGATOR = attribute("aggregator", "aggregator");
	private static final Pattern TITLE = attribute("title-id", "title_id");

	private static final Map<String, Integer> RESOLUTIONS = new LinkedHashMap<>();

	static {
		RESOLUTIONS.put("mpegTinyUrl", 144);
		RESOLUTIONS.put("mpegLowestUrl", 240);
		RESOLUTIONS.put("mpegLowUrl", 360);
		RESOLUTIONS.put("mpegMediumUrl", 480);
		RESOLUTIONS.put("mpegHighUrl", 720);
		RESOLUTIONS.put("mpegFullHdUrl", 1080);
		RESOLUTIONS.put("mpegQhdUrl", 1440);
		RESOLUTIONS.put("mpeg2kUrl", 2048);
		RESOLUTIONS.put("mpeg4kUrl", 4096);
	}

	private CdnVideoHubExtractor() {
	}

	private static Pattern attribute(String dashed, String underscored) {
		return Pattern.compile("data-(?:" + dashed + "|" + underscored + ")\\s*=\\s*[\"']([^\"']+)[\"']",
				Pattern.CASE_INSENSITIVE);
	}

	public static boolean handles(String url) {
		return url != null && url.toLowerCase().contains("/cdn-iframe/");
	}

	public static AnimeModels.Stream extract(String pageUrl, String referer, int quality) throws Exception {
		String target = Http.absolute(pageUrl);
		String dubber = "";
		int season = 1;
		int episode = 1;
		Matcher path = IFRAME_PATH.matcher(target);
		if (path.find()) {
			dubber = decode(path.group(2));
			season = parse(path.group(3), 1);
			episode = parse(path.group(4), 1);
		}

		String origin = origin(target);
		String html = Http.get(target, Http.headers(
				"Referer", referer == null || referer.isBlank() ? origin + "/" : referer,
				"Accept", "text/html,application/xhtml+xml,*/*;q=0.8",
				"X-Requested-With", "XMLHttpRequest",
				"Accept-Language", "ru-RU,ru;q=0.9"));

		String publisher = first(PUBLISHER, html);
		String aggregator = first(AGGREGATOR, html);
		String titleId = first(TITLE, html);
		if (publisher == null || aggregator == null || titleId == null) {
			YozoraClient.LOGGER.warn("cdnvideohub: нет параметров плеера на {} ({} байт)", target, html.length());
			throw new IllegalStateException("cdnvideohub не отдал параметры плеера");
		}

		JsonObject playlist = Http.getJson(API + "/playlist?pub=" + Http.encode(publisher)
				+ "&aggr=" + Http.encode(aggregator)
				+ "&id=" + Http.encode(titleId), apiHeaders(origin));
		String vkId = pickVkId(playlist, dubber, season, episode);
		if (vkId == null) {
			throw new IllegalStateException("cdnvideohub: серия " + episode + " не нашлась в плейлисте");
		}

		JsonObject video = Http.getJson(API + "/video/" + vkId, apiHeaders(origin));
		JsonObject sources = video != null && video.has("sources") && video.get("sources").isJsonObject()
				? video.getAsJsonObject("sources")
				: null;
		if (sources == null) {
			throw new IllegalStateException("cdnvideohub: api не отдало ссылки на видео");
		}
		return build(sources, origin, quality);
	}

	private static final Pattern JS_PUBLISHER = Pattern.compile(
			"(?:data_pub_id|dataPubId|pubId|pub)\\s*[:=]\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
	private static final Pattern JS_AGGREGATOR = Pattern.compile(
			"(?:aggr|aggregator)\\s*[:=]\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

	private static final Pattern JSON_PUBLISHER = Pattern.compile(
			"[\"']data-publisher-id[\"']\\s*:\\s*[\"']?(\\d+)[\"']?", Pattern.CASE_INSENSITIVE);
	private static final Pattern JSON_AGGREGATOR = Pattern.compile(
			"[\"']data-aggregator[\"']\\s*:\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
	private static final Pattern JSON_TITLE = Pattern.compile(
			"[\"']data-title-id[\"']\\s*:\\s*[\"']?(\\d+)[\"']?", Pattern.CASE_INSENSITIVE);

	public static String[] paramsFrom(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}
		String publisher = first(PUBLISHER, text);
		if (publisher == null) {
			publisher = first(JSON_PUBLISHER, text);
		}
		if (publisher == null) {
			publisher = first(JS_PUBLISHER, text);
		}
		String aggregator = first(AGGREGATOR, text);
		if (aggregator == null) {
			aggregator = first(JSON_AGGREGATOR, text);
		}
		if (aggregator == null) {
			aggregator = first(JS_AGGREGATOR, text);
		}
		String titleId = first(TITLE, text);
		if (titleId == null) {
			titleId = first(JSON_TITLE, text);
		}
		if (publisher == null || aggregator == null) {
			return null;
		}
		return new String[] {publisher, aggregator, titleId == null ? "" : titleId};
	}

	public static AnimeModels.Stream fromParams(String publisher, String aggregator, String titleId,
												int season, int episode, String dubber,
												String referer, int quality) throws Exception {
		if (publisher == null || publisher.isBlank() || aggregator == null || aggregator.isBlank()
				|| titleId == null || titleId.isBlank()) {
			throw new IllegalStateException("cdnvideohub: не хватает параметров плеера");
		}
		String origin = referer == null || referer.isBlank()
				? "https://plapi.cdnvideohub.com"
				: origin(referer);

		JsonObject playlist = Http.getJson(API + "/playlist?pub=" + Http.encode(publisher)
				+ "&aggr=" + Http.encode(aggregator)
				+ "&id=" + Http.encode(titleId), apiHeaders(origin));
		String vkId = pickVkId(playlist, dubber == null ? "" : dubber, season, episode);
		if (vkId == null) {
			throw new IllegalStateException("cdnvideohub: серия " + episode + " не нашлась в плейлисте");
		}

		JsonObject video = Http.getJson(API + "/video/" + vkId, apiHeaders(origin));
		JsonObject sources = video != null && video.has("sources") && video.get("sources").isJsonObject()
				? video.getAsJsonObject("sources")
				: null;
		if (sources == null) {
			throw new IllegalStateException("cdnvideohub: api не отдало ссылки на видео");
		}
		return build(sources, origin, quality);
	}

	private static String pickVkId(JsonObject playlist, String dubber, int season, int episode) {
		if (playlist == null || !playlist.has("items") || !playlist.get("items").isJsonArray()) {
			return null;
		}
		JsonArray items = playlist.getAsJsonArray("items");
		String byEpisode = null;
		String any = null;
		for (JsonElement element : items) {
			if (!element.isJsonObject()) {
				continue;
			}
			JsonObject item = element.getAsJsonObject();
			String vkId = text(item, "vkId");
			if (vkId == null || vkId.isBlank()) {
				continue;
			}
			if (any == null) {
				any = vkId;
			}
			if (number(item, "episode", -1) != episode) {
				continue;
			}
			int itemSeason = number(item, "season", -1);
			if (itemSeason >= 0 && itemSeason != season) {
				continue;
			}
			if (byEpisode == null) {
				byEpisode = vkId;
			}
			String studio = text(item, "voiceStudio");
			if (studio != null && !dubber.isBlank() && studio.equalsIgnoreCase(dubber)) {
				return vkId;
			}
		}
		return byEpisode != null ? byEpisode : any;
	}

	private static AnimeModels.Stream build(JsonObject sources, String origin, int quality) {
		String best = null;
		int bestHeight = -1;
		String top = null;
		int topHeight = 0;
		for (Map.Entry<String, Integer> entry : RESOLUTIONS.entrySet()) {
			String link = text(sources, entry.getKey());
			if (link == null || link.isBlank()) {
				continue;
			}
			int height = entry.getValue();
			if (height > topHeight) {
				topHeight = height;
				top = link;
			}
			if (height <= quality && height > bestHeight) {
				bestHeight = height;
				best = link;
			}
		}
		String kind = "MP4";
		if (best == null) {
			best = top;
			bestHeight = topHeight;
		}
		if (best == null) {
			best = text(sources, "hlsUrl");
			kind = "HLS";
			bestHeight = quality;
		}
		if (best == null) {
			best = text(sources, "dashUrl");
			kind = "MPD";
			bestHeight = quality;
		}
		if (best == null) {
			throw new IllegalStateException("cdnvideohub: список ссылок пустой");
		}

		AnimeModels.Stream stream = new AnimeModels.Stream();
		stream.url = Http.absolute(best);
		stream.kind = kind;

		stream.forceRelay = true;
		stream.quality = bestHeight;
		stream.maxQuality = topHeight > 0 ? topHeight : null;
		stream.headers.put("Referer", origin + "/");
		stream.headers.put("Origin", origin);
		stream.headers.put("User-Agent", Http.USER_AGENT);
		stream.headers.put("Accept-Language", "ru-RU");
		YozoraClient.LOGGER.debug("cdnvideohub: {} {}p", kind, bestHeight);
		return stream;
	}

	private static Map<String, String> apiHeaders(String origin) {
		return Http.headers(
				"Accept", "application/json, text/plain, */*",
				"Referer", origin + "/",
				"Origin", origin,
				"X-Requested-With", "XMLHttpRequest",
				"Accept-Language", "ru-RU,ru;q=0.9");
	}

	private static String text(JsonObject object, String key) {
		if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
			return null;
		}
		try {
			return object.get(key).getAsString();
		} catch (Exception error) {
			return null;
		}
	}

	private static int number(JsonObject object, String key, int fallback) {
		if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
			return fallback;
		}
		try {
			return object.get(key).getAsInt();
		} catch (Exception error) {
			return fallback;
		}
	}

	private static String first(Pattern pattern, String text) {
		Matcher matcher = pattern.matcher(text);
		return matcher.find() ? matcher.group(1).trim() : null;
	}

	private static int parse(String value, int fallback) {
		try {
			return Integer.parseInt(value.trim());
		} catch (Exception error) {
			return fallback;
		}
	}

	private static String decode(String value) {
		try {
			return URLDecoder.decode(value, StandardCharsets.UTF_8);
		} catch (Exception error) {
			return value;
		}
	}

	private static String origin(String url) {
		String host = Http.host(url);
		return host == null || host.isBlank() ? url : "https://" + host;
	}
}
