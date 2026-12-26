package inventionmod.workshop;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import org.jspecify.annotations.Nullable;

import inventionmod.InventionMod;
import inventionmod.behavior.ScriptRunner;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.invention.RecipeShape;
import inventionmod.network.InventionPackets.InventAnswer;
import inventionmod.network.InventionPackets.InventRequest;
import inventionmod.network.InventionPackets.InventionInfo;

/** The game server's side of inventing: it asks the workshop, and tells the players what is new. */
public class InventionServer {
	private static final Gson GSON = new Gson();
	private static final int TICKS_BETWEEN_UPDATES = 20 * 20;
	private static final int SECONDS_BETWEEN_QUESTIONS = 3;
	private static final int MOST_QUESTIONS = 200;
	private static final int MOST_REQUESTS_FOR_ONE_PLAYER = 10;
	private static final String SAVED_FILE_NAME = "inventionmod-inventions.json";

	private static WorkshopConnection workshop = new WorkshopConnection(new ModSettings().workshopAddress);
	private static String bookId = "";
	private static long lastChangeNumber;
	private static boolean isUpdating;
	private static final Set<WaitingRequest> WAITING_REQUESTS = new HashSet<>();

	/** One recipe that one player is waiting for. A player can wait for several at once. */
	private record WaitingRequest(UUID playerId, String playerName, String recipeKey, String ingredientNames) {
	}

	private static class SavedInventions {
		String workshopAddress = "";
		String bookId = "";
		List<Invention> inventions = List.of();
	}

	public static void register() {
		ServerLifecycleEvents.SERVER_STARTING.register(InventionServer::start);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			InventionLibrary.SERVER.clear();
			ScriptRunner.clear();
			WAITING_REQUESTS.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % TICKS_BETWEEN_UPDATES == 1) {
				askForChanges(server);
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			for (Invention invention : InventionLibrary.SERVER.all()) {
				ServerPlayNetworking.send(handler.player, InventionInfo.of(invention));
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(InventRequest.TYPE,
				(request, context) -> handleRequest(context.player(), request));
	}

	private static void start(MinecraftServer server) {
		String address = ModSettings.load().workshopAddress;
		workshop = new WorkshopConnection(address);
		ScriptRunner.listenForProblems((invention, problem) -> workshop.reportProblem(invention, problem));
		bookId = "";
		lastChangeNumber = 0;
		isUpdating = false;
		loadSavedInventions(address);
	}

	/** Adds an invention to this game, or replaces it with a newer revision. */
	public static void learn(MinecraftServer server, Invention invention) {
		Invention known = InventionLibrary.SERVER.findById(invention.id);
		if (known != null && known.revision >= invention.revision) {
			return;
		}
		invention.readScriptFunctions();
		InventionLibrary.SERVER.add(invention);
		ScriptRunner.load(invention);

		InventionInfo info = InventionInfo.of(invention);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ServerPlayNetworking.send(player, info);
			// Someone may have this recipe in the grid already, so let the grid look again.
			if (player.containerMenu instanceof AbstractCraftingMenu menu) {
				menu.slotsChanged(menu.craftSlots);
			}
		}
	}

	private static void askForChanges(MinecraftServer server) {
		if (isUpdating) {
			return;
		}
		isUpdating = true;
		workshop.findChangesAfter(lastChangeNumber).whenCompleteAsync((list, problem) -> {
			isUpdating = false;
			if (problem != null || list == null) {
				return;
			}
			if (!list.bookId.equals(bookId)) {
				startNewBook(server, list.bookId);
				return;
			}
			if (list.inventions.isEmpty()) {
				return;
			}
			for (Invention invention : list.inventions) {
				learn(server, invention);
				lastChangeNumber = Math.max(lastChangeNumber, invention.changeNumber);
			}
			saveInventions();
			// There may be more than one page.
			askForChanges(server);
		}, server);
	}

	/** The workshop has a different recipe book than last time, so the old inventions no longer count. */
	private static void startNewBook(MinecraftServer server, String newBookId) {
		InventionLibrary.SERVER.clear();
		ScriptRunner.clear();
		bookId = newBookId;
		lastChangeNumber = 0;
		saveInventions();
		askForChanges(server);
	}

