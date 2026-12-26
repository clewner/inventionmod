package inventionmod.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class InventionScriptTest {
	private final List<Object> seen = new ArrayList<>();

	private boolean runScript(String source) {
		InventionScript script = new InventionScript(source);
		ScriptHandle event = new ScriptHandle(script);
		event.addValue("position", () -> new ScriptPosition(1, 2, 3));
		event.addFunction("tell", arguments -> {
			seen.add(arguments.raw(0));
			return null;
		});
		event.addFunction("move", arguments -> arguments.position(0));
		return script.call("onUse", event);
	}

	private String problemOf(String source) {
		return assertThrows(ScriptProblem.class, () -> runScript(source)).getMessage();
	}

	private static void assertContains(String expected, String text) {
		assertTrue(text.contains(expected), text);
	}

	@Test
	void modernScriptWorks() {
		assertTrue(runScript("""
				const speeds = [1, 2, 3];
				function onUse(event) {
				  const {x, y} = event.position;
				  let total = 0;
				  for (const speed of speeds) { total += speed; }
				  event.tell(`total ${total + x + y} ${[...speeds].map(speed => speed * 2).join("-")}`);
				  event.tell(event.move({x: 5, y: 6, z: 7}).z);
				  return true;
				}"""));
		assertEquals("total 9 2-4-6", seen.get(0).toString());
		assertEquals(7.0, seen.get(1));
	}

	@Test
	void constInsideLoopsWorks() {
		runScript("""
				function onUse(event) {
				  for (const number of [1, 2, 3]) {
				    const doubled = number * 2;
				    if (doubled > 2) { const big = doubled; event.tell(big); }
				  }
				  { const same = 7; event.tell(same); }
				  { const same = 8; event.tell(same); }
				}""");
		assertEquals(List.of(4.0, 6.0, 7.0, 8.0), seen.stream().map(number -> ((Number) number).doubleValue()).toList());
	}

	@Test
	void missingFunctionIsFine() {
		assertFalse(runScript("function onEaten(event) {}"));
	}

	@Test
	void problemsNameTheLine() {
		assertContains("line 2", problemOf("function onUse(event) {\n  missing();\n}"));
		assertContains("line 1", problemOf("function onUse(event {"));
		assertContains("needs a position", problemOf("function onUse(event) {\n event.move(4); }"));
		assertContains("normal number", problemOf("function onUse(event) { event.move({x: 0/0, y: 1, z: 1}); }"));
		assertContains("cannot change", problemOf("function onUse(event) { event.position = 4; }"));
	}

	@Test
	void endlessScriptsAreStopped() {
		assertContains("too long", problemOf("while (true) {}"));
		assertContains("too long", problemOf("function onUse(event) { while (true) { try { while (true) {} } catch (error) {} finally { continue; } } }"));
		assertContains("2000 times", problemOf("function onUse(event) { for (let i = 0; i < 5000; i++) { event.tell(i); } }"));
		problemOf("function onUse(event) { onUse(event); }");
	}

	@Test
	void scriptsCannotReachJava() {
		problemOf("java.lang.System.exit(1)");
		problemOf("Packages.java.lang.System.exit(1)");
		problemOf("function onUse(event) { event.getClass().forName('java.lang.Runtime'); }");
		problemOf("function onUse(event) { event.tell.getClass(); }");
		problemOf("new JavaImporter()");
		runScript("function onUse(event) { try { null.x } catch (error) { event.tell(typeof error.javaException); event.tell(typeof error.rhinoException); } }");
		assertEquals("undefined", seen.get(0).toString());
		assertEquals("undefined", seen.get(1).toString());
	}
}
