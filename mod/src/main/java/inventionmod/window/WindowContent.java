package inventionmod.window;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import inventionmod.invention.Invention;
import inventionmod.script.ScriptProblem;

/** What the window of an invention shows, from top to bottom. */
public class WindowContent {
	private static final Gson GSON = new Gson();
	private static final int MOST_ROWS = 10;
	private static final int MOST_IN_A_ROW = 6;
	private static final int LONGEST_TITLE = 40;
	private static final int LONGEST_TEXT = 300;

	public static final StreamCodec<ByteBuf, WindowContent> CODEC =
			ByteBufCodecs.stringUtf8(30_000).map(json -> GSON.fromJson(json, WindowContent.class), WindowContent::toJson);

	public String title = "";
	/** Whether the item storage is below the other things. */
	public boolean showsStorage;
	public List<WindowElement> elements = new ArrayList<>();

	/** The server fills these in. */
	String inventionId = "";
	int storageSlots;

	/** Gson needs this one. */
	public WindowContent() {
	}

	public WindowContent(String title) {
		this.title = title;
	}

	public WindowContent add(WindowElement element) {
		elements.add(element);
		return this;
	}

	public WindowContent showStorage() {
		showsStorage = true;
		return this;
	}

	public static WindowContent read(String json) {
		try {
			WindowContent content = GSON.fromJson(json, WindowContent.class);
			if (content == null) {
				throw new ScriptProblem("openWindow needs an object such as {title: \"Radio\", elements: []}.");
			}
			return content;
		} catch (JsonParseException problem) {
			throw new ScriptProblem("openWindow could not read its window: " + problem.getMessage());
		}
	}

	String toJson() {
		return GSON.toJson(this);
	}

	public String inventionId() {
		return inventionId;
	}

	public int storageSlots() {
		return storageSlots;
	}

	/** Checks everything that the invention wrote, and adds what the player's game has to know. */
	void prepare(Invention invention) {
		inventionId = invention.id;
		storageSlots = showsStorage ? invention.definition.storageSlots : 0;
		if (showsStorage && storageSlots == 0) {
			throw new ScriptProblem("This window shows the storage, but the invention's storageSlots is 0.");
		}
		if (title == null || title.length() > LONGEST_TITLE) {
			throw new ScriptProblem("A window needs a title of at most " + LONGEST_TITLE + " characters.");
		}
		if (elements == null || elements.size() > MOST_ROWS) {
			throw new ScriptProblem("A window can have at most " + MOST_ROWS + " elements below each other.");
		}
		Set<String> ids = new HashSet<>();
		for (WindowElement element : elements) {
			check(element, invention, ids, true);
		}
	}

	private static void check(WindowElement element, Invention invention, Set<String> ids, boolean mayBeRow) {
		if (element == null || !WindowElement.TYPES.contains(element.type)) {
			throw new ScriptProblem("The type of a window element must be one of " + WindowElement.TYPES + ".");
		}
		if (element.text == null || element.text.length() > LONGEST_TEXT) {
			throw new ScriptProblem("The text of a window element can have at most " + LONGEST_TEXT + " characters.");
		}
		if (element.color == null || !element.color.isEmpty() && !element.color.matches("#[0-9a-fA-F]{6}")) {
			throw new ScriptProblem("The color '" + element.color + "' must look like #a1b2c3.");
		}
		boolean needsId = element.type.equals("button") || element.type.equals("input");
		if (needsId && (element.id == null || element.id.isEmpty() || element.id.length() > 64 || !ids.add(element.id))) {
			throw new ScriptProblem("Each button and input of a window needs its own id.");
		}
		if (element.type.equals("picture")
				&& invention.definition.textures.stream().noneMatch(texture -> texture.id.equals(element.texture))) {
			throw new ScriptProblem("There is no texture '" + element.texture + "' for the window.");
		}
		if (element.type.equals("item")) {
			Identifier itemId = Identifier.tryParse(String.valueOf(element.item));
			if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) {
				throw new ScriptProblem("There is no item called '" + element.item + "'.");
			}
		}
		if (element.type.equals("row")) {
			if (!mayBeRow || element.elements == null || element.elements.isEmpty() || element.elements.size() > MOST_IN_A_ROW) {
				throw new ScriptProblem("A row has 1 to " + MOST_IN_A_ROW + " elements, and no rows inside.");
			}
			for (WindowElement inner : element.elements) {
				check(inner, invention, ids, false);
			}
		}
	}

	/** Finds a button that can be pressed, or an input. */
	boolean has(String type, String id) {
		for (WindowElement element : elements) {
			List<WindowElement> candidates = element.type.equals("row") ? element.elements : List.of(element);
			for (WindowElement candidate : candidates) {
				if (candidate.type.equals(type) && candidate.id.equals(id) && !candidate.isDisabled) {
					return true;
				}
			}
		}
		return false;
	}
}
