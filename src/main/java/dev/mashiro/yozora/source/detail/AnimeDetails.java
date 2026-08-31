package dev.mashiro.yozora.source.detail;

import java.util.ArrayList;
import java.util.List;

public final class AnimeDetails {
	public String title = "";
	public String originalTitle = "";
	public String description = "";
	public String posterUrl = "";
	public String status = "";
	public String type = "";
	public String year = "";
	public String studio = "";
	public String ageRating = "";
	public String episodesText = "";

	public final List<String> genres = new ArrayList<>();
	public final List<Rating> ratings = new ArrayList<>();
	public final List<Related> related = new ArrayList<>();

	public void rating(String source, String value) {
		if (source == null || source.isBlank() || value == null || value.isBlank()) {
			return;
		}
		for (Rating rating : ratings) {
			if (rating.source.equalsIgnoreCase(source)) {
				return;
			}
		}
		ratings.add(new Rating(source.trim(), value.trim()));
	}

	public void genre(String name) {
		if (name == null) {
			return;
		}
		String clean = name.trim();
		if (clean.isBlank() || genres.size() >= 12) {
			return;
		}
		for (String genre : genres) {
			if (genre.equalsIgnoreCase(clean)) {
				return;
			}
		}
		genres.add(clean);
	}

	public void relate(String provider, String relation, String title, String url, String id) {
		if (title == null || title.isBlank() || id == null || id.isBlank()) {
			return;
		}
		for (Related item : related) {
			if (item.id.equals(id)) {
				return;
			}
		}
		Related item = new Related();
		item.provider = provider == null ? "" : provider;
		item.relation = relation == null ? "" : relation.trim();
		item.title = title.trim();
		item.url = url == null ? "" : url;
		item.id = id;
		related.add(item);
	}

	public static final class Rating {
		public final String source;
		public final String value;

		public Rating(String source, String value) {
			this.source = source;
			this.value = value;
		}
	}

	public static final class Related {
		public String provider = "";
		public String relation = "";
		public String title = "";
		public String url = "";
		public String id = "";
	}
}
