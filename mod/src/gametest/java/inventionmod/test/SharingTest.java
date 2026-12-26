package inventionmod.test;

import java.util.List;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

/** Runs on a server without any players. An invention that another game made must arrive here by itself. */
public class SharingTest {
	@GameTest(maxTicks = 600)
	public void inventionFromAnotherGameCanBeCrafted(GameTestHelper helper) {
		ItemStack planks = new ItemStack(Items.SPRUCE_PLANKS);
		ItemStack stick = new ItemStack(Items.STICK);
		CraftingInput input = CraftingInput.of(3, 2, List.of(planks, ItemStack.EMPTY, stick, planks, planks, ItemStack.EMPTY));

		helper.succeedWhen(() -> {
			var recipe = helper.getLevel().getServer().getRecipeManager()
					.getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());
			helper.assertTrue(recipe.isPresent(), "The recipe has not arrived yet");
			String name = recipe.get().value().assemble(input).getHoverName().getString();
			helper.assertTrue(name.equals("Plank Paddle"), "Expected a paddle, but got " + name);
		});
	}
}
