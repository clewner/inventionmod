package inventionmod.code;

import org.jspecify.annotations.Nullable;

/** One call of a hooked method of Minecraft, which an invention's code can look at and change. */
public final class HookCall {
	private final HookTypes types;
	private final @Nullable Object self;
	private final Object[] arguments;
	private final boolean isBefore;
	private @Nullable Object result;
	private boolean isCancelled;

	HookCall(HookTypes types, @Nullable Object self, Object[] arguments, boolean isBefore, @Nullable Object result) {
		this.types = types;
		this.self = self;
		this.arguments = arguments;
		this.isBefore = isBefore;
		this.result = result;
	}

	/** The object that the method was called on, or null for a static method. */
	@SuppressWarnings("unchecked")
	public <T> T self() {
		return (T) self;
	}

	/** An argument of the method. The first one is number 0. */
	@SuppressWarnings("unchecked")
	public <T> T argument(int index) {
		return (T) arguments[index];
	}

	/** Changes an argument. Only possible before the method runs. */
	public void setArgument(int index, @Nullable Object value) {
		checkIsBefore("setArgument");
		arguments[index] = types.convertArgument(index, value);
	}

	/** Stops a method without a result from running. */
	public void cancel() {
		checkIsBefore("cancel");
		if (types.hasResult()) {
			throw new IllegalStateException("This method has a result, so use cancelWith(result).");
		}
		isCancelled = true;
	}

	/** Stops the method from running, and gives this result instead. */
	public void cancelWith(@Nullable Object newResult) {
		checkIsBefore("cancelWith");
		result = types.convertResult(newResult);
		isCancelled = true;
	}

	/** What the method returned. Only known after it ran. */
	@SuppressWarnings("unchecked")
	public <T> T result() {
		return (T) result;
	}

	/** Changes what the method returned. Only possible after it ran. */
	public void setResult(@Nullable Object newResult) {
		if (isBefore) {
			throw new IllegalStateException("Before the method runs, use cancelWith(result).");
		}
		result = types.convertResult(newResult);
	}

	private void checkIsBefore(String name) {
		if (!isBefore) {
			throw new IllegalStateException(name + " only works in a @Before method.");
		}
	}

	/** Used by the hooked method itself. */
	public boolean isCancelled() {
		return isCancelled;
	}
}
