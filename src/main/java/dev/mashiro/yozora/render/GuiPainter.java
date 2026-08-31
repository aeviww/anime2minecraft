package dev.mashiro.yozora.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public final class GuiPainter implements Painter {
	private final GuiGraphicsExtractor graphics;

	public GuiPainter(GuiGraphicsExtractor graphics) {
		this.graphics = graphics;
	}

	public GuiGraphicsExtractor graphics() {
		return graphics;
	}

	@Override
	public void rect(int x1, int y1, int x2, int y2, int argb) {
		graphics.fill(x1, y1, x2, y2, argb);
	}

	@Override
	public void image(Identifier texture, int x, int y, int width, int height,
					  int textureWidth, int textureHeight) {
		TextureBlitter.blit(graphics, texture, x, y, width, height, textureWidth, textureHeight);
	}

	@Override
	public void label(String text, int x, int y, int argb) {
		graphics.text(Minecraft.getInstance().font, text, x, y, argb, true);
	}

	@Override
	public int textWidth(String text) {
		return Minecraft.getInstance().font.width(text);
	}

	@Override
	public void smallLabel(String text, int x, int y, int argb) {
		SmallText.draw(graphics, text, x, y, argb);
	}

	@Override
	public int smallTextWidth(String text) {
		return SmallText.width(text);
	}

	@Override
	public int smallLineHeight() {
		return SmallText.lineHeight();
	}

	@Override
	public int lineHeight() {
		return Minecraft.getInstance().font.lineHeight;
	}
}
