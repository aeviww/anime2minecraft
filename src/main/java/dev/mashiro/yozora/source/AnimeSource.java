package dev.mashiro.yozora.source;

import java.util.List;

public interface AnimeSource {
	String id();

	String displayName();

	List<AnimeModels.Anime> search(String query) throws Exception;

	AnimeModels.Episodes episodes(AnimeModels.Anime anime) throws Exception;

	AnimeModels.Stream stream(AnimeModels.Anime anime, AnimeModels.Translation translation,
							  int episode, int quality) throws Exception;

	default boolean supportsCatalog() {
		return false;
	}

	default boolean supportsFilters() {
		return false;
	}

	default List<AnimeModels.CatalogFilter> catalog() throws Exception {
		return List.of();
	}

	default List<AnimeModels.Anime> browse(AnimeModels.CatalogFilter filter, int page) throws Exception {
		return List.of();
	}

	default List<AnimeModels.Anime> browse(AnimeModels.CatalogFilter filter, int page,
										   AnimeModels.CatalogQuery query) throws Exception {
		AnimeModels.CatalogQuery request = query == null ? new AnimeModels.CatalogQuery() : query;
		List<AnimeModels.Anime> found;
		if (request.hasSearch()) {
			found = page > 1 ? List.of() : search(request.search);
		} else {
			found = browse(filter, page);
		}
		return supportsFilters() ? request.apply(found) : found;
	}
}
