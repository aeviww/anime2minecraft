package dev.mashiro.yozora.source;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.debug.DebugLog;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LocalManifest {
	private static final AtomicLong COUNTER = new AtomicLong();
	private static volatile Path directory;

	private static final Pattern XML_TEXT = Pattern.compile(
			"(<(?:BaseURL|Location|Initialization|RepresentationIndex)>)([^<]+)(</)",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern XML_ATTRIBUTE = Pattern.compile(
			"(\\b(?:media|initialization|sourceURL|index)=\")([^\"]+)(\")",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern HLS_URI = Pattern.compile("URI=\"([^\"]+)\"");

	private LocalManifest() {
	}

	public static String dash(String url, Map<String, String> headers) throws Exception {
		String body = Http.get(url, headers);
		if (body == null || !body.contains("<MPD")) {
			throw new IllegalStateException("aniboom отдал не mpd (" + (body == null ? 0 : body.length()) + " байт)");
		}
		return store(absoluteXml(body, url), ".mpd");
	}

	public static String hls(String url, Map<String, String> headers) throws Exception {
		String body = Http.get(url, headers);
		if (body == null || !body.contains("#EXTM3U")) {
			throw new IllegalStateException("плеер отдал не m3u8 (" + (body == null ? 0 : body.length()) + " байт)");
		}
		return store(absoluteHls(body, url), ".m3u8");
	}

	public static String absoluteXml(String body, String manifestUrl) {
		String result = replace(XML_TEXT, body, manifestUrl);
		return replace(XML_ATTRIBUTE, result, manifestUrl);
	}

	public static String absoluteHls(String body, String manifestUrl) {
		StringBuilder out = new StringBuilder(body.length() + 512);
		for (String line : body.split("\n", -1)) {
			String trimmed = line.strip();
			if (trimmed.isEmpty()) {
				out.append(line).append('\n');
				continue;
			}
			if (trimmed.startsWith("#")) {
				Matcher matcher = HLS_URI.matcher(trimmed);
				StringBuilder rebuilt = new StringBuilder();
				while (matcher.find()) {
					matcher.appendReplacement(rebuilt,
							Matcher.quoteReplacement("URI=\"" + resolve(matcher.group(1), manifestUrl) + "\""));
				}
				matcher.appendTail(rebuilt);
				out.append(rebuilt).append('\n');
				continue;
			}
			out.append(resolve(trimmed, manifestUrl)).append('\n');
		}
		return out.toString();
	}

	private static String replace(Pattern pattern, String body, String manifestUrl) {
		Matcher matcher = pattern.matcher(body);
		StringBuilder out = new StringBuilder(body.length() + 1024);
		while (matcher.find()) {
			String value = matcher.group(2);
			String replacement = matcher.group(1) + resolve(value, manifestUrl) + matcher.group(3);
			matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
		}
		matcher.appendTail(out);
		return out.toString();
	}

	public static String resolve(String value, String manifestUrl) {
		String raw = value == null ? "" : value.trim();
		if (raw.isEmpty() || raw.startsWith("http://") || raw.startsWith("https://")) {
			return raw;
		}
		if (raw.startsWith("//")) {
			return "https:" + raw;
		}
		String base = manifestUrl == null ? "" : manifestUrl;
		int mark = base.indexOf('?');
		if (mark > 0) {
			base = base.substring(0, mark);
		}
		int slash = base.lastIndexOf('/');
		String folder = slash > 8 ? base.substring(0, slash + 1) : base;
		if (raw.startsWith("./")) {
			raw = raw.substring(2);
		}
		if (raw.startsWith("/")) {
			try {
				URI uri = URI.create(base);
				String scheme = uri.getScheme() == null ? "https" : uri.getScheme();
				return scheme + "://" + uri.getAuthority() + raw;
			} catch (RuntimeException ignored) {
				return raw;
			}
		}
		return folder + raw;
	}

	private static synchronized String store(String body, String suffix) throws Exception {
		if (directory == null || !Files.isDirectory(directory)) {
			directory = Files.createTempDirectory("yozora-manifests");
			directory.toFile().deleteOnExit();
		}
		Path file = directory.resolve("stream-" + COUNTER.incrementAndGet() + suffix);
		Files.writeString(file, body, StandardCharsets.UTF_8);
		file.toFile().deleteOnExit();
		String uri = file.toUri().toString();
		YozoraClient.LOGGER.info("манифест сохранён локально: {} ({} байт)", uri, body.length());
		DebugLog.trace("манифест", "сохранён локально · " + uri + " · " + body.length() + " байт");
		return uri;
	}
}
