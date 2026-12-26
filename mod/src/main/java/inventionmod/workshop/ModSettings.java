package inventionmod.workshop;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import inventionmod.InventionMod;
import inventionmod.table.InventingCost;

/** The settings in config/inventionmod.json. */
class ModSettings {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Where the shared workshop is. Everyone who uses the same address shares the same inventions. */
	String workshopAddress = "http://127.0.0.1:8787";

	/** What one invention costs. Only the settings of the computer that runs the world count. */
	String inventingItem = "minecraft:diamond";
	int inventingItemCount = 1;
	int inventingLevels = 5;

	InventingCost readCost() {
		Identifier itemId = Identifier.tryParse(inventingItem);
		Item item = itemId == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(itemId);
		if (item == Items.AIR) {
			InventionMod.LOGGER.error("There is no item called '{}', so inventing costs diamonds", inventingItem);
			item = Items.DIAMOND;
		}
		int itemCount = Math.clamp(inventingItemCount, 0, item.getDefaultMaxStackSize());
		return new InventingCost(item, itemCount, Math.max(0, inventingLevels));
	}

	static ModSettings load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("inventionmod.json");
		ModSettings settings = new ModSettings();
		try {
			if (Files.exists(file)) {
				ModSettings savedSettings = GSON.fromJson(Files.readString(file), ModSettings.class);
				if (savedSettings != null) {
					settings = savedSettings;
				}
			}
			// Writing the file each time also adds settings that are new in this version of the mod.
			Files.writeString(file, GSON.toJson(settings));
		} catch (IOException | JsonParseException problem) {
			InventionMod.LOGGER.error("Could not use {}", file, problem);
		}
		return settings;
	}
}
