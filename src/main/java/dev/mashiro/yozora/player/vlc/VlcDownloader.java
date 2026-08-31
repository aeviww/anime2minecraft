package dev.mashiro.yozora.player.vlc;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URI;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class VlcDownloader {
	private static final int BUFFER = 1 << 16;
	private static final long REPORT_STEP = 1024L * 1024L;
	private static final long BREATHE_STEP = 4L * 1024L * 1024L;

	private VlcDownloader() {
	}

	public static void fetch(String url, Path target, VlcState state) throws Exception {
		Files.createDirectories(target.getParent());
		VlcFiles.deleteQuietly(target);

		URLConnection connection = open(url);
		connection.setConnectTimeout(20_000);
		connection.setReadTimeout(60_000);
		connection.setRequestProperty("User-Agent", "Yozora/1.0");

		long total = connection.getContentLengthLong();
		long done = 0L;
		long nextReport = REPORT_STEP;
		long nextBreath = BREATHE_STEP;

		try (InputStream input = connection.getInputStream();
			 OutputStream output = Files.newOutputStream(target,
					 StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
			byte[] buffer = new byte[BUFFER];
			int read;
			while ((read = input.read(buffer)) > 0) {
				output.write(buffer, 0, read);
				done += read;
				if (total > 0L) {
					state.progress((float) done / (float) total);
				}
				if (done >= nextReport) {
					nextReport += REPORT_STEP;
					state.set(VlcStatus.DOWNLOADING, megabytes(done) + " мб");
				}
				if (done >= nextBreath) {
					nextBreath += BREATHE_STEP;
					VlcThrottle.breathe(5L);
				}
			}
		}

		long size = Files.size(target);
		if (size < VlcRelease.MIN_ARCHIVE_BYTES) {
			VlcFiles.deleteQuietly(target);
			throw new IllegalStateException("зеркало отдало только " + megabytes(size) + " мб");
		}
		YozoraClient.LOGGER.info("vlc: скачано {} мб с {}", megabytes(size), VlcRelease.hostOf(url));
	}

	private static URLConnection open(String url) throws Exception {
		URI uri = URI.create(url);
		Proxy proxy = proxy();
		return proxy == null ? uri.toURL().openConnection() : uri.toURL().openConnection(proxy);
	}

	private static Proxy proxy() {
		String configured = ConfigManager.get().proxy;
		if (configured == null || configured.isBlank()) {
			return null;
		}
		try {
			String value = configured.trim().replaceFirst("^[a-zA-Z]+://", "");
			int separator = value.lastIndexOf(':');
			if (separator <= 0) {
				return null;
			}
			String host = value.substring(0, separator);
			int port = Integer.parseInt(value.substring(separator + 1).replaceAll("[^0-9]", ""));
			return new Proxy(Proxy.Type.HTTP, new InetSocketAddress(host, port));
		} catch (Exception ignored) {
			return null;
		}
	}

	public static long megabytes(long bytes) {
		return bytes / (1024L * 1024L);
	}
}
