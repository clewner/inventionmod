package inventionmod.workshop;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import inventionmod.InventionMod;

/**
 * Which recipes each player invented, for the Book of Inventions. This is kept on the computer that runs the world,
 * and counts for all of its worlds.
 */
public class InventedRecipes {
	private static final Gson GSON = new Gson();
	private static final TypeToken<Map<UUID, Map<String, List<List<String>>>>> FILE_TYPE = new TypeToken<>() {
	};

	/** The rows of each recipe by the id of the invention, from old to new. */
	public static Map<String, List<List<String>>> listOf(UUID playerId) {
		return load().getOrDefault(playerId, Map.of());
	}

	static void remember(UUID playerId, String inventionId, List<List<String>> recipe) {
		Map<UUID, Map<String, List<List<String>>>> books = load();
		books.computeIfAbsent(playerId, id -> new LinkedHashMap<>()).put(inventionId, recipe);
		try {
			Files.writeString(file(), GSON.toJson(books, FILE_TYPE.getType()));
		} catch (IOException problem) {
			InventionMod.LOGGER.error("Could not save the invented recipes", problem);
		}
	}

	private static Map<UUID, Map<String, List<List<String>>>> load() {
		try {
			if (Files.exists(file())) {
				Map<UUID, Map<String, List<List<String>>>> books = GSON.fromJson(Files.readString(file()), FILE_TYPE);
				if (books != null) {
					return books;
				}
			}
		} catch (IOException | JsonParseException problem) {
			InventionMod.LOGGER.error("Could not read the invented recipes", problem);
		}
		return new LinkedHashMap<>();
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("inventionmod-invented-recipes.json");
	}
}
