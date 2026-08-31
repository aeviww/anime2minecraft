package dev.mashiro.yozora.source;

import com.google.gson.JsonObject;
import dev.mashiro.yozora.YozoraClient;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AksorExtractor {
	private static final Pattern VIDEO_ID = Pattern.compile(
			"aksor(?:\\.yani)?\\.tv/video/([A-Za-z0-9]+)", Pattern.CASE_INSENSITIVE);
	private static final String API = "https://player.aksor.tv/api/video/";
	private static final String ORIGIN = "https://player.aksor.tv";

	private static final String[] KEYS = {"q360", "q480", "q720", "q1080", "q2k", "q4k"};
	private static final int[] HEIGHTS = {360, 480, 720, 1080, 1440, 2160};

	private AksorExtractor() {
	}

	public static boolean handles(String host) {
		return host != null && host.toLowerCase().contains("aksor");
	}

	public static AnimeModels.Stream extract(String pageUrl, String referer, int quality) throws Exception {
		Matcher matcher = VIDEO_ID.matcher(pageUrl);
		if (!matcher.find()) {
			throw new IllegalStateException("aksor: в ссылке нет id видео");
		}
		String id = matcher.group(1);
		JsonObject json = Http.getJson(API + id, Http.headers(
				"Accept", "application/json",
				"Referer", referer == null || referer.isBlank() ? ORIGIN + "/" : referer,
				"Accept-Language", "ru-RU,ru;q=0.9"));
		JsonObject qualities = json != null && json.has("qualities") && json.get("qualities").isJsonObject()
				? json.getAsJsonObject("qualities")
				: null;
		if (qualities == null) {
			throw new IllegalStateException("aksor: в ответе нет списка качеств");
		}

		String best = null;
		int bestHeight = -1;
		String top = null;
		int topHeight = 0;
		for (int i = 0; i < KEYS.length; i++) {
			if (!qualities.has(KEYS[i]) || qualities.get(KEYS[i]).isJsonNull()) {
				continue;
			}
			String link;
			try {
				link = qualities.get(KEYS[i]).getAsString();
			} catch (Exception error) {
				continue;
			}
			if (link == null || link.isBlank()) {
				continue;
			}
			int height = HEIGHTS[i];
			if (height > topHeight) {
				topHeight = height;
				top = link;
			}
			if (height <= quality && height > bestHeight) {
				bestHeight = height;
				best = link;
			}
		}
		if (best == null) {
			best = top;
			bestHeight = topHeight;
		}
		if (best == null) {
			throw new IllegalStateException("aksor: ни одно качество не отдалось");
		}

		AnimeModels.Stream stream = new AnimeModels.Stream();
		stream.url = Http.absolute(best);
		stream.kind = stream.url.toLowerCase().contains(".m3u8") ? "HLS"
				: (stream.url.toLowerCase().contains(".mpd") ? "MPD" : "MP4");
		stream.quality = bestHeight;
		stream.maxQuality = topHeight > 0 ? topHeight : null;
		stream.headers.put("Referer", ORIGIN + "/");
		stream.headers.put("Origin", ORIGIN);
		stream.headers.put("User-Agent", Http.USER_AGENT);
		stream.headers.put("Accept-Language", "ru-RU");
		stream.forceRelay = true;
		YozoraClient.LOGGER.debug("aksor: {} -> {}p", id, bestHeight);
		return stream;
	}
}
