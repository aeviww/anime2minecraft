package dev.mashiro.yozora.source;

import com.google.gson.JsonObject;
import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.debug.DebugLog;
import dev.mashiro.yozora.source.shikimori.ShikimoriCatalog;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AnimegoSource implements AnimeSource {
	private static final List<String> FALLBACK_MIRRORS = List.of(
			"https://animego.me", "https://animego.org", "https://animego.one");

	private static final Pattern ANIME_LINK = Pattern.compile(
			"<a\\s+([^>]*?href=\"(?:https?://[^\"]*?)?/anime/([A-Za-z0-9_-]+?-([0-9]+))\"[^>]*?)>",
			Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern TITLE_ATTR = Pattern.compile("title=\"([^\"]+)\"");
	private static final Pattern GENRE_LINK = Pattern.compile(
			"<a[^>]*?href=\"(?:https?://[^\"]*?)?/anime/genre/([a-z0-9_-]+)\"[^>]*?>(.{0,160}?)</a>",
			Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern SPACES = Pattern.compile("\\s+");
	private static final Pattern YEAR = Pattern.compile("/anime/season/([0-9]{4})");
	private static final Pattern SCORE = Pattern.compile("rating-value[^>]*>([0-9][.,][0-9])");
	private static final Pattern DATA_EPISODE = Pattern.compile("data-episode=\"([0-9]+)\"");
	private static final int MAX_EPISODES = 4000;
	private static final Pattern DATA_ID = Pattern.compile("data-id=\"([0-9]+)\"");
	private static final Pattern CDN_EPISODE = Pattern.compile("/cdn-iframe/[^/]+/[^/]+/([0-9]+)(?=/|\\?|$)");
	private static final Pattern EPISODE_TAG = Pattern.compile(
			"<[A-Za-z]+[^>]*?data-episode=\"[0-9]+\"[^>]*?>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern DUBBING_ITEM = Pattern.compile(
			"data-dubbing=\"([0-9]+)\"[^>]*>(.{0,400}?)</(?:div|span|li|a)>",
			Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern PLAYER_ITEM = Pattern.compile(
			"<[A-Za-z]+[^>]*?data-player=\"([^\"]+)\"[^>]*?>",
			Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern PLAYER_DUBBING = Pattern.compile("data-provide-dubbing=\"([0-9]+)\"");
	private static final Pattern PLAYER_PROVIDER_NAME = Pattern.compile("data-provider-name=\"([^\"]+)\"");
	private static final Pattern PLAYER_PROVIDER = Pattern.compile("data-provider=\"([0-9]+)\"");
	private static final Pattern PLAYER_BUTTON = Pattern.compile(
			"<button([^>]*?data-player=\"([^\"]+)\"[^>]*?)>(.*?)</button>",
			Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern PLAYER_TRANSLATION = Pattern.compile(
			"data-(?:ptranslation|provide-dubbing|dubbing)=\"([0-9]+)\"", Pattern.CASE_INSENSITIVE);
	private static final Pattern PLAYER_TRANSLATION_TITLE = Pattern.compile(
			"data-translation-title=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);

	private static final String[] FALLBACK_GENRES = {
			"komediya", "drama", "priklyucheniya", "fentezi", "fantastika", "romantika", "shkola",
			"sverhestestvennoe", "mehi", "muzyka", "sport", "uzhasy", "detektiv", "istoricheskiy",
			"povsednevnost", "psihologicheskoe", "triller", "etti", "garem", "magiya",
			"boevye-iskusstva", "kosmos", "voennoe", "parodiya", "samurai", "igry", "deti", "vampiry"
	};

	private final Map<String, AnimeModels.Episodes> cache = new LinkedHashMap<>();
	private final Map<String, Map<Integer, String>> episodeIds = new LinkedHashMap<>();
	private final Map<String, String> resolved = new LinkedHashMap<>();

	private volatile String liveMirror = "";

	private final Map<String, Long> deadUntil = new java.util.concurrent.ConcurrentHashMap<>();
	private static final long DEAD_MS = 180_000L;
	private volatile long blockedNotice;

	@Override
	public String id() {
		return "animego";
	}

	@Override
	public String displayName() {
		return "AnimeGO";
	}

	private static String mirror() {
		String configured = ConfigManager.get().animegoMirror;
		return configured == null || configured.isBlank() ? FALLBACK_MIRRORS.get(0) : configured;
	}

	private List<String> mirrors() {
		Set<String> hosts = new LinkedHashSet<>();
		if (!liveMirror.isBlank()) {
			hosts.add(liveMirror);
		}
		hosts.add(mirror());
		hosts.addAll(FALLBACK_MIRRORS);
		long now = System.currentTimeMillis();
		List<String> alive = new ArrayList<>();
		for (String host : hosts) {
			Long until = deadUntil.get(host);
			if (until == null || until < now) {
				alive.add(host);
			}
		}
		return alive.isEmpty() ? List.copyOf(hosts) : List.copyOf(alive);
	}

	private void markDead(String host) {
		if (host == null || host.isBlank()) {
			return;
		}
		deadUntil.put(host, System.currentTimeMillis() + DEAD_MS);
		if (host.equals(liveMirror)) {
			liveMirror = "";
		}
	}

	private List<AnimeModels.Anime> anilibriaFallback(String query) {
		try {
			List<AnimeModels.Anime> found =
					new dev.mashiro.yozora.source.anilibria.AnilibriaSource().search(query);
			if (found != null && !found.isEmpty()) {
				notifyBlocked();
				return found;
			}
		} catch (Exception ignored) {
		}
		return List.of();
	}

	private void notifyBlocked() {
		long now = System.currentTimeMillis();
		if (now - blockedNotice < 60_000L) {
			return;
		}
		blockedNotice = now;
		Notices.chat("§dAniyume: §fanimego не отвечает (в РФ его блокируют), ищу через AniLibria");
	}

	private void rememberMirror(String host) {
		liveMirror = host;
		deadUntil.remove(host);
		if (!host.equals(ConfigManager.get().animegoMirror)) {
			ConfigManager.get().animegoMirror = host;
			ConfigManager.save();
			YozoraClient.LOGGER.debug("animego: перешёл на живое зеркало {}", host);
		}
	}

	private static String fetch(String url, String host) throws Exception {
		return Http.get(url, Http.headers(
				"Referer", host + "/",
				"Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
				"Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8",
				"Upgrade-Insecure-Requests", "1"));
	}

	@Override
	public List<AnimeModels.Anime> search(String query) throws Exception {
		List<String> problems = new ArrayList<>();
		String encoded = Http.encode(query);

		for (String host : mirrors()) {
			for (String path : List.of("/search/anime?q=", "/search/all?q=")) {
				String url = host + path + encoded;
				try {
					String html = fetch(url, host);
					List<AnimeModels.Anime> found = parseCards(html, host);
					if (!found.isEmpty()) {
						rememberMirror(host);
						return found;
					}
					problems.add(Http.host(host) + ": ответ " + html.length() + " байт, тайтлов 0");
				} catch (Exception error) {
					problems.add(Http.host(host) + ": " + Sources.describe(error));
					YozoraClient.LOGGER.warn("animego: {} не ответил: {}", url, error.toString());
					if (!missingPage(error)) {
						markDead(host);
					}
					break;
				}
			}
		}
		List<AnimeModels.Anime> viaAnilibria = anilibriaFallback(query);
		if (!viaAnilibria.isEmpty()) {
			return viaAnilibria;
		}
		throw new IllegalStateException("animego не отдал результаты ("
				+ String.join(" | ", problems) + "). проверь интернет/блокировки или укажи прокси в настройках");
	}

	private List<AnimeModels.Anime> parseCards(String html, String host) {
		Map<String, AnimeModels.Anime> byId = new LinkedHashMap<>();
		if (html == null || html.isEmpty()) {
			return List.of();
		}

		Matcher matcher = ANIME_LINK.matcher(html);
		while (matcher.find()) {
			String attributes = matcher.group(1);
			String slug = matcher.group(2);
			String numeric = matcher.group(3);

			String title = "";
			Matcher titleAttr = TITLE_ATTR.matcher(attributes);
			if (titleAttr.find()) {
				title = clean(titleAttr.group(1));
			}
			if (title.isBlank()) {
				int from = matcher.end();
				int to = Math.min(html.length(), from + 400);
				String inner = html.substring(from, to);
				int close = inner.indexOf("</a>");
				if (close > 0) {
					inner = inner.substring(0, close);
				}
				title = clean(Http.stripTags(inner));
			}
			if (title.length() < 2 || title.matches("[0-9]+")) {
				continue;
			}

			AnimeModels.Anime existing = byId.get(numeric);
			if (existing != null) {
				if (existing.title.length() < title.length()) {
					existing.title = title;
				}
				continue;
			}

			AnimeModels.Anime anime = new AnimeModels.Anime(id(), slug, title);
			anime.pageUrl = host + "/anime/" + slug;

			int from = matcher.end();
			String tail = html.substring(from, Math.min(html.length(), from + 900));
			Matcher year = YEAR.matcher(tail);
			if (year.find()) {
				anime.year = year.group(1);
			}
			Matcher score = SCORE.matcher(tail);
			if (score.find()) {
				anime.score = score.group(1).replace(',', '.');
			}

			byId.put(numeric, anime);
		}
		return List.copyOf(byId.values());
	}

	private static String clean(String raw) {
		if (raw == null) {
			return "";
		}
		return SPACES.matcher(Http.unescapeHtml(raw)).replaceAll(" ").trim();
	}

	@Override
	public boolean supportsCatalog() {
		return true;
	}

	@Override
	public boolean supportsFilters() {
		return true;
	}

	@Override
	public List<AnimeModels.CatalogFilter> catalog() throws Exception {
		return ShikimoriCatalog.filters();
	}

	@Override
	public List<AnimeModels.Anime> browse(AnimeModels.CatalogFilter filter, int page) throws Exception {
		return ShikimoriCatalog.browse(id(), filter, page);
	}

	@Override
	public List<AnimeModels.Anime> browse(AnimeModels.CatalogFilter filter, int page,
										  AnimeModels.CatalogQuery query) throws Exception {
		return ShikimoriCatalog.browse(id(), filter, page, query);
	}

	public AnimeModels.Anime resolve(AnimeModels.Anime anime) throws Exception {
		if (anime == null || anime.id == null || !anime.id.startsWith("shikimori:")) {
			return anime;
		}
		String cached = resolved.get(anime.id);
		if (cached != null) {
			apply(anime, cached);
			return anime;
		}
		List<String> queries = new ArrayList<>();
		queries.add(anime.title);
		if (anime.originalTitle != null && !anime.originalTitle.isBlank()) {
			queries.add(anime.originalTitle);
		}
		for (String query : queries) {
			if (query == null || query.isBlank()) {
				continue;
			}
			List<AnimeModels.Anime> found;
			try {
				found = search(query);
			} catch (Exception error) {
				continue;
			}
			AnimeModels.Anime best = best(found, query, anime.year);
			if (best != null) {
				resolved.put(anime.id, best.id);
				apply(anime, best.id);
				return anime;
			}
		}
		throw new IllegalStateException("на animego нет тайтла \"" + anime.title + "\"");
	}

	private void apply(AnimeModels.Anime anime, String slug) {
		anime.id = slug;
		anime.pageUrl = mirrors().get(0) + "/anime/" + slug;
	}

	private static AnimeModels.Anime best(List<AnimeModels.Anime> found, String query, String year) {
		if (found == null || found.isEmpty()) {
			return null;
		}
		String needle = normalize(query);
		AnimeModels.Anime fallback = found.get(0);
		for (AnimeModels.Anime candidate : found) {
			String title = normalize(candidate.title);
			boolean sameYear = year == null || year.isBlank()
					|| candidate.year == null || candidate.year.isBlank()
					|| year.equals(candidate.year);
			if (title.equals(needle) && sameYear) {
				return candidate;
			}
		}
		for (AnimeModels.Anime candidate : found) {
			String title = normalize(candidate.title);
			if (title.startsWith(needle) || needle.startsWith(title)) {
				return candidate;
			}
		}
		return fallback;
	}

	private static String normalize(String value) {
		if (value == null) {
			return "";
		}
		return value.toLowerCase().replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
	}

	private String fetchCatalog(String url, String host) throws Exception {
		return Http.get(url, Http.headers(
				"Referer", host + "/",
				"X-Requested-With", "XMLHttpRequest",
				"Accept", "application/json, text/javascript, */*; q=0.01"));
	}

	private static String prettify(String slug) {
		String text = slug.replace('-', ' ').replace('_', ' ').trim();
		if (text.isEmpty()) {
			return slug;
		}
		return Character.toUpperCase(text.charAt(0)) + text.substring(1);
	}

	@Override
	public AnimeModels.Episodes episodes(AnimeModels.Anime anime) throws Exception {
		resolve(anime);
		String numeric = numericId(anime.id);
		if (numeric.isEmpty()) {
			throw new IllegalStateException("не понял id тайтла animego: " + anime.id);
		}
		AnimeModels.Episodes cached = cache.get(anime.id);
		if (cached != null && !cached.translations.isEmpty()) {
			return cached;
		}
		List<String> problems = new ArrayList<>();
		for (String host : mirrors()) {
			for (String path : List.of("/player/" + numeric, "/anime/" + numeric + "/player?_allow=true")) {
				String content;
				try {
					content = playerContent(host + path, host, anime.pageUrl);
				} catch (Exception error) {
					problems.add(Http.host(host) + path + ": " + Sources.describe(error));
					if (!missingPage(error)) {
						markDead(host);
					}
					continue;
				}
				if (content.isBlank()) {
					problems.add(Http.host(host) + path + ": пустой ответ");
					continue;
				}

				rememberEpisodes(anime.id, content);
				AnimeModels.Episodes episodes = parsePlayers(content);
				if (episodes.translations.isEmpty()) {
					String episodeId = firstEpisodeId(content);
					if (!episodeId.isEmpty()) {
						try {
							String videos = videosContent(host, anime.pageUrl, episodeId,
									firstEpisodeNumber(content), "", "");
							AnimeModels.Episodes perEpisode = parsePlayers(videos);
							if (!perEpisode.translations.isEmpty()) {
								perEpisode.total = Math.max(perEpisode.total, episodes.total);
								for (AnimeModels.Translation translation : perEpisode.translations) {
									translation.episodes = perEpisode.total;
								}
								episodes = perEpisode;
							}
						} catch (Exception error) {
							problems.add(Http.host(host) + " серия " + episodeId + ": " + Sources.describe(error));
						}
					}
				}

				YozoraClient.LOGGER.debug("animego: {}{} -> {} байт, серий {}, озвучек {}",
						host, path, content.length(), episodes.total, episodes.translations.size());
				if (!episodes.translations.isEmpty()) {
					rememberMirror(host);
					cache.put(anime.id, episodes);
					return episodes;
				}
				problems.add(Http.host(host) + path + ": плееров не нашлось");
			}
		}
		throw new IllegalStateException("animego не отдал плееры для «" + anime.displayTitle()
				+ "». попробуй другое зеркало или источник anilibria. подробности: " + String.join("; ", problems));
	}

	private static String playerList(String host, String numeric, String pageUrl) throws Exception {
		Exception last = null;
		for (String path : List.of("/player/" + numeric, "/anime/" + numeric + "/player?_allow=true")) {
			try {
				String content = playerContent(host + path, host, pageUrl);
				if (!content.isBlank()) {
					return content;
				}
			} catch (Exception error) {
				last = error;
				DebugLog.trace("animego", "список плееров не вышел · " + path
						+ " · " + Sources.describe(error));
			}
		}
		if (last != null) {
			throw last;
		}
		return "";
	}

	private static boolean missingPage(Throwable error) {
		String text = error == null ? "" : String.valueOf(error.getMessage());
		return text.contains("HTTP 404") || text.contains("HTTP 403");
	}

	private static String playerContent(String url, String host, String pageUrl) throws Exception {
		String body = Http.get(url, Http.headers(
				"Referer", pageUrl == null || pageUrl.isBlank() ? host + "/" : pageUrl,
				"X-Requested-With", "XMLHttpRequest",
				"Accept", "application/json, text/javascript, */*; q=0.01",
				"Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8"));
		String trimmed = body == null ? "" : body.trim();
		if (!trimmed.startsWith("{")) {
			return trimmed;
		}
		JsonObject json = Http.parseObject(trimmed);
		JsonObject holder = json.has("data") && json.get("data").isJsonObject()
				? json.getAsJsonObject("data")
				: json;
		if (holder.has("content") && holder.get("content").isJsonPrimitive()) {
			return holder.get("content").getAsString();
		}
		if (json.has("content") && json.get("content").isJsonPrimitive()) {
			return json.get("content").getAsString();
		}
		return "";
	}

	private static String videosContent(String host, String pageUrl, String episodeId, int episode,
										String dubbingId, String providerId) throws Exception {
		String dubbing = dubbingId != null && dubbingId.matches("[0-9]+") ? dubbingId : "2";
		String provider = providerId != null && providerId.matches("[0-9]+") ? providerId : "24";
		int number = episode > 0 ? episode : 1;
		List<String> paths = List.of(
				"/player/videos/" + episodeId,
				"/anime/series?dubbing=" + dubbing + "&provider=" + provider
						+ "&episode=" + number + "&id=" + episodeId);
		Exception last = null;
		for (String path : paths) {
			try {
				String content = playerContent(host + path, host, pageUrl);
				if (!content.isBlank()) {
					DebugLog.trace("animego", "плееры серии " + number + " · " + Http.host(host) + path
							+ " · " + content.length() + " байт");
					return content;
				}
			} catch (Exception error) {
				last = error;
				DebugLog.trace("animego", "не вышло " + path + " · " + Sources.describe(error));
			}
		}
		if (last != null) {
			throw last;
		}
		return "";
	}

	private void rememberEpisodes(String animeId, String content) {
		Map<Integer, String> found = episodeMap(content);
		if (found.isEmpty()) {
			return;
		}
		synchronized (episodeIds) {
			episodeIds.computeIfAbsent(animeId, key -> new LinkedHashMap<>()).putAll(found);
		}
		DebugLog.trace("animego", "запомнил id серий: " + found.size());
	}

	private String knownEpisodeId(String animeId, int episode) {
		synchronized (episodeIds) {
			Map<Integer, String> found = episodeIds.get(animeId);
			if (found == null) {
				return "";
			}
			String value = found.get(episode);
			return value == null ? "" : value;
		}
	}

	private static Map<Integer, String> episodeMap(String content) {
		Map<Integer, String> found = new LinkedHashMap<>();
		Matcher tag = EPISODE_TAG.matcher(content == null ? "" : content);
		while (tag.find()) {
			String block = tag.group();
			Matcher number = DATA_EPISODE.matcher(block);
			Matcher identifier = DATA_ID.matcher(block);
			if (number.find() && identifier.find()) {
				int value = number(number.group(1));
				if (value > 0 && value <= MAX_EPISODES) {
					found.putIfAbsent(value, identifier.group(1));
				}
			}
		}
		return found;
	}

	private static int firstEpisodeNumber(String content) {
		int best = 0;
		for (Integer number : episodeMap(content).keySet()) {
			if (best == 0 || number < best) {
				best = number;
			}
		}
		return best <= 0 ? 1 : best;
	}

	private static String firstEpisodeId(String content) {
		Matcher tag = EPISODE_TAG.matcher(content);
		int bestNumber = Integer.MAX_VALUE;
		String bestId = "";
		while (tag.find()) {
			String block = tag.group();
			Matcher number = DATA_EPISODE.matcher(block);
			Matcher identifier = DATA_ID.matcher(block);
			if (number.find() && identifier.find()) {
				int value = Integer.parseInt(number.group(1));
				if (value < bestNumber) {
					bestNumber = value;
					bestId = identifier.group(1);
				}
			}
		}
		return bestId;
	}

	private static AnimeModels.Episodes parsePlayers(String content) {
		AnimeModels.Episodes episodes = new AnimeModels.Episodes();

		int total = 0;
		int seen = 0;
		Matcher episodeMatcher = DATA_EPISODE.matcher(content);
		while (episodeMatcher.find()) {
			seen++;
			int value = number(episodeMatcher.group(1));
			if (value > 0 && value <= MAX_EPISODES) {
				total = Math.max(total, value);
			}
		}
		if (total == 0) {
			total = Math.min(seen, MAX_EPISODES);
		}
		episodes.total = Math.max(1, total);

		Map<String, String> dubbingNames = new LinkedHashMap<>();
		Matcher dubbing = DUBBING_ITEM.matcher(content);
		while (dubbing.find()) {
			String name = Http.stripTags(dubbing.group(2));
			if (!name.isBlank()) {
				dubbingNames.putIfAbsent(dubbing.group(1), clean(name));
			}
		}

		Matcher button = PLAYER_BUTTON.matcher(content);
		while (button.find()) {
			addTranslation(episodes, dubbingNames, button.group(1), button.group(2), button.group(3));
		}
		if (episodes.translations.isEmpty()) {
			Matcher player = PLAYER_ITEM.matcher(content);
			while (player.find()) {
				addTranslation(episodes, dubbingNames, player.group(), player.group(1), "");
			}
		}

		episodes.translations.sort(java.util.Comparator.comparingInt(AnimegoSource::playerRank));
		return episodes;
	}

	private static int playerRank(AnimeModels.Translation translation) {
		String kind = translation.player == null ? "" : translation.player.toLowerCase();
		if (kind.contains("aniboom")) {
			return 0;
		}
		if (kind.contains("kodik")) {
			return 1;
		}
		return 2;
	}

	private static void addTranslation(AnimeModels.Episodes episodes, Map<String, String> dubbingNames,
									   String attributes, String rawPlayer, String inner) {
		String embed = normalizeEmbed(Http.unescapeHtml(rawPlayer));
		if (embed.isEmpty()) {
			return;
		}
		if (unsupportedPlayer(embed)) {
			return;
		}
		for (AnimeModels.Translation existing : episodes.translations) {
			if (embed.equals(existing.embed)) {
				return;
			}
		}

		String dubbingId = attribute(PLAYER_TRANSLATION, attributes);
		String kind = playerKind(embed);

		String name = Http.unescapeHtml(attribute(PLAYER_TRANSLATION_TITLE, attributes));
		if (name.isBlank()) {
			name = Http.unescapeHtml(attribute(PLAYER_PROVIDER_NAME, attributes));
		}
		if (name.isBlank()) {
			name = clean(Http.stripTags(inner));
		}
		if (name.isBlank() && !dubbingId.isEmpty()) {
			name = dubbingNames.getOrDefault(dubbingId, "");
		}
		if (name.isBlank()) {
			name = kind.isBlank() ? "неизвестная озвучка" : kind;
		}

		String id = dubbingId.isEmpty() ? "p" + (episodes.translations.size() + 1) : dubbingId;

		AnimeModels.Translation translation =
				new AnimeModels.Translation(id, name, "озвучка", kind);
		translation.embed = embed;
		translation.provider = attribute(PLAYER_PROVIDER, attributes);
		translation.episodes = episodes.total;
		episodes.translations.add(translation);
	}

	private static String normalizeEmbed(String raw) {
		String value = raw == null ? "" : raw.trim();
		if (value.isEmpty()) {
			return "";
		}
		if (value.startsWith("//")) {
			value = "https:" + value;
		} else if (!value.startsWith("http")) {
			return "";
		}
		return value.contains(".") ? value : "";
	}

	private static boolean unsupportedPlayer(String embed) {
		String host = Http.host(embed);
		host = host == null ? "" : host.toLowerCase();
		return host.isEmpty();
	}

	private static String playerKind(String embed) {
		String host = Http.host(embed);
		host = host == null ? "" : host.toLowerCase();
		if (host.contains("aniboom")) {
			return "aniboom";
		}
		if (KodikExtractor.handles(embed)) {
			return "kodik";
		}
		if (host.contains("cvh") || host.contains("csst") || host.contains("vh.ru")) {
			return "cvh";
		}
		if (host.contains("aksor")) {
			return "aksor";
		}
		if (host.contains("sibnet")) {
			return "sibnet";
		}
		if (host.contains("sovetromantica")) {
			return "sovetromantica";
		}
		return host;
	}

	private static String attribute(Pattern pattern, String text) {
		Matcher matcher = pattern.matcher(text == null ? "" : text);
		return matcher.find() ? matcher.group(1) : "";
	}

	@Override
	public AnimeModels.Stream stream(AnimeModels.Anime anime, AnimeModels.Translation translation,
									 int episode, int quality) throws Exception {
		resolve(anime);
		try {
			return streamOnce(anime, translation, episode, quality);
		} catch (Exception primary) {
			YozoraClient.LOGGER.warn("animego: основной плеер не дал видео ({}), ищу запасной",
					Sources.describe(primary));
			AnimeModels.Stream fallback = fallbackStream(anime, translation, episode, quality);
			if (fallback != null) {
				return fallback;
			}
			throw primary;
		}
	}

	private AnimeModels.Stream fallbackStream(AnimeModels.Anime anime, AnimeModels.Translation failed,
											  int episode, int quality) {
		List<AnimeModels.Translation> alternatives = new ArrayList<>(alternatives(anime, episode));
		alternatives.sort(java.util.Comparator.comparingInt(AnimegoSource::playerRank));
		for (AnimeModels.Translation candidate : alternatives) {
			if (candidate == null || candidate.embed == null || candidate.embed.isBlank()) {
				continue;
			}
			if (failed != null && candidate.embed.equals(failed.embed)) {
				continue;
			}
			if (playerRank(candidate) > 2) {
				continue;
			}
			try {
				YozoraClient.LOGGER.debug("animego: пробую запасной плеер {} ({})",
						candidate.name, candidate.player);
				return streamOnce(anime, candidate, episode, quality);
			} catch (Exception error) {
				YozoraClient.LOGGER.debug("animego: запасной {} тоже не сработал: {}",
						candidate.name, error.toString());
			}
		}
		return null;
	}

	private List<AnimeModels.Translation> alternatives(AnimeModels.Anime anime, int episode) {
		String numeric = numericId(anime.id);
		if (!numeric.isEmpty()) {
			for (String host : mirrors()) {
				try {
					String content = playerList(host, numeric, anime.pageUrl);
					rememberEpisodes(anime.id, content);
					java.util.LinkedHashMap<String, AnimeModels.Translation> found = new java.util.LinkedHashMap<>();
					AnimeModels.Episodes general = parsePlayers(content);
					for (AnimeModels.Translation item : general.translations) {
						found.putIfAbsent(item.embed, item);
					}
					String episodeId = episodeIdFor(content, episode);
					if (!episodeId.isEmpty()) {
						for (AnimeModels.Translation voice : general.translations) {
							try {
								AnimeModels.Episodes perVoice = parsePlayers(videosContent(host, anime.pageUrl,
										episodeId, episode, voice.id, voice.provider));
								for (AnimeModels.Translation item : perVoice.translations) {
									found.putIfAbsent(item.embed, item);
								}
							} catch (Exception ignored) {
							}
						}
					}
					if (!found.isEmpty()) {
						rememberMirror(host);
						return new ArrayList<>(found.values());
					}
				} catch (Exception error) {
					YozoraClient.LOGGER.debug("animego: зеркало {} не дало список плееров: {}",
							host, error.toString());
				}
			}
		}
		try {
			return episodes(anime).translations;
		} catch (Exception ignored) {
			return List.of();
		}
	}

	private AnimeModels.Stream streamOnce(AnimeModels.Anime anime, AnimeModels.Translation translation,
										  int episode, int quality) throws Exception {
		if (translation == null || translation.embed == null || translation.embed.isBlank()) {
			throw new IllegalStateException("не выбрана озвучка");
		}
		String referer = (liveMirror.isBlank() ? mirror() : liveMirror) + "/";
		String raw = translation.embed;

		if (episode > 0) {
			String perEpisode = embedForEpisode(anime, translation, episode);
			if (perEpisode != null && !perEpisode.isBlank()) {
				raw = perEpisode;
			}
		}
		String embed = withParams(Http.absolute(raw), episode, translation.id);
		String host = String.valueOf(Http.host(embed)).toLowerCase();

		if (unsupportedPlayer(embed)) {
			throw new IllegalStateException(
					"этот плеер больше не поддерживается, выбери озвучку с плеером aniboom");
		}
		if ("aniboom".equals(translation.player) || host.contains("aniboom")) {
			AnimeModels.Stream stream = AniboomExtractor.extract(embed, referer);
			stream.quality = quality;
			return stream;
		}
		if (KodikExtractor.handles(embed)) {
			return KodikExtractor.extract(embed, referer, quality);
		}
		if (CdnVideoHubExtractor.handles(embed)) {
			return CdnVideoHubExtractor.extract(embed, referer, quality);
		}
		if (AksorExtractor.handles(host)) {
			return AksorExtractor.extract(embed, referer, quality);
		}
		if (CsstExtractor.handles(host)) {
			return CsstExtractor.extract(embed, referer, quality);
		}
		if (SibnetExtractor.handles(host)) {
			return SibnetExtractor.extract(embed, referer, quality);
		}

		YozoraClient.LOGGER.debug("animego: разбираю плеер {} напрямую", embed);
		return AnimegoCdnExtractor.extract(embed, referer, episode, quality);
	}

	private static String withParams(String embed, int episode, String translationId) {
		String result = embed;
		if (result.contains("/cdn-iframe/")) {
			return Http.absolute(cdnEpisode(result, episode));
		}
		if (episode > 0) {
			result = setParam(result, "episode", String.valueOf(episode));
		}

		if (translationId != null && translationId.matches("[0-9]+") && !result.contains("translation=")) {
			result = result + (result.contains("?") ? "&" : "?") + "translation=" + translationId;
		}
		return result;
	}

	private static String setParam(String url, String key, String value) {
		if (url.matches(".*[?&]" + key + "=[^&]*.*")) {
			String replaced = url.replaceAll("([?&])" + key + "=[^&]*", "$1" + key + "=" + value);
			if (!replaced.equals(url)) {
				YozoraClient.LOGGER.debug("animego: подставил {}={} в ссылку плеера", key, value);
			}
			return replaced;
		}
		return url + (url.contains("?") ? "&" : "?") + key + "=" + value;
	}

	private static String cdnEpisode(String url, int episode) {
		if (episode <= 0) {
			return url;
		}
		Matcher matcher = CDN_EPISODE.matcher(url);
		if (!matcher.find()) {
			return url;
		}
		return url.substring(0, matcher.start(1)) + episode + url.substring(matcher.end(1));
	}

	private String embedForEpisode(AnimeModels.Anime anime, AnimeModels.Translation translation, int episode) {
		String numeric = numericId(anime.id);
		if (numeric.isEmpty()) {
			return null;
		}
		for (String host : mirrors()) {
			try {
				String episodeId = knownEpisodeId(anime.id, episode);
				if (episodeId.isEmpty()) {
					String content = playerList(host, numeric, anime.pageUrl);
					rememberEpisodes(anime.id, content);
					episodeId = episodeIdFor(content, episode);
				}
				if (episodeId.isEmpty()) {
					continue;
				}
				AnimeModels.Episodes perEpisode = parsePlayers(videosContent(host, anime.pageUrl,
						episodeId, episode, translation.id, translation.provider));
				for (AnimeModels.Translation candidate : perEpisode.translations) {
					boolean sameId = candidate.id != null && candidate.id.equals(translation.id);
					boolean sameName = candidate.name != null && candidate.name.equalsIgnoreCase(translation.name);
					if (sameId || sameName) {
						rememberMirror(host);
						return candidate.embed;
					}
				}
			} catch (Exception error) {
				YozoraClient.LOGGER.warn("animego: не смог обновить ссылку под серию {} ({})",
						episode, Sources.describe(error));
			}
		}
		return null;
	}

	private static String episodeIdFor(String content, int episode) {
		Matcher tag = EPISODE_TAG.matcher(content);
		while (tag.find()) {
			String block = tag.group();
			Matcher number = DATA_EPISODE.matcher(block);
			Matcher identifier = DATA_ID.matcher(block);
			if (number.find() && identifier.find() && number(number.group(1)) == episode) {
				return identifier.group(1);
			}
		}
		return "";
	}

	private static int number(String value) {
		try {
			return Integer.parseInt(value.trim());
		} catch (RuntimeException ignored) {
			return 0;
		}
	}

	public static String numericId(String slug) {
		if (slug == null || slug.isBlank()) {
			return "";
		}
		int index = slug.lastIndexOf('-');
		if (index < 0 || index + 1 >= slug.length()) {
			return slug.matches("[0-9]+") ? slug : "";
		}
		String tail = slug.substring(index + 1);
		return tail.matches("[0-9]+") ? tail : "";
	}
}
