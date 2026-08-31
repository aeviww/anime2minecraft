package dev.mashiro.yozora.render;

public final class Icons {
	public static final String PLAY = "";
	public static final String PAUSE = "";
	public static final String STOP = "";
	public static final String NEXT = "";
	public static final String PREVIOUS = "";
	public static final String FORWARD = "";
	public static final String BACKWARD = "";
	public static final String SKIP = "";
	public static final String VOLUME = "";
	public static final String STAR = "";
	public static final String HEART = "";
	public static final String SPARKLE = "";
	public static final String FLOWER = "";
	public static final String CHECK = "+";
	public static final String CROSS = "x";
	public static final String CLOCK = "";
	public static final String HOURGLASS = "";
	public static final String SEARCH = "";
	public static final String FOLDER = "";
	public static final String ARROW = ">";
	public static final String BACK = "<";
	public static final String DOT = "-";
	public static final String TV = "";
	public static final String CAT = "";

	private static final String[] SPINNER = {".", "..", "...", "...."};

	private Icons() {
	}

	public static String spinner() {
		int index = (int) ((System.currentTimeMillis() / 220L) % SPINNER.length);
		return SPINNER[index];
	}

	public static String pill(String icon, String text) {
		if (text == null || text.isBlank()) {
			return "";
		}
		if (icon == null || icon.isBlank()) {
			return text;
		}
		return icon + " " + text;
	}
}
