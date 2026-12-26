package inventionmod.code;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

import inventionmod.InventionMod;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.screen.ScreenEffects;

/**
 * Runs the code that the AI wrote for inventions. It only ever runs on the server. An invention's code starts in a
 * world when the first player there has the item, and starts again each time that world is opened.
 */
public class CodeRunner {
	private static final int MOST_PROBLEMS = 20;
	private static final int LONGEST_REPORT_LINES = 12;

	private static final Map<String, RunningCode> RUNNING = new HashMap<>();
	/** Inventions that wait for the backup of the world to be ready. */
	private static final Set<String> WAITING = new HashSet<>();
	private static final Map<String, Integer> FAILED_REVISIONS = new HashMap<>();
	private static BiConsumer<Invention, String> problemListener = (invention, problem) -> { };
	private static @Nullable MinecraftServer server;

	private static class RunningCode {
		final Invention invention;
		final InventionCode code;
		final Set<String> eventFunctions;
		final Map<String, Method> eventMethods = new HashMap<>();
		int problemCount;

		RunningCode(Invention invention, InventionCode code, Set<String> eventFunctions) {
			this.invention = invention;
			this.code = code;
			this.eventFunctions = eventFunctions;
		}
	}

	public static void register() {
		CodeStorage.register();
		ServerTickEvents.END_SERVER_TICK.register(tickingServer -> {
			for (RunningCode running : List.copyOf(RUNNING.values())) {
				run(running, () -> {
					running.code.everyTick();
					return true;
				});
			}
		});
	}

	public static void listenForProblems(BiConsumer<Invention, String> listener) {
		problemListener = listener;
	}

	/** The worlds are loaded now, and nobody has joined yet. */
	public static void startServer(MinecraftServer newServer) {
		server = newServer;
		CodeHooks.startServer(newServer);
		CodeSwitch.start(newServer);
		startAll();
	}

	/** Starts everything that already ran in this world before. */
	static void startAll() {
		if (server != null) {
			for (String inventionId : CodeStorage.listInventions(server)) {
				start(InventionLibrary.SERVER.findById(inventionId));
			}
		}
	}

	public static void stopServer() {
		stopAll();
		CodeSwitch.stop();
		CodeHooks.stopServer();
		WAITING.clear();
		FAILED_REVISIONS.clear();
		server = null;
	}

	static void stopAll() {
		for (RunningCode running : List.copyOf(RUNNING.values())) {
			stop(running.invention.id);
		}
	}

	static Collection<String> listRunning() {
		return RUNNING.keySet();
	}

	/** A player has the item. The first time that happens in a world, the world is saved in a backup first. */
	public static void noticeOwned(MinecraftServer currentServer, Invention invention) {
		boolean isDone = !invention.hasCode() || RUNNING.containsKey(invention.id) || WAITING.contains(invention.id);
		if (isDone || hasFailed(invention) || !CodeSwitch.isOn(invention)) {
			return;
		}
		if (CodeStorage.listInventions(currentServer).contains(invention.id)) {
			start(invention);
			return;
		}
		WAITING.add(invention.id);
		WorldBackup.make(currentServer).whenCompleteAsync((file, problem) -> {
			boolean isStillWaiting = WAITING.remove(invention.id);
			if (!isStillWaiting || server != currentServer) {
				return;
			}
			if (problem != null) {
				InventionMod.LOGGER.error("Could not make a backup, so {} cannot run its code", invention.definition.name, problem);
				FAILED_REVISIONS.put(invention.id, invention.revision);
				CodeSwitch.tellOwners(currentServer, Component.translatable("inventionmod.code.no_backup", invention.definition.name));
				return;
			}
			CodeStorage.add(currentServer, invention.id);
			start(InventionLibrary.SERVER.findById(invention.id));
		}, currentServer);
	}