	private static void handleRequest(ServerPlayer player, InventRequest request) {
		MinecraftServer server = player.level().getServer();
		boolean isSameMenu = player.containerMenu.containerId == request.containerId();
		if (!isSameMenu || !(player.containerMenu instanceof AbstractCraftingMenu menu)) {
			ServerPlayNetworking.send(player, new InventAnswer(request.recipeKey()));
			return;
		}

		CraftingInput input = menu.craftSlots.asCraftInput();
		WaitingRequest waiting = new WaitingRequest(
				player.getUUID(), player.getScoreboardName(), request.recipeKey(), listIngredients(input));
		boolean isSameRecipe = RecipeShape.makeKey(input).equals(request.recipeKey());
		boolean alreadyMakesSomething = server.getRecipeManager()
				.getRecipeFor(RecipeType.CRAFTING, input, player.level()).isPresent();
		if (input.isEmpty() || !isSameRecipe || alreadyMakesSomething) {
			finish(server, waiting, Component.translatable("inventionmod.failed.changed"));
			return;
		}
		if (WAITING_REQUESTS.contains(waiting)) {
			return;
		}
		long requestCount = WAITING_REQUESTS.stream()
				.filter(other -> other.playerId().equals(player.getUUID())).count();
		if (requestCount >= MOST_REQUESTS_FOR_ONE_PLAYER) {
			finish(server, waiting, Component.translatable("inventionmod.failed.busy", MOST_REQUESTS_FOR_ONE_PLAYER));
			return;
		}
		WAITING_REQUESTS.add(waiting);
		askWorkshop(server, waiting, RecipeShape.readRows(input), 1);
	}

	/** With several inventions at once, a message has to say which one it is about. */
	private static String listIngredients(CraftingInput input) {
		return input.items().stream()
				.filter(stack -> !stack.isEmpty())
				.map(stack -> stack.getHoverName().getString())
				.distinct()
				.collect(Collectors.joining(", "));
	}

	/** Asks again every few seconds, because inventing takes the workshop a minute or two. */
	private static void askWorkshop(MinecraftServer server, WaitingRequest waiting, List<List<String>> recipe, int questionNumber) {
		workshop.requestInvention(recipe).whenCompleteAsync((answer, problem) -> {
			// The world may have been closed in the meantime. The workshop still finishes the invention.
			if (!WAITING_REQUESTS.contains(waiting) || !server.isRunning()) {
				return;
			}
			if (problem != null || answer == null) {
				InventionMod.LOGGER.warn("Could not reach the workshop", problem);
				finish(server, waiting, Component.translatable("inventionmod.failed.workshop"));
			} else if (answer.status.equals("ready") && answer.invention != null) {
				learn(server, answer.invention);
				if (questionNumber > 1) {
					Invention.Definition definition = answer.invention.definition;
					server.getPlayerList().broadcastSystemMessage(Component.translatable(
							"inventionmod.invented", waiting.playerName(), definition.name, definition.description), false);
				}
				finish(server, waiting, null);
			} else if (answer.status.equals("inventing") && questionNumber < MOST_QUESTIONS) {
				CompletableFuture.delayedExecutor(SECONDS_BETWEEN_QUESTIONS, TimeUnit.SECONDS, server)
						.execute(() -> askWorkshop(server, waiting, recipe, questionNumber + 1));
			} else {
				finish(server, waiting, Component.literal(answer.message));
			}
		}, server);
	}

	private static void finish(MinecraftServer server, WaitingRequest waiting, @Nullable Component problem) {
		WAITING_REQUESTS.remove(waiting);
		ServerPlayer player = server.getPlayerList().getPlayer(waiting.playerId());
		if (player == null) {
			return;
		}
		ServerPlayNetworking.send(player, new InventAnswer(waiting.recipeKey()));
		if (problem != null) {
			player.sendSystemMessage(Component.translatable("inventionmod.failed", waiting.ingredientNames(), problem));
		}
	}

	private static Path savedFile() {
		return FabricLoader.getInstance().getConfigDir().resolve(SAVED_FILE_NAME);
	}

	/** Inventions are kept on this computer too, so they still work when the workshop cannot be reached. */
	private static void loadSavedInventions(String address) {
		if (!Files.exists(savedFile())) {
			return;
		}
		try {
			SavedInventions saved = GSON.fromJson(Files.readString(savedFile()), SavedInventions.class);
			if (saved == null || !saved.workshopAddress.equals(address)) {
				return;
			}
			bookId = saved.bookId;
			for (Invention invention : saved.inventions) {
				invention.readScriptFunctions();
				InventionLibrary.SERVER.add(invention);
				lastChangeNumber = Math.max(lastChangeNumber, invention.changeNumber);
			}
		} catch (IOException | JsonParseException problem) {
			InventionMod.LOGGER.error("Could not read the saved inventions", problem);
		}
	}

	private static void saveInventions() {
		SavedInventions saved = new SavedInventions();
		saved.workshopAddress = ModSettings.load().workshopAddress;
		saved.bookId = bookId;
		saved.inventions = List.copyOf(InventionLibrary.SERVER.all());
		try {
			Files.writeString(savedFile(), GSON.toJson(saved));
		} catch (IOException problem) {
			InventionMod.LOGGER.error("Could not save the inventions", problem);
		}
	}
}
