package inventionmod.test;

import java.util.List;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

import inventionmod.invention.Invention;
import inventionmod.item.InventionStacks;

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

	@GameTest
	public void wornInventionHasAllArmorStats(GameTestHelper helper) {
		Invention invention = new Invention();
		invention.id = "armortest";
		invention.definition.wearSlot = "chest";
		invention.definition.armorPoints = 8;
		invention.definition.armorToughness = 3;
		invention.definition.knockbackResistance = 0.1;
		LivingEntity zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 1, 1, 1);
		double armorBefore = zombie.getAttributeValue(Attributes.ARMOR);
		zombie.setItemSlot(EquipmentSlot.CHEST, InventionStacks.create(invention, 1));
		helper.succeedWhen(() -> {
			checkNear(helper, armorBefore + 8, zombie.getAttributeValue(Attributes.ARMOR), "armor");
			checkNear(helper, 3, zombie.getAttributeValue(Attributes.ARMOR_TOUGHNESS), "toughness");
			checkNear(helper, 0.1, zombie.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), "knockback resistance");
		});
	}

	private static void checkNear(GameTestHelper helper, double expected, double found, String name) {
		helper.assertTrue(Math.abs(expected - found) < 0.001, "The " + name + " should be " + expected + ", not " + found);
	}
}
