package dev.mashiro.yozora.gui;

import dev.mashiro.yozora.render.Kaomoji;
import dev.mashiro.yozora.render.PlayerOverlay;
import dev.mashiro.yozora.stats.WatchStats;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class StatsScreen extends PanelScreen {
	private static final int BACK = 0;
	private static final int RESET = 1;
	private static final int COPY = 2;

	private final Screen parent;
	private final List<Line> lines = new ArrayList<>();
	private String notice = "";

	public StatsScreen(Screen parent) {
		super(Component.literal("\u0441\u0442\u0430\u0442\u0438\u0441\u0442\u0438\u043a\u0430 \u043f\u0440\u043e\u0441\u043c\u043e\u0442\u0440\u043e\u0432"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		super.init();
		rebuild();
	}

	private void rebuild() {
		lines.clear();
		lines.add(new Line("\u041d\u0430\u0437\u0430\u0434", "", true));
		lines.add(new Line("\u0421\u0431\u0440\u043e\u0441\u0438\u0442\u044c \u0441\u0442\u0430\u0442\u0438\u0441\u0442\u0438\u043a\u0443", "", true));
		lines.add(new Line("\u0421\u043a\u043e\u043f\u0438\u0440\u043e\u0432\u0430\u0442\u044c \u043e\u0442\u0447\u0451\u0442", "", true));
		section("\u0432\u0441\u0435\u0433\u043e");
		for (String value : WatchStats.summary()) {
			lines.add(new Line(value, "", false));
		}
		List<String> providers = WatchStats.providerLines();
		if (!providers.isEmpty()) {
			section("\u043f\u043e \u0438\u0441\u0442\u043e\u0447\u043d\u0438\u043a\u0430\u043c");
			for (String value : providers) {
				lines.add(new Line(value, "", false));
			}
		}
		List<String> titles = WatchStats.titleLines(15);
		if (!titles.isEmpty()) {
			section("\u0442\u043e\u043f \u0442\u0430\u0439\u0442\u043b\u043e\u0432");
			for (String value : titles) {
				lines.add(new Line(value, "", false));
			}
		}
		scroll = 0;
	}

	private void section(String name) {
		lines.add(new Line("-- " + name + " --", "", false));
	}

	@Override
	protected int rowCount() {
		return lines.size();
	}

	@Override
	protected int rowHeight() {
		return 16;
	}

	@Override
	protected void renderRow(GuiGraphicsExtractor graphics, int index, int x, int y,
							 int width, int height, boolean hovered) {
		if (index < 0 || index >= lines.size()) {
			return;
		}
		Line line = lines.get(index);
		if (line.action() && hovered) {
			graphics.fill(x, y, x + width, y + height, 0x60FF6699);
		} else if (line.action()) {
			graphics.fill(x, y, x + width, y + height, 0x40202028);
		}
		int color = line.action() ? 0xFFFFFFFF : (line.text().startsWith("--") ? 0xFFFF6699 : 0xFFD8D8E4);
		drawWrapped(graphics, line.text(), x + 4, y + 4, width - 8, color);
	}

	@Override
	protected void onRowClicked(int index) {
		if (index == BACK) {
			goBack();
			return;
		}
		if (index == RESET) {
			WatchStats.reset();
			notice = "\u0441\u0442\u0430\u0442\u0438\u0441\u0442\u0438\u043a\u0430 \u043e\u0431\u043d\u0443\u043b\u0435\u043d\u0430";
			rebuild();
			return;
		}
		if (index == COPY) {
			if (this.minecraft != null && this.minecraft.keyboardHandler != null) {
				this.minecraft.keyboardHandler.setClipboard(WatchStats.report());
				notice = "\u043e\u0442\u0447\u0451\u0442 \u0432 \u0431\u0443\u0444\u0435\u0440\u0435 \u043e\u0431\u043c\u0435\u043d\u0430";
			}
		}
	}

	private void goBack() {
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(parent);
		}
	}

	@Override
	protected String statusLine() {
		if (!notice.isBlank()) {
			return Kaomoji.good(notice);
		}
		String short_ = WatchStats.shortLine();
		if (short_.isBlank()) {
			return Kaomoji.calm("\u043f\u043e\u043a\u0430 \u043d\u0438\u0447\u0435\u0433\u043e \u043d\u0435 \u0441\u043c\u043e\u0442\u0440\u0435\u043b\u0438");
		}
		return Kaomoji.happy() + " " + short_;
	}

	@Override
	protected String hintLine() {
		return "esc - назад, r - сброс, c - скопировать";
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == 256) {
			goBack();
			return true;
		}
		if (key == 82) {
			onRowClicked(RESET);
			return true;
		}
		if (key == 67) {
			onRowClicked(COPY);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	protected int titleY() {
		return 8;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		String mood = Kaomoji.idle();
		int x = listLeft() + listWidth() - this.font.width(mood);
		graphics.text(this.font, mood, x, titleY() + Kaomoji.bounce(1), PlayerOverlay.DIM, true);
	}

	private record Line(String text, String value, boolean action) {
	}
}
