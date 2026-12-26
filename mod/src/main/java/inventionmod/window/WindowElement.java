package inventionmod.window;

import java.util.ArrayList;
import java.util.List;

/** One thing in the window of an invention. Which fields matter depends on the type. */
public class WindowElement {
	public static final List<String> TYPES = List.of("text", "button", "meter", "picture", "item", "input", "row");

	public String type = "";
	/** The name of a button or an input, for the invention itself. */
	public String id = "";
	/** The words on it. For an input, the hint that shows while it is empty. */
	public String text = "";
	public String color = "";
	/** How full a meter is, from 0 to 1. */
	public double filled;
	public String texture = "";
	/** The Minecraft id of an item to show. */
	public String item = "";
	public int count = 1;
	public boolean isDisabled;
	/** Only for a row: the things that are next to each other. */
	public List<WindowElement> elements = new ArrayList<>();

	private static WindowElement make(String type) {
		WindowElement element = new WindowElement();
		element.type = type;
		return element;
	}

	public static WindowElement text(String text) {
		WindowElement element = make("text");
		element.text = text;
		return element;
	}

	public static WindowElement button(String id, String text) {
		WindowElement element = make("button");
		element.id = id;
		element.text = text;
		return element;
	}

	public static WindowElement meter(double filled, int color, String text) {
		WindowElement element = make("meter");
		element.filled = filled;
		element.text = text;
		return element.color(color);
	}

	/** One of the invention's own textures. */
	public static WindowElement picture(String textureId) {
		WindowElement element = make("picture");
		element.texture = textureId;
		return element;
	}

	public static WindowElement item(String itemId, int count) {
		WindowElement element = make("item");
		element.item = itemId;
		element.count = count;
		return element;
	}

	public static WindowElement input(String id, String hint) {
		WindowElement element = make("input");
		element.id = id;
		element.text = hint;
		return element;
	}

	public static WindowElement row(WindowElement... elements) {
		WindowElement element = make("row");
		element.elements.addAll(List.of(elements));
		return element;
	}

	/** Such as 0xff8800. */
	public WindowElement color(int color) {
		this.color = String.format("#%06x", color & 0xFFFFFF);
		return this;
	}

	/** A button that is grey and cannot be pressed. */
	public WindowElement disabled(boolean isDisabled) {
		this.isDisabled = isDisabled;
		return this;
	}
}
