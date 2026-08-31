package dev.mashiro.yozora.source;

import dev.mashiro.yozora.YozoraClient;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class StreamRelay {
	private record Entry(String url, Map<String, String> headers) {
	}

	private static final Map<String, Entry> ENTRIES = new ConcurrentHashMap<>();
	private static final AtomicLong COUNTER = new AtomicLong();
	private static final Pattern URI_ATTRIBUTE = Pattern.compile("URI=\"([^\"]+)\"");
	private static final Pattern ABSOLUTE_URL = Pattern.compile("https?://[^\\s\"'<>]+");
	private static final Pattern XML_URL_TEXT = Pattern.compile(
			"(<(?:BaseURL|Location|Initialization|RepresentationIndex)>)([^<]+)(</[^>]+>)",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern XML_URL_ATTRIBUTE = Pattern.compile(
			"(\\b(?:media|initialization|sourceURL|index|href)=\")([^\"]+)(\")",
			Pattern.CASE_INSENSITIVE);

	private static volatile ServerSocket socket;
	private static volatile ExecutorService workers;
	private static volatile int port;

	private StreamRelay() {
	}

	public static synchronized String publish(String url, Map<String, String> headers) throws IOException {
		start();
		if (ENTRIES.size() > 512) {
			ENTRIES.clear();
		}
		String id = Long.toHexString(COUNTER.incrementAndGet()) + Long.toHexString(System.nanoTime());
		Map<String, String> copy = new LinkedHashMap<>();
		if (headers != null) {
			headers.forEach((key, value) -> {
				if (key != null && value != null && !value.isBlank()) {
					copy.put(key, value);
				}
			});
		}
		ENTRIES.put(id, new Entry(url, copy));
		return "http://127.0.0.1:" + port + "/s/" + id;
	}

	public static boolean running() {
		return socket != null && !socket.isClosed();
	}

	public static synchronized void stop() {
		ENTRIES.clear();
		try {
			if (socket != null) {
				socket.close();
			}
		} catch (Exception ignored) {
		}
		socket = null;
		port = 0;
		if (workers != null) {
			workers.shutdownNow();
			workers = null;
		}
	}

	private static void start() throws IOException {
		if (running()) {
			return;
		}
		ServerSocket created = new ServerSocket();
		created.setReuseAddress(true);
		created.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 64);
		ExecutorService pool = Executors.newCachedThreadPool(task -> {
			Thread thread = new Thread(task, "yozora-relay");
			thread.setDaemon(true);
			return thread;
		});
		socket = created;
		workers = pool;
		port = created.getLocalPort();
		Thread acceptor = new Thread(() -> accept(created, pool), "yozora-relay-accept");
		acceptor.setDaemon(true);
		acceptor.start();
		YozoraClient.LOGGER.info("локальный релей видео слушает 127.0.0.1:{}", port);
	}

	private static void accept(ServerSocket server, ExecutorService pool) {
		while (!server.isClosed()) {
			try {
				Socket client = server.accept();
				pool.execute(() -> serve(client));
			} catch (IOException error) {
				if (!server.isClosed()) {
					YozoraClient.LOGGER.warn("релей: соединение не принято ({})", error.toString());
				}
				return;
			} catch (Exception ignored) {
				return;
			}
		}
	}

	private static void serve(Socket client) {
		try (Socket open = client) {
			open.setSoTimeout(30_000);
			open.setTcpNoDelay(true);
			InputStream in = open.getInputStream();
			String requestLine = readLine(in);
			if (requestLine == null || requestLine.isBlank()) {
				return;
			}
			String[] parts = requestLine.split(" ");
			String method = parts.length > 0 ? parts[0] : "GET";
			String path = parts.length > 1 ? parts[1] : "/";
			String range = null;
			String line;
			while ((line = readLine(in)) != null && !line.isEmpty()) {
				int colon = line.indexOf(':');
				if (colon > 0 && "Range".equalsIgnoreCase(line.substring(0, colon).trim())) {
					range = line.substring(colon + 1).trim();
				}
			}
			respond(open, method, path, range);
		} catch (IOException ignored) {
		} catch (Exception error) {
			YozoraClient.LOGGER.warn("релей не смог отдать поток: {}", error.toString());
		}
	}

	private static void respond(Socket client, String method, String path, String range) throws Exception {
		String id = path.startsWith("/s/") ? path.substring(3) : "";
		int cut = id.indexOf('?');
		if (cut >= 0) {
			id = id.substring(0, cut);
		}
		OutputStream out = new BufferedOutputStream(client.getOutputStream(), 128 * 1024);
		Entry entry = ENTRIES.get(id);
		if (entry == null) {
			writeHead(out, 404, "text/plain", 0L, null);
			out.flush();
			return;
		}
		HttpResponse<InputStream> upstream = Http.open(entry.url(), entry.headers(), range);
		int code = upstream.statusCode();
		String type = upstream.headers().firstValue("Content-Type").orElse("");
		if (manifest(entry.url(), type)) {
			byte[] body = rewrite(entry, upstream);
			writeHead(out, code, type.isBlank() ? "application/vnd.apple.mpegurl" : type,
					(long) body.length, null);
			if (!"HEAD".equalsIgnoreCase(method)) {
				out.write(body);
			}
			out.flush();
			return;
		}
		long length = upstream.headers().firstValueAsLong("Content-Length").orElse(-1L);
		String contentRange = upstream.headers().firstValue("Content-Range").orElse(null);
		writeHead(out, code, type.isBlank() ? "video/mp4" : type, length, contentRange);
		if ("HEAD".equalsIgnoreCase(method)) {
			upstream.body().close();
			out.flush();
			return;
		}
		try (InputStream body = upstream.body()) {
			body.transferTo(out);
			out.flush();
		} catch (IOException ignored) {
		}
	}

	private static boolean manifest(String url, String type) {
		String lower = url == null ? "" : url.toLowerCase();
		String mime = type == null ? "" : type.toLowerCase();
		return lower.contains(".m3u8") || lower.contains(".mpd")
				|| mime.contains("mpegurl") || mime.contains("dash+xml");
	}

	private static byte[] rewrite(Entry entry, HttpResponse<InputStream> upstream) throws Exception {
		String text;
		try (InputStream body = upstream.body()) {
			text = new String(body.readAllBytes(), StandardCharsets.UTF_8);
		}
		if (text.contains("#EXTM3U") || entry.url().toLowerCase().contains(".m3u8")) {
			StringBuilder result = new StringBuilder(text.length() + 512);
			for (String line : text.split("\n", -1)) {
				String trimmed = line.strip();
				if (trimmed.isEmpty()) {
					result.append(line).append('\n');
				} else if (trimmed.startsWith("#")) {
					result.append(attributes(entry, line)).append('\n');
				} else {
					result.append(relay(entry, trimmed)).append('\n');
				}
			}
			return result.toString().getBytes(StandardCharsets.UTF_8);
		}

		return rewriteXmlUrls(entry, text).getBytes(StandardCharsets.UTF_8);
	}

	private static String rewriteXmlUrls(Entry entry, String text) {
		Matcher nodes = XML_URL_TEXT.matcher(text);
		StringBuffer first = new StringBuffer(text.length() + 256);
		while (nodes.find()) {
			String value = xmlDecode(nodes.group(2).trim());
			String replacement = nodes.group(1) + xmlEncode(absolute(entry, value)) + nodes.group(3);
			nodes.appendReplacement(first, Matcher.quoteReplacement(replacement));
		}
		nodes.appendTail(first);

		Matcher attrs = XML_URL_ATTRIBUTE.matcher(first.toString());
		StringBuffer second = new StringBuffer(first.length() + 256);
		while (attrs.find()) {
			String value = xmlDecode(attrs.group(2));

			String target = absolute(entry, value);
			String replacement = attrs.group(1) + xmlEncode(target) + attrs.group(3);
			attrs.appendReplacement(second, Matcher.quoteReplacement(replacement));
		}
		attrs.appendTail(second);
		return second.toString();
	}

	private static String absolute(Entry entry, String candidate) {
		try {
			return URI.create(entry.url()).resolve(candidate.strip()).toString();
		} catch (Exception ignored) {
			return candidate;
		}
	}

	private static String xmlDecode(String value) {
		return value.replace("&amp;", "&").replace("&quot;", "\"");
	}

	private static String xmlEncode(String value) {
		return value.replace("&", "&amp;").replace("\"", "&quot;");
	}

	private static String attributes(Entry entry, String line) {
		Matcher matcher = URI_ATTRIBUTE.matcher(line);
		StringBuilder result = new StringBuilder(line.length() + 128);
		while (matcher.find()) {
			String replacement = "URI=\"" + relay(entry, matcher.group(1)) + "\"";
			matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
		}
		matcher.appendTail(result);
		return result.toString();
	}

	private static String relay(Entry entry, String candidate) {
		try {
			return publish(absolute(entry, candidate), entry.headers());
		} catch (Exception ignored) {
			return candidate;
		}
	}

	private static void writeHead(OutputStream out, int code, String type, long length, String contentRange)
			throws IOException {
		StringBuilder head = new StringBuilder(256);
		head.append("HTTP/1.1 ").append(code).append(' ').append(reason(code)).append("\r\n");
		head.append("Content-Type: ").append(type).append("\r\n");
		if (length >= 0L) {
			head.append("Content-Length: ").append(length).append("\r\n");
		}
		if (contentRange != null && !contentRange.isBlank()) {
			head.append("Content-Range: ").append(contentRange).append("\r\n");
		}
		head.append("Accept-Ranges: bytes\r\n");
		head.append("Connection: close\r\n\r\n");
		out.write(head.toString().getBytes(StandardCharsets.ISO_8859_1));
	}

	private static String reason(int code) {
		return switch (code) {
			case 200 -> "OK";
			case 206 -> "Partial Content";
			case 404 -> "Not Found";
			case 416 -> "Range Not Satisfiable";
			case 502 -> "Bad Gateway";
			default -> "OK";
		};
	}

	private static String readLine(InputStream in) throws IOException {
		StringBuilder line = new StringBuilder(128);
		int symbol = in.read();
		while (symbol != -1 && symbol != '\n') {
			if (symbol != '\r') {
				line.append((char) symbol);
			}
			if (line.length() > 8192) {
				break;
			}
			symbol = in.read();
		}
		if (symbol == -1 && line.isEmpty()) {
			return null;
		}
		return line.toString();
	}
}
