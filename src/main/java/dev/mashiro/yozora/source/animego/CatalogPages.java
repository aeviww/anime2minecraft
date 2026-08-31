package dev.mashiro.yozora.source.animego;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class CatalogPages {
	private CatalogPages() {
	}

	public static List<String> urls(String host, String path, int page) {
		String base = trimSlash(host);
		String clean = path == null ? "" : path.trim();
		if (!clean.startsWith("/")) {
			clean = "/" + clean;
		}
		String query = "";
		int mark = clean.indexOf('?');
		if (mark >= 0) {
			query = clean.substring(mark + 1);
			clean = clean.substring(0, mark);
		}
		clean = trimSlash(clean);

		Set<String> urls = new LinkedHashSet<>();
		if (page <= 1) {
			urls.add(base + clean + (query.isBlank() ? "" : "?" + query));
			urls.add(base + "/anime/filter/all?" + merge(query, "sort=a.createdAt&direction=desc&type=animes&page=1"));
			return new ArrayList<>(urls);
		}

		urls.add(base + clean + "?" + merge(query, "page=" + page));
		urls.add(base + clean + "?" + merge(query, "type=animes&page=" + page));
		if (clean.equals("/anime") || clean.isBlank()) {
			urls.add(base + "/anime/filter/all?"
					+ merge(query, "sort=a.createdAt&direction=desc&type=animes&page=" + page));
		}
		urls.add(base + clean + "/page/" + page + (query.isBlank() ? "" : "?" + query));
		return new ArrayList<>(urls);
	}

	public static String unwrap(String body) {
		String text = body == null ? "" : body.trim();
		if (!text.startsWith("{")) {
			return text;
		}
		try {
			JsonElement element = JsonParser.parseString(text);
			if (!element.isJsonObject()) {
				return text;
			}
			JsonObject json = element.getAsJsonObject();
			for (String key : new String[]{"content", "html", "data"}) {
				if (json.has(key) && json.get(key).isJsonPrimitive()) {
					return json.get(key).getAsString();
				}
			}
			return text;
		} catch (Exception ignored) {
			return text;
		}
	}

	private static String merge(String query, String extra) {
		if (query == null || query.isBlank()) {
			return extra;
		}
		String clean = query;
		for (String pair : extra.split("&")) {
			String key = pair.split("=")[0];
			clean = clean.replaceAll("(^|&)" + key + "=[^&]*", "");
		}
		clean = clean.replaceAll("^&+", "").replaceAll("&+", "&");
		return clean.isBlank() ? extra : clean + "&" + extra;
	}

	public static String trimSlash(String value) {
		if (value == null) {
			return "";
		}
		String clean = value.trim();
		while (clean.endsWith("/")) {
			clean = clean.substring(0, clean.length() - 1);
		}
		return clean;
	}
}
