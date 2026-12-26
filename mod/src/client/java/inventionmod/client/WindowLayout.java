package inventionmod.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;

import inventionmod.player.KeyNames;
import inventionmod.window.WindowContent;
import inventionmod.window.WindowElement;

/** Works out where each thing in the window of an invention goes. Things are below each other, except in a row. */
class WindowLayout {
	static final int LINE_HEIGHT = 10;
	private static final int BUTTON_HEIGHT = 18;
	private static final int METER_HEIGHT = 12;
	private static final int PICTURE_SIZE = 32;
	private static final int ITEM_SIZE = 16;
	private static final int DISTANCE = 4;

	/** One thing in the window, measured from the top left corner of the area. */
	record Place(WindowElement element, int x, int y, int width, int height) {
	}

	private final Font font;
	private final List<Place> places = new ArrayList<>();
	private int height;

	WindowLayout(Font font, WindowContent content, int width) {
		this.font = font;
		for (WindowElement element : content.elements) {
			List<WindowElement> row = element.type.equals("row") ? element.elements : List.of(element);
			height += addRow(row, width) + DISTANCE;
		}
	}

	private int addRow(List<WindowElement> row, int width) {
		int itemWidth = (width - DISTANCE * (row.size() - 1)) / row.size();
		int rowHeight = 0;
		for (WindowElement element : row) {
			rowHeight = Math.max(rowHeight, heightOf(element, itemWidth));
		}
		int x = 0;
		for (WindowElement element : row) {
			int elementHeight = heightOf(element, itemWidth);
			places.add(new Place(element, x, height + (rowHeight - elementHeight) / 2, itemWidth, elementHeight));
			x += itemWidth + DISTANCE;
		}
		return rowHeight;
	}

	private int heightOf(WindowElement element, int width) {
		return switch (element.type) {
			case "text" -> font.split(KeyNames.fillIn(element.text), width).size() * LINE_HEIGHT;
			case "meter" -> METER_HEIGHT;
			case "picture" -> Math.min(PICTURE_SIZE, width);
			case "item" -> ITEM_SIZE;
			default -> BUTTON_HEIGHT;
		};
	}

	List<Place> places() {
		return places;
	}

	int height() {
		return height;
	}
}
