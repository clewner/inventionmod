package inventionmod.script;

import java.util.List;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.NativeJSON;
import org.mozilla.javascript.RhinoException;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;
import org.mozilla.javascript.WrappedException;

/** The loaded script of one invention. Only use it from the server thread. */
public class InventionScript {
	private static final int MOST_STEPS = 1_000_000;
	private static final int MOST_GAME_CALLS = 2_000;
	private static final ScriptSandbox SANDBOX = new ScriptSandbox();

	private final ScriptableObject scope;
	private long stepCount;
	private int gameCallCount;
	private boolean isRunning;

	/** Loads the script. Throws a ScriptProblem if it cannot be understood. */
	public InventionScript(String source) {
		Context context = SANDBOX.enterContext();
		try {
			scope = context.initSafeStandardObjects();
			removeMemoryTraps();
		} finally {
			Context.exit();
		}
		// The engine gives a const inside a loop its first value forever, while let works as expected.
		String safeSource = source.replaceAll("\\bconst\\b", "let");
		run(loadContext -> loadContext.evaluateString(scope, safeSource, "script", 1, null));
	}

	ScriptableObject scope() {
		return scope;
	}

	public boolean hasFunction(String name) {
		return ScriptableObject.getProperty(scope, name) instanceof Function;
	}

	/** Calls a function of the script. Returns true only if the script returned true. */
	public boolean call(String functionName, ScriptHandle event) {
		if (!(ScriptableObject.getProperty(scope, functionName) instanceof Function function)) {
			return false;
		}
		// A script's action can cause another event, such as a hit that hits again. Those are skipped.
		if (isRunning) {
			return false;
		}
		Object result = run(context -> function.call(context, scope, scope, new Object[] {event}));
		return Boolean.TRUE.equals(result);
	}

	private Object run(ScriptAction action) {
		stepCount = 0;
		gameCallCount = 0;
		isRunning = true;
		Context context = SANDBOX.enterContext();
		// One script can cause another to run, for example when it hurts a creature that wears an invention.
		Object outerScript = context.getThreadLocal(InventionScript.class);
		try {
			context.putThreadLocal(InventionScript.class, this);
			return action.run(context);
		} catch (WrappedException exception) {
			throw new ScriptProblem(exception.getWrappedException().getMessage() + " (line " + exception.lineNumber() + ")");
		} catch (RhinoException exception) {
			throw new ScriptProblem(exception.details() + " (line " + exception.lineNumber() + ")");
		} catch (ScriptSandbox.LimitReached limit) {
			throw new ScriptProblem(limit.getMessage());
		} catch (StackOverflowError error) {
			throw new ScriptProblem("The script called itself too many times.");
		} finally {
			if (outerScript == null) {
				context.removeThreadLocal(InventionScript.class);
			} else {
				context.putThreadLocal(InventionScript.class, outerScript);
			}
			Context.exit();
			isRunning = false;
		}
	}

	void countSteps(int newSteps) {
		stepCount += newSteps;
		if (stepCount > MOST_STEPS) {
			throw new ScriptSandbox.LimitReached("The script ran for too long. Check for loops that never end.");
		}
	}

	void countGameCall() {
		gameCallCount++;
		if (gameCallCount > MOST_GAME_CALLS) {
			throw new ScriptSandbox.LimitReached("The script used the game more than " + MOST_GAME_CALLS + " times in one call.");
		}
	}

	/** These make huge text in a single step, so the step limit would not stop them. */
	private void removeMemoryTraps() {
		Scriptable textPrototype = ScriptableObject.getClassPrototype(scope, "String");
		textPrototype.delete("repeat");
		textPrototype.delete("padStart");
		textPrototype.delete("padEnd");
	}

	Object toScriptValue(Object value) {
		if (value == null) {
			return null;
		}
		if (value instanceof ScriptPosition position) {
			Scriptable result = Context.getCurrentContext().newObject(scope);
			result.put("x", result, position.x());
			result.put("y", result, position.y());
			result.put("z", result, position.z());
			return result;
		}
		if (value instanceof List<?> list) {
			Object[] items = list.stream().map(this::toScriptValue).toArray();
			return Context.getCurrentContext().newArray(scope, items);
		}
		if (value instanceof Number number) {
			return number.doubleValue();
		}
		if (value instanceof String || value instanceof Boolean || value instanceof Scriptable || Undefined.isUndefined(value)) {
			return value;
		}
		throw new IllegalArgumentException("A script must not see a " + value.getClass().getName());
	}

	/** Writes a plain object of the script as text, for example the description of a window. */
	public String writeJson(Object value) {
		Object json = NativeJSON.stringify(Context.getCurrentContext(), scope, value, null, null);
		if (json instanceof CharSequence text) {
			return text.toString();
		}
		throw new ScriptProblem("That is not an object with plain values.");
	}

	private interface ScriptAction {
		Object run(Context context);
	}
}
