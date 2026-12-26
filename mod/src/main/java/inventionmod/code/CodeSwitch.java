package inventionmod.code;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

import inventionmod.InventionMod;
import inventionmod.invention.Invention;
import inventionmod.workshop.ModSettings;

/**
 * Decides whether inventions may run their own code. It is off when the owner says so, when the workshop belongs to
 * someone who is not trusted, and after a crash, so that a bad invention can never keep a world from opening.
 */
public class CodeSwitch {
	private static final Set<String> OWN_ADDRESSES = Set.of("127.0.0.1", "localhost", "[::1]");
	private static final String MARK_FILE_NAME = "inventionmod-code-is-running";

	private static ModSettings settings = new ModSettings();
	private static boolean isWorkshopTrusted;
	private static boolean isPausedAfterCrash;
	private static boolean hasCrashed;
	/** This file is there as long as code runs. If it is still there at the start, the game did not end normally. */
	private static @Nullable Path markFile;

	static void start(MinecraftServer server) {
		settings = ModSettings.load();
		hasCrashed = false;
		isWorkshopTrusted = checkWorkshop();
		markFile = server.getWorldPath(LevelResource.ROOT).resolve(MARK_FILE_NAME);
		isPausedAfterCrash = Files.exists(markFile);
	}

	static void stop() {
		if (!hasCrashed && !isPausedAfterCrash) {
			deleteMark();
		}
	}

	/** Minecraft calls this before it closes the crashed world. */
	public static void noticeCrash() {
		hasCrashed = true;
	}

	static void noticeRunningCode() {
		try {
			if (markFile != null && !Files.exists(markFile)) {
				Files.writeString(markFile, "The code of inventions is running. This file is gone after the world is closed normally.\n");
			}
		} catch (IOException problem) {
			InventionMod.LOGGER.warn("Could not write {}", markFile, problem);
		}
	}

	private static void deleteMark() {
		try {
			if (markFile != null) {
				Files.deleteIfExists(markFile);
			}
		} catch (IOException problem) {
			InventionMod.LOGGER.warn("Could not delete {}", markFile, problem);
		}
	}

	static boolean isOn(Invention invention) {
		return settings.allowInventionCode && isWorkshopTrusted && !isPausedAfterCrash
				&& !settings.inventionsWithoutCode.contains(invention.id);
	}

	/** Whoever runs the workshop decides what code runs here. By default that is only the workshop on this computer. */
	private static boolean checkWorkshop() {
		String host = URI.create(settings.workshopAddress).getHost();
		return OWN_ADDRESSES.contains(host) || settings.workshopAddress.equals(settings.trustedWorkshopAddress);
	}

	/** Why no invention can run its code, or null if they can. */
	static @Nullable Component whyOff() {
		if (!settings.allowInventionCode) {
			return Component.translatable("inventionmod.code.off");
		}
		if (!isWorkshopTrusted) {
			return Component.translatable("inventionmod.code.untrusted", settings.workshopAddress);
		}
		return isPausedAfterCrash ? Component.translatable("inventionmod.code.crashed") : null;
	}

	static void switchAll(boolean isOn) {
		settings.allowInventionCode = isOn;
		settings.save();
		if (isOn) {
			isPausedAfterCrash = false;
			deleteMark();
			CodeRunner.startAll();
		} else {
			CodeRunner.stopAll();
		}
	}

	static void switchOne(Invention invention, boolean isOn) {
		if (isOn) {
			settings.inventionsWithoutCode.remove(invention.id);
			CodeRunner.forgetFailure(invention.id);
			settings.save();
			CodeRunner.start(invention);
		} else {
			settings.inventionsWithoutCode.add(invention.id);
			settings.save();
			CodeRunner.stop(invention.id);
		}
	}

	static boolean isOwner(MinecraftServer server, ServerPlayer player) {
		return server.isSingleplayerOwner(player.nameAndId()) || server.getPlayerList().isOp(player.nameAndId());
	}

	/** Tells the player who opened the world, or the operators of a server. */
	static void tellOwners(MinecraftServer server, Component message) {
		InventionMod.LOGGER.info(message.getString());
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (isOwner(server, player)) {
				player.sendSystemMessage(message);
			}
		}
	}

	/** Someone who can do something about it should know that code is off after a crash or because of the address. */
	public static void greet(ServerPlayer player) {
		Component reason = whyOff();
		boolean isWorthTelling = reason != null && (isPausedAfterCrash || settings.allowInventionCode);
		if (isWorthTelling && isOwner(player.level().getServer(), player)) {
			player.sendSystemMessage(reason);
		}
	}
}
