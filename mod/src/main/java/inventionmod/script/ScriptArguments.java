package inventionmod.script;

import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;

/** The values a script passed to one of our functions, checked as they are read. */
public class ScriptArguments {
	private static final double FARTHEST_NUMBER = 1.0e9;

	private final String functionName;
	private final Object[] arguments;

	public ScriptArguments(String functionName, Object[] arguments) {
		this.functionName = functionName;
		this.arguments = arguments;
	}

	public boolean has(int index) {
		return index < arguments.length && arguments[index] != null && !Undefined.isUndefined(arguments[index]);
	}

	public Object raw(int index) {
		return has(index) ? arguments[index] : null;
	}

	public String text(int index) {
		if (has(index) && arguments[index] instanceof CharSequence text) {
			return text.toString();
		}
		throw wrongArgument(index, "text");
	}

	public double number(int index) {
		if (has(index) && arguments[index] instanceof Number number) {
			return checkNumber(number.doubleValue(), index);
		}
		throw wrongArgument(index, "a number");
	}

	public double number(int index, double valueIfMissing) {
		return has(index) ? number(index) : valueIfMissing;
	}

	/** Reads a number and moves it into the allowed range. */
	public double numberBetween(int index, double lowest, double highest) {
		return Math.clamp(number(index), lowest, highest);
	}

	public int integerBetween(int index, int lowest, int highest) {
		return (int) Math.round(numberBetween(index, lowest, highest));
	}

	public boolean isTrue(int index) {
		return Boolean.TRUE.equals(raw(index));
	}

	public ScriptPosition position(int index) {
		if (raw(index) instanceof Scriptable position) {
			return new ScriptPosition(
					readCoordinate(position, "x", index),
					readCoordinate(position, "y", index),
					readCoordinate(position, "z", index));
		}
		throw wrongArgument(index, "a position like {x: 1, y: 2, z: 3}");
	}

	private double readCoordinate(Scriptable position, String name, int index) {
		if (ScriptableObject.getProperty(position, name) instanceof Number number) {
			return checkNumber(number.doubleValue(), index);
		}
		throw wrongArgument(index, "a position like {x: 1, y: 2, z: 3}");
	}

	private double checkNumber(double number, int index) {
		if (Double.isFinite(number) && Math.abs(number) < FARTHEST_NUMBER) {
			return number;
		}
		throw wrongArgument(index, "a normal number, not " + number);
	}

	private ScriptProblem wrongArgument(int index, String expected) {
		return new ScriptProblem(functionName + " needs " + expected + " as argument number " + (index + 1) + ".");
	}
}
