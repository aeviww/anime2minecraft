package dev.mashiro.yozora.source;

import dev.mashiro.yozora.YozoraClient;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SibnetExtractor {
	private static final String ORIGIN = "https://video.sibnet.ru";

	private static final Pattern PLAYER_SRC = Pattern.compile(
			"player\\.src\\s*\\(\\s*\\[?\\s*\\{[^}]*?src\\s*:\\s*[\"']([^\"']+)[\"']",
			Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern SRC_FIELD = Pattern.compile(
			"[\"']?(?:src|file|video|url)[\"']?\\s*[:=]\\s*[\"']([^\"']+\\.(?:mp4|m3u8)[^\"']*)[\"']",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern ANY_PATH = Pattern.compile(
			"[\"'](/(?:v|video|videos|s)/[^\"'\\s]+\\.(?:mp4|m3u8)[^\"'\\s]*)[\"']",
			Pattern.CASE_INSENSITIVE);

	private SibnetExtractor() {
	}

	public static boolean handles(String host) {
		return host != null && host.toLowerCase().contains("sibnet");
	}

	public static AnimeModels.Stream extract(String pageUrl, String referer, int quality) throws Exception {
		String target = Http.absolute(pageUrl);
		String html = Http.get(target, Http.headers(
				"Referer", referer == null || referer.isBlank() ? ORIGIN + "/" : referer,
				"Accept", "text/html,application/xhtml+xml,*/*;q=0.8",
				"Accept-Language", "ru-RU,ru;q=0.9"));
		String flat = html.replace("\\/", "/");

		String link = first(PLAYER_SRC, flat);
		if (link == null) {
			link = first(SRC_FIELD, flat);
		}
		if (link == null) {
			link = first(ANY_PATH, flat);
		}
		if (link == null) {
			YozoraClient.LOGGER.warn("sibnet: не нашёл файл на {} ({} байт)", target, html.length());
			throw new IllegalStateException("sibnet не отдал ссылку на видео");
		}

		AnimeModels.Stream stream = new AnimeModels.Stream();
		stream.url = absolute(Http.unescapeHtml(link).trim());
		stream.kind = stream.url.toLowerCase().contains(".m3u8") ? "HLS" : "MP4";
		stream.quality = quality;

		stream.headers.put("Referer", target);
		stream.headers.put("Origin", ORIGIN);
		stream.headers.put("User-Agent", Http.USER_AGENT);
		stream.headers.put("Accept-Language", "ru-RU");
		YozoraClient.LOGGER.debug("sibnet: {} -> {}", Http.host(target), stream.kind);
		return stream;
	}

	private static String first(Pattern pattern, String text) {
		Matcher matcher = pattern.matcher(text);
		while (matcher.find()) {
			String value = matcher.group(1).trim();
			String lower = value.toLowerCase();
			if (lower.contains(".mp4") || lower.contains(".m3u8")) {
				return value;
			}
		}
		return null;
	}

	private static String absolute(String link) {
		if (link.startsWith("http")) {
			return Http.absolute(link);
		}
		if (link.startsWith("//")) {
			return Http.absolute("https:" + link);
		}
		return Http.absolute(ORIGIN + (link.startsWith("/") ? link : "/" + link));
	}
}
