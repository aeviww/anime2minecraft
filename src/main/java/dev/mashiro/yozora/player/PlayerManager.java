package dev.mashiro.yozora.player;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.YozoraConfig;
import dev.mashiro.yozora.debug.DebugLog;
import dev.mashiro.yozora.player.vlc.VlcStatus;
import dev.mashiro.yozora.stats.WatchStats;
import dev.mashiro.yozora.render.ActionFlash;
import dev.mashiro.yozora.render.icon.IconTexture;
import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.AnimeSource;
import dev.mashiro.yozora.source.Sources;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class PlayerManager {
	private final PlaybackState state = new PlaybackState();

	private AnimeSource source;
	private AnimePlayer player;
	private long lastHistorySaveMs;
	private long requestId;
	private boolean autoNextTriggered;
	private long stallSinceMs;
	private int stallRestarts;

	private boolean restarting;

	private long lastDiagMs;
	private final FocusRules focus = new FocusRules();

	private AnimeModels.Stream pendingStream;
	private long pendingStartMs;

	public PlaybackState state() {
		return state;
	}

	public AnimePlayer player() {
		return player;
	}

	public boolean isActive() {
		return player != null;
	}

	public boolean isLoading() {
		return state.loading;
	}

	public void watch(AnimeSource animeSource, AnimeModels.Anime anime, AnimeModels.Translation translation,
					  int episode, int totalEpisodes) {
		long startMs = 0L;
		YozoraConfig cfg = ConfigManager.get();
		if (cfg.resumeFromHistory) {
			YozoraConfig.HistoryEntry entry = ConfigManager.findHistory(animeSource.id(), anime.id);
			if (entry != null && entry.episode == episode && entry.positionMs > 15_000L) {
				startMs = entry.positionMs;
			}
		}
		watch(animeSource, anime, translation, episode, totalEpisodes, startMs);
	}

	public void watch(AnimeSource animeSource, AnimeModels.Anime anime, AnimeModels.Translation translation,
					  int episode, int totalEpisodes, long startMs) {
		this.source = animeSource;
		state.provider = animeSource.id();
		state.anime = anime;
		state.translation = translation;
		state.episode = Math.max(1, episode);
		state.totalEpisodes = Math.max(state.episode, totalEpisodes);
		state.stream = null;
		state.loading = true;
		state.statusMessage = "ищу ссылку на видео...";
		state.buffering = false;
		autoNextTriggered = false;
		stallSinceMs = 0L;

		if (!restarting) {
			stallRestarts = 0;

			VlcPlayer.applySavedProfile();
		}
		restarting = false;
		ConfigManager.get().overlayVisible = true;

		final long ticket = ++requestId;
		final int quality = ConfigManager.get().quality;
		final int episodeNumber = state.episode;
		WatchStats.startEpisode(state.provider, anime == null ? "" : anime.title, episodeNumber);
		DebugLog.player("запрос ссылки · " + state.provider + " · " + (anime == null ? "?" : anime.title)
				+ " · серия " + episodeNumber + " · озвучка "
				+ (translation == null ? "-" : translation.name) + " · качество " + quality + "p");

		Sources.async(() -> {
			try {
				return animeSource.stream(anime, translation, episodeNumber, quality);
			} catch (Exception error) {
				throw new RuntimeException(error);
			}
		}).whenComplete((stream, error) -> Minecraft.getInstance().execute(() -> {
			if (ticket != requestId) {
				return;
			}
			state.loading = false;
			if (error != null) {
				state.statusMessage = Sources.describe(error);
				DebugLog.playerError("не получил ссылку на видео (" + state.provider + ")", error);
				YozoraClient.LOGGER.error("не смог получить ссылку: {}", state.statusMessage);
				chat("§cAniyume: " + state.statusMessage);
				return;
			}
			state.stream = stream;
			DebugLog.player("ссылка получена · " + (stream == null ? "-" : stream.url));
			state.statusMessage = "";
			openStream(stream, startMs);
		}));
	}

	private void openStream(AnimeModels.Stream stream, long startMs) {
		YozoraConfig cfg = ConfigManager.get();
		pendingStream = null;

		if (!VlcPlayer.nativesAvailable()) {
			if (VlcNatives.busy() || (cfg.autoDownloadVlc && VlcNatives.canInstall()
					&& VlcNatives.status() != VlcStatus.FAILED
					&& VlcNatives.status() != VlcStatus.UNSUPPORTED)) {
				VlcNatives.ensureAsync();
				stopPlayer();
				pendingStream = stream;
				pendingStartMs = startMs;
				state.loading = true;
				state.statusMessage = VlcNatives.statusText();
				chat("§eaniyume: качаю библиотеку видео, подожди - серия откроется прямо в игре");
				return;
			}
			String reason = VlcNatives.message().isBlank() ? "libvlc не найдена" : VlcNatives.message();
			DebugLog.playerError("libvlc недоступна: " + reason, null);
			state.loading = false;
			state.statusMessage = reason;
			chat("§cAniyume: " + reason + " - укажи путь к vlc в настройках");
			return;
		}
		startBackend(stream, startMs);
	}

	private void startBackend(AnimeModels.Stream stream, long startMs) {
		stopPlayer();
		YozoraConfig cfg = ConfigManager.get();

		state.loading = true;
		state.statusMessage = "запускаю видео...";
		final long ticket = requestId;
		final int volume = cfg.volume;
		Thread worker = new Thread(() -> {
			AnimePlayer opened = null;
			Throwable failure = null;
			try {
				opened = new VlcPlayer();
				opened.open(stream, startMs);
				opened.setVolume(volume);
			} catch (Throwable error) {
				failure = error;
				closeQuietly(opened);
				opened = null;
			}
			final AnimePlayer ready = opened;
			final Throwable error = failure;
			Minecraft.getInstance().execute(() -> {
				if (ticket != requestId) {
					closeQuietly(ready);
					return;
				}
				if (error != null) {
					DebugLog.playerError("плеер не открыл поток", error);
					YozoraClient.LOGGER.warn("встроенный плеер не открылся: {}", error.toString());
					state.loading = false;
					state.buffering = false;
					state.statusMessage = describe(error);
					chat("§cAniyume: " + state.statusMessage);
					return;
				}
				player = ready;
				state.loading = false;
				state.buffering = false;
				state.statusMessage = "";
			});
		}, "yozora-vlc-open");
		worker.setDaemon(true);
		worker.start();
	}

	private static void closeQuietly(AnimePlayer backend) {
		if (backend == null) {
			return;
		}
		try {
			backend.close();
		} catch (Throwable ignored) {
		}
	}

	private static String describe(Throwable error) {
		if (error instanceof NoClassDefFoundError || error instanceof ClassNotFoundException) {
			return "в сборке нет части vlcj (" + error.getMessage() + ")";
		}
		if (error instanceof UnsatisfiedLinkError) {
			return "libvlc не загрузилась (" + error.getMessage() + ")";
		}
		return error.getMessage() == null ? error.toString() : error.getMessage();
	}

	private void tickPendingLibrary() {
		if (pendingStream == null) {
			return;
		}
		switch (VlcNatives.status()) {
			case READY -> {
				AnimeModels.Stream stream = pendingStream;
				long startMs = pendingStartMs;
				pendingStream = null;
				VlcPlayer.rediscover();
				chat("§aaniyume: библиотека готова, включаю видео в игре");
				startBackend(stream, startMs);
			}
			case FAILED, UNSUPPORTED -> {
				pendingStream = null;
				state.loading = false;
				state.statusMessage = VlcNatives.message();
				chat("§cAniyume: " + VlcNatives.message());
			}
			default -> {
				state.loading = true;
				state.statusMessage = VlcNatives.statusText();
			}
		}
	}

	public void togglePause() {
		if (player == null) {
			return;
		}
		player.togglePause();
		ActionFlash.show(player.isPlaying() ? IconTexture.PLAY : IconTexture.PAUSE, "");
	}

	public void seekBy(long deltaMs) {
		if (player == null) {
			return;
		}
		player.seekBy(deltaMs);
		long seconds = Math.abs(deltaMs) / 1000L;
		ActionFlash.show(deltaMs >= 0L ? IconTexture.FORWARD : IconTexture.BACKWARD,
				(deltaMs >= 0L ? "+" : "-") + seconds + " с");
	}

	public void applyConfiguredSpeed() {
		if (player != null) {
			player.setSpeed(ConfigManager.get().playbackSpeed);
		}
	}

	public void adjustSpeed(int direction) {
		YozoraConfig cfg = ConfigManager.get();
		float[] steps = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f};
		int index = 2;
		for (int i = 0; i < steps.length; i++) {
			if (Math.abs(steps[i] - cfg.playbackSpeed) < 0.01f) {
				index = i;
				break;
			}
		}
		index = Math.clamp(index + (direction >= 0 ? 1 : -1), 0, steps.length - 1);
		cfg.playbackSpeed = steps[index];
		ConfigManager.save();
		if (player != null) {
			player.setSpeed(cfg.playbackSpeed);
		}
		ActionFlash.show(IconTexture.FORWARD, speedLabel(cfg.playbackSpeed));
	}

	public static String speedLabel(float speed) {
		String text = String.format(java.util.Locale.ROOT, "%.2f", speed);
		while (text.endsWith("0")) {
			text = text.substring(0, text.length() - 1);
		}
		if (text.endsWith(".")) {
			text = text.substring(0, text.length() - 1);
		}
		return text + "x";
	}

	public void skipIntro() {
		if (player == null || state.stream == null) {
			return;
		}
		long target = state.stream.skipTargetMs(player.positionMs());
		if (target > 0L) {
			player.seekTo(target);
		} else {
			player.seekBy(85_000L);
		}
		ActionFlash.show(IconTexture.SKIP, "пропуск заставки");
	}

	public void adjustVolume(int delta) {
		YozoraConfig cfg = ConfigManager.get();
		cfg.volume = Math.clamp(cfg.volume + delta, 0, 100);
		ConfigManager.save();
		if (player != null) {
			player.setVolume(cfg.volume);
		}
		ActionFlash.show(cfg.volume == 0 ? IconTexture.MUTE : IconTexture.VOLUME,
				cfg.volume + "%");
		status("громкость: " + cfg.volume + "%");
	}

	public void nextEpisode() {
		if (source == null || !state.hasNext()) {
			return;
		}
		ActionFlash.show(IconTexture.NEXT, "серия " + (state.episode + 1));
		watch(source, state.anime, state.translation, state.episode + 1, state.totalEpisodes, 0L);
	}

	public void previousEpisode() {
		if (source == null || !state.hasPrevious()) {
			return;
		}
		ActionFlash.show(IconTexture.PREV, "серия " + (state.episode - 1));
		watch(source, state.anime, state.translation, state.episode - 1, state.totalEpisodes, 0L);
	}

	public void stop() {
		ActionFlash.clear();
		saveHistory(true);
		stopPlayer();
		pendingStream = null;
		requestId++;
		state.loading = false;
		state.buffering = false;
		restarting = false;
		stallRestarts = 0;
		stallSinceMs = 0L;
		state.stream = null;
		state.statusMessage = "";
	}

	private void stopPlayer() {
		AnimePlayer dying = player;
		player = null;
		if (dying == null) {
			return;
		}
		try {
			dying.stop();
		} catch (Throwable ignored) {
		}
		closeQuietly(dying);
	}

	public void tick() {
		tickPendingLibrary();
		if (player == null) {
			return;
		}
		YozoraConfig cfg = ConfigManager.get();
		Minecraft client = Minecraft.getInstance();

		focus.apply(client, player);
		WatchStats.tick(state.provider, state.anime == null ? "" : state.anime.title,
				state.episode, player.positionMs());

		boolean noFrames = player instanceof VlcPlayer vlc && !vlc.hasFrames();
		if (player instanceof VlcPlayer buffering) {
			updateBufferingStatus(buffering);
		}
		if (player.videoStalled()) {
			long stallNow = System.currentTimeMillis();

			boolean unreachable = player instanceof VlcPlayer probe && probe.notConnected();
			String stallReason = player instanceof VlcPlayer why ? why.stallReason() : "видео зависло";
			String stallState = player instanceof VlcPlayer snap ? snap.debugState() : "-";

			int stallLimit = 3;
			if (stallSinceMs == 0L) {
				stallSinceMs = stallNow;
			} else if (stallNow - stallSinceMs > 2_000L && stallRestarts < stallLimit
					&& source != null && state.anime != null) {
				stallRestarts++;
				stallSinceMs = 0L;
				restarting = true;
				state.buffering = false;
				long resume = player.positionMs();
				stopPlayer();

				VlcPlayer.setFallbackLevel(stallRestarts);
				VlcPlayer.enableSafeMode();
				VlcPlayer.dropFactory();
				if (stallRestarts == 1) {
					chat("§dAniyume: " + stallReason + ", пробую другие настройки vlc");
				} else if (stallRestarts == 2) {
					chat("§dAniyume: " + stallReason + ", пробую vlc с чистыми настройками");
				} else {
					chat("§dAniyume: " + stallReason + ", последняя попытка");
				}
				DebugLog.playerError(stallReason + " · попытка " + stallRestarts + " из " + stallLimit
						+ " · сервер молчит: " + unreachable + " · " + stallState, null);
				YozoraClient.LOGGER.warn("{} ({} попытка из {}, сервер молчит: {}), состояние: {}",
						stallReason, stallRestarts, stallLimit, unreachable, stallState);
				watch(source, state.anime, state.translation, state.episode, state.totalEpisodes, resume);
				return;
			} else if (stallRestarts >= stallLimit && stallNow - stallSinceMs > 2_000L) {
				stallSinceMs = 0L;
				stallRestarts = 0;
				state.buffering = false;
				stopPlayer();
				state.statusMessage = stallReason + " - возьми другую озвучку или качество";
				chat("§cAniyume: " + state.statusMessage);
				DebugLog.playerError("сдаюсь после " + stallLimit + " попыток · " + stallState, null);
				YozoraClient.LOGGER.warn("сдаюсь после {} попыток: {}", stallLimit, stallState);
				return;
			}
		} else {
			stallSinceMs = 0L;
			if (player instanceof VlcPlayer healthy && healthy.hasFrames()) {
				stallRestarts = 0;
				VlcPlayer.rememberWorkingProfile();
			}
		}

		if (player.isFinished() && !autoNextTriggered) {
			autoNextTriggered = true;

			if (player instanceof VlcPlayer dead && !dead.hasFrames() && player.positionMs() < 1000L) {
				String reason = dead.errorText().isBlank()
						? "поток закрылся, не показав видео"
						: dead.errorText();
				stopPlayer();
				state.buffering = false;
				state.statusMessage = reason + " - возьми другую озвучку";
				DebugLog.playerError(reason, null);
				chat("§cAniyume: " + state.statusMessage);
				return;
			}
			WatchStats.episodeFinished(state.provider, state.anime == null ? "" : state.anime.title);
			if (cfg.autoNextEpisode && state.hasNext()) {
				status("следующая серия: " + (state.episode + 1));
				nextEpisode();
			} else {
				saveHistory(true);
			}
			return;
		}

		long now = System.currentTimeMillis();
		if (now - lastHistorySaveMs > 10_000L) {
			lastHistorySaveMs = now;
			saveHistory(false);
		}
	}

	public void tickRender() {
		if (player != null) {
			player.tickRender();
		}
	}

	private void saveHistory(boolean force) {
		if (player == null || state.anime == null) {
			return;
		}
		long position = player.positionMs();
		if (!force && position < 5_000L) {
			return;
		}
		YozoraConfig.HistoryEntry entry = new YozoraConfig.HistoryEntry();
		entry.provider = state.provider;
		entry.mediaId = state.anime.id;
		entry.title = state.anime.title;
		entry.pageUrl = state.anime.pageUrl == null ? "" : state.anime.pageUrl;
		if (state.translation != null) {
			entry.translationId = state.translation.id;
			entry.translationName = state.translation.name;
			entry.translationPlayer = state.translation.player;
		}
		entry.episode = state.episode;
		entry.totalEpisodes = state.totalEpisodes;
		entry.positionMs = position;
		ConfigManager.touchHistory(entry);
	}

	private void updateBufferingStatus(VlcPlayer vlc) {
		if (vlc.hasFrames()) {
			if (state.buffering) {
				state.buffering = false;
				state.statusMessage = "";
			}
			VlcPlayer.rememberWorkingProfile();
			float wanted = ConfigManager.get().playbackSpeed;
			if (Math.abs(vlc.speed() - wanted) > 0.01f) {
				vlc.setSpeed(wanted);
			}
			return;
		}

		long nowMs = System.currentTimeMillis();
		if (nowMs - lastDiagMs > 5_000L) {
			lastDiagMs = nowMs;
			YozoraClient.LOGGER.warn("видео ещё не пошло: {}", vlc.debugState());
			DebugLog.player("видео ещё не пошло · " + vlc.debugState());
		}
		if (!state.buffering && !state.statusMessage.isBlank()) {
			return;
		}
		state.buffering = true;
		long waited = vlc.waitingForFrameMs();
		StringBuilder text = new StringBuilder("буферизую видео");
		int cache = vlc.cachePercent();
		if (cache > 0 && cache < 100) {
			text.append(' ').append(cache).append('%');
		} else {
			text.append("...");
		}
		if (waited > 3000L) {
			text.append(" · ").append(waited / 1000L).append(" с");
		}
		if (vlc.notConnected()) {
			text.append(" · нет ответа от сервера");
		} else if (waited > vlc.frameTimeoutMs()) {
			text.append(" · перезапускаю");
		} else if (vlc.audioOnlyStall()) {
			text.append(" · звук есть, картинки нет");
		}
		state.statusMessage = text.toString();
	}

	private void status(String message) {
		state.buffering = false;
		state.statusMessage = message;
	}

	private static void chat(String message) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			client.player.sendSystemMessage(Component.literal(message));
		} else {
			YozoraClient.LOGGER.info(message);
		}
	}
}
