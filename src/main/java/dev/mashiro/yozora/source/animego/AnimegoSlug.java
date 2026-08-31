package dev.mashiro.yozora.source.animego;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AnimegoSlug {
	private static final Pattern TAIL = Pattern.compile("-(\\d+)(?:[/?#].*)?$");
	private static final Pattern DIGITS = Pattern.compile("(\\d{2,})");

	private AnimegoSlug() {
	}

	public static String numericId(String value) {
		if (value == null || value.isBlank()) {
			return "";
		}
		String clean = value.trim();
		Matcher tail = TAIL.matcher(clean);
		if (tail.find()) {
			return tail.group(1);
		}
		Matcher digits = DIGITS.matcher(clean);
		String last = "";
		while (digits.find()) {
			last = digits.group(1);
		}
		return last;
	}
}
