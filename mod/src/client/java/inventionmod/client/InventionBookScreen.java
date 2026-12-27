package inventionmod.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import inventionmod.ModContent;
import inventionmod.book.BookPackets.BookEntry;
import inventionmod.book.BookPackets.BookPart;

/** The Book of Inventions: a list on the left, and the recipe of the chosen invention on the right. */
public class InventionBookScreen extends Screen {
	private static final Identifier SLOT_FRAME = Identifier.withDefaultNamespace("container/slot");
	private static final int WIDTH = 276;
	private static final int HEIGHT = 206;
	private static final int MARGIN = 8;
	private static final int LIST_TOP = 20;
	private static final int LIST_WIDTH = 122;
	private static final int ROW_HEIGHT = 20;
	private static final int VISIBLE_ROWS = 9;
	private static final int DETAILS_LEFT = MARGIN + LIST_WIDTH + 8;
	private static final int DETAILS_WIDTH = WIDTH - DETAILS_LEFT - MARGIN;
	private static final int GRID_TOP = HEIGHT - 62;
	private static final int SLOT_SIZE = 18;
	private static final int LINE_HEIGHT = 10;
	private static final int CHOSEN_COLOR = 0xFFE8E8FF;
	private static final int ROW_COLOR = 0xFFB4B4B4;
	private static final int BAR_COLOR = 0xFF707070;

	private final List<BookEntry> entries = new ArrayList<>();
	private int chosenIndex;
	private int firstVisibleRow;
	private int left;
	private int top;

	private InventionBookScreen() {
		super(ModContent.BOOK.getName(ModContent.BOOK.getDefaultInstance()));
	}

	static void receive(BookPart part) {
		Minecraft client = Minecraft.getInstance();
		if (part.isFirst()) {
			client.gui.setScreen(new InventionBookScreen());
		}
		if (client.gui.screen() instanceof InventionBookScreen screen) {
			screen.entries.addAll(part.entries());
		}
	}

	@Override
	protected void init() {
		left = (width - WIDTH) / 2;
		top = (height - HEIGHT) / 2;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		Panels.draw(graphics, left, top, WIDTH, HEIGHT);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.text(font, title, left + MARGIN, top + 7, Panels.DARK_TEXT, false);
		if (entries.isEmpty()) {
			Component text = Component.translatable("inventionmod.book.empty");
			drawLines(graphics, text, left + MARGIN, top + LIST_TOP + 4, WIDTH - 2 * MARGIN, VISIBLE_ROWS);
			return;
		}
		drawList(graphics);
		drawDetails(graphics, entries.get(chosenIndex));
	}

	private void drawList(GuiGraphicsExtractor graphics) {
		int rowCount = Math.min(VISIBLE_ROWS, entries.size());
		for (int row = 0; row < rowCount; row++) {
			int index = firstVisibleRow + row;
			int rowLeft = left + MARGIN;
			int rowTop = top + LIST_TOP + row * ROW_HEIGHT;
			int color = index == chosenIndex ? CHOSEN_COLOR : ROW_COLOR;
			graphics.fill(rowLeft, rowTop, rowLeft + LIST_WIDTH, rowTop + ROW_HEIGHT - 1, color);
			ItemStack stack = entries.get(index).result();
			graphics.item(stack, rowLeft + 2, rowTop + 1);
			// A name that is too long ends at the edge. The whole name is on the right.
			String name = font.plainSubstrByWidth(stack.getHoverName().getString(), LIST_WIDTH - 24);
			graphics.text(font, name, rowLeft + 21, rowTop + 6, Panels.DARK_TEXT, false);
		}
		if (entries.size() > VISIBLE_ROWS) {
			drawScrollBar(graphics);
		}
	}

	private void drawScrollBar(GuiGraphicsExtractor graphics) {
		int listHeight = VISIBLE_ROWS * ROW_HEIGHT;
		int barHeight = Math.max(8, listHeight * VISIBLE_ROWS / entries.size());
		int barTop = top + LIST_TOP + (listHeight - barHeight) * firstVisibleRow / lastFirstRow();
		int barLeft = left + MARGIN + LIST_WIDTH + 2;
		graphics.fill(barLeft, barTop, barLeft + 2, barTop + barHeight, BAR_COLOR);
	}

