package inventionmod.code;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import net.bytebuddy.agent.ByteBuddyAgent;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Type;

/**
 * Changes methods of Minecraft while the game runs, so that they call inventions first and last.
 * A method that is no longer hooked gets its original code back.
 */
public class CodeHooks {
	private static final List<HookedMethod> HOOKED_METHODS = new CopyOnWriteArrayList<>();
	private static final Map<String, HookedMethod> METHODS_BY_KEY = new HashMap<>();
	/** The code to run for each hook, so that a failed invention can never leave its hooks behind. */
	private static final Object LOCK = new Object();
	private static @Nullable Instrumentation instrumentation;
	private static volatile @Nullable Throwable writingProblem;
	private static volatile @Nullable MinecraftServer server;

	interface Handler {
		void handle(HookCall call);
	}

	private record AddedHandler(String inventionId, boolean isBefore, boolean inBackground, Handler handler) {
	}

	private static class HookedMethod {
		final int number;
		final HookTarget target;
		final HookTypes types;
		volatile AddedHandler[] handlers = {};

		HookedMethod(int number, HookTarget target, HookTypes types) {
			this.number = number;
			this.target = target;
			this.types = types;
		}
	}

	static void startServer(MinecraftServer newServer) {
		server = newServer;
	}

	static void stopServer() {
		server = null;
	}

	/** Called by hooked methods. Returns null when nothing has to change. */
	public static @Nullable HookCall before(int number, @Nullable Object self, Object[] arguments) {
		HookedMethod method = HOOKED_METHODS.get(number);
		if (method.handlers.length == 0 || !isServerWork(method)) {
			return null;
		}
		HookCall call = new HookCall(method.types, self, arguments, true, null);
		run(method, call, true);
		return call;
	}

	/** Called by hooked methods. Returns the result that the method should give. */
	public static @Nullable Object after(@Nullable Object result, int number, @Nullable Object self, Object[] arguments) {
		HookedMethod method = HOOKED_METHODS.get(number);
		if (method.handlers.length == 0 || !isServerWork(method)) {
			return result;
		}
		HookCall call = new HookCall(method.types, self, arguments, false, result);
		run(method, call, false);
		return call.result();
	}

	private static void run(HookedMethod method, HookCall call, boolean isBefore) {
		boolean isServerThread = isServerThread();
		for (AddedHandler added : method.handlers) {
			if (added.isBefore == isBefore && (isServerThread || added.inBackground)) {
				added.handler.handle(call);
			}
			if (call.isCancelled()) {
				return;
			}
		}
	}

	/** In singleplayer the player's own game uses the same classes, and it must not notice the hooks. */
	private static boolean isServerWork(HookedMethod method) {
		if (isServerThread()) {
			return true;
		}
		if (server == null || !Thread.currentThread().getName().startsWith("Worker-")) {
			return false;
		}
		for (AddedHandler added : method.handlers) {
			if (added.inBackground) {
				return true;
			}
		}
		return false;
	}

	static boolean isServerThread() {
		MinecraftServer currentServer = server;
		return currentServer != null && Thread.currentThread() == currentServer.getRunningThread();
	}

	/** Adds one hook for each target. Either all of them work, or none is added and this throws. */
	static void add(String inventionId, Map<HookTarget, Handler> handlers) throws Exception {
		synchronized (LOCK) {
			List<HookedMethod> changedMethods = new ArrayList<>();
			for (Map.Entry<HookTarget, Handler> entry : handlers.entrySet()) {
				HookTarget target = entry.getKey();
				HookedMethod method = METHODS_BY_KEY.get(target.methodKey());
				if (method == null) {
					method = new HookedMethod(HOOKED_METHODS.size(), target, readTypes(target));
					METHODS_BY_KEY.put(target.methodKey(), method);
					HOOKED_METHODS.add(method);
				}
				List<AddedHandler> changedHandlers = new ArrayList<>(List.of(method.handlers));
				changedHandlers.add(new AddedHandler(inventionId, target.isBefore(), target.inBackground(), entry.getValue()));
				method.handlers = changedHandlers.toArray(AddedHandler[]::new);
				changedMethods.add(method);
			}
			try {
				rewrite(changedMethods);
			} catch (Exception | LinkageError problem) {
				remove(inventionId);
				throw problem;
			}
		}
	}

