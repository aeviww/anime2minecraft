package dev.mashiro.yozora.source;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mashiro.yozora.debug.DebugLog;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class KodikExtractor {
	private static final Pattern URL_PARAMS = Pattern.compile("urlParams\\s*=\\s*'([^']+)'");
	private static final Pattern VIDEO_TYPE = Pattern.compile("videoInfo\\.type\\s*=\\s*'([^']+)'");
	private static final Pattern VIDEO_HASH = Pattern.compile("videoInfo\\.hash\\s*=\\s*'([^']+)'");
	private static final Pattern VIDEO_ID = Pattern.compile("videoInfo\\.id\\s*=\\s*'([^']+)'");
	private static final Pattern PLAYER_SCRIPT = Pattern.compile(
			"<script[^>]+src\\s*=\\s*[\"']([^\"']*player[^\"']*\\.js[^\"']*)[\"']", Pattern.CASE_INSENSITIVE);
	private static final Pattern API_PATH = Pattern.compile("atob\\(\"([A-Za-z0-9+/=]{4,64})\"\\)");
	private static final Pattern PATH_INFO = Pattern.compile(
			"/(seria|serial|video|film|season|episode)/(\\d+)/([0-9a-zA-Z]+)/", Pattern.CASE_INSENSITIVE);

	private static final List<String> FALLBACK_PATHS = List.of("/ftor", "/gvi", "/kor");

	private KodikExtractor() {
	}

	public static boolean handles(String url) {
		String host = Http.host(url);
		host = host == null ? "" : host.toLowerCase();
		return host.contains("kodik") || host.contains("aniqit") || host.contains("anivod");
	}

	public static AnimeModels.Stream extract(String embedUrl, String referer, int quality) throws Exception {
		String url = Http.absolute(embedUrl);
		if (url.isBlank()) {
			throw new IllegalStateException("kodik: пустая ссылка на плеер");
		}
		String site = referer == null || referer.isBlank() ? "https://yummyani.me/" : referer;
		String page = Http.get(url, Http.headers(
				"Referer", site,
				"Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
				"Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8",
				"Sec-Fetch-Dest", "iframe",
				"Sec-Fetch-Mode", "navigate",
				"Sec-Fetch-Site", "cross-site"));

		String type = find(VIDEO_TYPE, page);
		String hash = find(VIDEO_HASH, page);
		String id = find(VIDEO_ID, page);
		Matcher path = PATH_INFO.matcher(url);
		if (path.find()) {
			if (type.isEmpty()) {
				type = path.group(1).toLowerCase();
			}
			if (id.isEmpty()) {
				id = path.group(2);
			}
			if (hash.isEmpty()) {
				hash = path.group(3);
			}
		}
		if (type.isEmpty() || hash.isEmpty() || id.isEmpty()) {
			DebugLog.error("kodik", "не нашёл videoInfo на странице · " + url
					+ " · " + page.length() + " байт", null);
			throw new IllegalStateException("kodik: страница плеера без параметров видео");
		}

		Map<String, String> form = new LinkedHashMap<>();
		form.put("hash", hash);
		form.put("id", id);
		form.put("type", type);
		String raw = find(URL_PARAMS, page);
		if (!raw.isBlank()) {
			try {
				JsonObject params = Http.parseObject(Http.unescapeHtml(raw));
				for (String key : List.of("d", "d_sign", "pd", "pd_sign", "ref", "ref_sign")) {
					if (params.has(key) && !params.get(key).isJsonNull()) {
						form.put(key, params.get(key).getAsString());
					}
				}
			} catch (Exception error) {
				DebugLog.trace("kodik", "urlParams не разобрались · " + Sources.describe(error));
			}
		}
		form.putIfAbsent("ref", origin(site));
		form.put("bad_user", "true");
		form.put("cdn_is_working", "true");
		form.put("info", "{}");

		String origin = origin(url);
		Exception last = null;
		for (String endpoint : endpoints(page, origin, site)) {
			try {
				JsonObject answer = Http.postFormJson(endpoint, form, Http.headers(
						"Origin", origin,
						"Referer", url,
						"X-Requested-With", "XMLHttpRequest",
						"Accept", "application/json, text/javascript, */*; q=0.01",
						"Accept-Language", "ru-RU,ru;q=0.9"));
				AnimeModels.Stream stream = fromAnswer(answer, quality, origin);
				if (stream != null) {
					DebugLog.trace("kodik", "поток " + stream.quality + "p · " + endpoint + " · " + stream.url);
					return stream;
				}
				DebugLog.trace("kodik", "ответ без ссылок · " + endpoint);
			} catch (Exception error) {
				last = error;
				DebugLog.trace("kodik", "не вышло " + endpoint + " · " + Sources.describe(error));
			}
		}
		if (last != null) {
			DebugLog.error("kodik", "ни один эндпоинт не ответил · " + url, last);
			throw last;
		}
		throw new IllegalStateException("kodik не отдал ссылки на видео");
	}

	private static List<String> endpoints(String page, String origin, String site) {
		Set<String> paths = new LinkedHashSet<>();
		Matcher inline = API_PATH.matcher(page);
		while (inline.find()) {
			String decoded = base64(inline.group(1));
			if (apiPath(decoded)) {
				paths.add(decoded);
			}
		}
		if (paths.isEmpty()) {
			Matcher scripts = PLAYER_SCRIPT.matcher(page);
			int tried = 0;
			while (scripts.find() && tried < 4 && paths.isEmpty()) {
				String src = Http.unescapeHtml(scripts.group(1)).trim();
				String scriptUrl = src.startsWith("http")
						? src
						: (src.startsWith("//") ? "https:" + src : origin + (src.startsWith("/") ? src : "/" + src));
				tried++;
				try {
					String body = Http.get(scriptUrl, Http.headers(
							"Referer", site,
							"Accept", "*/*"));
					Matcher found = API_PATH.matcher(body);
					while (found.find()) {
						String decoded = base64(found.group(1));
						if (apiPath(decoded)) {
							paths.add(decoded);
						}
					}
				} catch (Exception error) {
					DebugLog.trace("kodik", "скрипт плеера не скачался · " + scriptUrl
							+ " · " + Sources.describe(error));
				}
			}
		}
		paths.addAll(FALLBACK_PATHS);
		List<String> urls = new ArrayList<>();
		for (String path : paths) {
			urls.add(origin + path);
		}
		return urls;
	}

	private static boolean apiPath(String value) {
		return value != null && value.matches("/[A-Za-z0-9_-]{2,24}");
	}

	private static AnimeModels.Stream fromAnswer(JsonObject answer, int wanted, String origin) {
		if (answer == null || !answer.has("links") || !answer.get("links").isJsonObject()) {
			return null;
		}
		JsonObject links = answer.getAsJsonObject("links");
		TreeMap<Integer, String> byQuality = new TreeMap<>();
		for (Map.Entry<String, JsonElement> entry : links.entrySet()) {
			int height = number(entry.getKey());
			String src = firstSrc(entry.getValue());
			if (height <= 0 || src.isBlank()) {
				continue;
			}
			String link = decode(src);
			if (link.isBlank()) {
				continue;
			}
			if (link.startsWith("//")) {
				link = "https:" + link;
			}
			byQuality.put(height, link);
		}
		if (byQuality.isEmpty()) {
			return null;
		}
		Integer chosen = wanted > 0 ? byQuality.floorKey(wanted) : byQuality.lastKey();
		if (chosen == null) {
			chosen = byQuality.firstKey();
		}
		AnimeModels.Stream stream = new AnimeModels.Stream();
		stream.url = byQuality.get(chosen);
		stream.quality = chosen;
		stream.maxQuality = byQuality.lastKey();
		stream.kind = stream.url.toLowerCase().contains(".m3u8") ? "HLS" : "MP4";
		stream.headers.put("Referer", origin + "/");
		stream.headers.put("Origin", origin);
		stream.headers.put("User-Agent", Http.USER_AGENT);
		stream.headers.put("Accept-Language", "ru-RU");
		return stream;
	}

	private static String firstSrc(JsonElement element) {
		if (element == null || !element.isJsonArray()) {
			return "";
		}
		JsonArray array = element.getAsJsonArray();
		for (JsonElement item : array) {
			if (item != null && item.isJsonObject()) {
				JsonObject object = item.getAsJsonObject();
				if (object.has("src") && !object.get("src").isJsonNull()) {
					return object.get("src").getAsString();
				}
			}
		}
		return "";
	}

	private static String decode(String source) {
		String direct = base64(source);
		if (looksLikeLink(direct)) {
			return direct.trim();
		}
		for (int shift = 1; shift < 26; shift++) {
			String candidate = base64(rotate(source, shift));
			if (looksLikeLink(candidate)) {
				return candidate.trim();
			}
		}
		return "";
	}

	private static boolean looksLikeLink(String text) {
		if (text == null || text.length() < 8) {
			return false;
		}
		String lower = text.toLowerCase();
		boolean media = lower.contains(".m3u8") || lower.contains(".mp4") || lower.contains("manifest");
		return media && (lower.startsWith("//") || lower.startsWith("http"));
	}

	private static String rotate(String text, int shift) {
		StringBuilder sb = new StringBuilder(text.length());
		for (int index = 0; index < text.length(); index++) {
			char symbol = text.charAt(index);
			if (symbol >= 'a' && symbol <= 'z') {
				sb.append((char) ('a' + (symbol - 'a' + shift) % 26));
			} else if (symbol >= 'A' && symbol <= 'Z') {
				sb.append((char) ('A' + (symbol - 'A' + shift) % 26));
			} else {
				sb.append(symbol);
			}
		}
		return sb.toString();
	}

	private static String base64(String value) {
		String text = value == null ? "" : value.trim();
		if (text.isEmpty()) {
			return "";
		}
		int padding = text.length() % 4;
		if (padding != 0) {
			text = text + "====".substring(padding);
		}
		try {
			return new String(Base64.getDecoder().decode(text), StandardCharsets.UTF_8);
		} catch (RuntimeException ignored) {
			return "";
		}
	}

	private static String find(Pattern pattern, String text) {
		Matcher matcher = pattern.matcher(text == null ? "" : text);
		return matcher.find() ? matcher.group(1).trim() : "";
	}

	private static int number(String text) {
		StringBuilder digits = new StringBuilder();
		for (int index = 0; index < text.length(); index++) {
			if (Character.isDigit(text.charAt(index))) {
				digits.append(text.charAt(index));
			}
		}
		if (digits.isEmpty()) {
			return 0;
		}
		try {
			return Integer.parseInt(digits.toString());
		} catch (RuntimeException ignored) {
			return 0;
		}
	}

	private static String origin(String url) {
		String host = Http.host(url);
		return host == null || host.isBlank() ? "https://kodik.info" : "https://" + host;
	}
}
