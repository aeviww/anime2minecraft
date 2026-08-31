package dev.mashiro.yozora.gui;

import dev.mashiro.yozora.render.Kaomoji;
import dev.mashiro.yozora.render.PlayerOverlay;
import dev.mashiro.yozora.source.SourceNotice;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class SourceNoticeScreen extends PanelScreen {
	private final String sourceId;
	private final Screen parent;
	private final List<String> body = new ArrayList<>();

	public SourceNoticeScreen(String sourceId, Screen parent) {
		super(Component.literal(SourceNotice.title(sourceId)));
		this.sourceId = sourceId;
		this.parent = parent;
		this.body.addAll(SourceNotice.lines(sourceId));
	}

	@Override
	protected int rowCount() {
		return body.size() + 2;
	}

	@Override
	protected int rowHeight() {
		return 18;
	}

	@Override
	protected void renderRow(GuiGraphicsExtractor graphics, int index, int x, int y,
							 int width, int height, boolean hovered) {
		boolean action = index >= body.size();
		String text;
		if (!action) {
			text = body.get(index);
		} else if (index == body.size()) {
			text = "\u041f\u043e\u043d\u044f\u0442\u043d\u043e, \u043f\u0440\u043e\u0434\u043e\u043b\u0436\u0438\u0442\u044c";
		} else {
			text = "\u0411\u043e\u043b\u044c\u0448\u0435 \u043d\u0435 \u043f\u043e\u043a\u0430\u0437\u044b\u0432\u0430\u0442\u044c";
		}
		if (action) {
			graphics.fill(x, y, x + width, y + height, hovered ? 0x60FF6699 : 0x40202028);
		}
		int color = action ? 0xFFFFFFFF : 0xFFD8D8E4;
		drawWrapped(graphics, action ? text : "\u00b7 " + text, x + 4, y + 4, width - 8, color);
	}

	@Override
	protected void onRowClicked(int index) {
		if (index == body.size()) {
			SourceNotice.markShown(sourceId);
			close();
			return;
		}
		if (index == body.size() + 1) {
			SourceNotice.disable(sourceId);
			close();
		}
	}

	private void close() {
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(parent);
		}
	}

	@Override
	protected String statusLine() {
		return Kaomoji.sad("\u0431\u0435\u0437 \u0432\u043f\u043d \u0437\u0430\u043f\u0440\u043e\u0441\u044b \u043a animego \u043f\u0440\u043e\u0441\u0442\u043e \u043d\u0435 \u0434\u043e\u0439\u0434\u0443\u0442");
	}

	@Override
	protected String hintLine() {
		return "enter / esc - \u043f\u0440\u043e\u0434\u043e\u043b\u0436\u0438\u0442\u044c, n - \u0431\u043e\u043b\u044c\u0448\u0435 \u043d\u0435 \u043f\u043e\u043a\u0430\u0437\u044b\u0432\u0430\u0442\u044c";
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == 256 || key == 257 || key == 335) {
			onRowClicked(body.size());
			return true;
		}
		if (key == 78) {
			onRowClicked(body.size() + 1);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		String mood = Kaomoji.error();
		int x = listLeft() + listWidth() - this.font.width(mood);
		graphics.text(this.font, mood, x, titleY() + Kaomoji.bounce(1), PlayerOverlay.DIM, true);
	}
}