	private int lastFirstRow() {
		return Math.max(0, entries.size() - VISIBLE_ROWS);
	}

	private void drawDetails(GuiGraphicsExtractor graphics, BookEntry entry) {
		int detailsLeft = left + DETAILS_LEFT;
		int y = drawLines(graphics, entry.result().getHoverName(), detailsLeft, top + LIST_TOP, DETAILS_WIDTH, 2) + 4;
		ItemLore description = entry.result().getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
		List<FormattedCharSequence> axisLines = new ArrayList<>();
		for (Component line : entry.axes()) {
			axisLines.addAll(font.split(line, DETAILS_WIDTH));
		}
		int axesTop = top + GRID_TOP - 5 - axisLines.size() * LINE_HEIGHT;
		for (Component line : description.lines()) {
			int lineCount = (axesTop - y) / LINE_HEIGHT;
			y = drawLines(graphics, line.copy().withColor(Panels.DARK_TEXT & 0xFFFFFF), detailsLeft, y, DETAILS_WIDTH, lineCount);
		}

		for (int index = 0; index < axisLines.size(); index++) {
			graphics.text(font, axisLines.get(index), detailsLeft, axesTop + index * LINE_HEIGHT, Panels.DARK_TEXT, false);
		}

		List<ItemStack> ingredients = entry.ingredients();
		int gridTop = top + GRID_TOP;
		for (int place = 0; place < 9; place++) {
			int column = place % 3;
			int row = place / 3;
			int index = row * entry.columns() + column;
			boolean isUsed = column < entry.columns() && index < ingredients.size();
			ItemStack stack = isUsed ? ingredients.get(index) : ItemStack.EMPTY;
			drawSlot(graphics, stack, detailsLeft + column * SLOT_SIZE, gridTop + row * SLOT_SIZE);
		}
		graphics.text(font, "\u2192", detailsLeft + 3 * SLOT_SIZE + 7, gridTop + SLOT_SIZE + 5, Panels.DARK_TEXT, false);
		drawSlot(graphics, entry.result(), detailsLeft + 3 * SLOT_SIZE + 22, gridTop + SLOT_SIZE);
	}

	private void drawSlot(GuiGraphicsExtractor graphics, ItemStack stack, int slotLeft, int slotTop) {
		graphics.blitSprite(GuiPipeline.TEXTURED, SLOT_FRAME, slotLeft, slotTop, SLOT_SIZE, SLOT_SIZE);
		if (stack.isEmpty()) {
			return;
		}
		graphics.item(stack, slotLeft + 1, slotTop + 1);
		graphics.itemDecorations(font, stack, slotLeft + 1, slotTop + 1);
		int mouseX = graphics.mouseX();
		int mouseY = graphics.mouseY();
		boolean isHovered = mouseX >= slotLeft && mouseX < slotLeft + SLOT_SIZE && mouseY >= slotTop && mouseY < slotTop + SLOT_SIZE;
		if (isHovered) {
			graphics.setTooltipForNextFrame(font, stack, mouseX, mouseY);
		}
	}

	/** Returns where the next text can start. */
	private int drawLines(GuiGraphicsExtractor graphics, Component text, int x, int y, int lineWidth, int mostLines) {
		List<FormattedCharSequence> lines = font.split(text, lineWidth);
		int nextY = y;
		for (int index = 0; index < Math.min(mostLines, lines.size()); index++) {
			graphics.text(font, lines.get(index), x, nextY, Panels.DARK_TEXT, false);
			nextY += LINE_HEIGHT;
		}
		return nextY;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
		double x = event.x() - left - MARGIN;
		double y = event.y() - top - LIST_TOP;
		if (x >= 0 && x < LIST_WIDTH && y >= 0 && y < VISIBLE_ROWS * ROW_HEIGHT) {
			int index = firstVisibleRow + (int) (y / ROW_HEIGHT);
			if (index < entries.size()) {
				chosenIndex = index;
				return true;
			}
		}
		return super.mouseClicked(event, isDoubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		firstVisibleRow = Math.clamp(firstVisibleRow - (int) Math.signum(scrollY), 0, lastFirstRow());
		return true;
	}
}
