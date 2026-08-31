package dev.mashiro.yozora.gui;

import dev.mashiro.yozora.debug.DevTools;
import dev.mashiro.yozora.gui.detail.AnimeDetailScreen;
import dev.mashiro.yozora.render.Kaomoji;
import dev.mashiro.yozora.source.AnimeModels;
import dev.mashiro.yozora.source.AnimeSource;
import dev.mashiro.yozora.source.Sources;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class CatalogScreen extends PanelScreen {
	private static final String[] STATUS_KEYS = {"", "ongoing", "released", "anons"};
	private static final String[] STATUS_NAMES = {"статус: любой", "онгоинги", "вышедшее", "анонсы"};

	private static final String[] KIND_KEYS = {"", "tv", "movie", "ova", "ona", "special"};
	private static final String[] KIND_NAMES = {"тип: любой", "тв-сериалы", "фильмы", "ova", "ona", "спецвыпуски"};

	private static final String[] ORDER_KEYS = {"", "popularity", "ranked", "aired_on", "name"};
	private static final String[] ORDER_NAMES = {"сорт: как в разделе", "популярное", "рейтинг",
			"свежее", "по алфавиту"};

	private final AnimeSource source;
	private final Screen parent;

	private final List<AnimeModels.CatalogFilter> filters = new ArrayList<>();
	private final List<AnimeModels.Anime> results = new ArrayList<>();
	private final List<String> sections = new ArrayList<>();

	private EditBox searchBox;
	private Button statusButton;
	private Button kindButton;
	private Button orderButton;
	private Button sectionButton;

	private AnimeModels.CatalogFilter selected;
	private AnimeModels.CatalogQuery activeQuery;
	private String activeTitle = "";
	private boolean browsing;
	private int statusIndex;
	private int kindIndex;
	private int orderIndex;
	private int sectionIndex;
	private int page = 1;
	private boolean loading;
	private String status = "";
	private long requestTicket;

	public CatalogScreen(AnimeSource source, Screen parent) {
		super(Component.translatable("aniyume.gui.catalog_title"));
		this.source = source == null ? Sources.current() : source;
		this.parent = parent;
	}

	private int searchY() {
		return titleBottom() + 4;
	}

	private int filterY() {
		return searchY() + 23;
	}

	@Override
	protected int listTop() {
		return filterY() + 24;
	}

	@Override
	protected void init() {
		int left = listLeft();
		int width = listWidth();

		searchBox = new EditBox(this.font, left, searchY(), width - 74, 20,
				Component.literal("поиск"));
		searchBox.setMaxLength(120);
		searchBox.setHint(Component.literal("название или жанр..."));
		addRenderableWidget(searchBox);
		setInitialFocus(searchBox);

		addRenderableWidget(Button.builder(Component.literal("искать"),
				button -> runSearch()).bounds(left + width - 70, searchY(), 70, 20).build());

		int quarter = (width - 12) / 4;
		statusButton = Button.builder(Component.literal(STATUS_NAMES[statusIndex]), button -> {
			statusIndex = (statusIndex + 1) % STATUS_KEYS.length;
			onFilterChanged(statusButton, STATUS_NAMES[statusIndex]);
		}).bounds(left, filterY(), quarter, 20).build();
		addRenderableWidget(statusButton);

		kindButton = Button.builder(Component.literal(KIND_NAMES[kindIndex]), button -> {
			kindIndex = (kindIndex + 1) % KIND_KEYS.length;
			onFilterChanged(kindButton, KIND_NAMES[kindIndex]);
		}).bounds(left + quarter + 4, filterY(), quarter, 20).build();
		addRenderableWidget(kindButton);

		orderButton = Button.builder(Component.literal(ORDER_NAMES[orderIndex]), button -> {
			orderIndex = (orderIndex + 1) % ORDER_KEYS.length;
			onFilterChanged(orderButton, ORDER_NAMES[orderIndex]);
		}).bounds(left + (quarter + 4) * 2, filterY(), quarter, 20).build();
		addRenderableWidget(orderButton);

		if (!source.supportsFilters()) {
			statusButton.visible = false;
			statusButton.active = false;
			kindButton.visible = false;
			kindButton.active = false;
			orderButton.visible = false;
			orderButton.active = false;
			statusIndex = 0;
			kindIndex = 0;
			orderIndex = 0;
		}

		sectionButton = Button.builder(Component.literal(sectionLabel()), button -> {
			sectionIndex = sections.isEmpty() ? 0 : (sectionIndex + 1) % (sections.size() + 1);
			scroll = 0;
			sectionButton.setMessage(Component.literal(sectionLabel()));
		}).bounds(left + (quarter + 4) * 3, filterY(), quarter, 20).build();
		addRenderableWidget(sectionButton);

		int buttonY = screenH() - footerHeight();
		int third = (width - 8) / 3;
		addRenderableWidget(Button.builder(Component.translatable("aniyume.gui.back"),
				button -> goBack()).bounds(left, buttonY, third, 20).build());
		addRenderableWidget(Button.builder(Component.literal("сброс"),
				button -> resetFilters()).bounds(left + third + 4, buttonY, third, 20).build());
		addRenderableWidget(Button.builder(Component.literal("ещё"),
				button -> nextPage()).bounds(left + (third + 4) * 2, buttonY, third, 20).build());

		if (filters.isEmpty()) {
			loadFilters();
		}
	}

	private String sectionLabel() {
		if (sectionIndex <= 0 || sectionIndex > sections.size()) {
			return "раздел: все";
		}
		return "раздел: " + sections.get(sectionIndex - 1);
	}

	private void onFilterChanged(Button button, String label) {
		if (button != null) {
			button.setMessage(Component.literal(label));
		}
		if (browsing) {
			browse(selected);
			return;
		}
		status = "фильтры: " + filterSummary() + " · выбери раздел или нажми «искать»";
	}

	private void resetFilters() {
		statusIndex = 0;
		kindIndex = 0;
		orderIndex = 0;
		sectionIndex = 0;
		if (searchBox != null) {
			searchBox.setValue("");
		}
		if (statusButton != null) {
			statusButton.setMessage(Component.literal(STATUS_NAMES[0]));
		}
		if (kindButton != null) {
			kindButton.setMessage(Component.literal(KIND_NAMES[0]));
		}
		if (orderButton != null) {
			orderButton.setMessage(Component.literal(ORDER_NAMES[0]));
		}
		if (sectionButton != null) {
			sectionButton.setMessage(Component.literal(sectionLabel()));
		}
		selected = null;
		activeQuery = null;
		activeTitle = "";
		browsing = false;
		results.clear();
		page = 1;
		scroll = 0;
		status = "фильтры сброшены";
	}

	private String searchText() {
		return searchBox == null ? "" : searchBox.getValue().trim();
	}

	private AnimeModels.CatalogQuery query() {
		return new AnimeModels.CatalogQuery(searchText(), STATUS_KEYS[statusIndex],
				KIND_KEYS[kindIndex], ORDER_KEYS[orderIndex]);
	}

	private String filterSummary() {
		List<String> parts = new ArrayList<>();
		if (statusIndex > 0) {
			parts.add(STATUS_NAMES[statusIndex]);
		}
		if (kindIndex > 0) {
			parts.add(KIND_NAMES[kindIndex]);
		}
		if (orderIndex > 0) {
			parts.add(ORDER_NAMES[orderIndex]);
		}
		if (!searchText().isEmpty()) {
			parts.add("«" + searchText() + "»");
		}
		return parts.isEmpty() ? "не заданы" : String.join(" · ", parts);
	}

	private void runSearch() {
		browse(selected);
	}

	private void browse(AnimeModels.CatalogFilter base) {
		AnimeModels.CatalogQuery request = query();
		if (base == null && request.isEmpty()) {
			status = "выбери раздел в списке или задай фильтры";
			return;
		}
		if (base != null && !source.supportsCatalog()) {
			status = "у источника " + source.displayName() + " нет каталога, но поиск работает";
			return;
		}
		selected = base;
		activeQuery = request;
		activeTitle = title(base, request);
		browsing = true;
		results.clear();
		page = 1;
		scroll = 0;
		loadPage(1, true, 1);
	}

	private String title(AnimeModels.CatalogFilter base, AnimeModels.CatalogQuery request) {
		List<String> parts = new ArrayList<>();
		if (base != null && base.title != null && !base.title.isBlank()) {
			parts.add(base.title);
		}
		String described = request == null ? "" : request.describe();
		if (!described.isBlank()) {
			parts.add(described);
		}
		return parts.isEmpty() ? "весь каталог" : String.join(" · ", parts);
	}

	private void goBack() {
		if (browsing) {
			browsing = false;
			selected = null;
			activeQuery = null;
			activeTitle = "";
			results.clear();
			page = 1;
			scroll = 0;
			status = "";
			return;
		}
		this.minecraft.gui.setScreen(parent);
	}

	private void nextPage() {
		if (!browsing || loading) {
			return;
		}
		loadPage(page + 1, false, 4);
	}

	private void loadFilters() {
		if (!source.supportsCatalog()) {
			status = "у источника " + source.displayName() + " нет каталога, доступен только поиск";
			return;
		}
		final long ticket = ++requestTicket;
		loading = true;
		status = "загружаю каталог " + source.displayName() + "...";
		Sources.async(() -> {
			try {
				return source.catalog();
			} catch (Exception error) {
				throw new RuntimeException(error);
			}
		}).whenComplete((found, error) -> this.minecraft.execute(() -> {
			if (ticket != requestTicket) {
				return;
			}
			loading = false;
			if (error != null) {
				status = Sources.describe(error);
				return;
			}
			filters.clear();
			filters.addAll(found);
			rebuildSections();
			DevTools.log("каталог {}: разделов {}", source.id(), filters.size());
			status = filters.isEmpty()
					? "каталог пуст - возможно, источник недоступен"
					: "разделов: " + filters.size() + " · фильтры работают и в поиске";
		}));
	}

	private void rebuildSections() {
		sections.clear();
		for (AnimeModels.CatalogFilter filter : filters) {
			String kind = filter.kind == null ? "" : filter.kind.trim();
			if (!kind.isEmpty() && !sections.contains(kind)) {
				sections.add(kind);
			}
		}
		sectionIndex = 0;
		if (sectionButton != null) {
			sectionButton.setMessage(Component.literal(sectionLabel()));
		}
	}

	private void loadPage(int wanted, boolean reset, int attempts) {
		final long ticket = ++requestTicket;
		final AnimeModels.CatalogFilter filter = selected;
		final AnimeModels.CatalogQuery request = activeQuery == null
				? new AnimeModels.CatalogQuery() : activeQuery;
		loading = true;
		status = "открываю «" + activeTitle + "»" + (wanted > 1 ? ", страница " + wanted : "") + "...";
		if (reset) {
			scroll = 0;
		}
		DevTools.log("каталог {}: раздел «{}», страница {}, фильтры {}", source.id(),
				filter == null ? "поиск" : filter.title, wanted, request.describe());
		Sources.async(() -> {
			try {
				return source.browse(filter, wanted, request);
			} catch (Exception error) {
				throw new RuntimeException(error);
			}
		}).whenComplete((found, error) -> this.minecraft.execute(() -> {
			if (ticket != requestTicket) {
				return;
			}
			loading = false;
			if (error != null) {
				status = Sources.describe(error);
				return;
			}
			int added = merge(found);
			if (wanted == 1 || added > 0) {
				page = wanted;
			}
			if (added > 0) {
				status = activeTitle + " · тайтлов: " + results.size()
						+ " · страница " + page + " · «ещё» - дозагрузить";
				return;
			}
			if (attempts > 1) {
				loadPage(wanted + 1, false, attempts - 1);
				return;
			}
			if (!results.isEmpty()) {
				status = "дальше ничего нет · тайтлов: " + results.size();
				return;
			}
			status = "по этим фильтрам ничего не нашлось - попробуй «сброс»";
		}));
	}

	private int merge(List<AnimeModels.Anime> found) {
		int added = 0;
		if (found == null) {
			return 0;
		}
		for (AnimeModels.Anime anime : found) {
			boolean duplicate = false;
			for (AnimeModels.Anime existing : results) {
				if (existing.id.equals(anime.id)) {
					duplicate = true;
					break;
				}
			}
			if (!duplicate) {
				results.add(anime);
				added++;
			}
		}
		return added;
	}

	private List<AnimeModels.CatalogFilter> visibleFilters() {
		String query = searchText().toLowerCase();
		String section = sectionIndex <= 0 || sectionIndex > sections.size()
				? "" : sections.get(sectionIndex - 1).toLowerCase();
		List<AnimeModels.CatalogFilter> out = new ArrayList<>();
		for (AnimeModels.CatalogFilter filter : filters) {
			String kind = filter.kind == null ? "" : filter.kind.toLowerCase();
			String title = filter.title == null ? "" : filter.title.toLowerCase();
			if (!section.isEmpty() && !section.equals(kind)) {
				continue;
			}
			if (!query.isEmpty() && !title.contains(query) && !kind.contains(query)) {
				continue;
			}
			out.add(filter);
		}
		return out;
	}

	@Override
	protected int rowCount() {
		return browsing ? results.size() : visibleFilters().size();
	}

	@Override
	protected void renderRow(GuiGraphicsExtractor graphics, int index, int x, int y,
							 int width, int height, boolean hovered) {
		graphics.fill(x, y, x + width, y + height - 1, hovered ? 0x60FF6699 : 0x40202028);
		if (!browsing) {
			List<AnimeModels.CatalogFilter> list = visibleFilters();
			if (index < 0 || index >= list.size()) {
				return;
			}
			AnimeModels.CatalogFilter filter = list.get(index);
			String kind = filter.kind == null ? "" : filter.kind;
			if (!kind.isBlank()) {
				graphics.text(this.font, kind, x + width - 5 - this.font.width(kind), y + 3, 0xFFB9B9C6, true);
			}
			int filterY = drawWrapped(graphics, filter.title, x + 5, y + 3, width - 80, 0xFFFFFFFF);
			drawWrapped(graphics, "открыть с текущими фильтрами",
					x + 5, filterY + 1, width - 10, 0xFF8C8C99);
			return;
		}
		if (index < 0 || index >= results.size()) {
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
		if (!browsing) {
			List<AnimeModels.CatalogFilter> list = visibleFilters();
			if (index < 0 || index >= list.size()) {
				return;
			}
			browse(list.get(index));
			return;
		}
		if (index < 0 || index >= results.size()) {
			return;
		}
		AnimeModels.Anime anime = results.get(index);
		this.minecraft.gui.setScreen(new AnimeDetailScreen(Sources.byId(anime.provider), anime, this));
	}

	@Override
	protected String statusLine() {
		if (loading || !status.isBlank()) {
			return Kaomoji.decorate(status);
		}
		if (!source.supportsFilters()) {
			return Kaomoji.calm("у источника " + source.displayName()
					+ " фильтры недоступны, работают поиск и разделы");
		}
		if (browsing && results.isEmpty()) {
			return Kaomoji.sad("пусто, попробуй другой раздел");
		}
		return browsing ? "" : Kaomoji.search() + " жанры, онгоинги, типы и годы";
	}

	@Override
	protected String hintLine() {
		if (!source.supportsFilters()) {
			return "источник: " + source.displayName() + " · фильтры только у anilibria и animego";
		}
		return "источник: " + source.displayName() + " · фильтры: " + filterSummary();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int keyCode = event.key();
		boolean typing = searchBox != null && searchBox.isFocused();
		if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && typing) {
			runSearch();
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_BACKSPACE && browsing && !typing) {
			goBack();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}
}
