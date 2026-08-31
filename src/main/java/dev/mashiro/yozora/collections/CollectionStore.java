package dev.mashiro.yozora.collections;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.source.AnimeModels;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CollectionStore {
	public static final String WATCHING = "смотрю";
	public static final String PLANNED = "в планах";
	public static final String WATCHED = "просмотрено";
	public static final String DROPPED = "брошено";
	public static final String FAVORITE = "любимое";

	private static final String[] DEFAULTS = {WATCHING, PLANNED, WATCHED, DROPPED, FAVORITE};

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static CollectionData data;

	private CollectionStore() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("aniyume-collections.json");
	}

	public static synchronized CollectionData data() {
		if (data == null) {
			load();
		}
		return data;
	}

	private static void load() {
		CollectionData loaded = null;
		Path path = file();
		if (Files.exists(path)) {
			try {
				loaded = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), CollectionData.class);
			} catch (Exception error) {
				YozoraClient.LOGGER.warn("коллекции не прочитались: {}", error.toString());
			}
		}
		data = loaded == null ? new CollectionData() : loaded;
		if (data.lists == null) {
			data.lists = new LinkedHashMap<>();
		}
		for (String name : DEFAULTS) {
			data.lists.computeIfAbsent(name, key -> new ArrayList<>());
		}
	}

	public static synchronized void save() {
		try {
			Path path = file();
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(data()), StandardCharsets.UTF_8);
		} catch (Exception error) {
			YozoraClient.LOGGER.error("коллекции не сохранились: {}", error.toString());
		}
	}

	public static List<String> names() {
		return new ArrayList<>(data().lists.keySet());
	}

	public static List<CollectionEntry> entries(String name) {
		List<CollectionEntry> list = data().lists.get(name);
		return list == null ? new ArrayList<>() : list;
	}

	public static boolean isDefault(String name) {
		for (String value : DEFAULTS) {
			if (value.equals(name)) {
				return true;
			}
		}
		return false;
	}

	public static synchronized boolean create(String name) {
		String clean = name == null ? "" : name.trim();
		if (clean.isBlank() || data().lists.containsKey(clean)) {
			return false;
		}
		data().lists.put(clean, new ArrayList<>());
		save();
		return true;
	}

	public static synchronized void delete(String name) {
		if (isDefault(name)) {
			return;
		}
		data().lists.remove(name);
		save();
	}

	public static boolean contains(String name, AnimeModels.Anime anime) {
		for (CollectionEntry entry : entries(name)) {
			if (entry.same(anime)) {
				return true;
			}
		}
		return false;
	}

	public static synchronized void toggle(String name, AnimeModels.Anime anime, String poster) {
		if (contains(name, anime)) {
			remove(name, anime);
		} else {
			add(name, anime, poster);
		}
	}

	public static synchronized void add(String name, AnimeModels.Anime anime, String poster) {
		if (anime == null) {
			return;
		}
		List<CollectionEntry> list = data().lists.computeIfAbsent(name, key -> new ArrayList<>());
		list.removeIf(entry -> entry.same(anime));
		list.add(0, CollectionEntry.of(anime, poster));
		save();
	}

	public static synchronized void remove(String name, AnimeModels.Anime anime) {
		List<CollectionEntry> list = data().lists.get(name);
		if (list == null) {
			return;
		}
		list.removeIf(entry -> entry.same(anime));
		save();
	}

	public static List<String> containing(AnimeModels.Anime anime) {
		List<String> result = new ArrayList<>();
		for (Map.Entry<String, List<CollectionEntry>> entry : data().lists.entrySet()) {
			for (CollectionEntry item : entry.getValue()) {
				if (item.same(anime)) {
					result.add(entry.getKey());
					break;
				}
			}
		}
		return result;
	}

	public static final class CollectionData {
		public Map<String, List<CollectionEntry>> lists = new LinkedHashMap<>();
	}
}
