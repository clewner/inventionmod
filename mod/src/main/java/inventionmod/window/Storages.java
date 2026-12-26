package inventionmod.window;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import inventionmod.block.InventedBlockEntity;
import inventionmod.entity.InventedEntity;
import inventionmod.invention.Invention;

/** Finds the storage of an invention: that of the placed block, the entity or the item, whichever there is. */
public class Storages {
	/** The room that everything has. An invention only uses the first storageSlots of it. */
	public static final int SIZE = 54;

	public static @Nullable Container find(Invention invention, @Nullable ItemStack stack, @Nullable InventedEntity entity,
			@Nullable InventedBlockEntity blockEntity) {
		if (invention.definition.storageSlots == 0) {
			return null;
		}
		if (blockEntity != null) {
			return blockEntity.storage();
		}
		if (entity != null) {
			return entity.storage();
		}
		// Items that stack cannot hold things, because then every item of the stack would hold the same.
		boolean canHoldThings = stack != null && !stack.isEmpty() && invention.definition.maxStackSize == 1;
		return canHoldThings ? ItemStorage.of(stack) : null;
	}

	/** A storage that belongs to something that is saved with the world. */
	public static SimpleContainer create(Runnable whenChanged) {
		return new SimpleContainer(SIZE) {
			@Override
			public void setChanged() {
				super.setChanged();
				whenChanged.run();
			}
		};
	}
}
