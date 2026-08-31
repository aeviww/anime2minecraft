package dev.mashiro.yozora.source.animego;

import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.Http;
import dev.mashiro.yozora.source.detail.AnimeDetails;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AnimegoDetails {
	private static final Pattern POSTER =
			Pattern.compile("anime-poster[\\s\\S]{0,900}?<img[^>]+src=\"([^\"]+)\"");
	private static final Pattern DESCRIPTION =
			Pattern.compile("<div class=\"description[^\"]*\"[^>]*>([\\s\\S]{0,8000}?)</div>");
	private static final Pattern RATING =
			Pattern.compile("<span class=\"rating-value\"[^>]*>([^<]{1,12})</span>");
	private static final Pattern RATING_COUNT =
			Pattern.compile("rating-count[^>]*>([^<]{1,32})<");
	private static final Pattern INFO =
			Pattern.compile("<dt[^>]*>([\\s\\S]{0,200}?)</dt>\\s*<dd[^>]*>([\\s\\S]{0,800}?)</dd>");
	private static final Pattern LINK =
			Pattern.compile("<a[^>]+href=\"([^\"]*?/anime/[a-z0-9\\-]+-(\\d+))\"[^>]*>([\\s\\S]{0,160}?)</a>");
	private static final Pattern TITLE_ATTR =
			Pattern.compile("title=\"([^\"]+)\"");

	private AnimegoDetails() {
	}

	public static AnimeDetails load(AnimeModels.Anime anime) throws Exception {
		String page = anime == null ? "" : anime.pageUrl;
		if (page == null || page.isBlank()) {
			throw new IllegalStateException("animego: нет ссылки на страницу");
		}
		String host = "https://" + Http.host(page);
		String html = Http.get(page, Http.headers("Referer", host + "/"));

		AnimeDetails details = new AnimeDetails();
		details.title = anime.title == null ? "" : anime.title;
		details.originalTitle = anime.originalTitle == null ? "" : anime.originalTitle;
		details.year = anime.year == null ? "" : anime.year;

		Matcher poster = POSTER.matcher(html);
		if (poster.find()) {
			details.posterUrl = Http.absolute(Http.unescapeHtml(poster.group(1)));
		}

		Matcher description = DESCRIPTION.matcher(html);
		if (description.find()) {
			details.description = Http.stripTags(description.group(1));
		}

		Matcher rating = RATING.matcher(html);
		if (rating.find()) {
			String value = Http.unescapeHtml(rating.group(1));
			Matcher count = RATING_COUNT.matcher(html);
			String votes = count.find() ? Http.unescapeHtml(count.group(1)) : "";
			details.rating("AnimeGO", votes.isBlank() ? value : value + " (" + votes + ")");
		}

		info(details, html);
		related(details, html, page, host);
		return details;
	}

	private static void info(AnimeDetails details, String html) {
		Map<String, String> rows = new LinkedHashMap<>();
		Matcher matcher = INFO.matcher(html);
		while (matcher.find()) {
			String key = Http.stripTags(matcher.group(1));
			String value = Http.stripTags(matcher.group(2));
			if (!key.isBlank() && !value.isBlank() && !rows.containsKey(key)) {
				rows.put(key, value);
			}
		}
		details.type = first(rows, "тип");
		details.status = first(rows, "статус");
		details.studio = first(rows, "студия");
		details.episodesText = first(rows, "эпизоды");
		details.ageRating = first(rows, "возрастные ограничения");
		if (details.year.isBlank()) {
			details.year = first(rows, "год выхода");
		}
		String genres = first(rows, "жанр");
		for (String genre : genres.split("[,·]")) {
			details.genre(genre);
		}
	}

	private static String first(Map<String, String> rows, String prefix) {
		for (Map.Entry<String, String> entry : rows.entrySet()) {
			if (entry.getKey().toLowerCase().startsWith(prefix.toLowerCase())) {
				return entry.getValue();
			}
		}
		return "";
	}

	private static void related(AnimeDetails details, String page, String pageUrl, String host) {
		String current = AnimegoSlug.numericId(pageUrl);
		String chronology = "";
		try {
			chronology = CatalogPages.unwrap(Http.get(trim(pageUrl) + "/chronology", Http.headers(
					"Referer", pageUrl,
					"X-Requested-With", "XMLHttpRequest",
					"Accept", "application/json, text/javascript, */*; q=0.01")));
		} catch (Exception ignored) {
		}
		collect(details, chronology, current, "хронология", host);

		String linked = section(page);
		if (!linked.isBlank()) {
			collect(details, linked, current, "связанное", host);
		}
	}

	private static void collect(AnimeDetails details, String html, String current,
								String relation, String host) {
		if (html == null || html.isBlank()) {
			return;
		}
		Matcher matcher = LINK.matcher(html);
		while (matcher.find() && details.related.size() < 24) {
			String url = Http.absolute(Http.unescapeHtml(matcher.group(1)));
			if (url.startsWith("/")) {
				url = host + url;
			}
			String id = matcher.group(2);
			if (id.equals(current)) {
				continue;
			}
			String body = matcher.group(3);
			String title = Http.stripTags(body);
			if (title.isBlank()) {
				Matcher attr = TITLE_ATTR.matcher(matcher.group(0));
				if (attr.find()) {
					title = Http.unescapeHtml(attr.group(1));
				}
			}
			if (title.length() > 1) {
				details.relate("animego", relation, title, url, id);
			}
		}
	}

	private static String section(String html) {
		if (html == null || html.isEmpty()) {
			return "";
		}
		String lower = html.toLowerCase();
		int start = -1;
		for (String marker : new String[]{"связанное", "связанные "}) {
			int at = lower.indexOf(marker.toLowerCase());
			if (at >= 0 && (start < 0 || at < start)) {
				start = at;
			}
		}
		if (start < 0) {
			return "";
		}
		int end = Math.min(html.length(), start + 12000);
		for (String stop : new String[]{"похожие", "рекоменд", "коммент", "смотрят сейчас"}) {
			int at = lower.indexOf(stop.toLowerCase(), start + 8);
			if (at > start && at < end) {
				end = at;
			}
		}
		return html.substring(start, end);
	}

	private static String trim(String url) {
		return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
	}
}