	static void remove(String inventionId) {
		synchronized (LOCK) {
			List<HookedMethod> unusedMethods = new ArrayList<>();
			for (HookedMethod method : HOOKED_METHODS) {
				int oldCount = method.handlers.length;
				method.handlers = List.of(method.handlers).stream()
						.filter(added -> !added.inventionId.equals(inventionId)).toArray(AddedHandler[]::new);
				if (oldCount > 0 && method.handlers.length == 0) {
					unusedMethods.add(method);
				}
			}
			try {
				rewrite(unusedMethods);
			} catch (Exception | LinkageError problem) {
				// Without handlers, a hooked method does the same as before, only a little slower.
				inventionmod.InventionMod.LOGGER.warn("Could not give Minecraft's methods their old code back", problem);
			}
		}
	}

	private static void rewrite(List<HookedMethod> methods) throws Exception {
		if (methods.isEmpty()) {
			return;
		}
		List<Class<?>> classes = new ArrayList<>();
		for (HookedMethod method : methods) {
			Class<?> owner = findClass(method.target.owner());
			if (!classes.contains(owner)) {
				classes.add(owner);
			}
		}
		writingProblem = null;
		instrumentation().retransformClasses(classes.toArray(Class<?>[]::new));
		if (writingProblem != null) {
			throw new IllegalStateException("The hooks could not be added.", writingProblem);
		}
	}

	/** The part of Java that may change classes. Minecraft's own Java has it on every system. */
	private static Instrumentation instrumentation() {
		if (instrumentation == null) {
			instrumentation = ByteBuddyAgent.install();
			instrumentation.addTransformer(new ClassFileTransformer() {
				@Override
				public byte @Nullable [] transform(ClassLoader loader, String name, Class<?> oldClass, ProtectionDomain domain, byte[] classFile) {
					return addHooks(name, classFile);
				}
			}, true);
		}
		return instrumentation;
	}

	private static byte @Nullable [] addHooks(@Nullable String className, byte[] classFile) {
		try {
			Map<String, Integer> hookNumbers = new HashMap<>();
			for (HookedMethod method : HOOKED_METHODS) {
				if (method.handlers.length > 0 && method.target.owner().equals(className)) {
					hookNumbers.put(method.target.method() + method.target.description(), method.number);
				}
			}
			return hookNumbers.isEmpty() ? null : HookWriter.addHooks(classFile, hookNumbers);
		} catch (Throwable problem) {
			// Java would ignore this problem silently.
			writingProblem = problem;
			return null;
		}
	}

	private static HookTypes readTypes(HookTarget target) throws ClassNotFoundException {
		Type[] parameters = Type.getArgumentTypes(target.description());
		Class<?>[] parameterTypes = new Class<?>[parameters.length];
		for (int index = 0; index < parameters.length; index++) {
			parameterTypes[index] = findType(parameters[index]);
		}
		return new HookTypes(parameterTypes, findType(Type.getReturnType(target.description())));
	}

	private static Class<?> findType(Type type) throws ClassNotFoundException {
		return switch (type.getSort()) {
			case Type.VOID -> void.class;
			case Type.BOOLEAN -> boolean.class;
			case Type.CHAR -> char.class;
			case Type.BYTE -> byte.class;
			case Type.SHORT -> short.class;
			case Type.INT -> int.class;
			case Type.LONG -> long.class;
			case Type.FLOAT -> float.class;
			case Type.DOUBLE -> double.class;
			case Type.ARRAY -> Class.forName(type.getDescriptor().replace('/', '.'), false, CodeHooks.class.getClassLoader());
			default -> findClass(type.getInternalName());
		};
	}

	private static Class<?> findClass(String internalName) throws ClassNotFoundException {
		return Class.forName(internalName.replace('/', '.'), false, CodeHooks.class.getClassLoader());
	}
}
