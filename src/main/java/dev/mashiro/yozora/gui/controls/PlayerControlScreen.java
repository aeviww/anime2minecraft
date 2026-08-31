package dev.mashiro.yozora.gui.controls;

import dev.mashiro.yozora.YozoraClient;
import dev.mashiro.yozora.config.ConfigManager;
import dev.mashiro.yozora.gui.OverlayEditScreen;
import dev.mashiro.yozora.player.KeepPlayingScreen;
import dev.mashiro.yozora.player.PlayerManager;
import dev.mashiro.yozora.render.GuiPainter;
import dev.mashiro.yozora.render.PlayerOverlay;
import dev.mashiro.yozora.render.controls.ControlAction;
import dev.mashiro.yozora.render.controls.ControlCommands;
import dev.mashiro.yozora.render.controls.ControlLayout;
import dev.mashiro.yozora.render.controls.ControlPainter;
import dev.mashiro.yozora.render.controls.HoverControls;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public final class PlayerControlScreen extends Screen implements KeepPlayingScreen {
	private final Screen parent;

	public PlayerControlScreen(Screen parent) {
		super(Component.translatable("aniyume.gui.controls_title"));
		this.parent = parent;
	}

	private int screenW() {
		Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
		int value = client != null && client.getWindow() != null
				? client.getWindow().getGuiScaledWidth() : 0;
		return Math.max(200, value > 0 ? value : this.width);
	}

	private int screenH() {
		Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
		int value = client != null && client.getWindow() != null
				? client.getWindow().getGuiScaledHeight() : 0;
		return Math.max(120, value > 0 ? value : this.height);
	}

	private int[] rect() {
		return PlayerOverlay.bounds(screenW(), screenH());
	}

	@Override
	protected void init() {
		ConfigManager.get().overlayVisible = true;

		HoverControls.menuOpen(true);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		YozoraClient.playerManager().tickRender();

		GuiPainter painter = new GuiPainter(graphics);
		PlayerOverlay.renderHud(painter, screenW(), screenH(), false);

		int[] rect = rect();
		if (ControlLayout.hovered(mouseX, mouseY, rect)) {
			ControlPainter.render(painter, rect, mouseX, mouseY);
			return;
		}
		String hint = "esc - вернуться в игру";
		graphics.text(this.font, hint, Math.max(4, (screenW() - this.font.width(hint)) / 2),
				screenH() - 18, 0xFFB9B9C6, true);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() != 0) {
			return super.mouseClicked(event, doubleClick);
		}
		int[] rect = rect();
		PlayerManager manager = YozoraClient.playerManager();
		ControlAction action = ControlLayout.hit(event.x(), event.y(), rect);
		if (action != null) {
			ControlCommands.apply(action, manager);
			if (action == ControlAction.STOP) {
				onClose();
			}
			return true;
		}
		if (ControlLayout.onProgress(event.x(), event.y(), rect)) {
			ControlCommands.seekToFraction(manager, ControlLayout.fraction(event.x(), rect));
			return true;
		}

		if (PlayerOverlay.inside(event.x(), event.y(), rect)) {
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (scrollY != 0 && PlayerOverlay.inside(mouseX, mouseY, rect())) {
			YozoraClient.playerManager().adjustVolume(scrollY > 0 ? 5 : -5);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_M) {
			HoverControls.menuOpen(false);
			this.minecraft.gui.setScreen(new OverlayEditScreen(parent));
			return true;
		}
		if (ControlKeys.handle(event.key(), YozoraClient.playerManager())) {
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		HoverControls.menuOpen(false);
		ConfigManager.save();
		this.minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
