package dev.mashiro.yozora.gui.detail;

import dev.mashiro.yozora.render.GuiPainter;
import dev.mashiro.yozora.render.Icons;
import dev.mashiro.yozora.render.Kaomoji;
import dev.mashiro.yozora.render.PlayerOverlay;
import dev.mashiro.yozora.render.RemoteImage;
import dev.mashiro.yozora.render.icon.IconTexture;
import dev.mashiro.yozora.source.detail.AnimeDetails;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

public final class DetailHeader {
	public static final int POSTER_WIDTH = 58;
	public static final int POSTER_HEIGHT = 82;
	public static final int EXPANDED_LINES = 14;

	private static final int PANEL = 0x66101014;
	private static final int LINE = 9;
	private static final int MAX_WRAP = 200;

	private DetailHeader() {
	}

	public static int height(Font font, AnimeDetails details, int width, boolean expanded) {
		if (!expanded || details == null) {
			return POSTER_HEIGHT;
		}
		int textWidth = Math.max(40, width - POSTER_WIDTH - 8);
		int used = usedLines(font, details, textWidth);
		int lines = DetailText.wrap(font, details.description, textWidth, EXPANDED_LINES).size();
		return Math.max(POSTER_HEIGHT, used * LINE + lines * LINE + 12);
	}

	private static int usedLines(Font font, AnimeDetails details, int textWidth) {
		int used = countLines(font, details.title, textWidth - 12);
		used += countLines(font, details.originalTitle, textWidth);
		used += countLines(font, ratings(details), textWidth - 12);
		used += countLines(font, meta(details), textWidth - 12);
		if (!details.genres.isEmpty()) {
			used += countLines(font, DetailText.join(details.genres, ", ", 6), textWidth - 12);
		}
		return Math.max(1, used);
	}

	private static int countLines(Font font, String text, int width) {
		if (text == null || text.isBlank()) {
			return 0;
		}
		return Math.max(1, DetailText.wrap(font, text, width, MAX_WRAP).size());
	}

	private static int draw(GuiGraphicsExtractor graphics, Font font, String text, int x, int y,
							int width, int color) {
		int lineY = y;
		for (String part : DetailText.wrap(font, text, width, MAX_WRAP)) {
			graphics.text(font, part, x, lineY, color, true);
			lineY += LINE;
		}
		return lineY;
	}

	public static int render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width,
							 AnimeDetails details, RemoteImage poster, String fallbackTitle,
							 boolean expanded) {
		int boxHeight = height(font, details, width, expanded);
		graphics.fill(x - 2, y - 2, x + width + 2, y + boxHeight + 2, PANEL);
		poster(graphics, x, y, poster);

		GuiPainter painter = new GuiPainter(graphics);
		int textX = x + POSTER_WIDTH + 6;
		int textWidth = Math.max(40, width - POSTER_WIDTH - 8);
		int line = y;

		String title = details == null || details.title.isBlank() ? fallbackTitle : details.title;
		IconTexture.draw(painter, IconTexture.SPARKLE, textX, line);
		line = draw(graphics, font, title, textX + 12, line, textWidth - 12, 0xFFFFFFFF) + 1;

		if (details == null) {
			graphics.text(font, Kaomoji.loading() + "  гружу инфу...", textX, line + 4,
					PlayerOverlay.DIM, true);
			return boxHeight;
		}

		if (!details.originalTitle.isBlank()) {
			line = draw(graphics, font, details.originalTitle, textX, line, textWidth, 0xFF9C9CB0);
		}

		String ratings = ratings(details);
		if (!ratings.isBlank()) {
			IconTexture.draw(painter, IconTexture.STAR, textX, line);
			line = draw(graphics, font, ratings, textX + 12, line, textWidth - 12, 0xFFFFD86E);
		}

		String meta = meta(details);
		if (!meta.isBlank()) {
			IconTexture.draw(painter, IconTexture.TV, textX, line);
			line = draw(graphics, font, meta, textX + 12, line, textWidth - 12, 0xFF9BE7C4);
		}

		if (!details.genres.isEmpty()) {
			IconTexture.draw(painter, IconTexture.HEART, textX, line);
			String genres = DetailText.join(details.genres, ", ", 6);
			line = draw(graphics, font, genres, textX + 12, line, textWidth - 12, 0xFFC8A8FF);
		}

		int room = (y + boxHeight) - line;
		int maxLines = expanded ? EXPANDED_LINES : Math.max(0, room / LINE);
		List<String> description = DetailText.wrap(font, details.description, textWidth, maxLines);
		for (String text : description) {
			graphics.text(font, text, textX, line, 0xFFCFCFDA, true);
			line += LINE;
		}

		if (truncated(font, details, textWidth, maxLines)) {
			IconTexture.draw(painter, expanded ? IconTexture.COLLAPSE : IconTexture.EXPAND,
					x + width - 12, y + boxHeight - 10);
		}
		return boxHeight;
	}

	private static boolean truncated(Font font, AnimeDetails details, int textWidth, int maxLines) {
		if (details == null || details.description == null || details.description.isBlank()) {
			return false;
		}
		return DetailText.wrap(font, details.description, textWidth, MAX_WRAP).size() > maxLines;
	}

	public static String ratings(AnimeDetails details) {
		List<String> parts = new ArrayList<>();
		for (AnimeDetails.Rating rating : details.ratings) {
			parts.add(rating.source.toLowerCase() + " " + rating.value);
		}
		if (parts.isEmpty()) {
			return "";
		}
		return DetailText.join(parts, "   ", 4);
	}

	private static String meta(AnimeDetails details) {
		List<String> parts = new ArrayList<>();
		if (!details.type.isBlank()) {
			parts.add(details.type);
		}
		if (!details.year.isBlank()) {
			parts.add(details.year);
		}
		if (!details.episodesText.isBlank()) {
			parts.add(details.episodesText);
		}
		if (!details.status.isBlank()) {
			parts.add(details.status);
		}
		if (!details.ageRating.isBlank()) {
			parts.add(details.ageRating);
		}
		if (!details.studio.isBlank()) {
			parts.add(details.studio);
		}
		return DetailText.join(parts, " " + Icons.DOT + " ", 6);
	}

	private static void poster(GuiGraphicsExtractor graphics, int x, int y, RemoteImage poster) {
		graphics.fill(x, y, x + POSTER_WIDTH, y + POSTER_HEIGHT, 0xFF1A1A22);
		Identifier texture = poster == null ? null : poster.texture();
		GuiPainter painter = new GuiPainter(graphics);
		if (texture == null || poster.width() <= 0 || poster.height() <= 0) {
			String face = poster != null && poster.failed() ? Kaomoji.error() : Kaomoji.loading();
			int faceWidth = painter.textWidth(face);
			painter.label(face, x + Math.max(2, (POSTER_WIDTH - faceWidth) / 2),
					y + POSTER_HEIGHT / 2 - 4, PlayerOverlay.DIM);
			return;
		}
		float scale = Math.min(POSTER_WIDTH / (float) poster.width(), POSTER_HEIGHT / (float) poster.height());
		int drawWidth = Math.max(1, Math.round(poster.width() * scale));
		int drawHeight = Math.max(1, Math.round(poster.height() * scale));
		int drawX = x + (POSTER_WIDTH - drawWidth) / 2;
		int drawY = y + (POSTER_HEIGHT - drawHeight) / 2;
		painter.image(texture, drawX, drawY, drawWidth, drawHeight, poster.width(), poster.height());
	}
}
