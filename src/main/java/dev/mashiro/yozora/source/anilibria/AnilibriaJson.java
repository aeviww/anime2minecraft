package dev.mashiro.yozora.source.anilibria;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

public final class AnilibriaJson {
	private AnilibriaJson() {
	}

	public static String text(JsonObject json, String key) {
		if (json == null || !json.has(key) || json.get(key).isJsonNull()) {
			return "";
		}
		JsonElement element = json.get(key);
		return element.isJsonPrimitive() ? element.getAsString().trim() : "";
	}

	public static JsonObject object(JsonObject json, String key) {
		if (json == null || !json.has(key) || !json.get(key).isJsonObject()) {
			return new JsonObject();
		}
		return json.getAsJsonObject(key);
	}

	public static JsonArray array(JsonObject json, String key) {
		if (json == null || !json.has(key) || !json.get(key).isJsonArray()) {
			return new JsonArray();
		}
		return json.getAsJsonArray(key);
	}

	public static int integer(JsonObject json, String key) {
		try {
			String value = text(json, key);
			if (value.isBlank()) {
				return 0;
			}
			return (int) Math.round(Double.parseDouble(value));
		} catch (Exception ignored) {
			return 0;
		}
	}

	public static boolean flag(JsonObject json, String key) {
		if (json == null || !json.has(key) || !json.get(key).isJsonPrimitive()) {
			return false;
		}
		try {
			return json.get(key).getAsBoolean();
		} catch (Exception ignored) {
			return false;
		}
	}
}
