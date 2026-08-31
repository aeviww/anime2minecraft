package dev.mashiro.yozora.source.shikimori;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mashiro.yozora.source.Http;

public final class Shikimori {
	public static final String HOST = "https://shikimori.one";

	private Shikimori() {
	}

	public static JsonObject find(String title) throws Exception {
		if (title == null || title.isBlank()) {
			return null;
		}
		String url = HOST + "/api/animes?limit=1&search=" + Http.encode(title.trim());
		String body = Http.get(url, Http.headers(
				"Accept", "application/json",
				"User-Agent", "Aniyume"));
		JsonElement element = JsonParser.parseString(body);
		if (!element.isJsonArray()) {
			return null;
		}
		JsonArray array = element.getAsJsonArray();
		if (array.size() == 0 || !array.get(0).isJsonObject()) {
			return null;
		}
		return array.get(0).getAsJsonObject();
	}

	public static String value(JsonObject json, String key) {
		if (json == null || !json.has(key) || json.get(key).isJsonNull()) {
			return "";
		}
		JsonElement element = json.get(key);
		return element.isJsonPrimitive() ? element.getAsString().trim() : "";
	}

	public static String clean(String raw) {
		if (raw == null || raw.isBlank()) {
			return "";
		}
		String text = raw;
		text = text.replaceAll("\\[/?[a-zA-Z][^\\]]{0,200}\\]", "");
		text = text.replaceAll("data-[a-z-]+=\"[^\"]*\"", " ");
		text = text.replaceAll("data-[a-z-]+='[^']*'", " ");
		text = Http.stripTags(text);
		text = Http.unescapeHtml(text);
		text = text.replaceAll("\\s+", " ").trim();
		return text;
	}

	public static String score(JsonObject json) {
		String score = value(json, "score");
		if (score.isBlank() || score.startsWith("0.0") || score.equals("0")) {
			return "";
		}
		return score;
	}
}
