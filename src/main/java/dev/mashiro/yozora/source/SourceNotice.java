package dev.mashiro.yozora.source;

import dev.mashiro.yozora.config.ConfigManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class SourceNotice {
	private static final Set<String> SHOWN = new HashSet<>();

	private SourceNotice() {
	}

	public static boolean has(String id) {
		return "animego".equalsIgnoreCase(clean(id));
	}

	public static boolean needed(String id) {
		if (!has(id)) {
			return false;
		}
		if (disabled()) {
			return false;
		}
		return !SHOWN.contains(clean(id));
	}

	public static void markShown(String id) {
		SHOWN.add(clean(id));
	}

	public static void disable(String id) {
		markShown(id);
		ConfigManager.get().animegoNoticeDisabled = true;
		ConfigManager.save();
	}

	public static void enable() {
		SHOWN.clear();
		ConfigManager.get().animegoNoticeDisabled = false;
		ConfigManager.save();
	}

	public static boolean disabled() {
		try {
			return ConfigManager.get().animegoNoticeDisabled;
		} catch (Throwable error) {
			return false;
		}
	}

	public static String title(String id) {
		return has(id) ? "animego и россия" : "источник " + clean(id);
	}

	public static List<String> lines(String id) {
		List<String> out = new ArrayList<>();
		if (!has(id)) {
			return out;
		}
		out.add("animego в россии без впн не работает");
		out.add("сайт и его cdn блокируют провайдеры: поиск и серии будут падать");
		out.add("что делать: включи впн, либо укажи прокси в настройках, либо смени зеркало");
		out.add("без впн работают anilibria и yummy - они доступны напрямую");
		return out;
	}

	public static String chatText(String id) {
		return "§eAniyume: animego в россии без впн не работает - включи впн или возьми anilibria";
	}

	private static String clean(String id) {
		return id == null ? "" : id.trim().toLowerCase();
	}
}
