package inventionmod.invention;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RecipeShapeTest {
	/** The workshop has the same test, because both have to make the same fingerprint. */
	@Test
	void fingerprintIsTheSameAsInTheWorkshop() {
		assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", RecipeShape.makeFingerprint("abc"));
	}
}
