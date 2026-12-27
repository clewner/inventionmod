package inventionmod.item;

import java.util.List;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.Block;

import inventionmod.InventionMod;
import inventionmod.ModContent;
import inventionmod.invention.Invention;
import inventionmod.player.KeyNames;

/** Makes the item stack of an invention, with its name, strength, food value and so on. */
public class InventionStacks {
	private static final double PLAYER_ATTACK_DAMAGE = 1;
	private static final double PLAYER_ATTACK_SPEED = 4;

	public static ItemStack create(Invention invention, int count) {
		Invention.Definition definition = invention.definition;
		ItemStack stack = new ItemStack(ModContent.ITEM, count);

		stack.set(ModContent.INVENTION_ID, invention.id);
		stack.set(DataComponents.ITEM_NAME, Component.literal(definition.name));
		stack.set(DataComponents.LORE, new ItemLore(List.of(
				KeyNames.fillIn(definition.description).withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false)))));
		stack.set(DataComponents.ITEM_MODEL, InventionMod.id(modelNameOf(definition)));
		stack.set(DataComponents.MAX_STACK_SIZE, definition.maxStackSize);
		// Each invention has its own cooldown, instead of one for all inventions together.
		stack.set(DataComponents.USE_COOLDOWN, new UseCooldown(0.05F, Optional.of(InventionMod.id("invention/" + invention.id))));

		if (definition.shimmers) {
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		}
		if (definition.durability > 0) {
			stack.set(DataComponents.MAX_DAMAGE, definition.durability);
			stack.set(DataComponents.DAMAGE, 0);
			stack.set(DataComponents.WEAPON, new Weapon(1));
		}
		addTool(stack, definition);
		addFood(stack, definition);
		addStrength(stack, definition);
		return stack;
	}

	private static String modelNameOf(Invention.Definition definition) {
		if (definition.block != null) {
			return "invention_block";
		}
		// Things with a string point forward in the hand, like a fishing rod, so the string starts at the tip.
		if (definition.entities.stream().anyMatch(entity -> entity.lineColor != null)) {
			return "invention_rod";
		}
		return definition.heldLikeTool ? "invention_tool" : "invention";
	}

	private static void addTool(ItemStack stack, Invention.Definition definition) {
		TagKey<Block> minedBlocks = switch (definition.toolType) {
			case "pickaxe" -> BlockTags.MINEABLE_WITH_PICKAXE;
			case "axe" -> BlockTags.MINEABLE_WITH_AXE;
			case "shovel" -> BlockTags.MINEABLE_WITH_SHOVEL;
			case "hoe" -> BlockTags.MINEABLE_WITH_HOE;
			case "sword" -> BlockTags.SWORD_EFFICIENT;
			default -> null;
		};
		if (minedBlocks == null) {
			return;
		}

		TagKey<Block> tooHardBlocks = BlockTags.INCORRECT_FOR_WOODEN_TOOL;
		if (definition.miningSpeed >= 8) {
			tooHardBlocks = BlockTags.INCORRECT_FOR_DIAMOND_TOOL;
		} else if (definition.miningSpeed >= 6) {
			tooHardBlocks = BlockTags.INCORRECT_FOR_IRON_TOOL;
		} else if (definition.miningSpeed >= 4) {
			tooHardBlocks = BlockTags.INCORRECT_FOR_STONE_TOOL;
		}

		float speed = (float) definition.miningSpeed;
		stack.set(DataComponents.TOOL, new Tool(List.of(
				Tool.Rule.deniesDrops(BuiltInRegistries.BLOCK.getOrThrow(tooHardBlocks)),
				Tool.Rule.minesAndDrops(BuiltInRegistries.BLOCK.getOrThrow(minedBlocks), speed)), 1, 1, true));
	}

	private static void addFood(ItemStack stack, Invention.Definition definition) {
		Invention.Food food = definition.food;
		if (food == null) {
			return;
		}
		stack.set(DataComponents.FOOD, new FoodProperties(food.nutrition, (float) food.saturation, food.alwaysEdible));
		stack.set(DataComponents.CONSUMABLE, Consumables.defaultFood().consumeSeconds((float) food.eatSeconds).build());
	}

	private static void addStrength(ItemStack stack, Invention.Definition definition) {
		ItemAttributeModifiers.Builder modifiers = ItemAttributeModifiers.builder();

		if (definition.attackDamage > PLAYER_ATTACK_DAMAGE) {
			modifiers.add(Attributes.ATTACK_DAMAGE,
					new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, definition.attackDamage - PLAYER_ATTACK_DAMAGE,
							AttributeModifier.Operation.ADD_VALUE),
					EquipmentSlotGroup.MAINHAND);
			modifiers.add(Attributes.ATTACK_SPEED,
					new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, definition.attackSpeed - PLAYER_ATTACK_SPEED,
							AttributeModifier.Operation.ADD_VALUE),
					EquipmentSlotGroup.MAINHAND);
		}

		EquipmentSlot wearSlot = wearSlotOf(definition);
		if (wearSlot != null) {
			stack.set(DataComponents.EQUIPPABLE, Equippable.builder(wearSlot).build());
			addWornStrength(modifiers, Attributes.ARMOR, "armor", definition.armorPoints, wearSlot);
			addWornStrength(modifiers, Attributes.ARMOR_TOUGHNESS, "toughness", definition.armorToughness, wearSlot);
			addWornStrength(modifiers, Attributes.KNOCKBACK_RESISTANCE, "knockback_resistance",
					definition.knockbackResistance, wearSlot);
		}
		stack.set(DataComponents.ATTRIBUTE_MODIFIERS, modifiers.build());
	}

	private static void addWornStrength(ItemAttributeModifiers.Builder modifiers, Holder<Attribute> attribute,
			String name, double amount, EquipmentSlot wearSlot) {
		if (amount > 0) {
			modifiers.add(attribute,
					new AttributeModifier(InventionMod.id(name + "/" + wearSlot.getName()), amount,
							AttributeModifier.Operation.ADD_VALUE),
					EquipmentSlotGroup.bySlot(wearSlot));
		}
	}

	private static EquipmentSlot wearSlotOf(Invention.Definition definition) {
		return switch (definition.wearSlot) {
			case "head" -> EquipmentSlot.HEAD;
			case "chest" -> EquipmentSlot.CHEST;
			case "legs" -> EquipmentSlot.LEGS;
			case "feet" -> EquipmentSlot.FEET;
			default -> null;
		};
	}
}
