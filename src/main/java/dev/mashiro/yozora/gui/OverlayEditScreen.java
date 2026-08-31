package dev.mashiro.yozora.gui;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.config.YozoraConfig;
import dev.mashiro.yozora.render.GuiPainter;
import dev.mashiro.yozora.render.PlayerOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public final class OverlayEditScreen extends Screen {
	private int screenW() {
		net.minecraft.client.Minecraft client = this.minecraft != null
				? this.minecraft : net.minecraft.client.Minecraft.getInstance();
		int value = client != null && client.getWindow() != null
				? client.getWindow().getGuiScaledWidth() : 0;
		return Math.max(200, value > 0 ? value : this.width);
	}

	private int screenH() {
		net.minecraft.client.Minecraft client = this.minecraft != null
				? this.minecraft : net.minecraft.client.Minecraft.getInstance();
		int value = client != null && client.getWindow() != null
				? client.getWindow().getGuiScaledHeight() : 0;
		return Math.max(120, value > 0 ? value : this.height);
	}

	private static final int SNAP_DISTANCE = 6;

	private final Screen parent;

	private boolean dragging;
	private boolean resizing;
	private double grabOffsetX;
	private double grabOffsetY;

	public OverlayEditScreen(Screen parent) {
		super(Component.translatable("aniyume.gui.move_title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int buttonWidth = 110;
		int y = 8;
		addRenderableWidget(Button.builder(Component.translatable("aniyume.gui.snap_bottom_right"),
				button -> snapBottomRight()).bounds(8, y, buttonWidth, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("aniyume.gui.smaller"),
				button -> resizeBy(-0.02f)).bounds(8, y + 24, 52, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("aniyume.gui.bigger"),
				button -> resizeBy(0.02f)).bounds(66, y + 24, 52, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("aniyume.gui.done"),
				button -> onClose()).bounds(8, y + 48, buttonWidth, 20).build());
	}

	private void snapBottomRight() {
		YozoraConfig cfg = ConfigManager.get();
		int width = Math.max(PlayerOverlay.MIN_WIDTH, Math.round(cfg.overlayWidth * screenW()));
		float heightFraction = PlayerOverlay.totalHeight(width) / (float) screenH();
		cfg.snapBottomRight(heightFraction);
		ConfigManager.save();
	}

	private void resizeBy(float delta) {
		YozoraConfig cfg = ConfigManager.get();
		cfg.overlayWidth = Math.clamp(cfg.overlayWidth + delta, 0.12f, 1.0f);
		ConfigManager.save();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.fill(0, 0, screenW(), screenH(), 0x50101014);

		YozoraClient.playerManager().tickRender();
		PlayerOverlay.renderHud(new GuiPainter(graphics), screenW(), screenH(), true);

		YozoraConfig cfg = ConfigManager.get();
		int[] rect = PlayerOverlay.bounds(screenW(), screenH());
		String info = Math.round(cfg.overlayWidth * 100) + "% ширины · " + rect[2] + "x" + rect[3] + " px";
		graphics.text(this.font, info, 8, screenH() - 20, 0xFFB9B9C6, true);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mouseX = event.x();
		double mouseY = event.y();
		if (event.button() == 0) {
			int[] rect = PlayerOverlay.bounds(screenW(), screenH());
			if (PlayerOverlay.inResizeHandle(mouseX, mouseY, rect)) {
				resizing = true;
				return true;
			}
			if (PlayerOverlay.inside(mouseX, mouseY, rect)) {
				dragging = true;
				grabOffsetX = mouseX - rect[0];
				grabOffsetY = mouseY - rect[1];
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		double mouseX = event.x();
		double mouseY = event.y();
		YozoraConfig cfg = ConfigManager.get();
		if (resizing) {
			int[] rect = PlayerOverlay.bounds(screenW(), screenH());
			double newWidth = Math.max(PlayerOverlay.MIN_WIDTH, mouseX - rect[0]);
			cfg.overlayWidth = Math.clamp((float) (newWidth / screenW()), 0.12f, 1.0f);
			return true;
		}
		if (dragging) {
			int width = Math.max(PlayerOverlay.MIN_WIDTH, Math.round(cfg.overlayWidth * screenW()));
			int height = PlayerOverlay.totalHeight(width);
			double x = mouseX - grabOffsetX;
			double y = mouseY - grabOffsetY;
			if (cfg.snapToEdges) {
				if (x < SNAP_DISTANCE) {
					x = 2;
				}
				if (y < SNAP_DISTANCE) {
					y = 2;
				}
				if (x + width > screenW() - SNAP_DISTANCE) {
					x = screenW() - width - 2;
				}
				if (y + height > screenH() - SNAP_DISTANCE) {
					y = screenH() - height - 2;
				}
			}
			cfg.overlayX = Math.clamp((float) (x / screenW()), 0f, 1f);
			cfg.overlayY = Math.clamp((float) (y / screenH()), 0f, 1f);
			return true;
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging || resizing) {
			dragging = false;
			resizing = false;
			ConfigManager.save();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (scrollY != 0) {
			resizeBy((float) Math.signum(scrollY) * 0.02f);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int keyCode = event.key();
		YozoraConfig cfg = ConfigManager.get();
		float stepX = 1f / Math.max(1, screenW());
		float stepY = 1f / Math.max(1, screenH());
		boolean handled = true;
		switch (keyCode) {
			case GLFW.GLFW_KEY_LEFT -> cfg.overlayX = Math.clamp(cfg.overlayX - stepX, 0f, 1f);
			case GLFW.GLFW_KEY_RIGHT -> cfg.overlayX = Math.clamp(cfg.overlayX + stepX, 0f, 1f);
			case GLFW.GLFW_KEY_UP -> cfg.overlayY = Math.clamp(cfg.overlayY - stepY, 0f, 1f);
			case GLFW.GLFW_KEY_DOWN -> cfg.overlayY = Math.clamp(cfg.overlayY + stepY, 0f, 1f);
			case GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> resizeBy(0.02f);
			case GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> resizeBy(-0.02f);
			case GLFW.GLFW_KEY_R -> snapBottomRight();
			default -> handled = false;
		}
		if (handled) {
			ConfigManager.save();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		ConfigManager.save();
		this.minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
