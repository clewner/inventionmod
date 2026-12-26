package inventionmod.workshop;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;

import inventionmod.InventionMod;

/** The settings in config/inventionmod.json. */
class ModSettings {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Where the shared workshop is. Everyone who uses the same address shares the same inventions. */
	String workshopAddress = "http://127.0.0.1:8787";

	static ModSettings load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("inventionmod.json");
		ModSettings settings = new ModSettings();
		try {
			if (Files.exists(file)) {
				ModSettings savedSettings = GSON.fromJson(Files.readString(file), ModSettings.class);
				return savedSettings == null ? settings : savedSettings;
			}
			Files.writeString(file, GSON.toJson(settings));
		} catch (IOException | JsonParseException problem) {
			InventionMod.LOGGER.error("Could not use {}", file, problem);
		}
		return settings;
	}
}
