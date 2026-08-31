package dev.mashiro.yozora.gui.collections;

import dev.mashiro.yozora.collections.CollectionStore;
import dev.mashiro.yozora.gui.PanelScreen;
import dev.mashiro.yozora.render.Icons;
import dev.mashiro.yozora.render.Kaomoji;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class CollectionsScreen extends PanelScreen {
	private final Screen parent;
	private final List<String> names = new ArrayList<>();

	private EditBox nameBox;
	private String status = "";

	public CollectionsScreen(Screen parent) {
		super(Component.literal("коллекции"));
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
	protected void init() {
		refresh();
		int left = listLeft();
		int width = listWidth();

		nameBox = new EditBox(this.font, left, boxY(), width - 84, 20,
				Component.literal("новая коллекция"));
		nameBox.setMaxLength(48);
		nameBox.setHint(Component.literal("название коллекции"));
		addRenderableWidget(nameBox);

		addRenderableWidget(Button.builder(Component.literal("создать"),
				button -> create()).bounds(left + width - 80, boxY(), 80, 20).build());

		int buttonY = screenH() - footerHeight();
		addRenderableWidget(Button.builder(Component.literal(Icons.BACK + " назад"),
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
		if (CollectionStore.create(name)) {
			status = Icons.CHECK + " создал «" + name + "» " + Kaomoji.happy();
			nameBox.setValue("");
			refresh();
		} else {
			status = Icons.CROSS + " такая коллекция уже есть";
		}
	}

	@Override
	protected int rowCount() {
		return names.size();
	}

	@Override
	protected void renderRow(GuiGraphicsExtractor graphics, int index, int x, int y,
							 int width, int height, boolean hovered) {
		String name = names.get(index);
		int count = CollectionStore.entries(name).size();
		graphics.fill(x, y, x + width, y + height - 1, hovered ? 0x66FF6699 : 0x40202028);
		String icon = CollectionStore.isDefault(name) ? "" : "";
		drawWrapped(graphics, icon + " " + name, x + 4, y + 4, width - 60, 0xFFFFFFFF);
		String hint = count + " тайтлов";
		graphics.text(this.font, hint, x + width - this.font.width(hint) - 6, y + 4, 0xFFB9B9C6, true);
		if (!CollectionStore.isDefault(name)) {
			graphics.text(this.font, Icons.CROSS, x + width - this.font.width(hint) - 18, y + 4, 0xFFFF7B7B, true);
		}
	}

	@Override
	protected void onRowClicked(int index) {
		if (index < 0 || index >= names.size()) {
			return;
		}
		this.minecraft.gui.setScreen(new CollectionListScreen(names.get(index), this));
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 1) {
			int index = rowAt(event.x(), event.y());
			if (index >= 0 && index < names.size()) {
				String name = names.get(index);
				if (CollectionStore.isDefault(name)) {
					status = Icons.CROSS + " базовые списки не удаляются";
				} else {
					CollectionStore.delete(name);
					refresh();
					status = Icons.CHECK + " удалил «" + name + "»";
				}
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	private int rowAt(double mouseX, double mouseY) {
		int x = listLeft();
		int width = listWidth();
		if (mouseX < x || mouseX > x + width || mouseY < listTop() || mouseY >= listBottom()) {
			return -1;
		}
		return rowAt(mouseY);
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
