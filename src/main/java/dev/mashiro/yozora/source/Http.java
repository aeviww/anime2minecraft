package dev.mashiro.yozora.source;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.debug.DebugLog;

import java.io.InputStream;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Http {
	public static final String USER_AGENT =
			"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
					+ "Chrome/124.0.0.0 Safari/537.36";

	private static volatile HttpClient client;
	private static volatile String clientProxy = null;

	private Http() {
	}

	private static synchronized HttpClient client() {
		String proxy = ConfigManager.get().proxy == null ? "" : ConfigManager.get().proxy.trim();
		if (client != null && proxy.equals(clientProxy)) {
			return client;
		}
		HttpClient.Builder builder = HttpClient.newBuilder()
				.followRedirects(HttpClient.Redirect.NORMAL)
				.connectTimeout(Duration.ofSeconds(15))
				.cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL));
		if (!proxy.isEmpty()) {
			try {
				String clean = proxy.replaceFirst("^[a-zA-Z0-9]+://", "");
				String[] parts = clean.split(":");
				String host = parts[0];
				int port = parts.length > 1 ? Integer.parseInt(parts[1].replaceAll("[^0-9]", "")) : 8080;
				builder.proxy(ProxySelector.of(new InetSocketAddress(host, port)));
			} catch (Exception ignored) {
			}
		}
		clientProxy = proxy;
		client = builder.build();
		return client;
	}

	private static Duration timeout() {
		return Duration.ofSeconds(ConfigManager.get().httpTimeoutSeconds);
	}

	public static String get(String url, Map<String, String> headers) throws Exception {
		long ttl = cacheTtl(url);
		String key = "GET:" + url;
		if (ttl > 0L) {
			String cached = HttpCache.text(key);
			if (cached != null) {
				return cached;
			}
		}
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(url))
				.timeout(timeout())
				.header("User-Agent", USER_AGENT)
				.header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8")
				.GET();
		if (headers != null) {
			headers.forEach(request::header);
		}
		long started = System.currentTimeMillis();
		HttpResponse<String> response;
		try {
			response = client().send(request.build(),
					HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		} catch (Exception error) {
			DebugLog.requestFailed("GET", url, System.currentTimeMillis() - started, error);
			throw error;
		}
		long spent = System.currentTimeMillis() - started;
		String body = response.body();
		DebugLog.request("GET", url, response.statusCode(), spent,
				(body == null ? 0 : body.length()) + " симв.");
		if (response.statusCode() >= 400) {
			IllegalStateException failure =
					new IllegalStateException("HTTP " + response.statusCode() + " от " + host(url));
			DebugLog.error("http", "GET " + url, failure);
			throw failure;
		}
		if (ttl > 0L) {
			HttpCache.putText(key, body, ttl);
		}
		return body;
	}

	private static long cacheTtl(String url) {
		try {
			if (!ConfigManager.get().cacheEnabled) {
				return 0L;
			}
			String lower = url == null ? "" : url.toLowerCase();
			if (lower.contains(".m3u8") || lower.contains(".mpd") || lower.contains(".mp4")
					|| lower.contains("/ftor") || lower.contains("shell.php")
					|| lower.contains("aniboom") || lower.contains("token")) {
				return 0L;
			}
			return Math.max(0, ConfigManager.get().cacheMinutes) * 60_000L;
		} catch (Exception ignored) {
			return 0L;
		}
	}

	public static String get(String url) throws Exception {
		return get(url, null);
	}

	public record Playable(String url, boolean useSourceHeaders, String warning) {
	}

	public static Playable probe(String url, Map<String, String> headers) {
		if (url == null || url.isBlank() || !url.toLowerCase().startsWith("http")) {
			return new Playable(url, true, "");
		}
		int lastCode = 0;
		boolean[] plan = {true, true, false, false};
		boolean[] ranges = {true, false, true, false};
		for (int step = 0; step < plan.length; step++) {
			boolean withHeaders = plan[step];
			boolean withRange = ranges[step];
			try {
				HttpRequest.Builder request = HttpRequest.newBuilder(uri(url))
						.version(HttpClient.Version.HTTP_1_1)
						.timeout(Duration.ofSeconds(Math.clamp(ConfigManager.get().httpTimeoutSeconds, 5, 30)))
						.setHeader("User-Agent", agent(headers, withHeaders))
						.setHeader("Accept", "*/*")
						.GET();
				if (withRange) {
					request.setHeader("Range", "bytes=0-1");
				}
				if (withHeaders && headers != null) {
					headers.forEach((key, value) -> {
						if (key == null || value == null || value.isBlank()) {
							return;
						}
						if ("Accept-Encoding".equalsIgnoreCase(key) || "Range".equalsIgnoreCase(key)) {
							return;
						}
						request.setHeader(key, value);
					});
				}
				HttpResponse<InputStream> response = client().send(request.build(),
						HttpResponse.BodyHandlers.ofInputStream());
				int code = response.statusCode();
				try (InputStream body = response.body()) {
					body.readNBytes(2);
				} catch (Exception ignored) {
				}
				lastCode = code;

				if (code < 400 || code == 405 || code == 416) {
					String target = response.uri() == null ? url : response.uri().toString();
					return new Playable(target, withHeaders, "");
				}
			} catch (Exception ignored) {
			}
		}

		String warning = lastCode >= 400
				? "проверка ссылки: " + host(url) + " ответил HTTP " + lastCode
				: "проверка ссылки не дошла до " + host(url);
		return new Playable(url, lastCode < 400, warning);
	}

	public static HttpResponse<InputStream> open(String url, Map<String, String> headers, String range)
			throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(url))
				.version(HttpClient.Version.HTTP_1_1)
				.timeout(Duration.ofSeconds(60))
				.setHeader("User-Agent", agent(headers, true))
				.setHeader("Accept", "*/*")
				.GET();
		if (headers != null) {
			headers.forEach((key, value) -> {
				if (key == null || value == null || value.isBlank()) {
					return;
				}
				if ("Accept-Encoding".equalsIgnoreCase(key) || "Range".equalsIgnoreCase(key)
						|| "Host".equalsIgnoreCase(key) || "Connection".equalsIgnoreCase(key)
						|| "Content-Length".equalsIgnoreCase(key)) {
					return;
				}
				request.setHeader(key, value);
			});
		}
		if (range != null && !range.isBlank()) {
			request.setHeader("Range", range);
		}
		return client().send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
	}

	private static String agent(Map<String, String> headers, boolean useSourceHeaders) {
		if (useSourceHeaders && headers != null) {
			for (Map.Entry<String, String> entry : headers.entrySet()) {
				if ("User-Agent".equalsIgnoreCase(entry.getKey())
						&& entry.getValue() != null && !entry.getValue().isBlank()) {
					return entry.getValue();
				}
			}
		}
		return USER_AGENT;
	}

	public static byte[] bytes(String url) throws Exception {
		long maxAge = 0L;
		try {
			if (ConfigManager.get().cacheEnabled) {
				maxAge = Math.max(0, ConfigManager.get().imageCacheDays) * 86_400_000L;
			}
		} catch (Exception ignored) {
			maxAge = 0L;
		}
		if (maxAge > 0L) {
			byte[] cached = HttpCache.bytes(url, maxAge);
			if (cached != null && cached.length > 0) {
				return cached;
			}
		}
		HttpRequest request = HttpRequest.newBuilder(uri(url))
				.timeout(timeout())
				.header("User-Agent", USER_AGENT)
				.header("Accept", "image/avif,image/webp,image/jpeg,image/png,*/*")
				.header("Referer", referer(url))
				.GET()
				.build();
		long started = System.currentTimeMillis();
		HttpResponse<byte[]> response;
		try {
			response = client().send(request, HttpResponse.BodyHandlers.ofByteArray());
		} catch (Exception error) {
			DebugLog.requestFailed("GET-bytes", url, System.currentTimeMillis() - started, error);
			throw error;
		}
		byte[] body = response.body();
		DebugLog.request("GET-bytes", url, response.statusCode(), System.currentTimeMillis() - started,
				(body == null ? 0 : body.length / 1024) + " кб");
		if (response.statusCode() >= 400) {
			IllegalStateException failure =
					new IllegalStateException("HTTP " + response.statusCode() + " от " + host(url));
			DebugLog.error("http", "картинка " + url, failure);
			throw failure;
		}
		if (maxAge > 0L) {
			HttpCache.putBytes(url, body);
		}
		return body;
	}

	private static String referer(String url) {
		String host = host(url);
		if (host.isBlank()) {
			return "https://animego.me/";
		}
		if (host.contains("shikimori")) {
			return "https://shikimori.one/";
		}
		if (host.contains("anilibria")) {
			return "https://anilibria.top/";
		}
		return "https://animego.me/";
	}

	public static String postForm(String url, Map<String, String> form, Map<String, String> headers)
			throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(url))
				.timeout(timeout())
				.header("User-Agent", USER_AGENT)
				.header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
				.header("Accept", "application/json, text/javascript, */*; q=0.01")
				.POST(HttpRequest.BodyPublishers.ofString(encodeForm(form), StandardCharsets.UTF_8));
		if (headers != null) {
			headers.forEach(request::header);
		}
		HttpResponse<String> response = client().send(request.build(),
				HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		if (response.statusCode() >= 400) {
			throw new IllegalStateException("HTTP " + response.statusCode() + " от " + host(url));
		}
		return response.body();
	}

	public static JsonObject getJson(String url, Map<String, String> headers) throws Exception {
		return parseObject(get(url, headers));
	}

	public static JsonObject postFormJson(String url, Map<String, String> form, Map<String, String> headers)
			throws Exception {
		return parseObject(postForm(url, form, headers));
	}

	public static JsonObject parseObject(String body) {
		JsonElement element = JsonParser.parseString(body);
		if (!element.isJsonObject()) {
			throw new IllegalStateException("ожидался json-объект, пришло другое");
		}
		return element.getAsJsonObject();
	}

	public static String encodeForm(Map<String, String> form) {
		if (form == null || form.isEmpty()) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		form.forEach((key, value) -> {
			if (!sb.isEmpty()) {
				sb.append('&');
			}
			sb.append(encode(key)).append('=').append(encode(value == null ? "" : value));
		});
		return sb.toString();
	}

	public static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

	public static Map<String, String> headers(String... pairs) {
		Map<String, String> map = new LinkedHashMap<>();
		for (int i = 0; i + 1 < pairs.length; i += 2) {
			map.put(pairs[i], pairs[i + 1]);
		}
		return map;
	}

	public static String host(String url) {
		try {
			return uri(url).getHost();
		} catch (Exception error) {
			return url;
		}
	}

	public static URI uri(String url) {
		String value = absolute(url);
		try {
			return URI.create(value);
		} catch (Exception ignored) {
			return URI.create(sanitize(value));
		}
	}

	public static String sanitize(String url) {
		if (url == null || url.isBlank()) {
			return "";
		}
		String value = url.trim();
		StringBuilder result = new StringBuilder(value.length() + 16);
		int index = 0;
		while (index < value.length()) {
			int codePoint = value.codePointAt(index);
			int width = Character.charCount(codePoint);
			char symbol = value.charAt(index);
			if (symbol == '%' && index + 2 < value.length()
					&& isHex(value.charAt(index + 1)) && isHex(value.charAt(index + 2))) {
				result.append(value, index, index + 3);
				index += 3;
				continue;
			}
			boolean safe = codePoint > 0x20 && codePoint < 0x7F && "<>\"{}|\\^`".indexOf(symbol) < 0;
			if (safe) {
				result.append(symbol);
			} else {
				for (byte raw : new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8)) {
					result.append('%').append(String.format("%02X", raw & 0xFF));
				}
			}
			index += width;
		}
		return result.toString();
	}

	private static boolean isHex(char symbol) {
		return (symbol >= '0' && symbol <= '9')
				|| (symbol >= 'a' && symbol <= 'f')
				|| (symbol >= 'A' && symbol <= 'F');
	}

	public static String absolute(String url) {
		if (url == null || url.isBlank()) {
			return "";
		}
		String value = url.trim();
		if (value.startsWith("//")) {
			value = "https:" + value;
		}
		return sanitize(value);
	}

	public static String unescapeHtml(String value) {
		if (value == null) {
			return "";
		}
		String result = value
				.replace("&quot;", "\"")
				.replace("&#34;", "\"")
				.replace("&apos;", "'")
				.replace("&#39;", "'")
				.replace("&lt;", "<")
				.replace("&gt;", ">")
				.replace("&nbsp;", " ")
				.replace("&laquo;", "«")
				.replace("&raquo;", "»")
				.replace("&mdash;", "-")
				.replace("&ndash;", "-")
				.replace("&hellip;", "...");
		return result.replace("&amp;", "&").trim();
	}

	public static String stripTags(String html) {
		if (html == null) {
			return "";
		}
		return unescapeHtml(html.replaceAll("<[^>]*>", " ")).replaceAll("[ ]{2,}", " ").trim();
	}
}
