package inventionmod.screen;

import java.util.Arrays;
import java.util.List;

import inventionmod.script.ScriptProblem;

/** The things that a script can do on a player's own screen. A player has at most one of each kind. */
public enum ScreenEffectKind {
	ZOOM("zoom"),
	OVERLAY("overlay"),
	TINT("tint"),
	SHAKE("shake"),
	METER("meter"),
	/** Lines of text at the side of the screen. */
	PANEL("panel"),
	/** Changes the colors of everything. The text is the name of the filter. */
	FILTER("filter");

	public static final List<String> FILTERS = List.of("gray", "sepia", "green", "warm", "cold", "invert", "pixels", "blur");

	private final String scriptName;

	ScreenEffectKind(String scriptName) {
		this.scriptName = scriptName;
	}

	public static void checkFilter(String name) {
		if (!FILTERS.contains(name)) {
			throw new ScriptProblem("There is no filter '" + name + "'. The names are " + String.join(", ", FILTERS) + ".");
		}
	}

	public static ScreenEffectKind find(String scriptName) {
		return Arrays.stream(values())
				.filter(kind -> kind.scriptName.equals(scriptName))
				.findFirst()
				.orElseThrow(() -> new ScriptProblem("There is no screen effect '" + scriptName
						+ "'. The names are zoom, overlay, tint, shake, meter, panel and filter."));
	}
}
