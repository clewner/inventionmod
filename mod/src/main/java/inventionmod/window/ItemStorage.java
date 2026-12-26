package inventionmod.window;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jspecify.annotations.Nullable;

import inventionmod.ModContent;

/** The things inside an invention that a player carries, such as a backpack. They are saved on the item itself. */
public class ItemStorage extends SimpleContainer {
	/** Everyone who uses the same item gets the same storage, because two of them would double the things inside. */
	private static final Map<ItemStack, ItemStorage> STORAGES = new WeakHashMap<>();

	private final WeakReference<ItemStack> owner;
	private @Nullable ItemContainerContents savedContents;
	private boolean isLoading;

	private ItemStorage(ItemStack stack) {
		super(Storages.SIZE);
		owner = new WeakReference<>(stack);
	}

	static ItemStorage of(ItemStack stack) {
		ItemStorage storage = STORAGES.computeIfAbsent(stack, ItemStorage::new);
		storage.loadIfChanged(stack);
		return storage;
	}

	private void loadIfChanged(ItemStack stack) {
		ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
		if (contents == savedContents) {
			return;
		}
		savedContents = contents;
		isLoading = true;
		clearContent();
		if (contents != null) {
			contents.copyInto(getItems());
		}
		isLoading = false;
	}

	@Override
	public void setChanged() {
		super.setChanged();
		ItemStack stack = owner.get();
		if (isLoading || stack == null || stack.isEmpty()) {
			return;
		}
		savedContents = ItemContainerContents.fromItems(List.copyOf(getItems()));
		stack.set(DataComponents.CONTAINER, savedContents);
	}

	/** Storage inside storage would grow without end. */
	public static boolean mayGoInside(ItemStack stack) {
		boolean isInventionWithThings = stack.is(ModContent.ITEM) && stack.has(DataComponents.CONTAINER);
		return stack.getItem().canFitInsideContainerItems() && !isInventionWithThings;
	}
}
