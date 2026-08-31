package dev.mashiro.yozora.gui;

import dev.mashiro.yozora.render.Kaomoji;
import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.YozoraConfig;
import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.AnimeSource;
import dev.mashiro.yozora.source.Sources;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class EpisodeScreen extends PanelScreen {
	private final AnimeSource source;
	private final AnimeModels.Anime anime;
	private final Screen parent;

	private AnimeModels.Episodes episodes;
	private int translationIndex;
	private int selectedEpisode = 1;
	private String status = "загружаю список эпизодов...";
	private Button translationButton;
	private long requestTicket;

	private boolean choosingTranslation;
	private final List<AnimeSource> alternatives = new ArrayList<>();
	private boolean offeringSources;

	public EpisodeScreen(AnimeSource source, AnimeModels.Anime anime, Screen parent) {
		super(Component.literal(anime.displayTitle()));
		this.source = source;
		this.anime = anime;
		this.parent = parent;
	}

	@Override
	protected int footerHeight() {
		return 30;
	}

	@Override
	protected void init() {
		int left = listLeft();
		int width = listWidth();
		int buttonY = screenH() - 30;
		int third = (width - 8) / 3;

		addRenderableWidget(Button.builder(Component.translatable("aniyume.gui.watch"),
				button -> watch(selectedEpisode)).bounds(left, buttonY, third, 20).build());
		translationButton = Button.builder(translationLabel(), button -> toggleTranslationPicker())
				.bounds(left + third + 4, buttonY, third, 20).build();
		addRenderableWidget(translationButton);
		addRenderableWidget(Button.builder(Component.translatable("aniyume.gui.back"),
				button -> back()).bounds(left + (third + 4) * 2, buttonY, third, 20).build());

		if (episodes == null) {
			loadEpisodes();
		}
	}

	private void back() {
		if (choosingTranslation) {
			choosingTranslation = false;
			scroll = 0;
			status = summary();
			return;
		}
		this.minecraft.gui.setScreen(parent);
	}

	private void loadEpisodes() {
		final long ticket = ++requestTicket;
		status = "загружаю список эпизодов...";
		Sources.async(() -> {
			try {
				return source.episodes(anime);
			} catch (Exception error) {
				throw new RuntimeException(error);
			}
		}).whenComplete((loaded, error) -> this.minecraft.execute(() -> {
			if (ticket != requestTicket) {
				return;
			}
			if (error != null) {
				offerOtherSources(source.displayName() + " не ответил: " + Sources.describe(error));
				return;
			}
			if (loaded == null || loaded.translations.isEmpty()) {
				offerOtherSources(source.displayName() + " не дал ни одного плеера");
				return;
			}
			offeringSources = false;
			episodes = loaded;
			translationIndex = pickTranslationFromHistory();
			selectedEpisode = pickEpisodeFromHistory();
			scroll = Math.max(0, Math.min(selectedEpisode - 1, maxScroll()));
			status = summary();
			if (translationButton != null) {
				translationButton.setMessage(translationLabel());
			}
		}));
	}

	private void offerOtherSources(String reason) {
		alternatives.clear();
		for (AnimeSource other : Sources.all()) {
			if (!other.id().equals(source.id())) {
				alternatives.add(other);
			}
		}
		offeringSources = !alternatives.isEmpty();
		choosingTranslation = false;
		episodes = null;
		scroll = 0;
		status = offeringSources ? reason + " · возьми другой источник в списке" : reason;
	}

	private void trySource(int index) {
		if (index < 0 || index >= alternatives.size()) {
			return;
		}
		final AnimeSource other = alternatives.get(index);
		final long ticket = ++requestTicket;
		status = "ищу «" + anime.displayTitle() + "» на " + other.displayName() + "...";
		Sources.async(() -> {
			try {
				return other.search(anime.displayTitle());
			} catch (Exception error) {
				throw new RuntimeException(error);
			}
		}).whenComplete((found, error) -> this.minecraft.execute(() -> {
			if (ticket != requestTicket) {
				return;
			}
			if (error != null) {
				status = other.displayName() + ": " + Sources.describe(error);
				return;
			}
			if (found == null || found.isEmpty()) {
				status = other.displayName() + " не нашёл этот тайтл";
				return;
			}
			this.minecraft.gui.setScreen(new EpisodeScreen(other, found.get(0), parent));
		}));
	}

	private void renderSourceRow(GuiGraphicsExtractor graphics, int index, int x, int y,
								 int width, int height, boolean hovered) {
		AnimeSource other = alternatives.get(index);
		graphics.fill(x, y, x + width, y + height - 1, hovered ? 0x60FF6699 : 0x40202028);
		graphics.text(this.font, other.displayName(), x + 5, y + 7, 0xFFFFFFFF, true);
		String action = "попробовать здесь";
		graphics.text(this.font, action, x + width - 8 - this.font.width(action), y + 7,
				hovered ? 0xFFFF6699 : 0xFF8C8C99, true);
	}

	private String summary() {
		if (episodes == null) {
			return status;
		}
		return "озвучек: " + episodes.translations.size() + " · эпизодов: " + episodeCount()
				+ " · выбрана: " + translation().name;
	}

	private int pickTranslationFromHistory() {
		YozoraConfig.HistoryEntry entry = ConfigManager.findHistory(source.id(), anime.id);
		if (entry == null || episodes == null) {
			return 0;
		}
		for (int index = 0; index < episodes.translations.size(); index++) {
			if (episodes.translations.get(index).id.equals(entry.translationId)) {
				return index;
			}
		}
		return 0;
	}

	private int pickEpisodeFromHistory() {
		YozoraConfig.HistoryEntry entry = ConfigManager.findHistory(source.id(), anime.id);
		if (entry == null) {
			return 1;
		}
		return Math.clamp(entry.episode, 1, Math.max(1, episodeCount()));
	}

	private AnimeModels.Translation translation() {
		if (episodes == null || episodes.translations.isEmpty()) {
			return new AnimeModels.Translation("0", "по умолчанию", "", "");
		}
		return episodes.translations.get(Math.clamp(translationIndex, 0, episodes.translations.size() - 1));
	}

	private int episodeCount() {
		if (episodes == null) {
			return 1;
		}
		AnimeModels.Translation translation = translation();
		int count = translation.episodes > 0 ? translation.episodes : episodes.total;
		return Math.max(1, count);
	}

	private Component translationLabel() {
		if (episodes == null || episodes.translations.isEmpty()) {
			return Component.translatable("aniyume.gui.dub_loading");
		}
		if (choosingTranslation) {
			return Component.literal("← эпизоды");
		}
		return Component.literal("озвучка: " + translation().name);
	}

	private void toggleTranslationPicker() {
		if (episodes == null || episodes.translations.isEmpty()) {
			status = "озвучки ещё не загружены";
			return;
		}
		choosingTranslation = !choosingTranslation;
		scroll = choosingTranslation
				? Math.max(0, Math.min(translationIndex, maxScroll()))
				: Math.max(0, Math.min(selectedEpisode - 1, maxScroll()));
		status = choosingTranslation ? "выбери озвучку из списка" : summary();
		if (translationButton != null) {
			translationButton.setMessage(translationLabel());
		}
	}

	private void selectTranslation(int index) {
		if (episodes == null || episodes.translations.isEmpty()) {
			return;
		}
		translationIndex = Math.clamp(index, 0, episodes.translations.size() - 1);
		choosingTranslation = false;
		selectedEpisode = Math.clamp(selectedEpisode, 1, episodeCount());
		scroll = Math.max(0, Math.min(selectedEpisode - 1, maxScroll()));
		status = "озвучка: " + translation().label();
		if (translationButton != null) {
			translationButton.setMessage(translationLabel());
		}
	}

	private void watch(int episode) {
		if (episodes == null || episodes.translations.isEmpty()) {
			status = "нет ни одной озвучки - смотреть нечего";
			return;
		}
		selectedEpisode = Math.clamp(episode, 1, episodeCount());
		YozoraClient.playerManager().watch(source, anime, translation(), selectedEpisode, episodeCount());

		this.minecraft.gui.setScreen(null);
	}

	@Override
	protected int rowCount() {
		if (offeringSources) {
			return alternatives.size();
		}
		if (episodes == null) {
			return 0;
		}
		return choosingTranslation ? episodes.translations.size() : episodeCount();
	}

	@Override
	protected void renderRow(GuiGraphicsExtractor graphics, int index, int x, int y,
							 int width, int height, boolean hovered) {
		if (offeringSources) {
			renderSourceRow(graphics, index, x, y, width, height, hovered);
			return;
		}
		if (choosingTranslation) {
			renderTranslationRow(graphics, index, x, y, width, height, hovered);
			return;
		}
		int episode = index + 1;
		boolean selected = episode == selectedEpisode;
		int background = hovered ? 0x60FF6699 : (selected ? 0x50FF6699 : 0x40202028);
		graphics.fill(x, y, x + width, y + height - 1, background);

		String title = episodeTitle(episode);
		graphics.text(this.font, "эпизод " + episode, x + 5, y + 7, 0xFFFFFFFF, true);
		if (!title.isBlank()) {
			int titleX = x + 5 + this.font.width("эпизод 000  ");
			drawWrapped(graphics, title, titleX, y + 7, x + width - 70 - titleX, 0xFFB9B9C6);
		}
		String action = "смотреть";
		graphics.text(this.font, action, x + width - 8 - this.font.width(action), y + 7,
				hovered ? 0xFFFF6699 : 0xFF8C8C99, true);
	}

	private void renderTranslationRow(GuiGraphicsExtractor graphics, int index, int x, int y,
									  int width, int height, boolean hovered) {
		AnimeModels.Translation translation = episodes.translations.get(index);
		boolean selected = index == translationIndex;
		int background = hovered ? 0x60FF6699 : (selected ? 0x50FF6699 : 0x40202028);
		graphics.fill(x, y, x + width, y + height - 1, background);

		String mark = selected ? "● " : "";
		String right = translation.episodes > 0 ? translation.episodes + " эп." : "";
		String player = translation.player == null || translation.player.isBlank()
				? "?" : translation.player;
		int rightWidth = this.font.width(right) + 10;
		int nameY = drawWrapped(graphics, mark + translation.name, x + 5, y + 3,
				width - 90 - rightWidth, selected ? 0xFFFF6699 : 0xFFFFFFFF);
		drawWrapped(graphics, "плеер: " + player, x + 5, nameY + 1, width - 20, 0xFFB9B9C6);
		if (!right.isBlank()) {
			graphics.text(this.font, right, x + width - 8 - this.font.width(right), y + 7, 0xFF8C8C99, true);
		}
	}

	private String episodeTitle(int episode) {
		if (episodes == null) {
			return "";
		}
		for (AnimeModels.EpisodeTitle title : episodes.titles) {
			if (title.number != null && title.number == episode) {
				return title.title == null ? "" : title.title;
			}
		}
		return "";
	}

	@Override
	protected void onRowClicked(int index) {
		if (offeringSources) {
			trySource(index);
			return;
		}
		if (choosingTranslation) {
			selectTranslation(index);
			return;
		}
		watch(index + 1);
	}

	@Override
	protected String hintLine() {
		return "";
	}

	@Override
	protected String statusLine() {
		return Kaomoji.decorate(status);
	}

	@Override
	public void onClose() {
		if (choosingTranslation) {
			back();
			return;
		}
		this.minecraft.gui.setScreen(parent);
	}
}
