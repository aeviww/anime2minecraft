package dev.mashiro.yozora.gui;

import dev.mashiro.yozora.render.Kaomoji;
import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.YozoraConfig;
import dev.mashiro.yozora.gui.collections.CollectionsScreen;
import dev.mashiro.yozora.gui.detail.AnimeDetailScreen;
import dev.mashiro.yozora.render.Icons;
import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.AnimeSource;
import dev.mashiro.yozora.source.SourceNotice;
import dev.mashiro.yozora.source.Sources;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class MainPanelScreen extends PanelScreen {
	private EditBox searchBox;
	private Button sourceButton;

	private final List<AnimeModels.Anime> results = new ArrayList<>();
	private String status = "";
	private boolean searching;
	private long requestTicket;

	public MainPanelScreen() {
		super(Component.translatable("aniyume.gui.panel_title"));
	}

	private int searchY() {
		return titleBottom() + 4;
	}

	@Override
	protected int listTop() {
		return searchY() + 26;
	}

	@Override
	protected void init() {
		int left = listLeft();
		int width = listWidth();

		searchBox = new EditBox(this.font, left, searchY(), width - 74, 20,
				Component.translatable("aniyume.gui.search"));
		searchBox.setMaxLength(120);
		searchBox.setHint(Component.translatable("aniyume.gui.search_hint"));
		addRenderableWidget(searchBox);
		setInitialFocus(searchBox);

		addRenderableWidget(Button.builder(Component.translatable("aniyume.gui.find"),
				button -> startSearch()).bounds(left + width - 70, searchY(), 70, 20).build());

		int buttonY = screenH() - footerHeight();
		int buttonWidth = (width - 16) / 5;
		sourceButton = Button.builder(sourceLabel(), button -> cycleSource())
				.bounds(left, buttonY, buttonWidth, 20).build();
		addRenderableWidget(sourceButton);
		addRenderableWidget(Button.builder(Component.translatable("aniyume.gui.catalog"),
				button -> openCatalog())
				.bounds(left + buttonWidth + 4, buttonY, buttonWidth, 20).build());
		addRenderableWidget(Button.builder(Component.literal("коллекции"),
				button -> this.minecraft.gui.setScreen(new CollectionsScreen(this)))
				.bounds(left + (buttonWidth + 4) * 2, buttonY, buttonWidth, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("aniyume.gui.settings"),
				button -> this.minecraft.gui.setScreen(new ConfigScreen(this)))
				.bounds(left + (buttonWidth + 4) * 3, buttonY, buttonWidth, 20).build());
		addRenderableWidget(Button.builder(Component.literal("стоп"),
				button -> YozoraClient.playerManager().stop())
				.bounds(left + (buttonWidth + 4) * 4, buttonY, buttonWidth, 20).build());
	}

	private void openCatalog() {
		this.minecraft.gui.setScreen(new CatalogScreen(Sources.current(), this));
	}

	private Component sourceLabel() {
		return Component.literal(Sources.current().displayName());
	}

	private void cycleSource() {
		YozoraConfig cfg = ConfigManager.get();
		cfg.defaultProvider = Sources.next(cfg.defaultProvider).id();
		ConfigManager.save();
		if (sourceButton != null) {
			sourceButton.setMessage(sourceLabel());
		}
		if (!results.isEmpty() || !searchBox.getValue().isBlank()) {
			startSearch();
		}
		if (SourceNotice.needed(cfg.defaultProvider)) {
			this.minecraft.gui.setScreen(new SourceNoticeScreen(cfg.defaultProvider, this));
		}
	}

	private void startSearch() {
		String query = searchBox.getValue().trim();
		if (query.isEmpty()) {
			status = "";
			return;
		}
		final AnimeSource source = Sources.current();
		final long ticket = ++requestTicket;
		searching = true;
		status = "ищу «" + query + "» в " + source.displayName() + "...";
		YozoraClient.LOGGER.info("поиск: источник {} ({}), запрос «{}»", source.id(), source.displayName(), query);
		scroll = 0;

		Sources.async(() -> {
			try {
				return source.search(query);
			} catch (Exception error) {
				throw new RuntimeException(error);
			}
		}).whenComplete((found, error) -> this.minecraft.execute(() -> {
			if (ticket != requestTicket) {
				return;
			}
			searching = false;
			results.clear();
			if (error != null) {
				status = Sources.describe(error);
				return;
			}
			results.addAll(found);
			status = results.isEmpty()
					? source.displayName() + ": ничего не нашёл. попробуй другое название или другой источник"
					: source.displayName() + " · найдено: " + results.size();
		}));
	}

	private boolean showingHistory() {
		return results.isEmpty() && !ConfigManager.get().history.isEmpty();
	}

	@Override
	protected int rowCount() {
		return showingHistory() ? ConfigManager.get().history.size() : results.size();
	}

	@Override
	protected void renderRow(GuiGraphicsExtractor graphics, int index, int x, int y,
							 int width, int height, boolean hovered) {
		graphics.fill(x, y, x + width, y + height - 1, hovered ? 0x60FF6699 : 0x40202028);
		if (showingHistory()) {
			YozoraConfig.HistoryEntry entry = ConfigManager.get().history.get(index);
			String right = "серия " + entry.episode + " · " + entry.provider;
			graphics.text(this.font, right, x + width - 5 - this.font.width(right), y + 3, 0xFFB9B9C6, true);
			int historyY = drawWrapped(graphics, entry.title, x + 5, y + 3, width - 90, 0xFFFFFFFF);
			drawWrapped(graphics, "продолжить · " + entry.translationName,
					x + 5, historyY + 1, width - 10, 0xFF8C8C99);
			return;
		}
		AnimeModels.Anime anime = results.get(index);
		int textY = drawWrapped(graphics, anime.displayTitle(), x + 5, y + 3, width - 10, 0xFFFFFFFF);
		String subtitle = anime.subtitle();
		if (!subtitle.isBlank()) {
			drawWrapped(graphics, subtitle, x + 5, textY + 1, width - 10, 0xFFB9B9C6);
		}
	}

	@Override
	protected void onRowClicked(int index) {
		if (showingHistory()) {
			YozoraConfig.HistoryEntry entry = ConfigManager.get().history.get(index);
			AnimeSource source = Sources.byId(entry.provider);
			AnimeModels.Anime anime = new AnimeModels.Anime(entry.provider, entry.mediaId, entry.title);
			anime.pageUrl = entry.pageUrl;
			this.minecraft.gui.setScreen(new EpisodeScreen(source, anime, this));
			return;
		}
		AnimeModels.Anime anime = results.get(index);
		this.minecraft.gui.setScreen(new AnimeDetailScreen(Sources.byId(anime.provider), anime, this));
	}

	@Override
	protected String statusLine() {
		if (searching || !status.isBlank()) {
			return Kaomoji.decorate(status);
		}
		return showingHistory() ? "история просмотра" : "";
	}

	@Override
	protected String hintLine() {
		return "";
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int keyCode = event.key();
		boolean typing = searchBox != null && searchBox.isFocused();
		if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && typing) {
			startSearch();
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_M && !typing) {
			this.minecraft.gui.setScreen(new OverlayEditScreen(this));
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_C && !typing) {
			openCatalog();
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_L && !typing) {
			this.minecraft.gui.setScreen(new CollectionsScreen(this));
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_S && !typing) {
			this.minecraft.gui.setScreen(new StatsScreen(this));
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_K && !typing) {
			this.minecraft.gui.setScreen(new dev.mashiro.yozora.gui.controls.PlayerControlScreen(this));
			return true;
		}
		return super.keyPressed(event);
	}
}
