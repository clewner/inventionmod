package inventionmod.code;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;

import inventionmod.InventionMod;

/** Saved with each world: which inventions run their own code there, and what they want to remember. */
class CodeStorage {
	private static final AttachmentType<Map<String, CompoundTag>> SAVED_DATA = AttachmentRegistry.create(
			InventionMod.id("code_data"), builder -> builder.persistent(Codec.unboundedMap(Codec.STRING, CompoundTag.CODEC)));

	/** Minecraft has to know about the saved data before the first world is loaded. */
	static void register() {
		InventionMod.LOGGER.debug("Saving the data of inventions as {}", SAVED_DATA.identifier());
	}

	static Set<String> listInventions(MinecraftServer server) {
		return new HashSet<>(readAll(server).keySet());
	}

	static void add(MinecraftServer server, String inventionId) {
		writeData(server, inventionId, readData(server, inventionId));
	}

	static void remove(MinecraftServer server, String inventionId) {
		Map<String, CompoundTag> changedData = new HashMap<>(readAll(server));
		changedData.remove(inventionId);
		server.overworld().setAttached(SAVED_DATA, Map.copyOf(changedData));
	}

	static CompoundTag readData(MinecraftServer server, String inventionId) {
		CompoundTag data = readAll(server).get(inventionId);
		return data == null ? new CompoundTag() : data.copy();
	}

	static void writeData(MinecraftServer server, String inventionId, CompoundTag data) {
		Map<String, CompoundTag> changedData = new HashMap<>(readAll(server));
		changedData.put(inventionId, data.copy());
		server.overworld().setAttached(SAVED_DATA, Map.copyOf(changedData));
	}

	private static Map<String, CompoundTag> readAll(MinecraftServer server) {
		return server.overworld().getAttachedOrElse(SAVED_DATA, Map.of());
	}
}
