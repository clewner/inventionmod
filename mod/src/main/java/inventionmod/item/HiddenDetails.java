package inventionmod.item;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

import inventionmod.ModContent;

/**
 * Minecraft sends whole items to everyone who can see them. For inventions that would give away the name, description
 * and stats, so items that a player only sees are replaced by a copy that has just what it takes to draw them.
 */
public class HiddenDetails {
	/** CONSUMABLE is here because other players have to see how someone eats. */
	private static final List<DataComponentType<?>> VISIBLE_COMPONENTS = List.of(
			ModContent.INVENTION_ID, DataComponents.ITEM_MODEL, DataComponents.CUSTOM_NAME,
			DataComponents.ENCHANTMENT_GLINT_OVERRIDE, DataComponents.CONSUMABLE);
	private static final List<String> VISIBLE_COMPONENT_NAMES = VISIBLE_COMPONENTS.stream()
			.map(type -> BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type).toString()).toList();

	public static ItemStack hide(ItemStack stack) {
		if (stack.is(ModContent.ITEM)) {
			return copyLook(stack);
		}
		if (!hasInventionInside(stack)) {
			return stack;
		}
		ItemStack copy = stack.copy();
		BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
		if (bundle != null) {
			copy.set(DataComponents.BUNDLE_CONTENTS, bundle.copyWithContents(bundle.itemCopies().map(HiddenDetails::hide)));
		}
		ItemContainerContents container = stack.get(DataComponents.CONTAINER);
		if (container != null) {
			copy.set(DataComponents.CONTAINER, container.copyWithContents(container.itemCopies().map(HiddenDetails::hide)));
		}
		return copy;
	}

	private static ItemStack copyLook(ItemStack stack) {
		ItemStack look = new ItemStack(ModContent.ITEM, stack.getCount());
		for (DataComponentType<?> type : VISIBLE_COMPONENTS) {
			copyComponent(type, stack, look);
		}
		if (stack.hasFoil()) {
			look.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		}
		return look;
	}

	private static <T> void copyComponent(DataComponentType<T> type, ItemStack from, ItemStack to) {
		T value = from.get(type);
		if (value != null) {
			to.set(type, value);
		}
	}

	/** Bundles and shulker boxes can hold inventions, and each other. */
	private static boolean hasInventionInside(ItemStack stack) {
		BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
		if (bundle != null && bundle.itemCopies().anyMatch(HiddenDetails::isOrHasInvention)) {
			return true;
		}
		ItemContainerContents container = stack.get(DataComponents.CONTAINER);
		return container != null && container.itemCopies().anyMatch(HiddenDetails::isOrHasInvention);
	}

	private static boolean isOrHasInvention(ItemStack stack) {
		return stack.is(ModContent.ITEM) || hasInventionInside(stack);
	}

	/** The same for blocks that show items, such as shelves. They send their items as saved data. */
	public static CompoundTag hide(CompoundTag tag) {
		CompoundTag copy = tag.copy();
		hideInside(copy);
		return copy;
	}

	private static void hideInside(Tag tag) {
		if (tag instanceof ListTag list) {
			list.forEach(HiddenDetails::hideInside);
		}
		if (!(tag instanceof CompoundTag compound)) {
			return;
		}
		String inventionItemName = BuiltInRegistries.ITEM.getKey(ModContent.ITEM).toString();
		Optional<CompoundTag> components = compound.getCompound("components");
		if (compound.getStringOr("id", "").equals(inventionItemName) && components.isPresent()) {
			List<String> names = List.copyOf(components.get().keySet());
			names.stream().filter(name -> !VISIBLE_COMPONENT_NAMES.contains(name)).forEach(components.get()::remove);
		}
		List.copyOf(compound.keySet()).forEach(name -> hideInside(compound.get(name)));
	}
}
