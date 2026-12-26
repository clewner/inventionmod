package inventionmod.window;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import inventionmod.ModContent;

/** The window of an invention. With storage, it has slots like a chest, and otherwise it has none. */
public class InventionWindowMenu extends AbstractContainerMenu {
	public static final int SLOT_SIZE = 18;
	public static final int LEFT = 8;
	/** Between the storage and the player's own things. */
	public static final int GAP = 14;
	private static final int COLUMNS = 9;

	private final int storageSlots;
	private final @Nullable WindowSource source;
	private WindowContent content;

	/** For the player's game, which only knows what the window looks like. */
	public InventionWindowMenu(int containerId, Inventory inventory, WindowContent content) {
		this(containerId, inventory, content, new SimpleContainer(Storages.SIZE), null);
	}

	InventionWindowMenu(int containerId, Inventory inventory, WindowContent content, @Nullable Container storage,
			@Nullable WindowSource source) {
		super(ModContent.WINDOW_MENU, containerId);
		this.content = content;
		this.source = source;
		this.storageSlots = storage == null ? 0 : content.storageSlots();
		for (int number = 0; number < storageSlots; number++) {
			addSlot(new StorageSlot(storage, number, LEFT + number % COLUMNS * SLOT_SIZE, 1 + number / COLUMNS * SLOT_SIZE));
		}
		if (storageSlots > 0) {
			addInventory(inventory, storageRows(storageSlots) * SLOT_SIZE + GAP);
		}
	}

	private void addInventory(Inventory inventory, int top) {
		for (int number = 0; number < 27; number++) {
			addSlot(new InventorySlot(inventory, number + COLUMNS, LEFT + number % COLUMNS * SLOT_SIZE,
					top + number / COLUMNS * SLOT_SIZE, Slot.Section.INVENTORY));
		}
		for (int number = 0; number < COLUMNS; number++) {
			addSlot(new InventorySlot(inventory, number, LEFT + number * SLOT_SIZE, top + 58, Slot.Section.HOTBAR));
		}
	}

	public static int storageRows(int storageSlots) {
		return (storageSlots + COLUMNS - 1) / COLUMNS;
	}

	/** The things may only move while the source is really there. */
	private boolean isUsable(Player player) {
		return !(player instanceof ServerPlayer serverPlayer) || source == null || source.isInReach(serverPlayer);
	}

	private class StorageSlot extends Slot {
		StorageSlot(Container container, int number, int x, int y) {
			super(container, number, x, y, Slot.Section.CONTAINER);
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return ItemStorage.mayGoInside(stack) && (source == null || stack != source.stack());
		}

		@Override
		public boolean mayPickup(Player player) {
			return isUsable(player);
		}
	}

	/** The item that is open stays where it is. */
	private class InventorySlot extends Slot {
		InventorySlot(Inventory inventory, int number, int x, int y, Slot.Section section) {
			super(inventory, number, x, y, section);
		}

		@Override
		public boolean mayPickup(Player player) {
			return source == null || source.stack() == null || getItem() != source.stack();
		}
	}

	/** Number keys and the offhand key swap things without asking the slot that they come from. */
	@Override
	public void clicked(int slotIndex, int buttonNumber, ContainerInput input, Player player) {
		boolean movesSource = input == ContainerInput.SWAP && source != null && source.stack() != null
				&& player.getInventory().getItem(buttonNumber) == source.stack();
		if (!movesSource) {
			super.clicked(slotIndex, buttonNumber, input, player);
		}
	}

	public WindowContent content() {
		return content;
	}

	public void setContent(WindowContent content) {
		this.content = content;
	}

	@Nullable WindowSource source() {
		return source;
	}

	public int storageSlots() {
		return storageSlots;
	}

	@Override
	public boolean stillValid(Player player) {
		return isUsable(player);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slotIndex) {
		Slot slot = slots.get(slotIndex);
		if (!slot.hasItem() || !slot.mayPickup(player)) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack before = stack.copy();
		boolean isInStorage = slotIndex < storageSlots;
		boolean hasMoved = isInStorage
				? moveItemStackTo(stack, storageSlots, slots.size(), true)
				: moveItemStackTo(stack, 0, storageSlots, false);
		if (!hasMoved) {
			return ItemStack.EMPTY;
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return before;
	}
}
