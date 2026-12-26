package inventionmod.code;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * Checks the finished code of an invention without running it: that it only uses the game, and that the methods it hooks
 * exist. The workshop runs this too, so that the AI hears about problems before a player does.
 */
public class CodeChecker {
	private static final String BEFORE = Type.getDescriptor(Before.class);
	private static final String AFTER = Type.getDescriptor(After.class);
	private static final String SEVERAL_BEFORE = Type.getDescriptor(Before.Several.class);
	private static final String SEVERAL_AFTER = Type.getDescriptor(After.Several.class);
	private static final String HANDLER_DESCRIPTION = "(" + Type.getDescriptor(HookCall.class) + ")V";
	private static final String EVENT_DESCRIPTION = "(Linventionmod/code/InventionEvent;)Z";

	private final Map<String, byte[]> classFiles;
	private final Set<String> problems = new TreeSet<>();
	private final List<HookTarget> hooks = new ArrayList<>();
	private final Set<String> eventFunctions = new HashSet<>();

	/** The class files are by name, written with slashes. */
	public CodeChecker(Map<String, byte[]> classFiles) {
		this.classFiles = classFiles;
		check();
	}

	/** Plain sentences. If there are none, the code can be used. */
	public List<String> problems() {
		return List.copyOf(problems);
	}

	public List<HookTarget> hooks() {
		return hooks;
	}

	/** The events that the code reacts to, such as onUse. */
	public Set<String> eventFunctions() {
		return eventFunctions;
	}

	private void check() {
		byte[] mainClass = classFiles.get(CodeRules.MAIN_CLASS);
		if (mainClass == null) {
			problems.add("The code needs a public class Code in the package inventionmod.invented.");
			return;
		}
		if (!new ClassReader(mainClass).getSuperName().equals("inventionmod/code/InventionCode")) {
			problems.add("The class Code must extend InventionCode.");
		}
		for (Map.Entry<String, byte[]> entry : classFiles.entrySet()) {
			if (!entry.getKey().startsWith(CodeRules.CODE_PACKAGE)) {
				problems.add("The class " + entry.getKey() + " must be in the package inventionmod.invented.");
			}
			checkUsedTypes(entry.getValue());
			checkMembers(entry.getKey(), entry.getValue());
		}
	}

	private void checkUsedTypes(byte[] classFile) {
		ClassRemapper typeFinder = new ClassRemapper(new ClassWriter(0), new Remapper(Opcodes.ASM9) {
			@Override
			public String map(String className) {
				if (!CodeRules.mayUseClass(className)) {
					addForbidden(className.replace('/', '.'));
				}
				return className;
			}
		});
		new ClassReader(classFile).accept(typeFinder, 0);
	}

	private void addForbidden(String name) {
		problems.add("Inventions may not use " + name + ".");
	}

	private void checkMembers(String className, byte[] classFile) {
		boolean isMainClass = className.equals(CodeRules.MAIN_CLASS);
		new ClassReader(classFile).accept(new ClassVisitor(Opcodes.ASM9) {
			@Override
			public MethodVisitor visitMethod(int access, String name, String description, String signature, String[] exceptions) {
				if ((access & Opcodes.ACC_NATIVE) != 0) {
					problems.add("The method " + name + " may not be native.");
				}
				if (isMainClass && description.equals(EVENT_DESCRIPTION)) {
					eventFunctions.add(name);
				}
				return new MemberFinder(isMainClass, name, description);
			}
		}, 0);
	}

	private class MemberFinder extends MethodVisitor {
		private final boolean isMainClass;
		private final String name;
		private final String description;

		MemberFinder(boolean isMainClass, String name, String description) {
			super(Opcodes.ASM9);
			this.isMainClass = isMainClass;
			this.name = name;
			this.description = description;
		}

		private void checkMember(String owner, String member) {
			boolean isArray = owner.startsWith("[");
			if (!isArray && (!CodeRules.mayCallClass(owner) || !CodeRules.mayUseMember(owner, member))) {
				addForbidden(owner.replace('/', '.') + "." + member);
			}
		}

		@Override
		public void visitMethodInsn(int instruction, String owner, String member, String memberDescription, boolean isInterface) {
			checkMember(owner, member);
		}

		@Override
		public void visitFieldInsn(int instruction, String owner, String member, String memberDescription) {
			checkMember(owner, member);
		}

		@Override
		public void visitInvokeDynamicInsn(String member, String memberDescription, Handle bootstrap, Object... arguments) {
			if (!CodeRules.mayUseClass(bootstrap.getOwner())) {
				addForbidden(bootstrap.getOwner());
			}
			for (Object argument : arguments) {
				if (argument instanceof Handle handle) {
					checkMember(handle.getOwner(), handle.getName());
				}
			}
		}

