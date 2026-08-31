package dev.mashiro.yozora.source;

import com.google.gson.JsonObject;
import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.debug.DebugLog;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AniboomExtractor {
	public static final String PLAYER_ORIGIN = "https://aniboom.one";

	private static final Pattern PARAMETERS = Pattern.compile("data-parameters\\s*=\\s*\"([^\"]+)\"");
	private static final Pattern SRC = Pattern.compile("\"src\"\\s*:\\s*\"([^\"]+)\"");
	private static final Pattern RAW_HLS = Pattern.compile(
			"\"hls\"\\s*:\\s*\"(.{0,600}?\\.m3u8.{0,200}?)\"", Pattern.DOTALL);
	private static final Pattern ANY_M3U8 =
			Pattern.compile("https?://[^\"'\\s]{2,300}?\\.m3u8[^\"'\\s]*");
	private static final Pattern ANY_MPD =
			Pattern.compile("https?://[^\"'\\s]{2,300}?\\.mpd[^\"'\\s]*");

	private AniboomExtractor() {
	}

	public static AnimeModels.Stream extract(String embedUrl, String referer) throws Exception {
		return extract(embedUrl, referer, 0);
	}

	public static AnimeModels.Stream extract(String embedUrl, String referer, int quality) throws Exception {
		Exception first = null;
		for (String candidate : candidates(embedUrl)) {
			try {
				return extractOnce(candidate, referer, quality);
			} catch (Exception error) {
				if (first == null) {
					first = error;
				}
				DebugLog.trace("aniboom", "вариант не сработал · " + candidate + " · " + Sources.describe(error));
				YozoraClient.LOGGER.debug("aniboom: вариант {} не сработал: {}", candidate, error.toString());
			}
		}
		throw first == null ? new IllegalStateException("aniboom: пустая ссылка") : first;
	}

	private static List<String> candidates(String embedUrl) {
		String url = Http.absolute(embedUrl);
		Set<String> variants = new LinkedHashSet<>();
		if (url.isBlank()) {
			return List.of();
		}
		variants.add(url);

		int mark = url.indexOf('?');
		if (mark > 0) {
			String base = url.substring(0, mark);
			List<String> parts = new ArrayList<>();
			String episode = null;
			String translation = null;
			for (String part : url.substring(mark + 1).split("&")) {
				if (part.isBlank()) {
					continue;
				}
				if (part.startsWith("episode=")) {
					episode = part;
				}
				if (part.startsWith("translation=")) {
					translation = part;
				}
				parts.add(part);
			}
			variants.add(without(base, parts, "parent="));
			if (episode != null && translation != null) {
				variants.add(base + "?" + episode + "&" + translation);
			}
			variants.add(without(base, parts, "translation="));
			if (episode != null) {
				variants.add(base + "?" + episode);
			}
			variants.add(base);
		}
		return List.copyOf(variants);
	}

	private static String without(String base, List<String> parts, String dropPrefix) {
		List<String> keep = new ArrayList<>();
		for (String part : parts) {
			if (!part.startsWith(dropPrefix)) {
				keep.add(part);
			}
		}
		return keep.isEmpty() ? base : base + "?" + String.join("&", keep);
	}

	private static AnimeModels.Stream extractOnce(String embedUrl, String referer, int quality) throws Exception {
		String url = Http.absolute(embedUrl);
		String site = referer == null || referer.isBlank() ? "https://animego.me/" : referer;
		String html;
		try {
			html = Http.get(url, Http.headers(
					"Referer", site,
					"Origin", origin(site),
					"Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
					"Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8",
					"Sec-Fetch-Dest", "iframe",
					"Sec-Fetch-Mode", "navigate",
					"Sec-Fetch-Site", "cross-site",
					"Upgrade-Insecure-Requests", "1"));
		} catch (Exception error) {
			String message = String.valueOf(Sources.describe(error));
			DebugLog.error("aniboom", "страница плеера не открылась · " + url, error);
			if (message.contains("404")) {
				throw new IllegalStateException("aniboom ответил 404. обычно это значит, что в ссылке"
						+ " нет параметров episode/translation или серия ещё не вышла в этой озвучке."
						+ " ссылка: " + url);
			}
			if (message.contains("403")) {
				throw new IllegalStateException("aniboom ответил 403 - плеер отдаётся только для снг."
						+ " выключи vpn или выбери другую озвучку");
			}
			throw error;
		}

		String hls = "";
		String dash = "";
		Matcher matcher = PARAMETERS.matcher(html);
		if (matcher.find()) {
			String raw = Http.unescapeHtml(matcher.group(1));
			try {
				JsonObject parameters = Http.parseObject(raw);
				hls = value(innerSrc(parameters, "hls"));
				dash = value(innerSrc(parameters, "dash"));
			} catch (Exception error) {
				DebugLog.trace("aniboom", "data-parameters не разобрался как json · " + Sources.describe(error));
			}
			if (hls.isBlank()) {
				Matcher rawHls = RAW_HLS.matcher(raw);
				if (rawHls.find()) {
					hls = firstLink(rawHls.group(1));
				}
			}
		}
		if (hls.isBlank()) {
			hls = firstLink(html);
		}
		if (hls.isBlank() && dash.isBlank()) {
			Matcher mpd = ANY_MPD.matcher(unslash(html));
			if (mpd.find()) {
				dash = clean(mpd.group());
			}
		}
		if (hls.isBlank() && dash.isBlank()) {
			boolean blocked = html.contains("player-blocked") || html.contains("Вам недоступен");
			DebugLog.error("aniboom", "на странице нет ссылки на видео · " + url
					+ " · " + html.length() + " байт" + (blocked ? " · плеер заблокирован" : ""), null);
			throw new IllegalStateException(blocked
					? "aniboom не отдаёт видео в этом регионе, включи впн или возьми другую озвучку"
					: "aniboom: не нашёл ссылку на поток (страница плеера изменилась)");
		}

		AnimeModels.Stream stream = new AnimeModels.Stream();
		stream.headers.put("Referer", PLAYER_ORIGIN + "/");
		stream.headers.put("Origin", PLAYER_ORIGIN);
		stream.headers.put("Accept-Language", "ru-RU");
		stream.headers.put("User-Agent", Http.USER_AGENT);

		String dashUrl = dash.isBlank() ? "" : Http.absolute(dash);
		String hlsUrl = hls.isBlank() ? "" : Http.absolute(hls);
		if (dashUrl.toLowerCase().contains(".m3u8")) {
			if (hlsUrl.isBlank()) {
				hlsUrl = dashUrl;
			}
			dashUrl = "";
		}

		String local = "";
		if (!dashUrl.isBlank()) {
			try {
				local = LocalManifest.dash(dashUrl, stream.headers);
			} catch (Exception error) {
				DebugLog.trace("aniboom", "mpd не сохранился локально · " + Sources.describe(error));
			}
		}
		if (local.isBlank() && !hlsUrl.isBlank()) {
			try {
				local = LocalManifest.hls(hlsUrl, stream.headers);
			} catch (Exception error) {
				DebugLog.trace("aniboom", "m3u8 не сохранился локально · " + Sources.describe(error));
			}
		}

		if (!local.isBlank()) {
			boolean playlist = local.toLowerCase().endsWith(".m3u8");
			stream.url = local;
			stream.kind = playlist ? "HLS" : "MPD";
			stream.localFile = true;
			stream.forceRelay = false;
			if (!playlist && !hlsUrl.isBlank()) {
				stream.alternateUrl = hlsUrl;
				stream.alternateKind = "HLS";
			} else if (!dashUrl.isBlank() && playlist) {
				stream.alternateUrl = dashUrl;
				stream.alternateKind = "MPD";
			}
		} else if (!dashUrl.isBlank()) {
			stream.url = dashUrl;
			stream.kind = "MPD";
			stream.forceRelay = true;
			if (!hlsUrl.isBlank()) {
				stream.alternateUrl = hlsUrl;
				stream.alternateKind = "HLS";
			}
		} else {
			stream.url = hlsUrl;
			stream.kind = "HLS";
			stream.forceRelay = true;
		}

		if (quality > 0) {
			stream.quality = quality;
		}
		DebugLog.trace("aniboom", "поток " + stream.kind + " " + stream.quality + "p · " + stream.url);
		return stream;
	}

	private static String firstLink(String text) {
		if (text == null || text.isEmpty()) {
			return "";
		}
		Matcher matcher = ANY_M3U8.matcher(unslash(text));
		return matcher.find() ? clean(matcher.group()) : "";
	}

	private static String unslash(String text) {
		return text == null ? "" : text.replace("\\/", "/");
	}

	private static String clean(String link) {
		return link == null ? "" : link.replace("\\/", "/").replace("&amp;", "&").trim();
	}

	private static String value(String text) {
		return text == null ? "" : clean(text);
	}

	private static String origin(String referer) {
		String host = Http.host(referer);
		return host == null || host.isBlank() ? "https://animego.me" : "https://" + host;
	}

	private static String innerSrc(JsonObject parameters, String key) {
		if (parameters == null || !parameters.has(key) || parameters.get(key).isJsonNull()) {
			return null;
		}
		try {
			if (parameters.get(key).isJsonObject()) {
				JsonObject object = parameters.getAsJsonObject(key);
				return object.has("src") ? object.get("src").getAsString() : null;
			}
			String raw = parameters.get(key).getAsString();
			Matcher matcher = SRC.matcher(raw);
			if (matcher.find()) {
				return matcher.group(1);
			}
			if (raw.contains(".m3u8") || raw.contains(".mpd")) {
				return raw;
			}
		} catch (Exception ignored) {
			return null;
		}
		return null;
	}
}
