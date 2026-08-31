package dev.mashiro.yozora.source.shikimori;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.mashiro.yozora.source.Http;

import java.util.Map;

public final class ShikimoriApi {
	public static final String HOST = "https://shikimori.one";

	private ShikimoriApi() {
	}

	public static Map<String, String> headers() {
		return Http.headers(
				"Accept", "application/json",
				"User-Agent", "Aniyume");
	}

	public static JsonArray animes(String query) throws Exception {
		String url = HOST + "/api/animes?" + (query == null ? "" : query);
		return array(Http.get(url, headers()));
	}

	public static com.google.gson.JsonObject anime(String id) throws Exception {
		if (id == null || id.isBlank()) {
			return null;
		}
		String body = Http.get(HOST + "/api/animes/" + id.trim(), headers());
		JsonElement element = JsonParser.parseString(body == null ? "{}" : body);
		return element.isJsonObject() ? element.getAsJsonObject() : null;
	}

	public static JsonArray genres() throws Exception {
		return array(Http.get(HOST + "/api/genres", headers()));
	}

	public static String poster(com.google.gson.JsonObject json) {
		if (json == null || !json.has("image") || !json.get("image").isJsonObject()) {
			return "";
		}
		com.google.gson.JsonObject image = json.getAsJsonObject("image");
		for (String key : new String[]{"original", "preview", "x96"}) {
			String value = Shikimori.value(image, key);
			if (!value.isBlank()) {
				return value.startsWith("http") ? value : HOST + value;
			}
		}
		return "";
	}

	private static JsonArray array(String body) {
		JsonElement element = JsonParser.parseString(body == null ? "[]" : body);
		return element.isJsonArray() ? element.getAsJsonArray() : new JsonArray();
	}
}
