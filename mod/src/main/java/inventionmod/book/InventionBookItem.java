package inventionmod.book;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import inventionmod.book.BookPackets.BookEntry;
import inventionmod.book.BookPackets.BookPart;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.invention.RecipeShape;
import inventionmod.item.InventionStacks;
import inventionmod.workshop.BookAxes;
import inventionmod.workshop.InventedRecipes;

/**
 * Lists everything that the player who opens it has invented. The item itself knows nothing, so nobody can learn
 * the recipes of someone else by taking their book.
 */
public class InventionBookItem extends Item {
	private static final int ENTRIES_IN_ONE_PART = 50;

	public InventionBookItem(Item.Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer serverPlayer) {
			BookAxes.describe(serverPlayer).thenAccept(axes -> {
				if (!serverPlayer.hasDisconnected()) {
					send(serverPlayer, listEntries(serverPlayer, axes));
				}
			});
		}
		return InteractionResult.SUCCESS;
	}

	private static void send(ServerPlayer player, List<BookEntry> entries) {
		ServerPlayNetworking.send(player, new BookPart(true, takePart(entries, 0)));
		for (int start = ENTRIES_IN_ONE_PART; start < entries.size(); start += ENTRIES_IN_ONE_PART) {
			ServerPlayNetworking.send(player, new BookPart(false, takePart(entries, start)));
		}
	}

	private static List<BookEntry> takePart(List<BookEntry> entries, int start) {
		int end = Math.min(entries.size(), start + ENTRIES_IN_ONE_PART);
		return List.copyOf(entries.subList(start, end));
	}

	/** The newest invention comes first. The axes are texts by the id of the invention. */
	public static List<BookEntry> listEntries(ServerPlayer player, Map<String, List<Component>> axes) {
		List<BookEntry> entries = new ArrayList<>();
		for (Map.Entry<String, List<List<String>>> recipe : InventedRecipes.listOf(player.getUUID()).entrySet()) {
			// Inventions that were removed or belong to another workshop are not here.
			Invention invention = InventionLibrary.SERVER.findById(recipe.getKey());
			if (invention != null) {
				List<List<String>> rows = recipe.getValue();
				List<ItemStack> ingredients = rows.stream().flatMap(List::stream).map(RecipeShape::makeExample).toList();
				ItemStack result = InventionStacks.create(invention, invention.definition.craftedCount);
				entries.addFirst(new BookEntry(result, rows.getFirst().size(), ingredients,
						axes.getOrDefault(invention.id, List.of())));
			}
		}
		return entries;
	}
}
