package dev.mashiro.yozora.source.anilibria;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.AnimeSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class AnilibriaSource implements AnimeSource {
	private static final int PAGE_SIZE = 25;

	private final Map<String, JsonObject> cache = new ConcurrentHashMap<>();

	@Override
	public String id() {
		return "anilibria";
	}

	@Override
	public String displayName() {
		return "AniLibria";
	}

	@Override
	public List<AnimeModels.Anime> search(String query) throws Exception {
		return AnilibriaMapper.list(AnilibriaApi.search(query));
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
	public List<AnimeModels.CatalogFilter> catalog() {
		List<AnimeModels.CatalogFilter> filters = new ArrayList<>();
		filters.add(new AnimeModels.CatalogFilter("всё подряд", "", "all"));
		filters.add(new AnimeModels.CatalogFilter("онгоинги", "f[is_ongoing]=true", "ongoing"));
		filters.add(new AnimeModels.CatalogFilter("фильмы", "f[types][]=MOVIE", "movie"));
		try {
			JsonArray genres = AnilibriaApi.genres();
			for (JsonElement element : genres) {
				if (element == null || !element.isJsonObject()) {
					continue;
				}
				JsonObject genre = element.getAsJsonObject();
				String name = AnilibriaJson.text(genre, "name");
				String genreId = AnilibriaJson.text(genre, "id");
				if (!name.isBlank() && !genreId.isBlank()) {
					filters.add(new AnimeModels.CatalogFilter(name, "f[genres][]=" + genreId, "genre"));
				}
			}
		} catch (Exception error) {
			YozoraClient.LOGGER.warn("anilibria: жанры не загрузились ({})", error.toString());
		}
		return filters;
	}

	@Override
	public List<AnimeModels.Anime> browse(AnimeModels.CatalogFilter filter, int page) throws Exception {
		String query = filter == null ? "" : filter.path;
		JsonObject body = AnilibriaApi.catalogPage(query, page, PAGE_SIZE);
		return AnilibriaMapper.list(AnilibriaJson.array(body, "data"));
	}

	@Override
	public AnimeModels.Episodes episodes(AnimeModels.Anime anime) throws Exception {
		return AnilibriaMapper.episodes(release(anime));
	}

	@Override
	public AnimeModels.Stream stream(AnimeModels.Anime anime, AnimeModels.Translation translation,
									 int episode, int quality) throws Exception {
		return AnilibriaMapper.stream(release(anime), Math.max(1, episode), quality);
	}

	public JsonObject release(AnimeModels.Anime anime) throws Exception {
		String alias = anime == null ? "" : anime.id;
		if (alias == null || alias.isBlank()) {
			throw new IllegalStateException("anilibria: нет алиаса релиза");
		}
		JsonObject cached = cache.get(alias);
		if (cached != null) {
			return cached;
		}
		JsonObject release = AnilibriaApi.release(alias);
		cache.put(alias, release);
		return release;
	}
}
