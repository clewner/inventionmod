package inventionmod.code;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.Map;

/**
 * Adds two calls to a method of Minecraft: one at its start and one at each place where it returns. As source code, it adds:
 *
 * <pre>
 * HookCall call = CodeHooks.before(number, this, new Object[] {first, second});
 * if (call != null) {
 *     if (call.isCancelled()) {
 *         return call.result();
 *     }
 *     first = call.argument(0);
 *     second = call.argument(1);
 * }
 * ...
 * return CodeHooks.after(number, this, new Object[] {first, second}, result);
 * </pre>
 */
class HookWriter {
	private static final String HOOKS = Type.getInternalName(CodeHooks.class);
	private static final String CALL = Type.getInternalName(HookCall.class);
	private static final String OBJECT = "Ljava/lang/Object;";

	/** The hook numbers are by method name and description. */
	static byte[] addHooks(byte[] classFile, Map<String, Integer> hookNumbers) {
		ClassReader reader = new ClassReader(classFile);
		ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
			@Override
			public MethodVisitor visitMethod(int access, String name, String description, String signature, String[] exceptions) {
				MethodVisitor visitor = super.visitMethod(access, name, description, signature, exceptions);
				Integer number = hookNumbers.get(name + description);
				return number == null ? visitor : new HookedMethod(visitor, access, name, description, number);
			}
		}, 0);
		return writer.toByteArray();
	}

	private static class HookedMethod extends MethodVisitor {
		private final boolean isStatic;
		private final boolean isConstructor;
		private final Type[] parameterTypes;
		private final Type resultType;
		private final int hookNumber;

		HookedMethod(MethodVisitor visitor, int access, String name, String description, int hookNumber) {
			super(Opcodes.ASM9, visitor);
			this.isStatic = (access & Opcodes.ACC_STATIC) != 0;
			this.isConstructor = name.equals("<init>");
			this.parameterTypes = Type.getArgumentTypes(description);
			this.resultType = Type.getReturnType(description);
			this.hookNumber = hookNumber;
		}

		@Override
		public void visitCode() {
			super.visitCode();
			// An object does not exist yet at the start of its constructor.
			if (!isConstructor) {
				addStart();
			}
		}

		private void addStart() {
			Label changeArguments = new Label();
			Label goOn = new Label();
			loadSelfAndArguments();
			super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "before", "(I" + OBJECT + "[" + OBJECT + ")L" + CALL + ";", false);
			super.visitInsn(Opcodes.DUP);
			super.visitJumpInsn(Opcodes.IFNULL, goOn);
			super.visitInsn(Opcodes.DUP);
			super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CALL, "isCancelled", "()Z", false);
			super.visitJumpInsn(Opcodes.IFEQ, changeArguments);
			if (resultType == Type.VOID_TYPE) {
				super.visitInsn(Opcodes.POP);
			} else {
				super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CALL, "result", "()" + OBJECT, false);
				convertFromObject(resultType);
			}
			super.visitInsn(resultType.getOpcode(Opcodes.IRETURN));

			super.visitLabel(changeArguments);
			super.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {CALL});
			int place = isStatic ? 0 : 1;
			for (int index = 0; index < parameterTypes.length; index++) {
				super.visitInsn(Opcodes.DUP);
				super.visitIntInsn(Opcodes.SIPUSH, index);
				super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CALL, "argument", "(I)" + OBJECT, false);
				convertFromObject(parameterTypes[index]);
				super.visitVarInsn(parameterTypes[index].getOpcode(Opcodes.ISTORE), place);
				place += parameterTypes[index].getSize();
			}

			// Java wants at least one instruction between two frames, also when there are no arguments.
			super.visitInsn(Opcodes.NOP);
			super.visitLabel(goOn);
			super.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {CALL});
			super.visitInsn(Opcodes.POP);
		}

		@Override
		public void visitInsn(int instruction) {
			boolean isReturn = instruction >= Opcodes.IRETURN && instruction <= Opcodes.RETURN;
			if (isReturn) {
				addEnd();
			}
			super.visitInsn(instruction);
		}

		private void addEnd() {
			if (resultType == Type.VOID_TYPE) {
				super.visitInsn(Opcodes.ACONST_NULL);
			} else {
				convertToObject(resultType);
			}
			loadSelfAndArguments();
			super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "after",
					"(" + OBJECT + "I" + OBJECT + "[" + OBJECT + ")" + OBJECT, false);
			if (resultType == Type.VOID_TYPE) {
				super.visitInsn(Opcodes.POP);
			} else {
				convertFromObject(resultType);
			}
		}

		private void loadSelfAndArguments() {
			super.visitLdcInsn(hookNumber);
			if (isStatic) {
				super.visitInsn(Opcodes.ACONST_NULL);
			} else {
				super.visitVarInsn(Opcodes.ALOAD, 0);
			}
			super.visitIntInsn(Opcodes.SIPUSH, parameterTypes.length);
			super.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
			int place = isStatic ? 0 : 1;
			for (int index = 0; index < parameterTypes.length; index++) {
				super.visitInsn(Opcodes.DUP);
				super.visitIntInsn(Opcodes.SIPUSH, index);
				super.visitVarInsn(parameterTypes[index].getOpcode(Opcodes.ILOAD), place);
				convertToObject(parameterTypes[index]);
				super.visitInsn(Opcodes.AASTORE);
				place += parameterTypes[index].getSize();
			}
		}

		/** For example from int to Integer. */
		private void convertToObject(Type type) {
			String objectType = objectTypeOf(type);
			if (isPrimitive(type)) {
				super.visitMethodInsn(Opcodes.INVOKESTATIC, objectType, "valueOf", "(" + type + ")L" + objectType + ";", false);
			}
		}

		/** For example from Integer to int. */
		private void convertFromObject(Type type) {
			super.visitTypeInsn(Opcodes.CHECKCAST, objectTypeOf(type));
			if (isPrimitive(type)) {
				super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, objectTypeOf(type), type.getClassName() + "Value", "()" + type, false);
			}
		}

		private static boolean isPrimitive(Type type) {
			return type.getSort() != Type.OBJECT && type.getSort() != Type.ARRAY;
		}

		private static String objectTypeOf(Type type) {
			return switch (type.getSort()) {
				case Type.BOOLEAN -> "java/lang/Boolean";
				case Type.CHAR -> "java/lang/Character";
				case Type.BYTE -> "java/lang/Byte";
				case Type.SHORT -> "java/lang/Short";
				case Type.INT -> "java/lang/Integer";
				case Type.LONG -> "java/lang/Long";
				case Type.FLOAT -> "java/lang/Float";
				case Type.DOUBLE -> "java/lang/Double";
				default -> type.getInternalName();
			};
		}
	}
}
