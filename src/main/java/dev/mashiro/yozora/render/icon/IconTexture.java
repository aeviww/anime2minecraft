package dev.mashiro.yozora.render.icon;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.render.Painter;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

public final class IconTexture {
	public static final String PLAY = "play";
	public static final String PAUSE = "pause";
	public static final String STOP = "stop";
	public static final String NEXT = "next";
	public static final String PREV = "prev";
	public static final String FORWARD = "forward";
	public static final String BACKWARD = "backward";
	public static final String SKIP = "skip";
	public static final String VOLUME = "volume";
	public static final String MUTE = "mute";
	public static final String STAR = "star";
	public static final String HEART = "heart";
	public static final String SPARKLE = "sparkle";
	public static final String CHECK = "check";
	public static final String CROSS = "cross";
	public static final String CLOCK = "clock";
	public static final String SEARCH = "search";
	public static final String FOLDER = "folder";
	public static final String LIST = "list";
	public static final String ARROW = "arrow";
	public static final String BACK = "back";
	public static final String UP = "up";
	public static final String DOWN = "down";
	public static final String GEAR = "gear";
	public static final String TV = "tv";
	public static final String DOT = "dot";
	public static final String PLUS = "plus";
	public static final String TRASH = "trash";
	public static final String REFRESH = "refresh";
	public static final String EXPAND = "expand";
	public static final String COLLAPSE = "collapse";
	public static final String EYE = "eye";
	public static final String MOVE = "move";
	public static final String CHAT = "chat";

	public static final int SIZE = 10;
	public static final int SMALL = 8;
	public static final int LARGE = 12;

	private static final Map<String, Identifier> CACHE = new HashMap<>();

	private IconTexture() {
	}

	public static Identifier of(String name) {
		return CACHE.computeIfAbsent(name, key -> Identifier.fromNamespaceAndPath(
				YozoraClient.MOD_ID, "textures/gui/icons/" + key + ".png"));
	}

	public static void draw(Painter painter, String name, int x, int y) {
		draw(painter, name, x, y, SIZE);
	}

	public static void draw(Painter painter, String name, int x, int y, int size) {
		if (painter == null || name == null) {
			return;
		}
		painter.image(of(name), x, y, size, size, 16, 16);
	}
}
