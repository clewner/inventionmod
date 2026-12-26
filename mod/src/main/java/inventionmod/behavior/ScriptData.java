package inventionmod.behavior;

import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

import inventionmod.script.InventionScript;
import inventionmod.script.ScriptArguments;
import inventionmod.script.ScriptHandle;
import inventionmod.script.ScriptProblem;

/** The small memory with get(name) and set(name, value) that scripts use for items, entities and blocks. */
public class ScriptData {
	private static final int MOST_NAMES = 64;
	private static final int LONGEST_TEXT = 256;

	/** The place where a memory is really kept. */
	public interface Storage {
		CompoundTag read();

		void write(CompoundTag data);
	}

	static ScriptHandle createHandle(InventionScript script, Storage storage) {
		ScriptHandle handle = new ScriptHandle(script);
		handle.addFunction("get", arguments -> readValue(storage.read().get(arguments.text(0))));
		handle.addFunction("set", arguments -> {
			CompoundTag changedData = storage.read().copy();
			writeValue(changedData, arguments);
			storage.write(changedData);
			return null;
		});
		return handle;
	}

	private static Object readValue(Tag tag) {
		if (tag instanceof ByteTag byteTag) {
			return byteTag.byteValue() != 0;
		}
		if (tag instanceof NumericTag numericTag) {
			return numericTag.doubleValue();
		}
		if (tag instanceof StringTag stringTag) {
			return stringTag.value();
		}
		return null;
	}

	/** Reads an object with plain values, such as {fuel: 12}. */
	static CompoundTag readObject(Object object) {
		CompoundTag data = new CompoundTag();
		if (!(object instanceof Scriptable values)) {
			throw new ScriptProblem("The data must be an object such as {fuel: 12}.");
		}
		for (Object name : values.getIds()) {
			writeValue(data, new ScriptArguments("data", new Object[] {String.valueOf(name), ScriptableObject.getProperty(values, String.valueOf(name))}));
		}
		return data;
	}

	private static void writeValue(CompoundTag data, ScriptArguments arguments) {
		String name = arguments.text(0);
		Object value = arguments.raw(1);

		if (value == null) {
			data.remove(name);
		} else if (value instanceof Boolean trueOrFalse) {
			data.putBoolean(name, trueOrFalse);
		} else if (value instanceof Number) {
			data.putDouble(name, arguments.number(1));
		} else if (value instanceof CharSequence text) {
			if (text.length() > LONGEST_TEXT) {
				throw new ScriptProblem("data.set can only store text of up to " + LONGEST_TEXT + " characters.");
			}
			data.putString(name, text.toString());
		} else {
			throw new ScriptProblem("data.set can only store numbers, text and true or false.");
		}

		if (data.size() > MOST_NAMES || name.length() > LONGEST_TEXT) {
			throw new ScriptProblem("data can only hold " + MOST_NAMES + " short names.");
		}
	}
}
