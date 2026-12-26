package inventionmod.script;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import org.mozilla.javascript.LambdaFunction;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

/**
 * An object that a script can hold, such as a player or the world.
 * It only shows what is added here, so a script can never reach the Java object behind it.
 */
public class ScriptHandle extends ScriptableObject {
	private final InventionScript script;
	private final Map<String, Supplier<Object>> values = new HashMap<>();
	private final Map<String, LambdaFunction> functions = new HashMap<>();

	public ScriptHandle(InventionScript script) {
		this.script = script;
		setParentScope(script.scope());
		setPrototype(ScriptableObject.getObjectPrototype(script.scope()));
	}

	/** Adds something the script reads like a variable. It is worked out again on every read. */
	public ScriptHandle addValue(String name, Supplier<Object> value) {
		values.put(name, value);
		return this;
	}

	/** Adds something the script calls like a function. */
	public ScriptHandle addFunction(String name, Function<ScriptArguments, Object> function) {
		LambdaFunction lambda = new LambdaFunction(script.scope(), name, 0, (context, scope, thisObject, arguments) -> {
			script.countGameCall();
			return script.toScriptValue(function.apply(new ScriptArguments(name, arguments)));
		});
		functions.put(name, lambda);
		return this;
	}

	@Override
	public Object get(String name, Scriptable start) {
		if (functions.containsKey(name)) {
			return functions.get(name);
		}
		Supplier<Object> value = values.get(name);
		if (value == null) {
			return super.get(name, start);
		}
		script.countGameCall();
		return script.toScriptValue(value.get());
	}

	@Override
	public boolean has(String name, Scriptable start) {
		return values.containsKey(name) || functions.containsKey(name) || super.has(name, start);
	}

	@Override
	public void put(String name, Scriptable start, Object value) {
		throw new ScriptProblem("You cannot change '" + name + "' directly. Use a function such as setVelocity or data.set.");
	}

	@Override
	public String getClassName() {
		return "GameObject";
	}
}
