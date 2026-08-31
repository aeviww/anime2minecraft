package dev.mashiro.yozora.source;

import dev.mashiro.yozora.config.ConfigManager;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

public final class Sources {
	private static final Map<String, AnimeSource> REGISTRY = new LinkedHashMap<>();

	private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(6, new ThreadFactory() {
		private final AtomicInteger counter = new AtomicInteger(1);

		@Override
		public Thread newThread(Runnable runnable) {
			Thread thread = new Thread(runnable, "yozora-net-" + counter.getAndIncrement());
			thread.setDaemon(true);
			return thread;
		}
	});

	private Sources() {
	}

	public static void bootstrap() {
		if (!REGISTRY.isEmpty()) {
			return;
		}
		register(new AnimegoSource());
		register(new dev.mashiro.yozora.source.anilibria.AnilibriaSource());
		register(new dev.mashiro.yozora.source.yummy.YummyAnimeSource());
		dev.mashiro.yozora.YozoraClient.LOGGER.info("источники: {}", String.join(", ", REGISTRY.keySet()));
	}

	public static void register(AnimeSource source) {
		REGISTRY.put(source.id(), source);
	}

	public static List<AnimeSource> all() {
		bootstrap();
		return List.copyOf(REGISTRY.values());
	}

	public static List<AnimeSource> registered() {
		bootstrap();
		return List.copyOf(REGISTRY.values());
	}

	public static AnimeSource byId(String id) {
		bootstrap();
		AnimeSource source = REGISTRY.get(id);
		if (source == null) {
			dev.mashiro.yozora.YozoraClient.LOGGER.warn("источник «{}» не зарегистрирован, беру текущий", id);
			return current();
		}
		return source;
	}

	public static AnimeSource current() {
		bootstrap();
		AnimeSource source = REGISTRY.get(ConfigManager.get().defaultProvider);
		if (source != null) {
			return source;
		}
		return REGISTRY.get("animego");
	}

	public static List<AnimeSource> searchable() {
		return all();
	}

	public static AnimeSource next(String currentId) {
		List<AnimeSource> sources = searchable();
		for (int i = 0; i < sources.size(); i++) {
			if (sources.get(i).id().equals(currentId)) {
				return sources.get((i + 1) % sources.size());
			}
		}
		return sources.get(0);
	}

	public static <T> CompletableFuture<T> async(Supplier<T> work) {
		return CompletableFuture.supplyAsync(work, EXECUTOR);
	}

	public static String describe(Throwable error) {
		Throwable cause = error;
		while ((cause instanceof java.util.concurrent.CompletionException
				|| cause instanceof java.lang.RuntimeException && cause.getCause() != null)
				&& cause.getCause() != null) {
			cause = cause.getCause();
		}
		String message = cause.getMessage();
		if (message == null || message.isBlank()) {
			message = cause.getClass().getSimpleName();
		}
		return message;
	}

	public static void shutdown() {
		EXECUTOR.shutdownNow();
	}
}
