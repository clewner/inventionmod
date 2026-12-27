package inventionmod.workshop;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.workshop.WorkshopConnection.UsedAxes;

/** Writes what the inventions of a player were made with, for the Book of Inventions. */
public class BookAxes {
	private static final int LONGEST_WAIT_SECONDS = 3;
	private static final String INVENTION_START = "inventionmod:invention/";

	/** The lines of each invention by its id. The book also opens if the workshop does not answer. */
	public static CompletableFuture<Map<String, List<Component>>> describe(ServerPlayer player) {
		Set<String> ownIds = InventedRecipes.listOf(player.getUUID()).keySet();
		return InventionServer.workshop().findUsedAxes(ownIds)
				.orTimeout(LONGEST_WAIT_SECONDS, TimeUnit.SECONDS)
				.handleAsync((answer, problem) -> {
					Map<String, List<Component>> lines = new HashMap<>();
					for (String id : ownIds) {
						if (problem != null || answer == null) {
							lines.put(id, List.of(Component.translatable("inventionmod.book.no_answer")));
						} else {
							lines.put(id, writeLines(answer.axes.get(id), ownIds));
						}
					}
					return lines;
				}, player.level().getServer());
	}

	private static List<Component> writeLines(@Nullable UsedAxes used, Set<String> ownIds) {
		if (used == null) {
			return List.of(Component.translatable("inventionmod.book.no_axes"));
		}
		Component impact = used.impact.equals("material")
				? Component.translatable("inventionmod.axes.material") : Component.literal(used.impact);
		Component rarity = used.rarity == null
				? Component.translatable("inventionmod.book.unknown") : Component.literal(String.valueOf(used.rarity));
		Component weirdnessLine = writeLine("inventionmod.axes.weirdness", Component.literal(String.valueOf(used.weirdness)));
		Component impactLine = writeLine("inventionmod.axes.impact", impact);
		Component rarityLine = writeLine("inventionmod.axes.rarity", rarity);
		if (used.relatedItem == null) {
			return List.of(weirdnessLine, impactLine, rarityLine);
		}
		Component matchLine = writeLine("inventionmod.book.matches", nameRelated(used.relatedItem, ownIds));
		return List.of(weirdnessLine, impactLine, rarityLine, matchLine);
	}

	private static MutableComponent writeLine(String key, Component value) {
		return Component.translatable(key).append(": ").append(value);
	}

	/** An invention of another player stays a secret. */
	private static Component nameRelated(String item, Set<String> ownIds) {
		if (!item.startsWith(INVENTION_START)) {
			return BuiltInRegistries.ITEM.getValue(Identifier.parse(item)).getDefaultInstance().getHoverName();
		}
		String id = item.substring(INVENTION_START.length());
		Invention invention = ownIds.contains(id) ? InventionLibrary.SERVER.findById(id) : null;
		return invention == null
				? Component.translatable("inventionmod.book.not_yours") : Component.literal(invention.definition.name);
	}
}
