package inventionmod.code;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Runs a method of an invention's code each time right after a method of Minecraft ran on the server.
 * It can look at the result and change it.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(After.Several.class)
public @interface After {
	/** The class that contains the method's own code, not a class that inherits it. */
	Class<?> type();

	String method();

	/** Only needed when the class has several methods with this name. */
	Class<?>[] parameters() default {};

	/** True to also run on the background threads that make new parts of the world. */
	boolean inBackground() default false;

	@Target(ElementType.METHOD)
	@Retention(RetentionPolicy.RUNTIME)
	@interface Several {
		After[] value();
	}
}
