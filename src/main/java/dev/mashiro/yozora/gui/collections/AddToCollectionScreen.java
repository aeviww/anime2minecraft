package dev.mashiro.yozora.gui.collections;

import dev.mashiro.yozora.collections.CollectionStore;
import dev.mashiro.yozora.gui.PanelScreen;
import dev.mashiro.yozora.render.GuiPainter;
import dev.mashiro.yozora.render.Icons;
import dev.mashiro.yozora.render.Kaomoji;
import dev.mashiro.yozora.render.icon.IconTexture;
import dev.mashiro.yozora.source.AnimeModels;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class AddToCollectionScreen extends PanelScreen {
	private final AnimeModels.Anime anime;
	private final String poster;
	private final Screen parent;
	private final List<String> names = new ArrayList<>();

	private EditBox nameBox;
	private String status = "";

	public AddToCollectionScreen(AnimeModels.Anime anime, String poster, Screen parent) {
		super(Component.literal("в коллекцию: " + anime.displayTitle()));
		this.anime = anime;
		this.poster = poster == null ? "" : poster;
		this.parent = parent;
	}

	private int boxY() {
		return titleBottom() + 4;
	}

	@Override
	protected int listTop() {
		return boxY() + 26;
	}

	@Override
	protected int rowHeight() {
		return 18;
	}

	@Override
	protected void init() {
		refresh();
		int left = listLeft();
		int width = listWidth();

		nameBox = new EditBox(this.font, left, boxY(), width - 84, 20,
				Component.literal("новая коллекция"));
		nameBox.setMaxLength(48);
		nameBox.setHint(Component.literal("создать и добавить сюда"));
		addRenderableWidget(nameBox);

		addRenderableWidget(Button.builder(Component.literal("создать"),
				button -> create()).bounds(left + width - 80, boxY(), 80, 20).build());

		int buttonY = screenH() - footerHeight();
		addRenderableWidget(Button.builder(Component.literal("готово"),
				button -> this.minecraft.gui.setScreen(parent))
				.bounds(left, buttonY, width, 20).build());
	}

	private void refresh() {
		names.clear();
		names.addAll(CollectionStore.names());
	}

	private void create() {
		String name = nameBox == null ? "" : nameBox.getValue().trim();
		if (name.isBlank()) {
			status = Kaomoji.idle() + " введи название";
			return;
		}
		CollectionStore.create(name);
		CollectionStore.add(name, anime, poster);
		nameBox.setValue("");
		refresh();
		status = "добавил в «" + name + "» " + Kaomoji.happy();
	}

	@Override
	protected int rowCount() {
		return names.size();
	}

	@Override
	protected void renderRow(GuiGraphicsExtractor graphics, int index, int x, int y,
							 int width, int height, boolean hovered) {
		String name = names.get(index);
		boolean has = CollectionStore.contains(name, anime);
		graphics.fill(x, y, x + width, y + height - 1,
				hovered ? 0x66FF6699 : (has ? 0x4CFF6699 : 0x40202028));
		int iconY = y + (height - 1 - IconTexture.SIZE) / 2;
		IconTexture.draw(new GuiPainter(graphics), has ? IconTexture.CHECK : IconTexture.PLUS, x + 4, iconY);
		drawWrapped(graphics, name, x + 18, y + 5, width - 70, has ? 0xFFFFD6E7 : 0xFFFFFFFF);
		String count = CollectionStore.entries(name).size() + " шт";
		graphics.text(this.font, count, x + width - this.font.width(count) - 6, y + 5, 0xFFB9B9C6, true);
	}

	@Override
	protected void onRowClicked(int index) {
		if (index < 0 || index >= names.size()) {
			return;
		}
		String name = names.get(index);
		CollectionStore.toggle(name, anime, poster);
		status = (CollectionStore.contains(name, anime)
				? "добавил в «"
				: "убрал из «") + name + "»";
	}

	@Override
	protected String statusLine() {
		return status;
	}

	@Override
	protected String hintLine() {
		return "";
	}
}
