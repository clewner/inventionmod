package inventionmod.screen;

import java.util.Arrays;

import inventionmod.script.ScriptProblem;

/** The things that a script can do on a player's own screen. A player has at most one of each kind. */
public enum ScreenEffectKind {
	ZOOM("zoom"),
	OVERLAY("overlay"),
	TINT("tint"),
	SHAKE("shake"),
	METER("meter");

	private final String scriptName;

	ScreenEffectKind(String scriptName) {
		this.scriptName = scriptName;
	}

	public static ScreenEffectKind find(String scriptName) {
		return Arrays.stream(values())
				.filter(kind -> kind.scriptName.equals(scriptName))
				.findFirst()
				.orElseThrow(() -> new ScriptProblem("There is no screen effect '" + scriptName
						+ "'. The names are zoom, overlay, tint, shake and meter."));
	}
}
