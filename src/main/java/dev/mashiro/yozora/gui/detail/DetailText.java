package dev.mashiro.yozora.gui.detail;

import net.minecraft.client.gui.Font;

import java.util.ArrayList;
import java.util.List;

public final class DetailText {
	private DetailText() {
	}

	public static List<String> wrap(Font font, String text, int width, int maxLines) {
		List<String> lines = new ArrayList<>();
		if (text == null || text.isBlank() || width <= 10 || maxLines <= 0) {
			return lines;
		}
		StringBuilder line = new StringBuilder();
		for (String word : text.replace('\n', ' ').split(" ")) {
			if (word.isBlank()) {
				continue;
			}
			String candidate = line.isEmpty() ? word : line + " " + word;
			if (font.width(candidate) <= width) {
				line.setLength(0);
				line.append(candidate);
				continue;
			}
			if (!line.isEmpty()) {
				lines.add(line.toString());
				line.setLength(0);
			}
			line.append(word);
			if (lines.size() >= maxLines) {
				break;
			}
		}
		if (lines.size() < maxLines && !line.isEmpty()) {
			lines.add(line.toString());
		}
		return lines;
	}

	public static String join(List<String> values, String separator, int limit) {
		StringBuilder sb = new StringBuilder();
		int count = 0;
		for (String value : values) {
			if (value == null || value.isBlank()) {
				continue;
			}
			if (count >= limit) {
				sb.append(separator).append("...");
				break;
			}
			if (!sb.isEmpty()) {
				sb.append(separator);
			}
			sb.append(value.trim());
			count++;
		}
		return sb.toString();
	}
}
