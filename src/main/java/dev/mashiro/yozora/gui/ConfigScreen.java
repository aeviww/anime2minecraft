package dev.mashiro.yozora.gui;

import dev.mashiro.yozora.About;
import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.YozoraConfig;
import dev.mashiro.yozora.debug.DevTools;
import dev.mashiro.yozora.player.VlcNatives;
import dev.mashiro.yozora.player.PlayerManager;
import dev.mashiro.yozora.player.VlcPlayer;
import dev.mashiro.yozora.render.GuiPainter;
import dev.mashiro.yozora.render.PlayerOverlay;
import dev.mashiro.yozora.render.RemoteImage;
import dev.mashiro.yozora.render.Shapes;
import dev.mashiro.yozora.source.AnimeSource;
import dev.mashiro.yozora.source.SourceNotice;
import dev.mashiro.yozora.source.Sources;
import dev.mashiro.yozora.stats.WatchStats;
import dev.mashiro.yozora.debug.DebugLog;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class ConfigScreen extends PanelScreen {
	private static final int[] QUALITIES = {360, 480, 720, 1080};
	private static final int[] FPS_STEPS = {15, 24, 30, 60};
	private static final int[] FRAME_WIDTHS = {640, 854, 1280, 1920};
	private static final float[] SPEEDS = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f};
	private static final String[] CATEGORIES = {"источники", "плеер", "видео", "интерфейс",
			"поддержка", "разработчик", "о проекте"};
	private static final int TAB_HEIGHT = 19;
	private static final int SUPPORT = 4;
	private static final int DEV = 5;
	private static final int ABOUT = 6;
	private static final int ABOUT_HEADER = 34;

	private final Screen parent;
	private final List<Row> rows = new ArrayList<>();

	private EditBox valueBox;
	private Row editing;
	private String status = "";
	private int category;

	public ConfigScreen(Screen parent) {
		super(Component.translatable("aniyume.gui.settings_title"));
		this.parent = parent;
	}

	@Override
	protected int footerHeight() {
		return editing != null ? 54 : 30;
	}

	@Override
	protected int rowHeight() {
		return 20;
	}

	private int sidebarWidth() {
		return Math.clamp(screenW() / 6, 74, 104);
	}

	@Override
	protected int listWidth() {
		return Math.max(140, Math.min(320, screenW() - sidebarWidth() - 44));
	}

	@Override
	protected int listLeft() {
		int total = sidebarWidth() + 8 + listWidth();
		return Math.max(sidebarWidth() + 12, (screenW() - total) / 2 + sidebarWidth() + 8);
	}

	private int sidebarLeft() {
		return listLeft() - sidebarWidth() - 8;
	}

	private int panelTop() {
		return super.listTop();
	}

	private int aboutHeaderHeight() {
		return category == ABOUT ? ABOUT_HEADER : 0;
	}

	@Override
	protected int listTop() {
		return panelTop() + aboutHeaderHeight();
	}

	@Override
	protected void init() {
		int left = listLeft();
		int width = listWidth();

		valueBox = new EditBox(this.font, left, screenH() - 50, width, 18,
				Component.translatable("aniyume.gui.value"));
		valueBox.setMaxLength(512);
		valueBox.setHint(Component.translatable("aniyume.gui.value_hint"));
		valueBox.visible = false;
		valueBox.active = false;
		addRenderableWidget(valueBox);

		int buttonY = screenH() - 26;
		int half = (width - 4) / 2;
		addRenderableWidget(Button.builder(Component.translatable("aniyume.gui.move_player"),
				button -> this.minecraft.gui.setScreen(new OverlayEditScreen(this)))
				.bounds(left, buttonY, half, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("aniyume.gui.back"),
				button -> onClose()).bounds(left + half + 4, buttonY, half, 20).build());

		buildRows();
	}

	private void add(int group, Row row) {
		row.category = group;
		rows.add(row);
	}

	private void buildRows() {
		YozoraConfig cfg = ConfigManager.get();
		rows.clear();

		add(0, toggle("источник поиска", () -> Sources.current().displayName(), () -> {
			AnimeSource next = Sources.next(cfg.defaultProvider);
			cfg.defaultProvider = next.id();
			if (SourceNotice.needed(next.id())) {
				ConfigManager.save();
				this.minecraft.gui.setScreen(new SourceNoticeScreen(next.id(), this));
			}
		}));
		add(0, toggle("фильтры каталога", () -> Sources.current().supportsFilters() ? "есть" : "нет",
				() -> status = "фильтры работают только у anilibria и animego"));
		add(0, text("зеркало animego", () -> cfg.animegoMirror, value -> cfg.animegoMirror = value));
		add(0, text("http-прокси (host:port)", () -> cfg.proxy, value -> cfg.proxy = value));
		add(0, toggle("таймаут сети", () -> cfg.httpTimeoutSeconds + " с",
				() -> cfg.httpTimeoutSeconds = cfg.httpTimeoutSeconds >= 60 ? 5 : cfg.httpTimeoutSeconds + 5));
		add(0, toggle("кэш ответов", () -> onOff(cfg.cacheEnabled),
				() -> cfg.cacheEnabled = !cfg.cacheEnabled));

		add(1, toggle("качество", () -> cfg.quality + "p",
				() -> cfg.quality = cycle(QUALITIES, cfg.quality)));
		add(1, toggle("скорость воспроизведения", () -> PlayerManager.speedLabel(cfg.playbackSpeed), () -> {
			cfg.playbackSpeed = nextSpeed(cfg.playbackSpeed);
			YozoraClient.playerManager().applyConfiguredSpeed();
		}));
		add(1, toggle("громкость", () -> cfg.volume + "%",
				() -> cfg.volume = cfg.volume >= 100 ? 0 : Math.clamp(cfg.volume + 10, 0, 100)));
		add(1, toggle("приглушать без фокуса окна", () -> onOff(cfg.lowerVolumeWhenUnfocused),
				() -> cfg.lowerVolumeWhenUnfocused = !cfg.lowerVolumeWhenUnfocused));
		add(1, toggle("громкость без фокуса", () -> cfg.unfocusedVolumePercent + "% от основной",
				() -> cfg.unfocusedVolumePercent = cfg.unfocusedVolumePercent >= 100
						? 10 : Math.clamp(cfg.unfocusedVolumePercent + 10, 10, 100)));
		add(1, toggle("пауза без фокуса окна", () -> onOff(cfg.pauseWhenUnfocused),
				() -> cfg.pauseWhenUnfocused = !cfg.pauseWhenUnfocused));
		add(1, toggle("пауза на любом меню", () -> onOff(cfg.pauseWhenGameMenuOpen),
				() -> cfg.pauseWhenGameMenuOpen = !cfg.pauseWhenGameMenuOpen));
		add(1, toggle("шаг перемотки", () -> cfg.seekStepSeconds + " с",
				() -> cfg.seekStepSeconds = cfg.seekStepSeconds >= 60 ? 5 : cfg.seekStepSeconds + 5));
		add(1, toggle("автопереход к следующей серии", () -> onOff(cfg.autoNextEpisode),
				() -> cfg.autoNextEpisode = !cfg.autoNextEpisode));
		add(1, toggle("продолжать с места остановки", () -> onOff(cfg.resumeFromHistory),
				() -> cfg.resumeFromHistory = !cfg.resumeFromHistory));

		add(2, text("путь к libvlc", () -> cfg.vlcPath, value -> cfg.vlcPath = value));
		add(2, toggle("качать видео самим (обход ошибок tls)", () -> onOff(cfg.localRelay),
				() -> cfg.localRelay = !cfg.localRelay));
		add(2, toggle("запоминать рабочие настройки vlc", () -> onOff(cfg.rememberVlcProfile),
				() -> cfg.rememberVlcProfile = !cfg.rememberVlcProfile));
		add(2, toggle("сохранённый профиль vlc", () -> profileName(cfg), () -> {
			cfg.vlcLevel = 0;
			cfg.vlcSafeMode = false;
			VlcPlayer.applySavedProfile();
		}));
		add(2, toggle("аппаратное декодирование", () -> onOff(cfg.hardwareDecoding),
				() -> cfg.hardwareDecoding = !cfg.hardwareDecoding));
		add(2, toggle("макс. ширина кадра", () -> cfg.maxFrameWidth + " px",
				() -> cfg.maxFrameWidth = cycle(FRAME_WIDTHS, cfg.maxFrameWidth)));
		add(2, toggle("лимит fps текстуры", () -> cfg.maxTextureFps + " fps",
				() -> cfg.maxTextureFps = cycle(FPS_STEPS, cfg.maxTextureFps)));
		add(2, toggle("поменять красный/синий", () -> onOff(cfg.swapRedBlue),
				() -> cfg.swapRedBlue = !cfg.swapRedBlue));

		add(3, toggle("ширина окна плеера", () -> Math.round(cfg.overlayWidth * 100) + "%",
				() -> cfg.overlayWidth = cfg.overlayWidth >= 0.98f ? 0.12f
						: Math.clamp(cfg.overlayWidth + 0.02f, 0.12f, 1.0f)));
		add(3, toggle("прозрачность", () -> Math.round(cfg.opacity * 100) + "%",
				() -> cfg.opacity = cfg.opacity >= 0.99f ? 0.3f : Math.clamp(cfg.opacity + 0.1f, 0.3f, 1.0f)));
		add(3, toggle("шапка с названием", () -> modeName(cfg.titleMode),
				() -> cfg.titleMode = nextMode(cfg.titleMode)));
		add(3, toggle("полоса прогресса", () -> modeName(cfg.progressMode),
				() -> cfg.progressMode = nextMode(cfg.progressMode)));
		add(3, toggle("время на полосе", () -> onOff(cfg.showProgressTime),
				() -> cfg.showProgressTime = !cfg.showProgressTime));
		add(3, toggle("прятать вместе с hud (f1)", () -> onOff(cfg.hideWhenHudHidden),
				() -> cfg.hideWhenHudHidden = !cfg.hideWhenHudHidden));
		add(3, toggle("прилипать к краям экрана", () -> onOff(cfg.snapToEdges),
				() -> cfg.snapToEdges = !cfg.snapToEdges));
		add(3, toggle("прятать плеер в меню мода", () -> onOff(cfg.hidePlayerInMenus),
				() -> cfg.hidePlayerInMenus = !cfg.hidePlayerInMenus));

		add(SUPPORT, toggle("открыть latest.log", () -> "logs/latest.log",
				() -> openPath(DevTools.logFile())));
		add(SUPPORT, toggle("открыть aniyume.json", () -> "config", () -> openPath(DevTools.configFile())));
		add(SUPPORT, toggle("отчёт о среде", () -> "сохранить и открыть",
				() -> openPath(DevTools.saveReport())));
		add(SUPPORT, toggle("скопировать отчёт", () -> "в буфер обмена", () -> {
			copy(DevTools.report());
			status = "отчёт скопирован в буфер";
		}));
		add(SUPPORT, toggle("состояние vlc", VlcNatives::statusText, VlcNatives::retry));
		add(SUPPORT, toggle("очистить кэш ответов", () -> DevTools.memoryEntries() + " в памяти",
				() -> status = DevTools.clearCache()));
		add(SUPPORT, toggle("кэш картинок", RemoteImage::cacheSummary,
				() -> status = RemoteImage.clearDisk()));
		add(SUPPORT, toggle("предупреждение animego",
				() -> SourceNotice.disabled() ? "выкл" : "вкл",
				() -> {
					if (SourceNotice.disabled()) {
						SourceNotice.enable();
						status = "предупреждение вернулось";
					} else {
						SourceNotice.disable("animego");
						status = "больше не покажу предупреждение";
					}
				}));

		add(DEV, toggle("подробные логи", () -> onOff(cfg.debugLogging),
				() -> cfg.debugLogging = !cfg.debugLogging));
		add(DEV, toggle("расширенный дебаг", () -> onOff(cfg.extendedDebug),
				() -> cfg.extendedDebug = !cfg.extendedDebug));
		add(DEV, toggle("журнал событий", () -> DebugLog.size() + " записей",
				() -> openPath(DevTools.saveDebugLog())));
		add(DEV, toggle("скопировать журнал", () -> "в буфер обмена", () -> {
			copy(DebugLog.dump());
			status = "журнал скопирован";
		}));
		add(DEV, toggle("ошибки / запросы",
				() -> DebugLog.errors() + " / " + DebugLog.requests(),
				() -> status = DebugLog.lastError().isBlank()
						? "ошибок пока нет" : DebugLog.lastError()));
		add(DEV, toggle("очистить журнал", () -> "сбросить записи", () -> {
			DebugLog.clear();
			status = "журнал очищен";
		}));
		add(DEV, toggle("источники", () -> Sources.registered().size() + " шт.",
				() -> status = "источники: " + sourceIds()));
		add(DEV, toggle("папка vlc", () -> DevTools.vlcDir() == null ? "нет" : "libvlc",
				() -> openPath(DevTools.vlcDir())));
		add(DEV, toggle("сбросить статистику", () -> "обнулить просмотры", () -> {
			WatchStats.reset();
			status = "статистика обнулена";
		}));

		add(ABOUT, toggle("статистика просмотров",
				() -> WatchStats.shortLine().isBlank() ? "пусто" : WatchStats.shortLine(),
				() -> this.minecraft.gui.setScreen(new StatsScreen(this))));
		add(ABOUT, toggle("github", () -> About.AUTHOR_URL, () -> openUrl(About.AUTHOR_URL)));
		add(ABOUT, toggle("лицензия", () -> About.LICENSE, () -> copy(About.LICENSE_URL)));
		add(ABOUT, toggle("скопировать версию", () -> About.NAME + " " + About.VERSION,
				() -> copy(About.NAME + " " + About.VERSION)));
	}

	private void openPath(java.nio.file.Path path) {
		if (path == null) {
			status = "путь недоступен";
			return;
		}
		status = DevTools.open(path)
				? "открываю: " + path.getFileName()
				: "не удалось открыть: " + path;
	}

	private void openUrl(String url) {
		if (DevTools.openUrl(url)) {
			status = "открываю в браузере: " + url;
			return;
		}
		copy(url);
	}

	private static String sourceIds() {
		List<String> ids = new ArrayList<>();
		for (AnimeSource source : Sources.registered()) {
			ids.add(source.id());
		}
		return String.join(", ", ids);
	}

	private void copy(String value) {
		try {
			this.minecraft.keyboardHandler.setClipboard(value);
			status = "скопировано: " + value;
		} catch (Exception error) {
			status = value;
		}
	}

	private static String profileName(YozoraConfig cfg) {
		if (cfg.vlcLevel == 0 && !cfg.vlcSafeMode) {
			return "обычный";
		}
		return "уровень " + cfg.vlcLevel + (cfg.vlcSafeMode ? ", безопасный" : "");
	}

	private static float nextSpeed(float current) {
		for (int index = 0; index < SPEEDS.length; index++) {
			if (Math.abs(SPEEDS[index] - current) < 0.01f) {
				return SPEEDS[(index + 1) % SPEEDS.length];
			}
		}
		return 1.0f;
	}

	private static String modeName(String mode) {
		if ("always".equals(mode)) {
			return "всегда";
		}
		if ("off".equals(mode)) {
			return "скрыто";
		}
		return "по наведению";
	}

	private static String nextMode(String mode) {
		if ("always".equals(mode)) {
			return "hover";
		}
		if ("hover".equals(mode)) {
			return "off";
		}
		return "always";
	}

	private static String onOff(boolean value) {
		return value ? "вкл" : "выкл";
	}

	private static int cycle(int[] values, int current) {
		for (int index = 0; index < values.length; index++) {
			if (values[index] == current) {
				return values[(index + 1) % values.length];
			}
		}
		return values[0];
	}

	private Row toggle(String name, Supplier<String> value, Runnable action) {
		Row row = new Row();
		row.name = name;
		row.value = value;
		row.action = action;
		return row;
	}

	private Row text(String name, Supplier<String> value, Consumer<String> setter) {
		Row row = new Row();
		row.name = name;
		row.value = () -> {
			String current = value.get();
			return current == null || current.isBlank() ? "не задано" : current;
		};
		row.setter = setter;
		row.raw = value;
		return row;
	}

	private List<Row> visible() {
		List<Row> result = new ArrayList<>();
		for (Row row : rows) {
			if (row.category == category) {
				result.add(row);
			}
		}
		return result;
	}

	@Override
	protected int rowCount() {
		return visible().size();
	}

	@Override
	protected void renderRow(GuiGraphicsExtractor graphics, int index, int x, int y,
							 int width, int height, boolean hovered) {
		List<Row> list = visible();
		if (index < 0 || index >= list.size()) {
			return;
		}
		Row row = list.get(index);
		GuiPainter painter = new GuiPainter(graphics);
		boolean active = row == editing;
		int background = hovered ? 0x59FF6699 : (active ? 0x4DFF6699 : 0x40181820);
		Shapes.roundRect(painter, x, y, x + width, y + height - 2, 3, background);
		drawWrapped(graphics, row.name, x + 8, y + 6, width * 3 / 5, 0xFFFFFFFF);
		String value = row.value.get();
		drawWrappedRight(graphics, value, x + width - 8, y + 6, width * 2 / 5 - 10,
				hovered ? 0xFFFFD9E8 : 0xFFB9B9C6);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		GuiPainter painter = new GuiPainter(graphics);
		int left = sidebarLeft();
		int right = left + sidebarWidth();
		int top = panelTop() - 2;
		int bottom = listBottom() + 2;
		Shapes.roundRect(painter, left, top, right, bottom, 4, 0x73101014);
		Shapes.border(painter, left, top, right, bottom, 1, 0xFF2A2A33);

		int y = top + 4;
		for (int index = 0; index < CATEGORIES.length; index++) {
			boolean active = index == category;
			boolean hovered = mouseX >= left && mouseX <= right && mouseY >= y && mouseY < y + TAB_HEIGHT - 2;
			if (active || hovered) {
				Shapes.roundRect(painter, left + 3, y, right - 3, y + TAB_HEIGHT - 2, 3,
						active ? 0x66FF6699 : 0x26FFFFFF);
			}
			graphics.text(this.font, CATEGORIES[index], left + 9, y + 5,
					active ? 0xFFFFFFFF : 0xFFB9B9C6, true);
			y += TAB_HEIGHT;
		}
		if (category == ABOUT) {
			aboutCard(painter, graphics);
		}
	}

	private void aboutCard(GuiPainter painter, GuiGraphicsExtractor graphics) {
		int x = listLeft();
		int width = listWidth();
		int top = panelTop();
		int height = ABOUT_HEADER - 6;
		Shapes.roundRect(painter, x, top, x + width, top + height, 4, 0x73101014);
		Shapes.border(painter, x, top, x + width, top + height, 1, 0xFF2A2A33);

		int size = height - 8;
		int imageX = x + 5;
		int imageY = top + 4;
		RemoteImage avatar = RemoteImage.of(About.AVATAR_URL);
		Identifier texture = avatar == null ? null : avatar.texture();
		if (texture != null && avatar.width() > 0 && avatar.height() > 0) {
			painter.image(texture, imageX, imageY, size, size, avatar.width(), avatar.height());
		} else {
			Shapes.roundRect(painter, imageX, imageY, imageX + size, imageY + size, 4, 0x33FFFFFF);
		}

		int textX = imageX + size + 7;
		int textWidth = Math.max(20, width - (textX - x) - 8);
		int aboutY = drawWrapped(graphics, About.AUTHOR, textX, top + 5, textWidth, 0xFFFFFFFF);
		drawWrapped(graphics, About.NAME + " " + About.VERSION, textX, aboutY + 2, textWidth,
				PlayerOverlay.ACCENT);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 0) {
			int index = categoryAt(event.x(), event.y());
			if (index >= 0) {
				category = index;
				scroll = 0;
				editing = null;
				hideValueBox();
				status = "";
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	private int categoryAt(double mouseX, double mouseY) {
		int left = sidebarLeft();
		int right = left + sidebarWidth();
		if (mouseX < left || mouseX > right) {
			return -1;
		}
		int y = panelTop() + 2;
		for (int index = 0; index < CATEGORIES.length; index++) {
			if (mouseY >= y && mouseY < y + TAB_HEIGHT - 2) {
				return index;
			}
			y += TAB_HEIGHT;
		}
		return -1;
	}

	@Override
	protected String hintLine() {
		return "клик по строке - изменить, esc - назад";
	}

	@Override
	protected void onRowClicked(int index) {
		List<Row> list = visible();
		if (index < 0 || index >= list.size()) {
			return;
		}
		Row row = list.get(index);
		if (row.setter != null) {
			editing = row;
			String current = row.raw.get();
			valueBox.visible = true;
			valueBox.active = true;
			valueBox.setValue(current == null ? "" : current);
			valueBox.setFocused(true);
			setFocused(valueBox);
			status = row.name + " · enter сохраняет";
			return;
		}
		row.action.run();
		ConfigManager.save();
		if (row.category < SUPPORT) {
			status = row.name + ": " + row.value.get();
		}
	}

	@Override
	protected String statusLine() {
		return status;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int keyCode = event.key();
		if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
				&& editing != null && valueBox != null) {
			editing.setter.accept(valueBox.getValue().trim());
			ConfigManager.save();
			status = editing.name + " сохранён";
			editing = null;
			valueBox.setValue("");
			hideValueBox();
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_ESCAPE && editing != null) {
			editing = null;
			hideValueBox();
			status = "";
			return true;
		}
		return super.keyPressed(event);
	}

	private void hideValueBox() {
		if (valueBox == null) {
			return;
		}
		valueBox.setValue("");
		valueBox.setFocused(false);
		valueBox.visible = false;
		valueBox.active = false;
		if (getFocused() == valueBox) {
			setFocused(null);
		}
	}

	@Override
	public void onClose() {
		ConfigManager.save();
		this.minecraft.gui.setScreen(parent);
	}

	private static final class Row {
		private String name;
		private Supplier<String> value;
		private Supplier<String> raw;
		private Runnable action;
		private Consumer<String> setter;
		private int category;
	}
}
