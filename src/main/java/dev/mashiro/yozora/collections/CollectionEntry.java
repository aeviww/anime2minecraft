package dev.mashiro.yozora.collections;

import dev.mashiro.yozora.source.AnimeModels;

public final class CollectionEntry {
	public String provider = "";
	public String id = "";
	public String title = "";
	public String pageUrl = "";
	public String poster = "";
	public String year = "";
	public long addedAt;

	public static CollectionEntry of(AnimeModels.Anime anime, String poster) {
		CollectionEntry entry = new CollectionEntry();
		entry.provider = anime.provider == null ? "" : anime.provider;
		entry.id = anime.id == null ? "" : anime.id;
		entry.title = anime.title == null ? "" : anime.title;
		entry.pageUrl = anime.pageUrl == null ? "" : anime.pageUrl;
		entry.year = anime.year == null ? "" : anime.year;
		entry.poster = poster == null ? "" : poster;
		entry.addedAt = System.currentTimeMillis();
		return entry;
	}

	public AnimeModels.Anime toAnime() {
		AnimeModels.Anime anime = new AnimeModels.Anime(provider, id, title);
		anime.pageUrl = pageUrl;
		anime.year = year;
		return anime;
	}

	public boolean same(AnimeModels.Anime anime) {
		if (anime == null) {
			return false;
		}
		String otherProvider = anime.provider == null ? "" : anime.provider;
		String otherId = anime.id == null ? "" : anime.id;
		return provider.equals(otherProvider) && id.equals(otherId);
	}
}
