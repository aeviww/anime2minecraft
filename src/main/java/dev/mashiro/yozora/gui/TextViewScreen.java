package dev.mashiro.yozora.gui;

import dev.mashiro.yozora.render.GuiPainter;
import dev.mashiro.yozora.render.Kaomoji;
import dev.mashiro.yozora.render.Shapes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class TextViewScreen extends PanelScreen {
	private final Screen parent;
	private final String body;
	private final List<String> lines = new ArrayList<>();
	private String notice = "";

	public TextViewScreen(Screen parent, String title, String body) {
		super(Component.literal(title == null || title.isBlank() ? "\u0442\u0435\u043a\u0441\u0442" : title));
		this.parent = parent;
		this.body = body == null ? "" : body;
	}

	@Override
	protected void init() {
		super.init();
		rebuild();
	}

	private void rebuild() {
		lines.clear();
		int width = listWidth() - 16;
		for (String paragraph : body.replace("\r", "").split("\n")) {
			if (paragraph.isBlank()) {
				lines.add("");
				continue;
			}
			lines.addAll(wrap(paragraph.trim(), width));
		}
		if (lines.isEmpty()) {
			lines.add("\u043f\u0443\u0441\u0442\u043e");
		}
		scroll = 0;
	}

	private List<String> wrap(String text, int width) {
		List<String> result = new ArrayList<>();
		if (width <= 20) {
			result.add(text);
			return result;
		}
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (word.isEmpty()) {
				continue;
			}
			String candidate = line.isEmpty() ? word : line + " " + word;
			if (this.font.width(candidate) <= width) {
				line.setLength(0);
				line.append(candidate);
				continue;
			}
			if (!line.isEmpty()) {
				result.add(line.toString());
				line.setLength(0);
			}
			String rest = word;
			while (this.font.width(rest) > width) {
				String head = this.font.plainSubstrByWidth(rest, width);
				if (head.isEmpty()) {
					break;
				}
				result.add(head);
				rest = rest.substring(head.length());
			}
			line.append(rest);
		}
		if (!line.isEmpty()) {
			result.add(line.toString());
		}
		return result;
	}

	@Override
	protected int rowCount() {
		return lines.size();
	}

	@Override
	protected int rowHeight() {
		return 12;
	}

	@Override
	protected void renderRow(GuiGraphicsExtractor graphics, int index, int x, int y,
							 int width, int height, boolean hovered) {
		if (index < 0 || index >= lines.size()) {
			return;
		}
		if (hovered) {
			GuiPainter painter = new GuiPainter(graphics);
			Shapes.roundRect(painter, x, y, x + width, y + height - 1, 2, 0x33FF6699);
		}
		graphics.text(this.font, lines.get(index), x + 6, y + 1, 0xFFE7E7EE, true);
	}

	@Override
	protected void onRowClicked(int index) {
		copyAll();
	}

	private void copyAll() {
		if (this.minecraft == null || this.minecraft.keyboardHandler == null) {
			return;
		}
		this.minecraft.keyboardHandler.setClipboard(body);
		notice = Kaomoji.good("\u0441\u043a\u043e\u043f\u0438\u0440\u043e\u0432\u0430\u043d\u043e \u0432 \u0431\u0443\u0444\u0435\u0440");
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 67) {
			copyAll();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	protected String statusLine() {
		return notice;
	}

	@Override
	protected String hintLine() {
		return "esc - \u043d\u0430\u0437\u0430\u0434, c \u0438\u043b\u0438 \u043a\u043b\u0438\u043a - \u0441\u043a\u043e\u043f\u0438\u0440\u043e\u0432\u0430\u0442\u044c \u0442\u0435\u043a\u0441\u0442";
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(parent);
		}
	}
}
