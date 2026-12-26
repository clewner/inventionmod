package inventionmod.code;

import java.util.Map;

import org.jspecify.annotations.Nullable;

/** The types of a hooked method. Checking values early keeps a wrong one from crashing Minecraft's own code later. */
record HookTypes(Class<?>[] parameterTypes, Class<?> resultType) {
	private static final Map<Class<?>, Class<?>> OBJECT_TYPES = Map.of(
			boolean.class, Boolean.class, char.class, Character.class, byte.class, Byte.class, short.class, Short.class,
			int.class, Integer.class, long.class, Long.class, float.class, Float.class, double.class, Double.class);

	boolean hasResult() {
		return resultType != void.class;
	}

	Object convertArgument(int index, @Nullable Object value) {
		return convert(value, parameterTypes[index]);
	}

	@Nullable Object convertResult(@Nullable Object value) {
		if (!hasResult()) {
			throw new IllegalStateException("This method has no result.");
		}
		return convert(value, resultType);
	}

	private static Object convert(@Nullable Object value, Class<?> type) {
		if (value == null) {
			if (type.isPrimitive()) {
				throw new IllegalArgumentException("A " + type + " cannot be null.");
			}
			return null;
		}
		Object converted = value instanceof Number number ? convertNumber(number, type) : value;
		Class<?> neededType = OBJECT_TYPES.getOrDefault(type, type);
		if (!neededType.isInstance(converted)) {
			throw new IllegalArgumentException("This needs a " + type.getName() + ", not a " + value.getClass().getName() + ".");
		}
		return converted;
	}

	private static Object convertNumber(Number number, Class<?> type) {
		if (type == int.class) {
			return number.intValue();
		}
		if (type == long.class) {
			return number.longValue();
		}
		if (type == float.class) {
			return number.floatValue();
		}
		if (type == double.class) {
			return number.doubleValue();
		}
		if (type == short.class) {
			return number.shortValue();
		}
		if (type == byte.class) {
			return number.byteValue();
		}
		return number;
	}
}
