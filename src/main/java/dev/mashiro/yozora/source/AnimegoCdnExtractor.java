package dev.mashiro.yozora.source;

import dev.mashiro.yozora.YozoraClient;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AnimegoCdnExtractor {
	private static final Pattern IFRAME = Pattern.compile(
			"<iframe[^>]+src=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
	private static final Pattern PARAMETERS = Pattern.compile("data-parameters=\"([^\"]+)\"");
	private static final Pattern JSON_FIELD = Pattern.compile(
			"[\"'](?:file|src|hls|dash|url|manifest)[\"']\\s*:\\s*[\"']([^\"']+)[\"']",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern MEDIA = Pattern.compile(
			"(?:https?:)?//[^\"'\\s<>\\\\)]+?\\.(?:m3u8|mpd|mp4)(?:\\?[^\"'\\s<>\\\\)]*)?",
			Pattern.CASE_INSENSITIVE);

	private static final Pattern RELATIVE_MEDIA = Pattern.compile(
			"[\"'](/[^\"'\\s<>]+?\\.(?:m3u8|mpd|mp4)(?:\\?[^\"'\\s<>]*)?)[\"']",
			Pattern.CASE_INSENSITIVE);

	private AnimegoCdnExtractor() {
	}

	public static AnimeModels.Stream extract(String url, String referer, int episode, int quality)
			throws Exception {
		return extract(url, referer, episode, quality, 0);
	}

	private static AnimeModels.Stream extract(String url, String referer, int episode, int quality, int depth)
			throws Exception {
		String target = Http.absolute(url);
		String host = String.valueOf(Http.host(target)).toLowerCase();

		if (SibnetExtractor.handles(host)) {
			return SibnetExtractor.extract(target, referer, quality);
		}
		if (AksorExtractor.handles(host)) {
			return AksorExtractor.extract(target, referer, quality);
		}
		if (CsstExtractor.handles(host)) {
			return CsstExtractor.extract(target, referer, quality);
		}
		if (CdnVideoHubExtractor.handles(target)) {
			try {
				return CdnVideoHubExtractor.extract(target, referer, quality);
			} catch (Exception error) {
				YozoraClient.LOGGER.debug("cdnvideohub не сработал ({}), разбираю страницу", error.toString());
			}
		}

		String html = Http.get(target, Http.headers(
				"Referer", referer,
				"Accept", "text/html,application/xhtml+xml,*/*;q=0.8",
				"Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8"));
		String flat = html.replace("\\/", "/").replace("\\u0026", "&");

		if (depth < 2) {
			AnimeModels.Stream nested = fromNestedIframe(flat, target, referer, episode, quality, depth);
			if (nested != null) {
				return nested;
			}
		}

		Matcher parameters = PARAMETERS.matcher(html);
		if (parameters.find()) {
			String decoded = Http.unescapeHtml(parameters.group(1)).replace("\\/", "/");
			String link = firstMedia(collect(decoded), target);
			if (link != null) {
				return build(link, target, quality);
			}
		}

		String link = firstMedia(collect(flat), target);
		if (link != null) {
			return build(link, target, quality);
		}

		YozoraClient.LOGGER.warn("animego cdn: не нашёл видео на {} ({} байт)", target, html.length());
		throw new IllegalStateException("плеер " + Http.host(target)
				+ " не отдал ссылку на видео. выбери в списке озвучку с плеером aniboom");
	}

	private static AnimeModels.Stream fromNestedIframe(String html, String current, String referer,
													   int episode, int quality, int depth) throws Exception {
		Matcher iframe = IFRAME.matcher(html);
		while (iframe.find()) {
			String nested = Http.absolute(Http.unescapeHtml(iframe.group(1)));
			if (nested.isBlank() || nested.equals(current) || !nested.startsWith("http")) {
				continue;
			}
			String host = String.valueOf(Http.host(nested)).toLowerCase();
			if (host.contains("aniboom")) {
				AnimeModels.Stream stream = AniboomExtractor.extract(nested, referer);
				stream.quality = quality;
				return stream;
			}
			if (SibnetExtractor.handles(host)) {
				return SibnetExtractor.extract(nested, current, quality);
			}
			if (AksorExtractor.handles(host)) {
				return AksorExtractor.extract(nested, current, quality);
			}
			if (CsstExtractor.handles(host)) {
				return CsstExtractor.extract(nested, current, quality);
			}
			if (host.contains("kodik") || host.contains("anivod") || host.contains("aniqit")) {
				YozoraClient.LOGGER.debug("пропускаю неподдерживаемый плеер {}", host);
				continue;
			}
			if (host.contains("animego") || host.contains("cdn")) {
				return extract(nested, current, episode, quality, depth + 1);
			}
		}
		return null;
	}

	private static List<String> collect(String text) {
		List<String> found = new ArrayList<>();
		Matcher field = JSON_FIELD.matcher(text);
		while (field.find()) {
			found.add(field.group(1).replace("\\/", "/"));
		}
		Matcher media = MEDIA.matcher(text);
		while (media.find()) {
			found.add(media.group());
		}
		Matcher relative = RELATIVE_MEDIA.matcher(text);
		while (relative.find()) {
			found.add(relative.group(1));
		}
		return found;
	}

	private static String firstMedia(List<String> candidates, String pageUrl) {
		String mpd = null;
		String mp4 = null;
		for (String candidate : candidates) {
			String value = Http.unescapeHtml(candidate).trim();
			if (value.isEmpty()) {
				continue;
			}
			String lower = value.toLowerCase();
			boolean relative = value.startsWith("/") && !value.startsWith("//");
			if (!lower.startsWith("http") && !lower.startsWith("//") && !relative) {
				continue;
			}
			String resolved = relative ? origin(pageUrl) + value : value;
			if (lower.contains(".m3u8")) {
				return resolved;
			}
			if (mpd == null && lower.contains(".mpd")) {
				mpd = resolved;
			} else if (mp4 == null && lower.contains(".mp4")) {
				mp4 = resolved;
			}
		}
		return mpd != null ? mpd : mp4;
	}

	private static AnimeModels.Stream build(String link, String pageUrl, int quality) {
		AnimeModels.Stream stream = new AnimeModels.Stream();
		stream.url = Http.absolute(link);
		String lower = stream.url.toLowerCase();
		stream.kind = lower.contains(".m3u8") ? "HLS" : lower.contains(".mpd") ? "MPD" : "MP4";
		stream.quality = quality;
		stream.headers.put("Referer", pageUrl);
		stream.headers.put("Origin", origin(pageUrl));
		stream.headers.put("User-Agent", Http.USER_AGENT);
		stream.headers.put("Accept-Language", "ru-RU");
		YozoraClient.LOGGER.debug("AnimeGO CDN: {} -> {}", Http.host(pageUrl), stream.kind);
		return stream;
	}

	private static String origin(String url) {
		String host = Http.host(url);
		return host == null || host.isBlank() ? url : "https://" + host;
	}
}
