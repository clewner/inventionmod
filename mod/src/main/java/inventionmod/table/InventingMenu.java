package inventionmod.table;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import inventionmod.ModContent;

/** A crafting table with one more slot, for the item that an invention costs. */
public class InventingMenu extends CraftingMenu {
	public static final int PAYMENT_X = 98;
	public static final int PAYMENT_Y = 60;
	private static final int FIRST_INVENTORY_SLOT = 10;

	private final ContainerLevelAccess access;
	private final InventingCost cost;
	private final SimpleContainer payment = new SimpleContainer(1);
	private final Slot paymentSlot;

	public InventingMenu(int containerId, Inventory inventory, InventingCost cost) {
		this(containerId, inventory, cost, ContainerLevelAccess.NULL);
	}

	public InventingMenu(int containerId, Inventory inventory, InventingCost cost, ContainerLevelAccess access) {
		super(containerId, inventory, access);
		this.access = access;
		this.cost = cost;
		paymentSlot = addSlot(new Slot(payment, 0, PAYMENT_X, PAYMENT_Y, Slot.Section.SECOND_INPUT) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return stack.is(cost.item());
			}
		});
	}

	public InventingCost cost() {
		return cost;
	}

	public Slot paymentSlot() {
		return paymentSlot;
	}

	public boolean canPay(Player player) {
		return cost.canBePaid(player, paymentSlot.getItem());
	}

	/** Takes the item and the levels, and returns the item. Check canPay first. */
	public ItemStack takePayment(Player player) {
		if (player.hasInfiniteMaterials()) {
			return ItemStack.EMPTY;
		}
		player.giveExperienceLevels(-cost.levels());
		return paymentSlot.remove(cost.itemCount());
	}

	@Override
	public MenuType<?> getType() {
		return ModContent.INVENTING_MENU;
	}

	@Override
	public boolean stillValid(Player player) {
		return stillValid(access, player, ModContent.INVENTING_TABLE);
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		access.execute((level, position) -> clearContainer(player, payment));
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slotIndex) {
		Slot slot = slots.get(slotIndex);
		boolean isInInventory = slotIndex >= FIRST_INVENTORY_SLOT && slot != paymentSlot;
		if (isInInventory && paymentSlot.mayPlace(slot.getItem())) {
			ItemStack stack = slot.getItem();
			ItemStack before = stack.copy();
			if (moveItemStackTo(stack, paymentSlot.index, paymentSlot.index + 1, false)) {
				slot.setChanged();
				return before;
			}
		}
		return super.quickMoveStack(player, slotIndex);
	}
}
