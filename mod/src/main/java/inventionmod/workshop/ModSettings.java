package inventionmod.workshop;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;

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
public class ModSettings {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Where the shared workshop is. Everyone who uses the same address shares the same inventions. */
	public String workshopAddress = "http://127.0.0.1:8787";

	/** What one invention costs. Only the settings of the computer that runs the world count. */
	String inventingItem = "minecraft:diamond";
	int inventingItemCount = 1;
	int inventingLevels = 5;

	/** Whether inventions may run code that the AI wrote. The command /inventions code off changes this too. */
	public boolean allowInventionCode = true;

	/** A workshop on another computer may only send code if its address is here too. Only do that for someone you trust. */
	public String trustedWorkshopAddress = "";

	/** Inventions that may not run their code, and inventions that were removed here, by their ids. */
	public Set<String> inventionsWithoutCode = new TreeSet<>();
	public Set<String> removedInventions = new TreeSet<>();

	/** How many backups of each world to keep. */
	public int backupCount = 3;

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

	public static ModSettings load() {
		Path file = file();
		ModSettings settings = new ModSettings();
		try {
			if (Files.exists(file)) {
				ModSettings savedSettings = GSON.fromJson(Files.readString(file), ModSettings.class);
				if (savedSettings != null) {
					settings = savedSettings;
				}
			}
		} catch (IOException | JsonParseException problem) {
			InventionMod.LOGGER.error("Could not use {}", file, problem);
			return settings;
		}
		// Writing the file each time also adds settings that are new in this version of the mod.
		settings.save();
		return settings;
	}

	public void save() {
		try {
			Files.writeString(file(), GSON.toJson(this));
		} catch (IOException problem) {
			InventionMod.LOGGER.error("Could not write {}", file(), problem);
		}
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("inventionmod.json");
	}
}
