package inventionmod.invention;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import inventionmod.ModContent;

/** All inventions that this game knows. */
public class InventionLibrary {
	/** What the server knows. This one has the scripts. */
	public static final InventionLibrary SERVER = new InventionLibrary();
	/** What the server told this player's game. */
	public static final InventionLibrary CLIENT = new InventionLibrary();

	private final Map<String, Invention> inventionsById = new ConcurrentHashMap<>();
	private final Map<String, Invention> inventionsByRecipe = new ConcurrentHashMap<>();
	private Consumer<Invention> changeListener = invention -> { };

	public static InventionLibrary of(Level level) {
		return level.isClientSide() ? CLIENT : SERVER;
	}

	public void listenForChanges(Consumer<Invention> listener) {
		changeListener = listener;
	}

	public void add(Invention invention) {
		inventionsById.put(invention.id, invention);
		inventionsByRecipe.put(invention.recipeKey, invention);
		changeListener.accept(invention);
	}

	public void clear() {
		inventionsById.clear();
		inventionsByRecipe.clear();
	}

	public @Nullable Invention findById(@Nullable String id) {
		return id == null ? null : inventionsById.get(id);
	}

	public @Nullable Invention findByRecipe(String recipeKey) {
		return inventionsByRecipe.get(recipeKey);
	}

	public @Nullable Invention findByItem(ItemStack stack) {
		return findById(stack.get(ModContent.INVENTION_ID));
	}

	public Collection<Invention> all() {
		return inventionsById.values();
	}
}
