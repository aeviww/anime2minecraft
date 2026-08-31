package dev.mashiro.yozora.debug;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public final class DebugLog {
	private static final int MAX_ENTRIES = 500;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
	private static final Deque<String> ENTRIES = new ArrayDeque<>();

	private static int errorCount;
	private static int requestCount;
	private static String lastError = "";

	private DebugLog() {
	}

	public static boolean extended() {
		try {
			return ConfigManager.get().extendedDebug;
		} catch (Throwable error) {
			return false;
		}
	}

	public static synchronized void add(String category, String message) {
		push("[" + category + "] " + message);
	}

	public static void trace(String category, String message) {
		if (extended()) {
			add(category, message);
		}
	}

	public static synchronized void request(String method, String url, int code, long millis, String note) {
		requestCount++;
		if (!extended()) {
			return;
		}
		String extra = note == null || note.isBlank() ? "" : " · " + note;
		push("[http] " + method + " " + code + " · " + millis + " мс · " + shorten(url) + extra);
	}

	public static synchronized void requestFailed(String method, String url, long millis, Throwable error) {
		requestCount++;
		errorCount++;
		lastError = describe(error);
		push("[http] " + method + " упал · " + millis + " мс · " + shorten(url) + " · " + lastError);
	}

	public static synchronized void player(String message) {
		push("[плеер] " + message);
	}

	public static synchronized void playerError(String message, Throwable error) {
		errorCount++;
		lastError = error == null ? message : describe(error);
		String reason = error == null ? "" : " · " + lastError;
		push("[плеер] ошибка: " + message + reason);
		YozoraClient.LOGGER.warn("плеер: {}{}", message, reason);
	}

	public static synchronized void error(String category, String message, Throwable error) {
		errorCount++;
		lastError = error == null ? message : describe(error);
		String reason = error == null ? "" : " · " + lastError;
		push("[" + category + "] ошибка: " + message + reason);
	}

	public static synchronized List<String> tail(int count) {
		List<String> all = new ArrayList<>(ENTRIES);
		int from = Math.max(0, all.size() - Math.max(1, count));
		return new ArrayList<>(all.subList(from, all.size()));
	}

	public static synchronized String dump() {
		if (ENTRIES.isEmpty()) {
			return "журнал пуст";
		}
		return String.join(System.lineSeparator(), ENTRIES);
	}

	public static synchronized String block(int count) {
		List<String> lines = tail(count);
		if (lines.isEmpty()) {
			return "журнал пуст";
		}
		return String.join(System.lineSeparator(), lines);
	}

	public static synchronized int size() {
		return ENTRIES.size();
	}

	public static synchronized int errors() {
		return errorCount;
	}

	public static synchronized int requests() {
		return requestCount;
	}

	public static synchronized String lastError() {
		return lastError;
	}

	public static synchronized void clear() {
		ENTRIES.clear();
		errorCount = 0;
		requestCount = 0;
		lastError = "";
	}

	public static String describe(Throwable error) {
		if (error == null) {
			return "неизвестно";
		}
		Throwable root = error;
		StringBuilder chain = new StringBuilder();
		int depth = 0;
		while (root != null && depth < 4) {
			String message = root.getMessage();
			String name = root.getClass().getSimpleName();
			if (!chain.isEmpty()) {
				chain.append(" <- ");
			}
			chain.append(message == null || message.isBlank() ? name : name + ": " + message);
			if (root.getCause() == root) {
				break;
			}
			root = root.getCause();
			depth++;
		}
		return chain.toString();
	}

	private static String shorten(String url) {
		if (url == null) {
			return "-";
		}
		String value = url.trim();
		return value.length() <= 150 ? value : value.substring(0, 147) + "...";
	}

	private static void push(String line) {
		ENTRIES.addLast(LocalTime.now().format(TIME) + " " + line);
		while (ENTRIES.size() > MAX_ENTRIES) {
			ENTRIES.removeFirst();
		}
	}
}
