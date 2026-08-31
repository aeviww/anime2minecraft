package dev.mashiro.yozora.gui;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.render.PlayerOverlay;
import dev.mashiro.yozora.render.GuiPainter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public abstract class PanelScreen extends Screen {
	protected static final int LINE = 11;
	protected static final int TEXT_LINE = 9;

	protected int scroll;

	private final Map<Integer, Integer> measuredRows = new HashMap<>();
	private int measureTop = -1;
	private int measureBottom = -1;

	private boolean draggingOverlay;
	private boolean resizingOverlay;
	private double grabOffsetX;
	private double grabOffsetY;

	protected PanelScreen(Component title) {
		super(title);
	}

	protected int screenW() {
		Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
		int value = 0;
		if (client != null && client.getWindow() != null) {
			value = client.getWindow().getGuiScaledWidth();
		}
		if (value <= 0) {
			value = this.width;
		}
		return Math.max(200, value);
	}

	protected int screenH() {
		Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
		int value = 0;
		if (client != null && client.getWindow() != null) {
			value = client.getWindow().getGuiScaledHeight();
		}
		if (value <= 0) {
			value = this.height;
		}
		return Math.max(120, value);
	}

	protected int listWidth() {
		return Math.max(160, Math.min(420, screenW() - 40));
	}

	protected int listLeft() {
		return (screenW() - listWidth()) / 2;
	}

	protected int titleY() {
		return 8;
	}

	protected int titleHeight() {
		return Math.max(LINE, textHeight(this.title.getString(), listWidth()));
	}

	protected int titleBottom() {
		return titleY() + titleHeight();
	}

	protected int footerHeight() {
		return 30;
	}

	protected int statusHeight() {
		String status = statusLine();
		if (status == null || status.isBlank()) {
			return LINE;
		}
		return Math.max(LINE, textHeight(status, listWidth()));
	}

	protected int hintHeight() {
		if (!hasHint()) {
			return 0;
		}
		return Math.max(LINE, textHeight(hintLine(), listWidth()));
	}

	protected int statusY() {
		return screenH() - footerHeight() - statusHeight() - 2;
	}

	protected int hintY() {
		return statusY() - hintHeight();
	}

	protected int listTop() {
		return titleBottom() + 6;
	}

	protected int listBottom() {
		int bottom = (hasHint() ? hintY() : statusY()) - 5;
		return Math.max(listTop() + rowHeight(), bottom);
	}

	protected int rowHeight() {
		return 22;
	}

	protected int rowPadding() {
		return 5;
	}

	protected int rowHeight(int index) {
		Integer measured = measuredRows.get(index);
		int base = rowHeight();
		if (measured == null) {
			return base;
		}
		return Math.max(base, measured);
	}

	protected void resetRowHeights() {
		measuredRows.clear();
	}

	protected abstract int rowCount();

	protected abstract void renderRow(GuiGraphicsExtractor graphics, int index, int x, int y,
									  int width, int height, boolean hovered);

	protected void onRowClicked(int index) {
	}

	protected String statusLine() {
		return "";
	}

	protected String hintLine() {
		return "";
	}

	private boolean hasHint() {
		String hint = hintLine();
		return hint != null && !hint.isBlank() && screenH() >= 180;
	}

	protected int visibleRows() {
		int top = listTop();
		int bottom = listBottom();
		int rows = rowCount();
		int count = 0;
		int y = top;
		for (int index = Math.max(0, scroll); index < rows; index++) {
			int height = rowHeight(index);
			if (y + height > bottom) {
				break;
			}
			y += height;
			count++;
		}
		return Math.max(1, count);
	}

	protected int maxScroll() {
		int available = listBottom() - listTop();
		int used = 0;
		int index = rowCount() - 1;
		while (index >= 0) {
			int height = rowHeight(index);
			if (used + height > available) {
				break;
			}
			used += height;
			index--;
		}
		return Math.max(0, index + 1);
	}

	protected int rowAt(double mouseY) {
		if (mouseY < listTop() || mouseY >= listBottom()) {
			return -1;
		}
		int y = listTop();
		int bottom = listBottom();
		int rows = rowCount();
		for (int index = Math.max(0, scroll); index < rows; index++) {
			int height = rowHeight(index);
			if (y + height > bottom) {
				break;
			}
			if (mouseY >= y && mouseY < y + height) {
				return index;
			}
			y += height;
		}
		return -1;
	}

	protected List<String> wrapText(String text, int maxWidth) {
		List<String> lines = new ArrayList<>();
		if (text == null || text.isEmpty()) {
			return lines;
		}
		if (maxWidth <= 8) {
			lines.add(text);
			return lines;
		}
		for (String paragraph : text.replace("\r", "").split("\n", -1)) {
			if (paragraph.isEmpty()) {
				lines.add("");
				continue;
			}
			StringBuilder line = new StringBuilder();
			for (String word : paragraph.split(" ")) {
				if (word.isEmpty()) {
					continue;
				}
				String candidate = line.isEmpty() ? word : line + " " + word;
				if (this.font.width(candidate) <= maxWidth) {
					line.setLength(0);
					line.append(candidate);
					continue;
				}
				if (!line.isEmpty()) {
					lines.add(line.toString());
					line.setLength(0);
				}
				String rest = word;
				while (this.font.width(rest) > maxWidth) {
					String head = this.font.plainSubstrByWidth(rest, maxWidth);
					if (head.isEmpty()) {
						break;
					}
					lines.add(head);
					rest = rest.substring(head.length());
				}
				line.append(rest);
			}
			if (!line.isEmpty()) {
				lines.add(line.toString());
			}
		}
		if (lines.isEmpty()) {
			lines.add(text);
		}
		return lines;
	}

	protected int textHeight(String text, int maxWidth) {
		if (text == null || text.isBlank()) {
			return 0;
		}
		return Math.max(1, wrapText(text, maxWidth).size()) * TEXT_LINE;
	}

	protected int drawWrapped(GuiGraphicsExtractor graphics, String text, int x, int y,
							  int maxWidth, int color) {
		return drawWrapped(graphics, text, x, y, maxWidth, color, false);
	}

	protected int drawWrappedRight(GuiGraphicsExtractor graphics, String text, int rightX, int y,
								   int maxWidth, int color) {
		return drawWrapped(graphics, text, rightX, y, maxWidth, color, true);
	}

	private int drawWrapped(GuiGraphicsExtractor graphics, String text, int x, int y,
							int maxWidth, int color, boolean alignRight) {
		if (text == null || text.isBlank()) {
			return y;
		}
		int lineY = y;
		for (String line : wrapText(text, maxWidth)) {
			int drawX = alignRight ? x - this.font.width(line) : x;
			graphics.text(this.font, line, drawX, lineY, color, true);
			lineY += TEXT_LINE;
		}
		measure(lineY);
		return lineY;
	}

	protected void measure(int bottom) {
		if (measureTop >= 0 && bottom > measureBottom) {
			measureBottom = bottom;
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);

		int x = listLeft();
		int width = listWidth();
		int top = listTop();
		int bottom = listBottom();

		drawWrapped(graphics, this.title.getString(), x, titleY(), width, 0xFFFFFFFF);

		int y = top;
		int rows = rowCount();
		scroll = Math.clamp(scroll, 0, maxScroll());

		graphics.fill(x - 2, top - 2, x + width + 2, bottom + 2, 0x50000000);

		for (int index = scroll; index < rows; index++) {
			int height = rowHeight(index);
			if (y + height > bottom) {
				break;
			}
			boolean hovered = mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY < y + height;
			measureTop = y;
			measureBottom = y;
			renderRow(graphics, index, x, y, width, height, hovered);
			int content = measureBottom - measureTop;
			measureTop = -1;
			if (content > 0) {
				measuredRows.put(index, content + rowPadding());
			} else {
				measuredRows.remove(index);
			}
			y += height;
		}

		if (maxScroll() > 0) {
			int trackHeight = bottom - top;
			int thumbHeight = Math.max(16, trackHeight * visibleRows() / Math.max(1, rowCount()));
			int thumbY = top + (trackHeight - thumbHeight) * scroll / maxScroll();
			graphics.fill(x + width + 3, top, x + width + 7, bottom, 0x40FFFFFF);
			graphics.fill(x + width + 3, thumbY, x + width + 7, thumbY + thumbHeight, 0xFFFF6699);
		}

		if (hasHint()) {
			drawWrapped(graphics, hintLine(), x, hintY(), width, PlayerOverlay.DIM);
		}

		String status = statusLine();
		if (status != null && !status.isBlank()) {
			drawWrapped(graphics, status, x, statusY(), width, 0xFFB9B9C6);
		}

		if (showOverlayHere() && ConfigManager.get().overlayVisible
				&& YozoraClient.playerManager().isActive()) {
			YozoraClient.playerManager().tickRender();
			PlayerOverlay.renderHud(new GuiPainter(graphics), screenW(), screenH());
		}
	}

	protected boolean showOverlayHere() {
		return !ConfigManager.get().hidePlayerInMenus;
	}

	private boolean overlayLive() {
		return showOverlayHere() && ConfigManager.get().overlayVisible
				&& YozoraClient.playerManager().isActive();
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		double mouseX = event.x();
		double mouseY = event.y();
		dev.mashiro.yozora.config.YozoraConfig cfg = ConfigManager.get();
		if (resizingOverlay) {
			int[] rect = PlayerOverlay.bounds(screenW(), screenH());
			double newWidth = Math.max(PlayerOverlay.MIN_WIDTH, mouseX - rect[0]);
			cfg.overlayWidth = Math.clamp((float) (newWidth / screenW()), 0.12f, 1.0f);
			return true;
		}
		if (draggingOverlay) {
			cfg.overlayX = Math.clamp((float) ((mouseX - grabOffsetX) / screenW()), 0f, 1f);
			cfg.overlayY = Math.clamp((float) ((mouseY - grabOffsetY) / screenH()), 0f, 1f);
			return true;
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (draggingOverlay || resizingOverlay) {
			draggingOverlay = false;
			resizingOverlay = false;
			ConfigManager.save();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mouseX = event.x();
		double mouseY = event.y();

		if (event.button() == 0) {
			int x = listLeft();
			int width = listWidth();
			if (mouseX >= x && mouseX <= x + width) {
				int index = rowAt(mouseY);
				if (index >= 0 && index < rowCount()) {
					onRowClicked(index);
					return true;
				}
			}
		}
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		if (event.button() == 0 && overlayLive()) {
			int[] rect = PlayerOverlay.bounds(screenW(), screenH());
			if (PlayerOverlay.inResizeHandle(mouseX, mouseY, rect)) {
				resizingOverlay = true;
				return true;
			}
			if (PlayerOverlay.inside(mouseX, mouseY, rect)) {
				draggingOverlay = true;
				grabOffsetX = mouseX - rect[0];
				grabOffsetY = mouseY - rect[1];
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (maxScroll() > 0) {
			scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
