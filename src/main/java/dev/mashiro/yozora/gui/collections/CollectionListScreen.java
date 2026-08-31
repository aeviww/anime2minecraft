package dev.mashiro.yozora.gui.collections;

import dev.mashiro.yozora.collections.CollectionEntry;
import dev.mashiro.yozora.collections.CollectionStore;
import dev.mashiro.yozora.gui.PanelScreen;
import dev.mashiro.yozora.gui.detail.AnimeDetailScreen;
import dev.mashiro.yozora.render.Icons;
import dev.mashiro.yozora.render.Kaomoji;
import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.Sources;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class CollectionListScreen extends PanelScreen {
	private final String name;
	private final Screen parent;
	private final List<CollectionEntry> entries = new ArrayList<>();

	private String status = "";

	public CollectionListScreen(String name, Screen parent) {
		super(Component.literal(name));
		this.name = name;
		this.parent = parent;
	}

	@Override
	protected void init() {
		refresh();
		int left = listLeft();
		int width = listWidth();
		int buttonY = screenH() - footerHeight();
		addRenderableWidget(Button.builder(Component.literal(Icons.BACK + " назад"),
				button -> this.minecraft.gui.setScreen(parent))
				.bounds(left, buttonY, width, 20).build());
	}

	private void refresh() {
		entries.clear();
		entries.addAll(CollectionStore.entries(name));
		status = entries.isEmpty()
				? Kaomoji.idle() + " пусто. добавь тайтл со страницы аниме"
				: "в списке: " + entries.size();
	}

	@Override
	protected int rowCount() {
		return entries.size();
	}

	@Override
	protected void renderRow(GuiGraphicsExtractor graphics, int index, int x, int y,
							 int width, int height, boolean hovered) {
		CollectionEntry entry = entries.get(index);
		graphics.fill(x, y, x + width, y + height - 1, hovered ? 0x66FF6699 : 0x40202028);
		int metaY = drawWrapped(graphics, Icons.ARROW + " " + entry.title, x + 4, y + 3, width - 8,
				0xFFFFFFFF);
		String meta = entry.provider + (entry.year.isBlank() ? "" : "  " + Icons.DOT + "  " + entry.year);
		drawWrapped(graphics, meta, x + 4, metaY + 1, width - 8, 0xFFB9B9C6);
	}

	@Override
	protected void onRowClicked(int index) {
		if (index < 0 || index >= entries.size()) {
			return;
		}
		AnimeModels.Anime anime = entries.get(index).toAnime();
		this.minecraft.gui.setScreen(new AnimeDetailScreen(Sources.byId(anime.provider), anime, this));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 1) {
			int x = listLeft();
			int width = listWidth();
			if (event.x() >= x && event.x() <= x + width
					&& event.y() >= listTop() && event.y() < listBottom()) {
				int index = rowAt(event.y());
				if (index >= 0 && index < entries.size()) {
					CollectionStore.remove(name, entries.get(index).toAnime());
					refresh();
					status = Icons.CHECK + " убрал из списка";
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	protected String statusLine() {
		return Kaomoji.decorate(status);
	}

	@Override
	protected String hintLine() {
		return "";
	}
}