		@Override
		public @Nullable AnnotationVisitor visitAnnotation(String annotation, boolean isVisible) {
			boolean isBefore = annotation.equals(BEFORE);
			if (isBefore || annotation.equals(AFTER)) {
				return new HookReader(this, isBefore);
			}
			boolean isSeveralBefore = annotation.equals(SEVERAL_BEFORE);
			if (isSeveralBefore || annotation.equals(SEVERAL_AFTER)) {
				return new AnnotationVisitor(Opcodes.ASM9) {
					@Override
					public AnnotationVisitor visitArray(String listName) {
						return this;
					}

					@Override
					public AnnotationVisitor visitAnnotation(String listName, String innerAnnotation) {
						return new HookReader(MemberFinder.this, isSeveralBefore);
					}
				};
			}
			return null;
		}
	}

	/** Reads one @Before or @After. */
	private class HookReader extends AnnotationVisitor {
		private final MemberFinder handler;
		private final boolean isBefore;
		private String owner = "";
		private String method = "";
		private @Nullable List<String> parameters;
		private boolean inBackground;

		HookReader(MemberFinder handler, boolean isBefore) {
			super(Opcodes.ASM9);
			this.handler = handler;
			this.isBefore = isBefore;
		}

		@Override
		public void visit(String name, Object value) {
			switch (name) {
				case "type" -> owner = ((Type) value).getInternalName();
				case "method" -> method = (String) value;
				case "inBackground" -> inBackground = (Boolean) value;
				default -> { }
			}
		}

		@Override
		public AnnotationVisitor visitArray(String name) {
			List<String> found = new ArrayList<>();
			parameters = found;
			return new AnnotationVisitor(Opcodes.ASM9) {
				@Override
				public void visit(String ignored, Object value) {
					found.add(((Type) value).getDescriptor());
				}
			};
		}

		@Override
		public void visitEnd() {
			String label = owner.replace('/', '.') + "." + method;
			if (!handler.isMainClass || !handler.description.equals(HANDLER_DESCRIPTION)) {
				problems.add("The hook " + handler.name + " must be a method of the class Code that takes one HookCall and returns nothing.");
			} else if (!owner.startsWith("net/minecraft/") || !CodeRules.mayCallClass(owner)) {
				problems.add("Only classes of Minecraft can be hooked, not " + label + ".");
			} else if (isBefore && method.equals("<init>")) {
				problems.add("A constructor can only be hooked with @After: " + label + ".");
			} else {
				findMethod(label);
			}
		}

		private void findMethod(String label) {
			byte[] classFile = readClassFile(owner);
			if (classFile == null) {
				problems.add("There is no class " + owner.replace('/', '.') + " to hook.");
				return;
			}
			List<String> descriptions = findDescriptions(classFile, method, parameters);
			if (descriptions.isEmpty()) {
				problems.add("Cannot hook " + label + ". The class itself has no such method with code. "
						+ "Name the class that declares it, and give the right parameters.");
			} else if (descriptions.size() > 1) {
				problems.add("There are " + descriptions.size() + " methods called " + label + ", so the hook needs parameters.");
			} else {
				hooks.add(new HookTarget(owner, method, descriptions.getFirst(), handler.name, isBefore, inBackground));
			}
		}
	}

	private static List<String> findDescriptions(byte[] classFile, String method, @Nullable List<String> parameters) {
		List<String> found = new ArrayList<>();
		new ClassReader(classFile).accept(new ClassVisitor(Opcodes.ASM9) {
			@Override
			public @Nullable MethodVisitor visitMethod(int access, String name, String description, String signature, String[] exceptions) {
				boolean hasCode = (access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_BRIDGE)) == 0;
				boolean hasRightParameters = parameters == null
						|| parameters.equals(Stream.of(Type.getArgumentTypes(description)).map(Type::getDescriptor).toList());
				if (hasCode && name.equals(method) && hasRightParameters) {
					found.add(description);
				}
				return null;
			}
		}, ClassReader.SKIP_CODE);
		return found;
	}

	private static byte @Nullable [] readClassFile(String className) {
		try (InputStream input = CodeChecker.class.getClassLoader().getResourceAsStream(className + ".class")) {
			return input == null ? null : input.readAllBytes();
		} catch (IOException problem) {
			return null;
		}
	}

	/** For the workshop: checks the class files in a folder, and prints one line for each problem. */
	public static void main(String[] folders) throws IOException {
		Path folder = Path.of(folders[0]);
		Map<String, byte[]> classFiles = new HashMap<>();
		try (Stream<Path> files = Files.walk(folder)) {
			for (Path file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
				String name = folder.relativize(file).toString().replace('\\', '/');
				classFiles.put(name.substring(0, name.length() - ".class".length()), Files.readAllBytes(file));
			}
		}
		new CodeChecker(classFiles).problems().forEach(System.out::println);
	}
}
