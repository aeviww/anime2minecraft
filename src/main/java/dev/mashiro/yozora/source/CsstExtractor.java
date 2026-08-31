package dev.mashiro.yozora.source;

import dev.mashiro.yozora.YozoraClient;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CsstExtractor {
	private static final Pattern QUALITY_LINK = Pattern.compile(
			"\\[(\\d{3,4})p\\]\\s*(https?://[^\\s,\\]\"']+?\\.mp4[^\\s,\\]\"']*)",
			Pattern.CASE_INSENSITIVE);

	private CsstExtractor() {
	}

	public static boolean handles(String host) {
		if (host == null) {
			return false;
		}
		String lower = host.toLowerCase();
		return lower.contains("csst") || lower.contains("cvh") || lower.contains("vh.ru");
	}

	public static AnimeModels.Stream extract(String pageUrl, String referer, int quality) throws Exception {
		String target = Http.absolute(pageUrl);
		String html = Http.get(target, Http.headers(
				"Referer", referer == null || referer.isBlank() ? target : referer,
				"Accept", "text/html,application/xhtml+xml,*/*;q=0.8",
				"Accept-Language", "ru-RU,ru;q=0.9"));
		String flat = html.replace("\\/", "/");

		String best = null;
		int bestHeight = -1;
		String top = null;
		int topHeight = 0;
		Matcher matcher = QUALITY_LINK.matcher(flat);
		while (matcher.find()) {
			int height;
			try {
				height = Integer.parseInt(matcher.group(1));
			} catch (NumberFormatException error) {
				continue;
			}
			String link = Http.unescapeHtml(matcher.group(2)).trim();
			if (link.isEmpty()) {
				continue;
			}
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
			YozoraClient.LOGGER.warn("csst: не нашёл mp4 на {} ({} байт)", target, html.length());
			throw new IllegalStateException("csst не отдал ссылку на видео");
		}

		AnimeModels.Stream stream = new AnimeModels.Stream();
		stream.url = Http.absolute(best);
		stream.kind = "MP4";
		stream.quality = bestHeight;
		stream.maxQuality = topHeight > 0 ? topHeight : null;
		stream.headers.put("Referer", target);
		stream.headers.put("Origin", origin(target));
		stream.headers.put("User-Agent", Http.USER_AGENT);
		stream.headers.put("Accept-Language", "ru-RU");
		YozoraClient.LOGGER.debug("csst: {} -> {}p", Http.host(target), bestHeight);
		return stream;
	}

	private static String origin(String url) {
		String host = Http.host(url);
		return host == null || host.isBlank() ? url : "https://" + host;
	}
}
