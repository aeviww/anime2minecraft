package dev.mashiro.yozora.source.anilibria;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mashiro.yozora.source.Http;

public final class AnilibriaApi {
	public static final String HOST = "https://anilibria.top";

	private AnilibriaApi() {
	}

	public static JsonArray search(String query) throws Exception {
		String url = HOST + "/api/v1/app/search/releases?query=" + Http.encode(query);
		return array(Http.get(url, headers()));
	}

	public static JsonObject release(String alias) throws Exception {
		String url = HOST + "/api/v1/anime/releases/" + alias;
		return Http.parseObject(Http.get(url, headers()));
	}

	public static JsonObject catalogPage(String filter, int page, int limit) throws Exception {
		StringBuilder url = new StringBuilder(HOST + "/api/v1/anime/catalog/releases?page="
				+ Math.max(1, page) + "&limit=" + limit);
		if (filter != null && !filter.isBlank()) {
			url.append('&').append(filter);
		}
		return Http.parseObject(Http.get(url.toString(), headers()));
	}

	public static JsonArray genres() throws Exception {
		return array(Http.get(HOST + "/api/v1/anime/genres", headers()));
	}

	public static String media(String path) {
		if (path == null || path.isBlank()) {
			return "";
		}
		String value = path.trim();
		if (value.startsWith("http") || value.startsWith("//")) {
			return value;
		}
		return HOST + (value.startsWith("/") ? value : "/" + value);
	}

	public static java.util.Map<String, String> headers() {
		return Http.headers("Accept", "application/json", "Referer", HOST + "/");
	}

	private static JsonArray array(String body) {
		JsonElement element = JsonParser.parseString(body);
		if (element.isJsonArray()) {
			return element.getAsJsonArray();
		}
		if (element.isJsonObject()) {
			JsonObject json = element.getAsJsonObject();
			if (json.has("data") && json.get("data").isJsonArray()) {
				return json.getAsJsonArray("data");
			}
		}
		return new JsonArray();
	}
}
