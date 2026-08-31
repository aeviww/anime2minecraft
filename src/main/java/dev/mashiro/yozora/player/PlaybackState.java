package dev.mashiro.yozora.player;

import dev.mashiro.yozora.source.AnimeModels;

public final class PlaybackState {
	public String provider = "";
	public AnimeModels.Anime anime;
	public AnimeModels.Translation translation;
	public AnimeModels.Stream stream;

	public int episode = 1;
	public int totalEpisodes = 1;

	public String statusMessage = "";
	public boolean loading;

	public boolean buffering;

	public PlaybackState copy() {
		PlaybackState copy = new PlaybackState();
		copy.provider = provider;
		copy.anime = anime;
		copy.translation = translation;
		copy.stream = stream;
		copy.episode = episode;
		copy.totalEpisodes = totalEpisodes;
		copy.statusMessage = statusMessage;
		copy.loading = loading;
		copy.buffering = buffering;
		return copy;
	}

	public boolean hasMedia() {
		return anime != null;
	}

	public boolean hasNext() {
		return episode < totalEpisodes;
	}

	public boolean hasPrevious() {
		return episode > 1;
	}

	public String mediaId() {
		return anime == null ? "" : anime.id;
	}

	public String title() {
		return anime == null ? "" : anime.title;
	}

	public String label() {
		if (anime == null) {
			return "ничего не выбрано";
		}
		StringBuilder sb = new StringBuilder(anime.title);
		if (totalEpisodes > 1) {
			sb.append("  ·  ").append(episode).append('/').append(totalEpisodes);
		}
		if (translation != null && translation.name != null && !translation.name.isBlank()) {
			sb.append("  ·  ").append(translation.name);
		}
		return sb.toString();
	}
}
