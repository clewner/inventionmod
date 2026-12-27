package inventionmod.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Draws an empty window in the style of Minecraft's own, in any size. */
class Panels {
	static final int DARK_TEXT = 0xFF404040;
	private static final int BLACK = 0xFF000000;
	private static final int BACKGROUND = 0xFFC6C6C6;
	private static final int LIGHT_EDGE = 0xFFFFFFFF;
	private static final int DARK_EDGE = 0xFF555555;

	static void draw(GuiGraphicsExtractor graphics, int left, int top, int width, int height) {
		int right = left + width;
		int bottom = top + height;
		graphics.fill(left + 1, top, right - 1, bottom, BLACK);
		graphics.fill(left, top + 1, right, bottom - 1, BLACK);
		graphics.fill(left + 1, top + 1, right - 1, bottom - 1, DARK_EDGE);
		graphics.fill(left + 1, top + 1, right - 3, bottom - 3, LIGHT_EDGE);
		graphics.fill(left + 3, top + 3, right - 3, bottom - 3, BACKGROUND);
	}
}
