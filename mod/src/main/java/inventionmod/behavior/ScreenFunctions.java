package inventionmod.behavior;

import java.util.List;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import inventionmod.invention.Invention;
import inventionmod.screen.ScreenEffect;
import inventionmod.screen.ScreenEffectKind;
import inventionmod.screen.ScreenEffects;
import inventionmod.script.ScriptArguments;
import inventionmod.script.ScriptHandle;
import inventionmod.script.ScriptProblem;
import inventionmod.visual.Visuals;

/** Everything a script can do on a player's screen. */
class ScreenFunctions {
	private static final int LONGEST_SECONDS = 600;
	private static final int LONGEST_METER_TEXT = 24;

	private final Behavior behavior;
	private final ServerPlayer player;

	ScreenFunctions(Behavior behavior, ServerPlayer player) {
		this.behavior = behavior;
		this.player = player;
	}

	void addTo(ScriptHandle handle) {
		handle.addFunction("zoom", arguments ->
				show(ScreenEffectKind.ZOOM, "", 0, arguments.numberBetween(0, 1, 10), arguments, 1));
		handle.addFunction("showOverlay", arguments ->
				show(ScreenEffectKind.OVERLAY, readOverlay(arguments), 0, 1, arguments, 1));
		handle.addFunction("tintScreen", arguments ->
				show(ScreenEffectKind.TINT, "", readColor(arguments, 0), arguments.numberBetween(1, 0, 0.5), arguments, 2));
		handle.addFunction("shakeCamera", arguments ->
				show(ScreenEffectKind.SHAKE, "", 0, arguments.numberBetween(0, 0, 1), arguments, 1));
		handle.addFunction("showMeter", arguments -> {
			String text = arguments.has(2) ? arguments.text(2) : "";
			String shortText = text.substring(0, Math.min(text.length(), LONGEST_METER_TEXT));
			return show(ScreenEffectKind.METER, shortText, readColor(arguments, 1), arguments.numberBetween(0, 0, 1), arguments, 3);
		});
		handle.addFunction("showPanel", arguments ->
				show(ScreenEffectKind.PANEL, readLines(arguments.raw(0)), readColor(arguments, 1), 1, arguments, 2));
		handle.addFunction("showFilter", arguments -> {
			String filter = arguments.text(0);
			ScreenEffectKind.checkFilter(filter);
			return show(ScreenEffectKind.FILTER, filter, 0, 1, arguments, 1);
		});
		handle.addFunction("showOutline", arguments -> {
			Entity target = behavior.findCreature(arguments, 0);
			double seconds = arguments.numberBetween(2, 0, LONGEST_SECONDS);
			return target != null
					&& Visuals.showOutline(player, behavior.invention().id, target, readColor(arguments, 1), seconds);
		});
		handle.addFunction("hasScreenEffect", arguments ->
				ScreenEffects.isShowing(player, behavior.invention().id, ScreenEffectKind.find(arguments.text(0))));
		handle.addFunction("stopScreenEffect", arguments -> {
			ScreenEffects.stop(player, behavior.invention().id, ScreenEffectKind.find(arguments.text(0)));
			return null;
		});
	}

	private boolean show(ScreenEffectKind kind, String text, int color, double amount, ScriptArguments arguments, int secondsIndex) {
		int ticks = Math.max(1, (int) (arguments.numberBetween(secondsIndex, 0, LONGEST_SECONDS) * 20));
		ScreenEffect effect = new ScreenEffect(kind, behavior.invention().id, text, color, (float) amount, ticks);
		return ScreenEffects.show(player, behavior.player(), effect);
	}

	private String readOverlay(ScriptArguments arguments) {
		String overlayId = arguments.text(0);
		for (Invention.Overlay overlay : behavior.invention().definition.overlays) {
			if (overlay.id.equals(overlayId)) {
				return overlayId;
			}
		}
		throw new ScriptProblem("There is no overlay '" + overlayId + "'.");
	}

	/** Reads one text, or a list with a text for each line. */
	private static String readLines(Object value) {
		if (value instanceof List<?> lines) {
			return ScreenEffects.joinLines(lines.stream().map(String::valueOf).toList());
		}
		if (value instanceof CharSequence text) {
			return ScreenEffects.joinLines(List.of(text.toString()));
		}
		throw new ScriptProblem("showPanel needs a text or a list of texts as argument number 1.");
	}

	static int readColor(ScriptArguments arguments, int index) {
		String color = arguments.text(index);
		if (!color.matches("#[0-9a-fA-F]{6}")) {
			throw new ScriptProblem("The color '" + color + "' must look like #a1b2c3.");
		}
		return Integer.parseInt(color.substring(1), 16);
	}
}
