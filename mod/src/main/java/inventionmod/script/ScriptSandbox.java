package inventionmod.script;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;

/** Makes script contexts that cannot see any Java class and that stop after a fixed amount of work. */
class ScriptSandbox extends ContextFactory {
	private static final int CHECK_EVERY = 5_000;
	private static final int DEEPEST_CALL = 200;

	@Override
	protected Context makeContext() {
		Context context = super.makeContext();
		context.setLanguageVersion(Context.VERSION_ES6);
		context.setInterpretedMode(true);
		context.setInstructionObserverThreshold(CHECK_EVERY);
		context.setMaximumInterpreterStackDepth(DEEPEST_CALL);
		context.setClassShutter(className -> false);
		return context;
	}

	@Override
	protected void observeInstructionCount(Context context, int instructionCount) {
		InventionScript script = (InventionScript) context.getThreadLocal(InventionScript.class);
		if (script != null) {
			script.countSteps(instructionCount);
		}
	}

	/** Thrown when a script is over its limit. It is an Error so that a script cannot catch it. */
	static class LimitReached extends Error {
		LimitReached(String message) {
			super(message, null, false, false);
		}
	}
}
