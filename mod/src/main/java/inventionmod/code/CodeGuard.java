package inventionmod.code;

import java.util.function.BooleanSupplier;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.HashSet;
import java.util.Set;

/** Stops code that never ends. It adds a look at the clock to each loop and method of an invention's code. */
public class CodeGuard {
	private static final long LONGEST_NANOSECONDS = 2_000_000_000L;
	private static final int CHECKS_BETWEEN_CLOCK_READS = 256;
	private static final ThreadLocal<Timer> TIMERS = ThreadLocal.withInitial(Timer::new);

	private static class Timer {
		int depth;
		long startTime;
		int checkCount;
	}

	/** An error instead of an exception, so that the code does not catch it by accident. */
	static class TookTooLong extends Error {
		TookTooLong() {
			super("The code ran for more than 2 seconds without ending.");
		}
	}

	/** Runs code with a time limit. Code that is called from other limited code shares its time. */
	static boolean run(BooleanSupplier code) {
		Timer timer = TIMERS.get();
		if (timer.depth == 0) {
			timer.startTime = System.nanoTime();
		}
		timer.depth++;
		try {
			return code.getAsBoolean();
		} finally {
			timer.depth--;
		}
	}

	/** Called by every loop and method of an invention's code. */
	public static void check() {
		Timer timer = TIMERS.get();
		timer.checkCount++;
		boolean isTimeToLook = timer.checkCount % CHECKS_BETWEEN_CLOCK_READS == 0;
		if (isTimeToLook && timer.depth > 0 && System.nanoTime() - timer.startTime > LONGEST_NANOSECONDS) {
			throw new TookTooLong();
		}
	}

	static byte[] addChecks(byte[] classFile) {
		ClassReader reader = new ClassReader(classFile);
		ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
			@Override
			public MethodVisitor visitMethod(int access, String name, String description, String signature, String[] exceptions) {
				return new CheckedMethod(super.visitMethod(access, name, description, signature, exceptions));
			}
		}, 0);
		return writer.toByteArray();
	}

	private static class CheckedMethod extends MethodVisitor {
		private final Set<Label> passedLabels = new HashSet<>();

		CheckedMethod(MethodVisitor visitor) {
			super(Opcodes.ASM9, visitor);
		}

		private void addCheck() {
			super.visitMethodInsn(Opcodes.INVOKESTATIC, Type.getInternalName(CodeGuard.class), "check", "()V", false);
		}

		@Override
		public void visitCode() {
			super.visitCode();
			addCheck();
		}

		@Override
		public void visitLabel(Label label) {
			passedLabels.add(label);
			super.visitLabel(label);
		}

		@Override
		public void visitJumpInsn(int instruction, Label label) {
			// Every loop has to jump back at some point.
			if (passedLabels.contains(label)) {
				addCheck();
			}
			super.visitJumpInsn(instruction, label);
		}
	}
}