	/** The workshop sent a new revision. */
	public static void replace(Invention invention) {
		boolean wasRunning = RUNNING.containsKey(invention.id);
		stop(invention.id);
		boolean ranBefore = server != null && CodeStorage.listInventions(server).contains(invention.id);
		if (wasRunning || ranBefore) {
			start(invention);
		}
	}

	private static boolean hasFailed(Invention invention) {
		return FAILED_REVISIONS.getOrDefault(invention.id, 0) == invention.revision;
	}

	static void start(@Nullable Invention invention) {
		if (invention == null || server == null || !invention.hasCode() || RUNNING.containsKey(invention.id)
				|| hasFailed(invention) || !CodeSwitch.isOn(invention)) {
			return;
		}
		try {
			CodeChecker checker = new CodeChecker(invention.readClassFiles());
			if (!checker.problems().isEmpty()) {
				throw new IllegalStateException(String.join(" ", checker.problems()));
			}
			Class<?> mainClass = new CodeClassLoader(invention.readClassFiles()).loadClass(CodeRules.MAIN_CLASS.replace('/', '.'));
			InventionCode[] created = new InventionCode[1];
			CodeGuard.run(() -> {
				created[0] = create(mainClass);
				return true;
			});
			InventionCode code = created[0];
			code.prepare(invention.id, server);

			RunningCode running = new RunningCode(invention, code, checker.eventFunctions());
			RUNNING.put(invention.id, running);
			CodeSwitch.noticeRunningCode();
			CodeHooks.add(invention.id, makeHandlers(running, checker.hooks()));
			run(running, () -> {
				code.start();
				return true;
			});
			InventionMod.LOGGER.info("The code of {} runs now, with {} hooks", invention.definition.name, checker.hooks().size());
		} catch (Exception | LinkageError | CodeGuard.TookTooLong | StackOverflowError problem) {
			giveUp(invention, problem);
		}
	}

	private static InventionCode create(Class<?> mainClass) {
		try {
			return (InventionCode) mainClass.getDeclaredConstructor().newInstance();
		} catch (InvocationTargetException problem) {
			throw new IllegalStateException("The class Code cannot be created: " + problem.getCause(), problem.getCause());
		} catch (ReflectiveOperationException problem) {
			throw new IllegalStateException("The class Code cannot be created: " + problem, problem);
		}
	}

	private static Map<HookTarget, CodeHooks.Handler> makeHandlers(RunningCode running, List<HookTarget> hooks) throws NoSuchMethodException {
		Map<HookTarget, CodeHooks.Handler> handlers = new HashMap<>();
		for (HookTarget hook : hooks) {
			Method method = running.code.getClass().getDeclaredMethod(hook.handler(), HookCall.class);
			method.setAccessible(true);
			// A hook that causes its own method to run again would never end, so it skips those.
			ThreadLocal<Boolean> isBusy = ThreadLocal.withInitial(() -> false);
			handlers.put(hook, call -> {
				if (isBusy.get()) {
					return;
				}
				isBusy.set(true);
				try {
					run(running, () -> {
						invoke(method, running.code, call);
						return true;
					});
				} finally {
					isBusy.set(false);
				}
			});
		}
		return handlers;
	}

	private static Object invoke(Method method, InventionCode code, Object argument) {
		try {
			return method.invoke(code, argument);
		} catch (InvocationTargetException problem) {
			// The reflection is not interesting, so go on with the real problem.
			throw CodeRunner.<RuntimeException>rethrow(problem.getCause());
		} catch (IllegalAccessException problem) {
			throw new IllegalStateException(problem);
		}
	}

	@SuppressWarnings("unchecked")
	private static <T extends Throwable> RuntimeException rethrow(Throwable problem) throws T {
		throw (T) problem;
	}

	/** Passes an event to the invention's code. Returns true only if the code returned true. */
	public static boolean handleEvent(Invention invention, String functionName, InventionEvent event) {
		RunningCode running = RUNNING.get(invention.id);
		if (running == null || !running.eventFunctions.contains(functionName)) {
			return false;
		}
		return run(running, () -> {
			Method method = running.eventMethods.computeIfAbsent(functionName, name -> findEventMethod(running.code, name));
			return (Boolean) invoke(method, running.code, event);
		});
	}

