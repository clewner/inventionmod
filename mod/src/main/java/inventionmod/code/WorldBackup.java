package inventionmod.code;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

import inventionmod.InventionMod;
import inventionmod.workshop.ModSettings;

/** Copies the whole world into a zip file in Minecraft's own backups folder, while the game goes on. */
class WorldBackup {
	private static final long TICKS_BETWEEN_BACKUPS = 30 * 60 * 20;
	private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

	private static @Nullable MinecraftServer lastServer;
	private static long lastTick;
	private static @Nullable CompletableFuture<Path> lastBackup;

	/** Several inventions in a short time share one backup, because the world was still fine then. */
	static CompletableFuture<Path> make(MinecraftServer server) {
		boolean isRecent = lastBackup != null && lastServer == server && server.getTickCount() - lastTick < TICKS_BETWEEN_BACKUPS;
		if (!isRecent || lastBackup.isCompletedExceptionally()) {
			lastBackup = makeNow(server);
		}
		return lastBackup;
	}

	static CompletableFuture<Path> makeNow(MinecraftServer server) {
		lastServer = server;
		lastTick = server.getTickCount();
		CodeSwitch.tellOwners(server, Component.translatable("inventionmod.backup.started"));
		server.saveEverything(true, true, true);
		// The files must not change while they are copied.
		List<ServerLevel> pausedLevels = new ArrayList<>();
		for (ServerLevel level : server.getAllLevels()) {
			if (!level.noSave) {
				level.noSave = true;
				pausedLevels.add(level);
			}
		}

		Path world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
		return CompletableFuture.supplyAsync(() -> copy(world))
				.whenCompleteAsync((file, problem) -> {
					pausedLevels.forEach(level -> level.noSave = false);
					if (file != null) {
						CodeSwitch.tellOwners(server, Component.translatable("inventionmod.backup.done", file.getFileName().toString()));
					}
				}, server);
	}

	private static Path copy(Path world) {
		String worldName = world.getFileName().toString();
		Path folder = FabricLoader.getInstance().getGameDir().resolve("backups");
		String fileName = "inventionmod_" + worldName + "_" + LocalDateTime.now().format(TIME_FORMAT) + ".zip";
		Path file = folder.resolve(fileName);
		try {
			Files.createDirectories(folder);
			try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(file))) {
				copyFiles(world, worldName, output);
			}
			deleteOldBackups(folder, "inventionmod_" + worldName + "_");
		} catch (IOException problem) {
			throw new CompletionException(problem);
		}
		return file;
	}

	private static void copyFiles(Path world, String worldName, ZipOutputStream output) throws IOException {
		Files.walkFileTree(world, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
				// The running game keeps this one locked.
				if (!file.endsWith("session.lock")) {
					output.putNextEntry(new ZipEntry(worldName + "/" + world.relativize(file).toString().replace('\\', '/')));
					Files.copy(file, output);
					output.closeEntry();
				}
				return FileVisitResult.CONTINUE;
			}
		});
	}

	private static void deleteOldBackups(Path folder, String start) throws IOException {
		int highestCount = Math.max(1, ModSettings.load().backupCount);
		List<Path> backups;
		try (Stream<Path> files = Files.list(folder)) {
			backups = files.filter(file -> file.getFileName().toString().startsWith(start)).sorted().toList();
		}
		for (Path oldBackup : backups.subList(0, Math.max(0, backups.size() - highestCount))) {
			Files.delete(oldBackup);
			InventionMod.LOGGER.info("Deleted the old backup {}", oldBackup);
		}
	}
}
