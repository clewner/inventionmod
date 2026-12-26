package inventionmod.behavior;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import inventionmod.InventionMod;
import inventionmod.invention.Invention;
import inventionmod.screen.ScreenEffects;
import inventionmod.script.InventionScript;
import inventionmod.script.ScriptProblem;

/** Keeps the loaded scripts, and tells the workshop when one of them has a problem. */
public class ScriptRunner {
	private static final int MOST_PROBLEMS = 20;
	private static final Map<String, LoadedScript> LOADED_SCRIPTS = new HashMap<>();
	private static BiConsumer<Invention, String> problemListener = (invention, problem) -> { };

	private static class LoadedScript {
		int revision;
		int problemCount;
		@Nullable InventionScript script;
	}

	public static void listenForProblems(BiConsumer<Invention, String> listener) {
		problemListener = listener;
	}

	public static void clear() {
		LOADED_SCRIPTS.clear();
	}

	/** Loads the script now, so that a broken script is noticed before anyone uses the item. */
	public static void load(Invention invention) {
		run(invention, script -> true);
	}

	static boolean run(Invention invention, Predicate<InventionScript> action) {
		LoadedScript loaded = LOADED_SCRIPTS.get(invention.id);
		if (loaded == null || loaded.revision != invention.revision) {
			loaded = new LoadedScript();
			loaded.revision = invention.revision;
			LOADED_SCRIPTS.put(invention.id, loaded);
			try {
				loaded.script = new InventionScript(invention.definition.script);
			} catch (ScriptProblem problem) {
				report(invention, loaded, problem.getMessage());
			}
		}

		// A script that keeps failing is switched off until the workshop repairs it.
		if (loaded.script == null || loaded.problemCount >= MOST_PROBLEMS) {
			return false;
		}
		try {
			return action.test(loaded.script);
		} catch (ScriptProblem problem) {
			report(invention, loaded, problem.getMessage());
			return false;
		}
	}

	private static void report(Invention invention, LoadedScript loaded, String problem) {
		loaded.problemCount++;
		ScreenEffects.stopAllOf(invention.id);
		if (loaded.problemCount == 1) {
			InventionMod.LOGGER.warn("The script of {} ({}) has a problem: {}", invention.definition.name, invention.id, problem);
			problemListener.accept(invention, problem);
		}
	}
}