	private static Method findEventMethod(InventionCode code, String name) {
		try {
			Method method = code.getClass().getDeclaredMethod(name, InventionEvent.class);
			method.setAccessible(true);
			return method;
		} catch (NoSuchMethodException problem) {
			throw new IllegalStateException(problem);
		}
	}

	private static boolean run(RunningCode running, BooleanSupplier action) {
		if (running.problemCount >= MOST_PROBLEMS) {
			return false;
		}
		try {
			return CodeGuard.run(action);
		} catch (CodeGuard.TookTooLong | StackOverflowError | OutOfMemoryError problem) {
			// These can make the game stand still, so there is no second chance.
			giveUp(running.invention, problem);
			return false;
		} catch (Throwable problem) {
			running.problemCount++;
			if (running.problemCount == 1) {
				report(running.invention, problem);
			}
			if (running.problemCount >= MOST_PROBLEMS) {
				giveUp(running.invention, null);
			}
			return false;
		}
	}

	/** This revision does not run again. The workshop may send a better one. */
	private static void giveUp(Invention invention, @Nullable Throwable problem) {
		FAILED_REVISIONS.put(invention.id, invention.revision);
		RunningCode running = RUNNING.get(invention.id);
		if (running != null) {
			running.problemCount = MOST_PROBLEMS;
		}
		if (problem != null) {
			report(invention, problem);
		}
		if (server != null) {
			// A hook may be running right now, so wait until it is done.
			server.schedule(server.wrapRunnable(() -> stopIfFailed(invention)));
		}
	}

	private static void stopIfFailed(Invention invention) {
		RunningCode running = RUNNING.get(invention.id);
		if (running != null && running.invention == invention) {
			stop(invention.id);
		}
	}

	private static void report(Invention invention, Throwable problem) {
		ScreenEffects.stopAllOf(invention.id);
		InventionMod.LOGGER.warn("The code of {} ({}) has a problem", invention.definition.name, invention.id, problem);
		problemListener.accept(invention, describe(problem));
	}

	/** The error and the places in the invention's own code, which is what the AI needs to fix it. */
	private static String describe(Throwable problem) {
		List<String> lines = new ArrayList<>();
		for (Throwable cause = problem; cause != null && lines.size() < LONGEST_REPORT_LINES; cause = cause.getCause()) {
			lines.add(cause.toString());
			for (StackTraceElement place : cause.getStackTrace()) {
				boolean isMinecraftOrInvention = place.getClassName().startsWith("inventionmod.invented")
						|| place.getClassName().startsWith("net.minecraft");
				if (isMinecraftOrInvention && lines.size() < LONGEST_REPORT_LINES) {
					lines.add("  at " + place);
				}
			}
		}
		return String.join("\n", lines);
	}

	static void stop(String inventionId) {
		WAITING.remove(inventionId);
		RunningCode running = RUNNING.get(inventionId);
		if (running == null) {
			return;
		}
		boolean hasFailedCompletely = hasFailed(running.invention);
		CodeHooks.remove(inventionId);
		try {
			CodeGuard.run(() -> {
				running.code.stop();
				return true;
			});
		} catch (Throwable problem) {
			InventionMod.LOGGER.warn("The code of {} could not stop properly", running.invention.definition.name, problem);
			if (!hasFailedCompletely) {
				problemListener.accept(running.invention, describe(problem));
			}
		}
		RUNNING.remove(inventionId);
	}

	/** The invention no longer exists. */
	public static void forget(Invention invention) {
		stop(invention.id);
		if (server != null) {
			CodeStorage.remove(server, invention.id);
		}
	}

	/** Forgets that the invention failed, for when someone switches it on again. */
	static void forgetFailure(String inventionId) {
		FAILED_REVISIONS.remove(inventionId);
	}
}
