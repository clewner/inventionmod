package inventionmod.code;

/**
 * One method of Minecraft that an invention wants to hook, and the method of the invention that should run.
 * Class names are written with slashes, as in class files.
 */
public record HookTarget(String owner, String method, String description, String handler, boolean isBefore, boolean inBackground) {
	String methodKey() {
		return owner + "." + method + description;
	}
}
