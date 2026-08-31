package dev.mashiro.yozora.gui.detail;

import dev.mashiro.yozora.collections.CollectionStore;
import dev.mashiro.yozora.gui.EpisodeScreen;
import dev.mashiro.yozora.gui.PanelScreen;
import dev.mashiro.yozora.gui.collections.AddToCollectionScreen;
import dev.mashiro.yozora.gui.collections.CollectionsScreen;
import dev.mashiro.yozora.render.Kaomoji;
import dev.mashiro.yozora.render.RemoteImage;
import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.AnimeSource;
import dev.mashiro.yozora.source.Sources;
import dev.mashiro.yozora.source.detail.AnimeDetails;
import dev.mashiro.yozora.source.detail.DetailsLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class AnimeDetailScreen extends PanelScreen {
	private static final String[] LISTS = {
			CollectionStore.WATCHING,
			CollectionStore.PLANNED,
			CollectionStore.WATCHED,
			CollectionStore.DROPPED,
			CollectionStore.FAVORITE
	};

	private final AnimeSource source;
	private final AnimeModels.Anime anime;
	private final Screen parent;
	private final List<Button> chips = new ArrayList<>();

	private AnimeDetails details;
	private RemoteImage poster;
	private String status = "";
	private boolean expanded;
	private long ticket;

	public AnimeDetailScreen(AnimeSource source, AnimeModels.Anime anime, Screen parent) {
		super(Component.literal(anime.displayTitle()));
		this.source = source == null ? Sources.current() : source;
		this.anime = anime;
		this.parent = parent;
	}

	private int headerTop() {
		return titleBottom() + 4;
	}

	private int headerHeight() {
		return DetailHeader.height(this.font, details, listWidth(), expanded);
	}

	private int chipsY() {
		return headerTop() + headerHeight() + 6;
	}

	@Override
	protected int listTop() {
		return chipsY() + 22;
	}

	@Override
	protected int rowHeight() {
		return 20;
	}

	@Override
	protected void init() {
		chips.clear();
		int left = listLeft();
		int width = listWidth();
		int chipWidth = (width - 16) / LISTS.length;

		for (int index = 0; index < LISTS.length; index++) {
			final String name = LISTS[index];
			Button chip = Button.builder(chipLabel(name), button -> toggle(name))
					.bounds(left + index * (chipWidth + 4), chipsY(), chipWidth, 18)
					.build();
			chips.add(chip);
			addRenderableWidget(chip);
		}

		int buttonY = screenH() - footerHeight();
		int quarter = (width - 12) / 4;
		addRenderableWidget(Button.builder(Component.literal("смотреть"),
				button -> watch()).bounds(left, buttonY, quarter, 20).build());
		addRenderableWidget(Button.builder(Component.literal("в коллекцию"),
				button -> this.minecraft.gui.setScreen(new AddToCollectionScreen(anime,
						details == null ? "" : details.posterUrl, this)))
				.bounds(left + quarter + 4, buttonY, quarter, 20).build());
		addRenderableWidget(Button.builder(Component.literal("коллекции"),
				button -> this.minecraft.gui.setScreen(new CollectionsScreen(this)))
				.bounds(left + (quarter + 4) * 2, buttonY, quarter, 20).build());
		addRenderableWidget(Button.builder(Component.literal("назад"),
				button -> this.minecraft.gui.setScreen(parent))
				.bounds(left + (quarter + 4) * 3, buttonY, quarter, 20).build());

		if (details == null) {
			load();
		}
	}

	private Component chipLabel(String name) {
		String mark = CollectionStore.contains(name, anime) ? "+ " : "";
		return Component.literal(mark + name);
	}

	private void toggle(String name) {
		CollectionStore.toggle(name, anime, details == null ? "" : details.posterUrl);
		for (int index = 0; index < chips.size() && index < LISTS.length; index++) {
			chips.get(index).setMessage(chipLabel(LISTS[index]));
		}
		status = name + ": "
				+ (CollectionStore.contains(name, anime)
				? "добавил " + Kaomoji.happy()
				: "убрал");
	}

	private void watch() {
		this.minecraft.gui.setScreen(new EpisodeScreen(source, anime, this));
	}

	private void load() {
		final long current = ++ticket;
		status = "гружу инфу " + Kaomoji.loading();
		Sources.async(() -> {
			try {
				return DetailsLoader.load(anime);
			} catch (Exception error) {
				throw new RuntimeException(error);
			}
		}).whenComplete((loaded, error) -> this.minecraft.execute(() -> {
			if (current != ticket) {
				return;
			}
			if (error != null) {
				status = Kaomoji.error() + " " + Sources.describe(error);
				return;
			}
			details = loaded;
			poster = RemoteImage.of(details.posterUrl);
			status = summary();
			rebuildWidgets();
		}));
	}

	private String summary() {
		if (details == null) {
			return "";
		}
		String ratings = DetailHeader.ratings(details);
		String related = details.related.isEmpty()
				? "связанного не нашёл"
				: "связанное: " + details.related.size();
		return (ratings.isBlank() ? Kaomoji.happy() : ratings) + "   " + related;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		DetailHeader.render(graphics, this.font, listLeft(), headerTop(), listWidth(),
				details, poster, anime.displayTitle(), expanded);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mouseX = event.x();
		double mouseY = event.y();
		int top = headerTop();
		int bottom = top + headerHeight();
		if (event.button() == 0 && details != null
				&& mouseX >= listLeft() && mouseX <= listLeft() + listWidth()
				&& mouseY >= top && mouseY <= bottom) {
			expanded = !expanded;
			rebuildWidgets();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	protected int rowCount() {
		return details == null ? 0 : details.related.size();
	}

	@Override
	protected void renderRow(GuiGraphicsExtractor graphics, int index, int x, int y,
							 int width, int height, boolean hovered) {
		AnimeDetails.Related item = details.related.get(index);
		graphics.fill(x, y, x + width, y + height - 1, hovered ? 0x66FF6699 : 0x40202028);
		String relation = item.relation.isBlank() ? "" : item.relation.toLowerCase();
		int relationWidth = relation.isEmpty() ? 0 : Math.min(90, this.font.width(relation) + 4);
		if (!relation.isEmpty()) {
			drawWrapped(graphics, relation, x + 4, y + 6, relationWidth, 0xFF9C9CB0);
		}
		drawWrapped(graphics, item.title, x + relationWidth + 8, y + 6, width - relationWidth - 12,
				0xFFFFFFFF);
	}

	@Override
	protected void onRowClicked(int index) {
		if (details == null || index < 0 || index >= details.related.size()) {
			return;
		}
		AnimeDetails.Related item = details.related.get(index);
		String provider = item.provider.isBlank() ? anime.provider : item.provider;
		AnimeModels.Anime target = new AnimeModels.Anime(provider, item.id, item.title);
		target.pageUrl = item.url;
		this.minecraft.gui.setScreen(new AnimeDetailScreen(Sources.byId(provider), target, this));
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
