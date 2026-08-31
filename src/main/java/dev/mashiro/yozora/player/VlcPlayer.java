package dev.mashiro.yozora.player;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.YozoraConfig;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.debug.DebugLog;
import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.Http;
import dev.mashiro.yozora.source.StreamRelay;
import net.minecraft.resources.Identifier;
import uk.co.caprica.vlcj.factory.MediaPlayerFactory;
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery;
import uk.co.caprica.vlcj.player.base.MediaPlayer;
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter;
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer;
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat;
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallback;
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class VlcPlayer implements AnimePlayer {
	private static volatile Boolean nativesFound;

	private static volatile MediaPlayerFactory sharedFactory;
	private static volatile String sharedArgs = "";

	private static volatile boolean safeMode;

	private static volatile int fallbackLevel;

	private volatile FrameTexture frames = new FrameTexture();
	private final AtomicBoolean finished = new AtomicBoolean(false);
	private final AtomicBoolean failed = new AtomicBoolean(false);

	private MediaPlayerFactory factory;
	private EmbeddedMediaPlayer player;
	private volatile float rate = 1.0f;
	private volatile int videoWidth;
	private volatile int videoHeight;
	private volatile boolean released;
	private volatile long openedAt;
	private volatile long lastFrameAt;

	private volatile float cachePercent;

	private volatile boolean videoFormatKnown;
	private volatile boolean pausedNow;

	private volatile boolean everPlaying;
	private volatile long lastTimeChangeAt;
	private volatile long lastKnownTimeMs;
	private volatile String errorText = "";

	private volatile long frameTimeoutMs = 18_000L;
	private volatile long failureGraceMs = 12_000L;

	public static boolean nativesAvailable() {
		Boolean known = nativesFound;
		if (known != null) {
			return known;
		}
		return VlcNatives.installedFolder() != null;
	}

	public static synchronized boolean rediscover() {
		VlcNatives.applyPaths();
		boolean found = VlcNatives.installedFolder() != null;
		if (!found) {
			try {
				found = new NativeDiscovery().discover();
			} catch (Throwable error) {
				YozoraClient.LOGGER.error("поиск libvlc упал: {}", error.toString());
				DebugLog.playerError("поиск libvlc упал", error);
				found = false;
			}
		}
		nativesFound = found;
		YozoraClient.LOGGER.debug("libvlc найдена: {}", found);
		return found;
	}

	@Override
	public void open(AnimeModels.Stream stream, long startMs) {
		close();
		frames = new FrameTexture();
		released = false;
		finished.set(false);
		failed.set(false);
		cachePercent = 0f;
		videoFormatKnown = false;
		pausedNow = false;
		everPlaying = false;
		lastTimeChangeAt = 0L;
		lastKnownTimeMs = 0L;
		errorText = "";

		YozoraConfig cfg = ConfigManager.get();
		if (!rediscover()) {
			throw new IllegalStateException("libvlc ещё не готова. подожди загрузку или укажи vlcpath в конфиге");
		}

		List<String> args = new ArrayList<>(cfg.vlcArgs);
		if (!cfg.proxy.isBlank()) {
			args.add("--http-proxy=" + cfg.proxy.trim());
		}
		String joined = String.join(" ", args);
		if (!joined.contains("--intf")) {
			args.add("--intf=dummy");
		}
		if (!joined.contains("--no-video-title-show")) {
			args.add("--no-video-title-show");
		}
		if (!joined.contains("--no-snapshot-preview")) {
			args.add("--no-snapshot-preview");
		}

		args.removeIf(arg -> arg != null && arg.startsWith("--network-caching"));
		int caching = Math.clamp(cfg.networkCachingMs, 1000, 20000);
		args.add("--network-caching=" + caching);

		frameTimeoutMs = 60_000L;
		failureGraceMs = 60_000L;
		String streamKind = stream.kind == null ? "" : stream.kind.toUpperCase(java.util.Locale.ROOT);
		if ("MPD".equals(streamKind) || "HLS".equals(streamKind)) {
			frameTimeoutMs = Math.max(frameTimeoutMs, 60_000L);
			failureGraceMs = Math.max(failureGraceMs, 60_000L);
		}
		if ("MP4".equals(streamKind) && stream.forceRelay) {

			frameTimeoutMs = Math.max(frameTimeoutMs, 90_000L);
			failureGraceMs = 60_000L;
		}
		joined = String.join(" ", args);
		if (!joined.contains("--live-caching")) {
			args.add("--live-caching=1500");
		}
		if (!joined.contains("--file-caching")) {
			args.add("--file-caching=2000");
		}
		if (!joined.contains("--http-reconnect")) {
			args.add("--http-reconnect");
		}

		args.removeIf(arg -> arg != null && (arg.startsWith("--adaptive-")
				|| arg.startsWith("--http-continuous")));

		args.removeIf(arg -> arg != null && (arg.startsWith("--drop-late-frames")
				|| arg.startsWith("--skip-frames")
				|| arg.startsWith("--avcodec-fast")
				|| arg.startsWith("--clock-jitter")
				|| arg.startsWith("--avcodec-hw")
				|| arg.startsWith("--avcodec-threads")
				|| arg.startsWith("--avcodec-skip")));
		args.add("--no-drop-late-frames");
		args.add("--no-skip-frames");
		args.add("--avcodec-skip-frame=0");
		args.add("--avcodec-skip-idct=0");

		args.add(safeMode || !cfg.hardwareDecoding ? "--avcodec-hw=none" : "--avcodec-hw=any");
		args.add("--avcodec-threads=" + (safeMode ? 1 : 0));
		joined = String.join(" ", args);
		if (!joined.contains("--no-osd")) {
			args.add("--no-osd");
		}
		if (!joined.contains("--no-lua")) {
			args.add("--no-lua");
		}

		int level = fallbackLevel;
		if (level >= 1) {
			args.removeIf(arg -> arg != null && (arg.startsWith("--live-caching")
					|| arg.startsWith("--avcodec-threads")));
			args.add("--avcodec-threads=1");
		}
		if (level >= 2) {
			args.clear();
			args.add("--intf=dummy");
			args.add("--no-video-title-show");
			args.add("--no-osd");
			args.add("--no-lua");
			args.add("--avcodec-hw=none");
			args.add("--no-drop-late-frames");
			args.add("--no-skip-frames");
			args.add("--network-caching=3000");
			args.add("--http-reconnect");
			if (!cfg.proxy.isBlank()) {
				args.add("--http-proxy=" + cfg.proxy.trim());
			}
			frameTimeoutMs = Math.max(frameTimeoutMs, 45_000L);
		}

		args.removeIf(arg -> arg != null && arg.startsWith("--quiet"));
		if (level >= 1) {
			args.add("--verbose=1");
		}
		YozoraClient.LOGGER.warn("vlc запуск, уровень {}, аргументы: {}", level, String.join(" ", args));
		DebugLog.player("vlc запуск · уровень " + level + " · " + String.join(" ", args));

		try {
			factory = sharedFactory(args);
			player = factory.mediaPlayers().newEmbeddedMediaPlayer();
		} catch (Throwable error) {
			factory = null;
			player = null;
			nativesFound = false;
			YozoraClient.LOGGER.error("vlcj не запустился: {}", error.toString());
			DebugLog.playerError("vlcj не запустился", error);
			throw new IllegalStateException(error.getMessage() == null
					? error.toString()
					: error.getMessage(), error);
		}

		BufferFormatCallback formatCallback = new BufferFormatCallback() {
			@Override
			public BufferFormat getBufferFormat(int sourceWidth, int sourceHeight) {
				int width = sourceWidth;
				int height = sourceHeight;
				int maxWidth = ConfigManager.get().maxFrameWidth;
				if (safeMode) {
					maxWidth = Math.min(maxWidth, 854);
				}
				if (width > maxWidth) {
					height = Math.max(2, (int) Math.round(height * (maxWidth / (double) width)));
					height -= height % 2;
					width = maxWidth;
				}

				width = Math.max(32, width - width % 32);
				height = Math.max(2, height - height % 2);
				videoWidth = width;
				videoHeight = height;
				videoFormatKnown = true;
				YozoraClient.LOGGER.debug("видео {}x{} → буфер {}x{}",
						sourceWidth, sourceHeight, width, height);

				String chroma = safeMode || fallbackLevel >= 1 ? "RGBA" : ConfigManager.get().chroma;
				return new BufferFormat(chroma == null || chroma.isBlank() ? "RGBA" : chroma,
						width, height, new int[]{width * 4}, new int[]{height});
			}

			@Override
			public void allocatedBuffers(ByteBuffer[] buffers) {
			}
		};

		final FrameTexture target = frames;
		final java.util.concurrent.atomic.AtomicBoolean frameErrorLogged =
				new java.util.concurrent.atomic.AtomicBoolean();
		RenderCallback renderCallback = (mediaPlayer, nativeBuffers, bufferFormat) -> {
			if (released || nativeBuffers == null || nativeBuffers.length == 0) {
				return;
			}
			try {
				int[] pitches = bufferFormat.getPitches();
				int pitch = pitches != null && pitches.length > 0 ? pitches[0] : 0;
				target.submit(nativeBuffers[0], bufferFormat.getWidth(), bufferFormat.getHeight(), pitch);
				lastFrameAt = System.currentTimeMillis();
			} catch (Throwable error) {
				if (frameErrorLogged.compareAndSet(false, true)) {
					YozoraClient.LOGGER.error("кадр не дошёл до текстуры: {}", error.toString());
					DebugLog.playerError("кадр не дошёл до текстуры", error);
				}
			}
		};

		player.videoSurface().set(factory.videoSurfaces()
				.newVideoSurface(formatCallback, renderCallback, true));

		player.events().addMediaPlayerEventListener(new MediaPlayerEventAdapter() {
			@Override
			public void finished(MediaPlayer mediaPlayer) {
				finished.set(true);
			}

			@Override
			public void playing(MediaPlayer mediaPlayer) {
				pausedNow = false;
				everPlaying = true;
			}

			@Override
			public void paused(MediaPlayer mediaPlayer) {
				pausedNow = true;
			}

			@Override
			public void buffering(MediaPlayer mediaPlayer, float newCache) {
				cachePercent = newCache;
			}

			@Override
			public void timeChanged(MediaPlayer mediaPlayer, long newTime) {
				if (newTime != lastKnownTimeMs) {
					lastKnownTimeMs = newTime;
					lastTimeChangeAt = System.currentTimeMillis();
				}
			}

			@Override
			public void error(MediaPlayer mediaPlayer) {
				failed.set(true);
				errorText = "vlc не смог открыть поток";
				YozoraClient.LOGGER.error("vlc сообщил об ошибке воспроизведения");
				DebugLog.playerError("vlc сообщил об ошибке воспроизведения", null);
			}
		});

		String sourceUrl = stream.url;
		String selectedKind = stream.kind == null ? "" : stream.kind;
		if (fallbackLevel >= 2 && stream.alternateUrl != null && !stream.alternateUrl.isBlank()) {
			sourceUrl = stream.alternateUrl;
			selectedKind = stream.alternateKind == null ? "" : stream.alternateKind;
			YozoraClient.LOGGER.info("vlc: основной манифест не открылся, пробую запасной {}", selectedKind);
			DebugLog.player("запасной поток · " + selectedKind + " · " + sourceUrl);
		}

		boolean localFile = sourceUrl != null && sourceUrl.startsWith("file:");
		String playUrl = sourceUrl;
		boolean useSourceHeaders = true;
		if (localFile) {
			YozoraClient.LOGGER.info("vlc: играю локальный манифест {}", playUrl);
			DebugLog.player("локальный манифест · " + playUrl);
		} else {
			Http.Playable probed = Http.probe(sourceUrl, stream.headers);
			playUrl = probed.url();
			useSourceHeaders = probed.useSourceHeaders();
			if (!playUrl.equals(sourceUrl)) {
				YozoraClient.LOGGER.info("ссылка на видео переехала на {}", playUrl);
			}
			if (probed.warning() != null && !probed.warning().isBlank()) {
				YozoraClient.LOGGER.warn("{}, всё равно пробую открыть в vlc", probed.warning());
				DebugLog.player("проверка ссылки · " + probed.warning());
			}
		}

		List<String> options = new ArrayList<>();
		String referer = stream.referer();

		if (useSourceHeaders && referer != null && !referer.isBlank()) {
			options.add(":http-referrer=" + referer);
		} else if (referer != null && !referer.isBlank()) {
			YozoraClient.LOGGER.info("cdn не принял заголовки источника, играю без referer");
		}
		String userAgent = useSourceHeaders ? stream.userAgent() : null;
		if (userAgent == null || userAgent.isBlank()) {
			userAgent = Http.USER_AGENT;
		}
		options.add(":http-user-agent=" + userAgent);
		if (startMs > 3000L) {
			options.add(":start-time=" + (startMs / 1000L));
		}

		boolean manifest = "HLS".equalsIgnoreCase(selectedKind) || "MPD".equalsIgnoreCase(selectedKind)
				|| playUrl.toLowerCase().contains(".m3u8") || playUrl.toLowerCase().contains(".mpd");

		boolean bypassRelay = localFile || (manifest && fallbackLevel == 1);
		if (!bypassRelay && (cfg.localRelay || stream.forceRelay || manifest)) {
			try {
				String relayed = StreamRelay.publish(playUrl,
						useSourceHeaders ? stream.headers : null);
				YozoraClient.LOGGER.info("отдаю поток в vlc через локальный релей: {}", relayed);
				playUrl = relayed;
			} catch (Exception error) {
				YozoraClient.LOGGER.warn("релей не запустился ({}), отдаю ссылку в vlc напрямую",
						error.toString());
			}
		}

		player.audio().setVolume(cfg.volume);
		openedAt = System.currentTimeMillis();
		lastFrameAt = 0L;
		boolean started = player.media().play(playUrl, options.toArray(new String[0]));
		if (!started) {
			throw new IllegalStateException("vlc не смог открыть поток");
		}
	}

	@Override
	public void play() {
		if (player != null) {
			player.controls().play();
			applyRate();
		}
	}

	@Override
	public void setSpeed(float speed) {
		rate = Math.clamp(speed, 0.25f, 3.0f);
		applyRate();
	}

	@Override
	public float speed() {
		return rate;
	}

	private void applyRate() {
		try {
			if (player != null) {
				player.controls().setRate(rate);
			}
		} catch (Exception ignored) {
		}
	}

	@Override
	public void pause() {
		if (player != null) {
			player.controls().pause();
		}
	}

	@Override
	public void togglePause() {
		if (player != null) {
			player.controls().pause();
		}
	}

	@Override
	public void stop() {
		if (player != null) {
			try {
				player.controls().stop();
			} catch (Exception ignored) {
			}
		}
	}

	@Override
	public boolean isPlaying() {
		return player != null && player.status().isPlaying();
	}

	@Override
	public boolean isFinished() {
		return finished.get();
	}

	@Override
	public long positionMs() {
		return player == null ? 0L : Math.max(0L, player.status().time());
	}

	@Override
	public long durationMs() {
		return player == null ? 0L : Math.max(0L, player.status().length());
	}

	@Override
	public void seekTo(long positionMs) {
		if (player != null) {
			player.controls().setTime(Math.max(0L, positionMs));
		}
	}

	@Override
	public void setVolume(int volume) {
		if (player != null) {
			player.audio().setVolume(Math.clamp(volume, 0, 100));
		}
	}

	@Override
	public Identifier frameTexture() {
		return frames.textureId();
	}

	@Override
	public int frameWidth() {
		return frames.width() > 0 ? frames.width() : videoWidth;
	}

	@Override
	public int frameHeight() {
		return frames.height() > 0 ? frames.height() : videoHeight;
	}

	@Override
	public void tickRender() {
		if (!released) {
			frames.uploadIfDirty();
		}
	}

	@Override
	public boolean videoStalled() {
		if (player == null || released || openedAt <= 0L) {
			return false;
		}
		long now = System.currentTimeMillis();
		long frame = lastFrameAt;
		if (failed.get()) {

			return now - openedAt > failureGraceMs;
		}
		if (frame <= 0L) {
			if (audioWithoutVideo(now)) {
				return true;
			}

			if (neverConnected(now)) {
				return true;
			}

			return now - openedAt > frameTimeoutMs;
		}
		if (pausedNow) {
			return false;
		}

		return now - frame > 12_000L;
	}

	private boolean audioWithoutVideo(long now) {
		if (lastTimeChangeAt <= 0L || lastKnownTimeMs <= 0L) {
			return false;
		}
		return now - openedAt > 8_000L && now - lastTimeChangeAt < 3_000L;
	}

	private boolean neverConnected(long now) {
		return !everPlaying
				&& !videoFormatKnown
				&& cachePercent <= 0f
				&& lastTimeChangeAt <= 0L
				&& now - openedAt > Math.min(frameTimeoutMs, 60_000L);
	}

	public boolean notConnected() {
		return openedAt > 0L && !released && lastFrameAt <= 0L
				&& neverConnected(System.currentTimeMillis());
	}

	public String stallReason() {
		if (!errorText().isBlank()) {
			return errorText();
		}
		if (notConnected()) {
			return "нет ответа от видеосервера";
		}
		if (audioOnlyStall()) {
			return "звук идёт, а картинки нет";
		}
		if (lastFrameAt <= 0L) {
			return videoFormatKnown ? "видео не декодируется" : "видео не пошло";
		}
		return "видео подвисло";
	}

	public String debugState() {
		return "уровень=" + fallbackLevel
				+ " безопасный=" + safeMode
				+ " playing=" + everPlaying
				+ " видеодорожка=" + videoFormatKnown
				+ " буфер=" + cachePercent() + "%"
				+ " время=" + lastKnownTimeMs
				+ " кадры=" + (lastFrameAt > 0L)
				+ " ждём=" + waitingForFrameMs() + "мс"
				+ (errorText().isBlank() ? "" : " ошибка=" + errorText());
	}

	public boolean hasFrames() {
		return lastFrameAt > 0L;
	}

	public int cachePercent() {
		return (int) Math.clamp(Math.round(cachePercent), 0L, 100L);
	}

	public long waitingForFrameMs() {
		long started = openedAt;
		return started <= 0L || lastFrameAt > 0L ? 0L : System.currentTimeMillis() - started;
	}

	public long frameTimeoutMs() {
		return frameTimeoutMs;
	}

	public boolean videoTrackFound() {
		return videoFormatKnown;
	}

	public boolean audioOnlyStall() {
		return lastFrameAt <= 0L && audioWithoutVideo(System.currentTimeMillis());
	}

	public String errorText() {
		return errorText == null ? "" : errorText;
	}

	public boolean failedToPlay() {
		return failed.get();
	}

	public static boolean safeMode() {
		return safeMode;
	}

	public static synchronized void enableSafeMode() {
		if (safeMode) {
			return;
		}
		safeMode = true;
		YozoraClient.LOGGER.warn("видео: включаю безопасный режим (без аппаратного декодера)");
		DebugLog.player("включён безопасный режим vlc");
		dropFactory();
	}

	@Override
	public String backendName() {
		return "VLC";
	}

	public static void setFallbackLevel(int level) {
		fallbackLevel = Math.clamp(level, 0, 2);
	}

	public static synchronized void applySavedProfile() {
		YozoraConfig cfg = ConfigManager.get();
		int level = cfg.rememberVlcProfile ? Math.clamp(cfg.vlcLevel, 0, 2) : 0;
		boolean safe = cfg.rememberVlcProfile && cfg.vlcSafeMode;
		if (level == fallbackLevel && safe == safeMode) {
			return;
		}
		fallbackLevel = level;
		safeMode = safe;
		if (level > 0 || safe) {
			YozoraClient.LOGGER.info("видео: беру сохранённые настройки vlc (уровень {}, безопасный {})", level, safe);
		}
		dropFactory();
	}

	public static void rememberWorkingProfile() {
		YozoraConfig cfg = ConfigManager.get();
		if (!cfg.rememberVlcProfile) {
			return;
		}
		if (cfg.vlcLevel == fallbackLevel && cfg.vlcSafeMode == safeMode) {
			return;
		}
		cfg.vlcLevel = fallbackLevel;
		cfg.vlcSafeMode = safeMode;
		ConfigManager.save();
		YozoraClient.LOGGER.info("видео: запомнил рабочие настройки vlc (уровень {}, безопасный {})", fallbackLevel, safeMode);
	}

	public static int fallbackLevel() {
		return fallbackLevel;
	}

	public static synchronized void dropFactory() {
		final MediaPlayerFactory old = sharedFactory;
		sharedFactory = null;
		sharedArgs = "";
		if (old == null) {
			return;
		}
		Thread worker = new Thread(() -> {
			sleep(500L);
			try {
				old.release();
			} catch (Throwable ignored) {
			}
		}, "yozora-vlc-reset");
		worker.setDaemon(true);
		worker.start();
	}

	private static synchronized MediaPlayerFactory sharedFactory(List<String> args) {
		String key = String.join(" ", args);
		MediaPlayerFactory existing = sharedFactory;
		if (existing != null && key.equals(sharedArgs)) {
			return existing;
		}
		if (existing != null) {
			final MediaPlayerFactory old = existing;
			sharedFactory = null;
			Thread worker = new Thread(() -> {
				sleep(400L);
				try {
					old.release();
				} catch (Throwable ignored) {
				}
			}, "yozora-vlc-factory");
			worker.setDaemon(true);
			worker.start();
		}
		MediaPlayerFactory created = new MediaPlayerFactory(args.toArray(new String[0]));
		sharedArgs = key;
		sharedFactory = created;
		return created;
	}

	@Override
	public void close() {
		if (released && player == null && factory == null) {
			return;
		}
		released = true;
		frames.close();

		final EmbeddedMediaPlayer dying = player;
		player = null;

		factory = null;
		if (dying == null) {
			return;
		}

		Thread worker = new Thread(() -> teardown(dying, null), "yozora-vlc-close");
		worker.setDaemon(true);
		worker.start();
	}

	private static void teardown(EmbeddedMediaPlayer dying, MediaPlayerFactory dyingFactory) {
		try {
			if (dying != null) {
				try {
					dying.controls().stop();
				} catch (Throwable ignored) {
				}
				sleep(120L);
				dying.release();
			}
		} catch (Throwable error) {
			YozoraClient.LOGGER.debug("ошибка освобождения плеера: {}", error.toString());
		}
		try {
			if (dyingFactory != null) {
				sleep(60L);
				dyingFactory.release();
			}
		} catch (Throwable ignored) {
		}
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException ignored) {
			Thread.currentThread().interrupt();
		}
	}
}
