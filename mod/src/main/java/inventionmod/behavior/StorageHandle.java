package inventionmod.behavior;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import inventionmod.script.InventionScript;
import inventionmod.script.ScriptHandle;

/** Everything a script can do with the items that are stored in its invention. */
class StorageHandle {
	private final InventionScript script;
	private final Container storage;
	private final int slotCount;

	StorageHandle(InventionScript script, Container storage, int slotCount) {
		this.script = script;
		this.storage = storage;
		this.slotCount = slotCount;
	}

	ScriptHandle create() {
		ScriptHandle handle = new ScriptHandle(script);
		handle.addValue("items", this::listItems);
		handle.addFunction("count", arguments -> count(readItem(arguments.text(0))));
		handle.addFunction("take", arguments -> take(readItem(arguments.text(0)), arguments.integerBetween(1, 0, 4000)));
		handle.addFunction("add", arguments -> add(readItem(arguments.text(0)), arguments.integerBetween(1, 0, 4000)));
		return handle;
	}

	private static Item readItem(String itemId) {
		return GameLookup.find(BuiltInRegistries.ITEM, "item", itemId).value();
	}

	private List<ScriptHandle> listItems() {
		List<ScriptHandle> items = new ArrayList<>();
		for (int slot = 0; slot < slotCount; slot++) {
			ItemStack stack = storage.getItem(slot);
			if (!stack.isEmpty()) {
				String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
				String name = stack.getHoverName().getString();
				int count = stack.getCount();
				items.add(new ScriptHandle(script).addValue("id", () -> itemId).addValue("name", () -> name).addValue("count", () -> count));
			}
		}
		return items;
	}

	private int count(Item item) {
		int count = 0;
		for (int slot = 0; slot < slotCount; slot++) {
			ItemStack stack = storage.getItem(slot);
			if (stack.is(item)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	/** Returns how many there really were. */
	private int take(Item item, int wantedCount) {
		int taken = 0;
		for (int slot = 0; slot < slotCount && taken < wantedCount; slot++) {
			if (storage.getItem(slot).is(item)) {
				taken += storage.removeItem(slot, wantedCount - taken).getCount();
			}
		}
		return taken;
	}

	/** Returns how many fitted. */
	private int add(Item item, int wantedCount) {
		int left = wantedCount;
		for (int slot = 0; slot < slotCount && left > 0; slot++) {
			ItemStack stack = storage.getItem(slot);
			ItemStack addedStack = new ItemStack(item);
			boolean isFree = stack.isEmpty();
			boolean canGrow = isFree || ItemStack.isSameItemSameComponents(stack, addedStack);
			int added = canGrow ? Math.min(left, addedStack.getMaxStackSize() - stack.getCount()) : 0;
			if (added > 0) {
				storage.setItem(slot, addedStack.copyWithCount(stack.getCount() + added));
				left -= added;
			}
		}
		return wantedCount - left;
	}
}
