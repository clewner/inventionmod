package inventionmod.script;

/** Something a script did wrong. The message is written so that the inventor can fix the script. */
public class ScriptProblem extends RuntimeException {
	public ScriptProblem(String message) {
		super(message);
	}
}
