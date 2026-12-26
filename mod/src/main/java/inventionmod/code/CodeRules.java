package inventionmod.code;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the code of inventions may use: everything in the game, and nothing outside it. Files, the internet, other
 * programs and the inside of Java are left out. This stops accidents and simple tricks, but it is not a sandbox.
 * Class names are written with slashes, as in class files. A rule covers everything that starts with it.
 */
class CodeRules {
	static final String CODE_PACKAGE = "inventionmod/invented/";
	static final String MAIN_CLASS = CODE_PACKAGE + "Code";

	private static final List<String> ALLOWED = List.of(
			CODE_PACKAGE,
			"inventionmod/code/After", "inventionmod/code/Before", "inventionmod/code/HookCall",
			"inventionmod/code/InventionCode", "inventionmod/code/InventionEvent",
			"inventionmod/entity/InventedEntity", "inventionmod/block/InventedBlockEntity",
			"inventionmod/window/WindowContent", "inventionmod/window/WindowElement",
			"net/minecraft/",
			"com/mojang/datafixers/", "com/mojang/math/", "com/mojang/serialization/", "com/mojang/authlib/GameProfile",
			"com/google/common/base/", "com/google/common/collect/",
			"it/unimi/dsi/fastutil/", "org/joml/", "org/jspecify/",
			"java/lang/", "java/math/", "java/text/", "java/time/", "java/util/");

	private static final List<String> FORBIDDEN = List.of(
			"java/lang/ClassLoader", "java/lang/ClassValue", "java/lang/InheritableThreadLocal", "java/lang/Module",
			"java/lang/ProcessBuilder", "java/lang/Process", "java/lang/Runtime", "java/lang/ScopedValue", "java/lang/Shutdown",
			"java/lang/StackWalker", "java/lang/Thread", "java/lang/VirtualThread",
			"java/lang/classfile/", "java/lang/constant/", "java/lang/foreign/", "java/lang/instrument/", "java/lang/invoke/",
			"java/lang/management/", "java/lang/module/", "java/lang/ref/", "java/lang/reflect/",
			"java/util/Formatter", "java/util/ResourceBundle", "java/util/PropertyResourceBundle", "java/util/Scanner",
			"java/util/ServiceLoader", "java/util/Timer", "java/util/concurrent/", "java/util/jar/", "java/util/logging/",
			"java/util/prefs/", "java/util/zip/", "java/util/spi/",
			"it/unimi/dsi/fastutil/io/",
			"net/minecraft/client/", "net/minecraft/data/", "net/minecraft/gametest/", "net/minecraft/nbt/NbtIo",
			"net/minecraft/server/Main", "net/minecraft/server/dedicated/", "net/minecraft/server/jsonrpc/",
			"net/minecraft/server/packs/", "net/minecraft/server/rcon/", "net/minecraft/util/FileUtil",
			"net/minecraft/util/HttpUtil", "net/minecraft/util/Util$OS", "net/minecraft/util/filefix/",
			"net/minecraft/util/worldupdate/", "net/minecraft/world/level/chunk/storage/RegionFile",
			"net/minecraft/world/level/storage/LevelStorageSource", "net/minecraft/commands/Commands");

	/** Small exceptions inside the forbidden packages. */
	private static final List<String> ALLOWED_AFTER_ALL = List.of(
			"java/util/concurrent/ThreadLocalRandom", "java/util/concurrent/atomic/", "java/util/concurrent/ConcurrentHashMap",
			"java/util/concurrent/TimeUnit");

	/** The compiler itself needs these for lambdas, records, text and switch, and the code cannot call them directly. */
	private static final Set<String> COMPILER_CLASSES = Set.of(
			"java/lang/invoke/LambdaMetafactory", "java/lang/invoke/StringConcatFactory", "java/lang/invoke/MethodHandles",
			"java/lang/invoke/MethodHandles$Lookup", "java/lang/invoke/CallSite", "java/lang/invoke/MethodType",
			"java/lang/invoke/MethodHandle", "java/lang/invoke/TypeDescriptor", "java/lang/runtime/ObjectMethods",
			"java/lang/runtime/SwitchBootstraps", "java/lang/MatchException");

	/** Of these classes, only these members may be used. */
	private static final Map<String, Set<String>> ONLY_MEMBERS = Map.of(
			"java/lang/System", Set.of("currentTimeMillis", "nanoTime", "arraycopy", "identityHashCode"),
			"java/lang/Class", Set.of("getSimpleName", "getName", "isInstance", "cast", "equals", "hashCode", "toString",
					"isAssignableFrom", "desiredAssertionStatus", "getEnumConstants"));

	private static final Map<String, Set<String>> FORBIDDEN_MEMBERS = Map.of(
			"net/minecraft/server/MinecraftServer", Set.of("halt", "stopServer", "close", "storageSource", "runServer", "spin"),
			"net/minecraft/util/Util", Set.of("getPlatform", "shutdownExecutors", "startTimerHackThread"));

	static boolean mayUseClass(String className) {
		return COMPILER_CLASSES.contains(className) || mayCallClass(className);
	}

	/** Stricter: the code itself has no reason to call what only the compiler needs. */
	static boolean mayCallClass(String className) {
		if (startsWithAny(className, ALLOWED_AFTER_ALL)) {
			return true;
		}
		return startsWithAny(className, ALLOWED) && !startsWithAny(className, FORBIDDEN);
	}

	static boolean mayUseMember(String className, String member) {
		Set<String> onlyMembers = ONLY_MEMBERS.get(className);
		if (onlyMembers != null) {
			return onlyMembers.contains(member);
		}
		return !FORBIDDEN_MEMBERS.getOrDefault(className, Set.of()).contains(member);
	}

	private static boolean startsWithAny(String className, List<String> starts) {
		return starts.stream().anyMatch(className::startsWith);
	}
}
