package inventionmod.code;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.Nullable;

/** Reaches the private parts of Minecraft, but only of the classes that an invention may use anyway. */
class HiddenMembers {
	static Object read(Class<?> type, @Nullable Object object, String fieldName) {
		try {
			return findField(type, fieldName).get(object);
		} catch (IllegalAccessException problem) {
			throw new IllegalArgumentException(problem);
		}
	}

	static void write(Class<?> type, @Nullable Object object, String fieldName, @Nullable Object value) {
		try {
			findField(type, fieldName).set(object, value);
		} catch (IllegalAccessException problem) {
			throw new IllegalArgumentException(problem);
		}
	}

	static @Nullable Object call(Class<?> type, @Nullable Object object, String methodName, Object... arguments) {
		checkIsAllowed(type, methodName);
		List<Method> methods = Arrays.stream(type.getDeclaredMethods())
				.filter(method -> method.getName().equals(methodName) && fits(method, arguments)).toList();
		if (methods.size() != 1) {
			throw new IllegalArgumentException(type.getName() + " has " + methods.size() + " methods called " + methodName
					+ " that take these arguments.");
		}
		Method method = methods.getFirst();
		method.setAccessible(true);
		try {
			return method.invoke(object, arguments);
		} catch (IllegalAccessException problem) {
			throw new IllegalArgumentException(problem);
		} catch (InvocationTargetException problem) {
			throw new IllegalStateException(methodName + " failed: " + problem.getCause(), problem.getCause());
		}
	}

	private static Field findField(Class<?> type, String fieldName) {
		checkIsAllowed(type, fieldName);
		try {
			Field field = type.getDeclaredField(fieldName);
			field.setAccessible(true);
			return field;
		} catch (NoSuchFieldException problem) {
			throw new IllegalArgumentException(type.getName() + " has no field called " + fieldName + ".");
		}
	}

	private static void checkIsAllowed(Class<?> type, String member) {
		String internalName = type.getName().replace('.', '/');
		boolean isMinecraft = internalName.startsWith("net/minecraft/");
		if (!isMinecraft || !CodeRules.mayUseClass(internalName) || !CodeRules.mayUseMember(internalName, member)) {
			throw new IllegalArgumentException("Inventions may not use " + type.getName() + "." + member + ".");
		}
	}

	private static boolean fits(Method method, Object[] arguments) {
		Class<?>[] types = method.getParameterTypes();
		if (types.length != arguments.length) {
			return false;
		}
		for (int index = 0; index < types.length; index++) {
			boolean fitsHere = arguments[index] == null || types[index].isPrimitive() || types[index].isInstance(arguments[index]);
			if (!fitsHere) {
				return false;
			}
		}
		return true;
	}
}
