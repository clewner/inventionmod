package inventionmod.invention;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;

import inventionmod.ModContent;

/** Writes what is in a crafting grid as text, in the same way as recipe.py in the workshop. */
public class RecipeShape {
	/** One item alone cannot be invented from. The same number as in recipe.py in the workshop. */
	private static final int FEWEST_INGREDIENTS = 2;

	/** Counts filled slots, so a stack in one slot is one ingredient. */
	public static boolean hasEnoughIngredients(CraftingInput input) {
		return input.ingredientCount() >= FEWEST_INGREDIENTS;
	}

	/** One inner list for each row. An empty text is an empty slot. */
	public static List<List<String>> readRows(CraftingInput input) {
		List<List<String>> rows = new ArrayList<>();
		for (int y = 0; y < input.height(); y++) {
			List<String> row = new ArrayList<>();
			for (int x = 0; x < input.width(); x++) {
				row.add(nameOf(input.getItem(x, y)));
			}
			rows.add(row);
		}
		return rows;
	}

	/** Minecraft already removes the empty edges of the grid, so only mirroring is left to handle. */
	public static String makeKey(CraftingInput input) {
		List<List<String>> rows = readRows(input);
		List<List<String>> mirroredRows = rows.stream().map(List::reversed).toList();
		String normalText = joinRows(rows);
		String mirroredText = joinRows(mirroredRows);
		return normalText.compareTo(mirroredText) <= 0 ? normalText : mirroredText;
	}

	/** The same as makeRecipeFingerprint in recipe.py in the workshop. */
	public static String makeFingerprint(String recipeKey) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(recipeKey.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException problem) {
			throw new IllegalStateException("Every Java has SHA-256", problem);
		}
	}

	private static String joinRows(List<List<String>> rows) {
		return String.join("/", rows.stream().map(row -> String.join(",", row)).toList());
	}

	private static String nameOf(ItemStack stack) {
		if (stack.isEmpty()) {
			return "";
		}
		// Any planks and any logs count as the same ingredient, as in most of Minecraft's recipes.
		if (stack.is(ItemTags.PLANKS)) {
			return "#minecraft:planks";
		}
		if (stack.is(ItemTags.LOGS)) {
			return "#minecraft:logs";
		}
		String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		String inventionId = stack.get(ModContent.INVENTION_ID);
		return inventionId == null ? itemId : itemId + "/" + inventionId;
	}
}
