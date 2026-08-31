package dev.mashiro.yozora.render;

public final class Kaomoji {
	private static final String[][] IDLE = {
			{"(-_-)", "(-_-)", "(o_o)", "(-_-)"},
			{"(=^.^=)", "(=^.^=)", "(=^-^=)", "(=^.^=)"},
			{"(~_~)", "(~o~)", "(~_~)", "(~-~)"}
	};

	private static final String[][] LOADING = {
			{"(>_<)", "(>o<)", "(>_<)", "(>-<)"},
			{"(@_@)", "(@o@)", "(@_@)", "(@-@)"},
			{"(*_*)", "(*o*)", "(*_*)", "(*-*)"},
			{"(._.)\u30ce", "(._.)\u30fe", "(._.)\u30ce", "(._.)\uff89"},
			{"\u0295•\u1d25•\u0294", "\u0295•\u1d25•\u0294\u0669", "\u0295•\u1d25•\u0294", "\u0666\u0295•\u1d25•\u0294"}
	};

	private static final String[][] ERROR = {
			{"(x_x)", "(X_X)", "(x_x)", "(+_+)"},
			{"(T_T)", "(T~T)", "(T_T)", "(;_;)"},
			{"(o_O)", "(O_o)", "(o_O)", "(0_0)"}
	};

	private static final String[][] HAPPY = {
			{"(^_^)", "(^o^)", "(^_^)", "(^w^)"},
			{"(n_n)", "(n_n)", "(^-^)", "(n_n)"},
			{"(*w*)", "(*w*)", "(*o*)", "(*w*)"}
	};

	private static final String[] SPINNER = {"|", "/", "-", "\\"};

	private static final long POSE_MS = 6000L;
	private static final long FRAME_MS = 260L;

	private Kaomoji() {
	}

	public static String idle() {
		return animate(IDLE);
	}

	public static String loading() {
		return animate(LOADING);
	}

	public static String error() {
		return animate(ERROR);
	}

	public static String happy() {
		return animate(HAPPY);
	}

	public static String spinner() {
		int step = (int) ((System.currentTimeMillis() / 140L) % SPINNER.length);
		return SPINNER[step];
	}

	public static String dots() {
		int step = (int) ((System.currentTimeMillis() / 400L) % 4L);
		return ".".repeat(step);
	}

	public static String decorate(String text) {
		if (text == null || text.isBlank()) {
			return text == null ? "" : text;
		}
		String trimmed = text.strip();
		if (!trimmed.endsWith("...")) {
			return text;
		}
		String body = trimmed.substring(0, trimmed.length() - 3);
		return loading() + " " + body + dots();
	}

	public static int bounce(int amplitude) {
		double phase = (System.currentTimeMillis() % 1400L) / 1400.0 * Math.PI * 2.0;
		return (int) Math.round(Math.sin(phase) * amplitude);
	}

	private static String animate(String[][] pool) {
		long now = System.currentTimeMillis();
		String[] pose = pool[(int) ((now / POSE_MS) % pool.length)];
		return pose[(int) ((now / FRAME_MS) % pose.length)];
	}

	private static final String[][] SEARCH = {
			{"(๑•́ᴗ•̀๑)", "(๑•̀ᴗ•́๑)", "(๑•́ᴗ•̀๑)", "(๑•̀ᴥ•́๑)"},
			{"(•_•)", "(•_•)?", "(◔_◔)", "(◔_◔)?"}
	};

	private static final String[][] SLEEPY = {
			{"(-.-)zzZ", "(-.-)zZ", "(-.-)z", "(-.-)"},
			{"(_ _)..zzZ", "(_ _)..zZ", "(_ _)..z", "(_ _).."}
	};

	private static final String[][] CELEBRATE = {
			{"\\(^o^)/", "\\(^o^)／", "＼(^o^)/", "\\(^o^)/"},
			{"(≧▽≦)", "(≧△≦)", "(≧▽≦)", "(≧◇≦)"}
	};

	private static final String[] WAVE = {"ヾ", "ノ", "ﾉ", "ノ"};

	public static String search() {
		return animate(SEARCH);
	}

	public static String sleepy() {
		return animate(SLEEPY);
	}

	public static String celebrate() {
		return animate(CELEBRATE);
	}

	public static String wave() {
		int step = (int) ((System.currentTimeMillis() / 200L) % WAVE.length);
		return WAVE[step];
	}

	public static String bar(int width) {
		if (width <= 1) {
			return spinner();
		}
		int head = (int) ((System.currentTimeMillis() / 120L) % width);
		StringBuilder line = new StringBuilder();
		for (int i = 0; i < width; i++) {
			line.append(i == head ? '=' : '-');
		}
		return "[" + line + "]";
	}

	public static String working(String text) {
		String body = text == null ? "" : text.strip();
		return loading() + " " + body + dots();
	}

	public static String sad(String text) {
		String body = text == null ? "" : text.strip();
		return error() + " " + body;
	}

	public static String good(String text) {
		String body = text == null ? "" : text.strip();
		return happy() + " " + body;
	}

	public static String calm(String text) {
		String body = text == null ? "" : text.strip();
		return idle() + " " + body;
	}
}
