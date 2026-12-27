package inventionmod.invention;

import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import inventionmod.code.CodeChecker;

/** One invention, exactly as the workshop sends it. */
public class Invention {
	private static final Pattern FUNCTION_PATTERN = Pattern.compile("\\bfunction\\s+(\\w+)");

	/** A fingerprint of the recipe. A grid can be compared with it, but the recipe cannot be read from it. */
	public String recipeFingerprint = "";
	/** The readable recipe. Only files and workshops from before the fingerprints still have it. */
	public String recipeKey = "";
	public String id = "";
	public int revision;
	public long changeNumber;
	/** The workshop's owner removed it for everyone. */
	public boolean isRemoved;
	public Definition definition = new Definition();

	/** Which functions the script has. Players' games get this instead of the script itself. */
	public Set<String> scriptFunctions = new HashSet<>();
	/** Which events the invention's own code reacts to. Players' games get these as if they were in the script. */
	public Set<String> codeFunctions = new HashSet<>();

	/** Replaces a readable recipe with its fingerprint. */
	public void hideRecipe() {
		if (!recipeKey.isEmpty()) {
			recipeFingerprint = RecipeShape.makeFingerprint(recipeKey);
			recipeKey = "";
		}
	}

	public static class Definition {
		public String name = "";
		public String description = "";
		public int craftedCount = 1;
		public int maxStackSize = 64;
		public int durability;
		public boolean shimmers;
		public boolean heldLikeTool;
		public double attackDamage;
		public double attackSpeed = 4;
		public String toolType = "none";
		public double miningSpeed = 1;
		public String wearSlot = "none";
		public double armorPoints;
		public double armorToughness;
		/** From 0 to 1, where 1 is never pushed back. */
		public double knockbackResistance;
		public @Nullable Food food;
		public String itemTexture = "";
		public List<Texture> textures = List.of();
		public @Nullable BlockTextures block;
		public List<EntityDefinition> entities = List.of();
		/** Pictures for the whole screen, such as the view through a scope. */
		public List<Overlay> overlays = List.of();
		/** The room for items in the item, block or entity itself, such as in a backpack. 0 is none. */
		public int storageSlots;
		public String script = "";
		/** The invention's own code, already compiled by the workshop: class files as text, by class name. */
		public Map<String, String> compiledCode = Map.of();
	}

	public static class Food {
		public int nutrition;
		public double saturation;
		public boolean alwaysEdible;
		public double eatSeconds = 1.6;
	}

	public static class Texture {
		public String id = "";
		public List<PaletteEntry> palette = List.of();
		public List<String> rows = List.of();
	}

	public static class PaletteEntry {
		public String symbol = "";
		public String color = "";
		/** Only the colors of overlays can be see-through. */
		public double opacity = 1;
	}

	public static class Overlay {
		public String id = "";
		public List<PaletteEntry> palette = List.of();
		public List<String> rows = List.of();
		/** The rows are only the top left quarter, and the other quarters mirror it. */
		public boolean isMirrored;
		/** Stretched over the whole screen, instead of a square in the middle. */
		public boolean fillsScreen;
	}

	public static class BlockTextures {
		public String topTexture = "";
		public String sideTexture = "";
		public String bottomTexture = "";
	}

	public static class EntityDefinition {
		public String id = "";
		public String texture = "";
		public double width = 0.5;
		public double height = 0.5;
		public double gravity;
		public double drag;
		public double bounciness;
		public boolean floatsOnWater;
		/** 0 means that it stays until it is removed. */
		public double lifetimeSeconds = 60;
		public boolean glowsInTheDark;
		public @Nullable String lineColor;
		/** The 3D body, or null for a flat picture. */
		public @Nullable BodyModel model;
		/** How it drives, or null if nobody can ride it. */
		public @Nullable Drive drive;
	}

	/** Lets a player sit on an entity and steer it. The player's own game does this, as smoothly as with a boat. */
	public static class Drive {
		/** Where it can go: ground, water or air. */
		public String kind = "ground";
		/** In blocks per second. */
		public double topSpeed = 10;
		public double secondsToTopSpeed = 1.5;
		/** In degrees per second. */
		public double turnSpeed = 120;
		/** It turns to where the driver looks, instead of with the left and right keys. */
		public boolean steersWithView;
		public double stepHeight = 1;
		public double jumpHeight;
		/** Where people sit, in pixels like the body. The first seat is the driver's. */
		public List<Numbers> seats = List.of();
	}

	public static class BodyModel {
		public List<BodyPart> parts = List.of();
	}

	/**
	 * One box of a body. Everything is measured in pixels, 16 to a block, from the middle of the ground under the body.
	 * The body looks along z, y is up, and x is the body's own left.
	 */
	public static class BodyPart {
		public String id = "";
		/** The part that this one is attached to, so that they move together. */
		public @Nullable String parent;
		public Numbers from = new Numbers();
		public Numbers size = new Numbers();
		public Numbers pivot = new Numbers();
		public Numbers tilt = new Numbers();
		public String texture = "";
		public List<FaceTexture> faceTextures = List.of();
		public String motion = "none";
	}

	public static class Numbers {
		public float x;
		public float y;
		public float z;
	}

	public static class FaceTexture {
		public String side = "";
		public String texture = "";
	}

	public boolean hasCode() {
		return !definition.compiledCode.isEmpty();
	}

	public Map<String, byte[]> readClassFiles() {
		Map<String, byte[]> classFiles = new HashMap<>();
		definition.compiledCode.forEach((name, text) -> classFiles.put(name, Base64.getDecoder().decode(text)));
		return classFiles;
	}

	/** Finds the names of the functions in the script and the code. */
	public void readFunctions() {
		codeFunctions = hasCode() ? new CodeChecker(readClassFiles()).eventFunctions() : new HashSet<>();
		scriptFunctions = new HashSet<>();
		Matcher matcher = FUNCTION_PATTERN.matcher(definition.script);
		while (matcher.find()) {
			scriptFunctions.add(matcher.group(1));
		}
	}

	public boolean hasFunction(String name) {
		return scriptFunctions.contains(name) || codeFunctions.contains(name);
	}

	public @Nullable EntityDefinition findEntity(String entityId) {
		for (EntityDefinition entity : definition.entities) {
			if (entity.id.equals(entityId)) {
				return entity;
			}
		}
		return null;
	}
}
