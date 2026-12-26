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
	/** What the server told this player's game: only the inventions that this game came across. */
	public static final InventionLibrary CLIENT = new InventionLibrary();

	private final Map<String, Invention> inventionsById = new ConcurrentHashMap<>();
	private final Map<String, Invention> inventionsByRecipe = new ConcurrentHashMap<>();
	private Consumer<Invention> changeListener = invention -> { };
	private Consumer<String> unknownIdListener = id -> { };

	public static InventionLibrary of(Level level) {
		return level.isClientSide() ? CLIENT : SERVER;
	}

	public void listenForChanges(Consumer<Invention> listener) {
		changeListener = listener;
	}

	/** The listener hears about every id that was looked up and is not here. */
	public void listenForUnknownIds(Consumer<String> listener) {
		unknownIdListener = listener;
	}

	public void add(Invention invention) {
		inventionsById.put(invention.id, invention);
		if (!invention.recipeFingerprint.isEmpty()) {
			inventionsByRecipe.put(invention.recipeFingerprint, invention);
		}
		changeListener.accept(invention);
	}

	public void remove(Invention invention) {
		inventionsById.remove(invention.id);
		inventionsByRecipe.remove(invention.recipeFingerprint);
	}

	public void clear() {
		inventionsById.clear();
		inventionsByRecipe.clear();
	}

	public @Nullable Invention findById(@Nullable String id) {
		if (id == null || id.isEmpty()) {
			return null;
		}
		Invention invention = inventionsById.get(id);
		if (invention == null) {
			unknownIdListener.accept(id);
		}
		return invention;
	}

	public @Nullable Invention findByRecipe(String recipeKey) {
		return inventionsByRecipe.get(RecipeShape.makeFingerprint(recipeKey));
	}

	public @Nullable Invention findByItem(ItemStack stack) {
		return findById(stack.get(ModContent.INVENTION_ID));
	}

	public Collection<Invention> all() {
		return inventionsById.values();
	}
}
