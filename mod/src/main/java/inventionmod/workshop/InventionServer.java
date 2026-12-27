package inventionmod.workshop;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import org.jspecify.annotations.Nullable;

import inventionmod.InventionMod;
import inventionmod.player.KeyNames;
import inventionmod.behavior.ScriptRunner;
import inventionmod.code.CodeRunner;
import inventionmod.code.CodeSwitch;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.invention.InventionView;
import inventionmod.invention.RecipeShape;
import inventionmod.network.InventionPackets.InventAnswer;
import inventionmod.network.InventionPackets.InventRequest;
import inventionmod.network.InventionPackets.InventionInfo;
import inventionmod.network.InventionPackets.InventionQuestion;
import inventionmod.screen.ScreenEffects;
import inventionmod.table.AxisChoices;
import inventionmod.table.InventingCost;
import inventionmod.table.InventingMenu;

/** The game server's side of inventing: it asks the workshop, and tells each player only what they came across. */
public class InventionServer {
	private static final Gson GSON = new Gson();
	private static final int TICKS_BETWEEN_UPDATES = 20 * 20;
	private static final int SECONDS_BETWEEN_QUESTIONS = 3;
	private static final int MOST_QUESTIONS = 600;
	private static final int MOST_REQUESTS_FOR_ONE_PLAYER = 10;
	private static final int MOST_SEEN_BY_ONE_PLAYER = 10_000;
	private static final String SAVED_FILE_NAME = "inventionmod-inventions.json";

	private static WorkshopConnection workshop = new WorkshopConnection(new ModSettings().workshopAddress);
	private static InventingCost cost = new InventingCost(Items.DIAMOND, 1, 5);
	private static String bookId = "";
	private static long lastChangeNumber;
	private static boolean isUpdating;
	/** Inventions that the owner of this computer does not want. They are not used, but can be restored. */
	private static final Map<String, Invention> REMOVED = new HashMap<>();
	private static Set<String> removedIds = Set.of();
	private static final Set<WaitingRequest> WAITING_REQUESTS = new HashSet<>();
	/** What each player got to know since joining, by the ids of the player and the invention. */
	private static final Map<UUID, Map<String, InventionView>> VIEWS = new HashMap<>();

	/** One recipe that one player is waiting for. A player can wait for several at once. */
	private record WaitingRequest(UUID playerId, String recipeKey) {
	}

	private static class SavedInventions {
		String workshopAddress = "";
		String bookId = "";
		List<Invention> inventions = List.of();
	}

	public static InventingCost cost() {
		return cost;
	}

	static WorkshopConnection workshop() {
		return workshop;
	}

	public static void register() {
		PaidInvention.register();
		CreativeAxes.register();
		ServerLifecycleEvents.SERVER_STARTING.register(InventionServer::start);
		ServerLifecycleEvents.SERVER_STARTED.register(CodeRunner::startServer);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> CodeRunner.stopServer());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			REMOVED.clear();
			InventionLibrary.SERVER.clear();
			ScriptRunner.clear();
			WAITING_REQUESTS.clear();
			VIEWS.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % TICKS_BETWEEN_UPDATES == 1) {
				askForChanges(server);
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			continueWaiting(handler.player);
			CodeSwitch.greet(handler.player);
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, isAlive) -> continueWaiting(newPlayer));
		ServerPlayConnectionEvents.DISCONNECT.register(
				(handler, server) -> VIEWS.remove(handler.player.getUUID()));
		ServerPlayNetworking.registerGlobalReceiver(InventionQuestion.TYPE,
				(question, context) -> showItem(context.player(), question.inventionId()));
		ServerPlayNetworking.registerGlobalReceiver(InventRequest.TYPE,
				(request, context) -> handleRequest(context.player(), request));
	}

	private static void start(MinecraftServer server) {
		ModSettings settings = ModSettings.load();
		String address = settings.workshopAddress;
		cost = settings.readCost();
		workshop = new WorkshopConnection(address);
		removedIds = settings.removedInventions;
		CodeRunner.listenForProblems((invention, problem) -> workshop.reportProblem(invention, problem));
		ScriptRunner.listenForProblems((invention, problem) -> workshop.reportProblem(invention, problem));
		bookId = "";
		lastChangeNumber = 0;
		isUpdating = false;
		loadSavedInventions(address);
	}

	/** The player's game came across an item that it does not know, and gets to know what it looks like. */
	private static void showItem(ServerPlayer player, String inventionId) {
		Map<String, InventionView> views = VIEWS.computeIfAbsent(player.getUUID(), playerId -> new HashMap<>());
		if (views.size() < MOST_SEEN_BY_ONE_PLAYER && !views.containsKey(inventionId)) {
			views.put(inventionId, new InventionView());
			sendView(player, inventionId);
		}
	}

	/** The player has the item, so their game has to know which clicks do something. */
	public static void showOwned(ServerPlayer player, String inventionId) {
		if (viewOf(player, inventionId).noticeOwned()) {
			sendView(player, inventionId);
		}
		Invention invention = InventionLibrary.SERVER.findById(inventionId);
		if (invention != null) {
			CodeRunner.noticeOwned(player.level().getServer(), invention);
		}
	}

	/** Something that an invention made has come into the player's view. */
	public static void showEntity(ServerPlayer player, String inventionId, String entityId) {
		if (viewOf(player, inventionId).noticeEntity(entityId)) {
			sendView(player, inventionId);
		}
	}

	private static InventionView viewOf(ServerPlayer player, String inventionId) {
		return VIEWS.computeIfAbsent(player.getUUID(), playerId -> new HashMap<>())
				.computeIfAbsent(inventionId, id -> new InventionView());
	}

	private static void sendView(ServerPlayer player, String inventionId) {
		Invention invention = InventionLibrary.SERVER.findById(inventionId);
		if (invention != null) {
			ServerPlayNetworking.send(player, InventionInfo.of(invention, viewOf(player, inventionId)));
		}
	}

	/** Adds an invention to this game, or replaces it with a newer revision. */
	public static void learn(MinecraftServer server, Invention invention) {
		Invention known = InventionLibrary.SERVER.findById(invention.id);
		if (invention.isRemoved) {
			REMOVED.remove(invention.id);
			if (known != null) {
				forget(server, known);
			}
			return;
		}
		if (known != null && known.revision >= invention.revision) {
			return;
		}
		invention.hideRecipe();
		if (removedIds.contains(invention.id)) {
			REMOVED.put(invention.id, invention);
			return;
		}
		invention.readFunctions();
		InventionLibrary.SERVER.add(invention);
		CodeRunner.replace(invention);
		ScreenEffects.stopAllOf(invention.id);
		ScriptRunner.load(invention);

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (VIEWS.getOrDefault(player.getUUID(), Map.of()).containsKey(invention.id)) {
				sendView(player, invention.id);
			}
		}
		// Someone may have this recipe in the grid already.
		letGridsLookAgain(server);
	}

	/** Takes an invention out of this game. Its items stay in the world, but no longer do or show anything. */
	public static void remove(MinecraftServer server, Invention invention) {
		ModSettings settings = ModSettings.load();
		settings.removedInventions.add(invention.id);
		settings.save();
		removedIds = settings.removedInventions;
		REMOVED.put(invention.id, invention);
		forget(server, invention);
	}

	private static void forget(MinecraftServer server, Invention invention) {
		CodeRunner.forget(invention);
		ScreenEffects.stopAllOf(invention.id);
		InventionLibrary.SERVER.remove(invention);
		letGridsLookAgain(server);
	}

	public static void restore(MinecraftServer server, Invention invention) {
		ModSettings settings = ModSettings.load();
		settings.removedInventions.remove(invention.id);
		settings.save();
		removedIds = settings.removedInventions;
		REMOVED.remove(invention.id);
		learn(server, invention);
	}

	public static Collection<Invention> listRemoved() {
		return REMOVED.values();
	}

	private static void letGridsLookAgain(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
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
		InventionLibrary.SERVER.all().forEach(CodeRunner::forget);
		InventionLibrary.SERVER.clear();
		REMOVED.clear();
		ScriptRunner.clear();
		bookId = newBookId;
		lastChangeNumber = 0;
		saveInventions();
		askForChanges(server);
	}

	private static void handleRequest(ServerPlayer player, InventRequest request) {
		MinecraftServer server = player.level().getServer();
		boolean isSameMenu = player.containerMenu.containerId == request.containerId();
		if (!isSameMenu || !(player.containerMenu instanceof InventingMenu menu)) {
			ServerPlayNetworking.send(player, new InventAnswer(request.recipeKey()));
			return;
		}

		CraftingInput input = menu.craftSlots.asCraftInput();
		boolean isSameRecipe = RecipeShape.makeKey(input).equals(request.recipeKey());
		boolean alreadyMakesSomething = server.getRecipeManager()
				.getRecipeFor(RecipeType.CRAFTING, input, player.level()).isPresent();
		if (input.isEmpty() || !isSameRecipe || alreadyMakesSomething) {
			refuse(player, request, input, Component.translatable("inventionmod.failed.changed"));
			return;
		}
		if (!RecipeShape.hasEnoughIngredients(input)) {
			refuse(player, request, input, Component.translatable("inventionmod.failed.one_item"));
			return;
		}
		WaitingRequest waiting = new WaitingRequest(player.getUUID(), request.recipeKey());
		if (WAITING_REQUESTS.contains(waiting)) {
			return;
		}
		long requestCount = WAITING_REQUESTS.stream()
				.filter(other -> other.playerId().equals(player.getUUID())).count();
		if (requestCount >= MOST_REQUESTS_FOR_ONE_PLAYER) {
			refuse(player, request, input, Component.translatable("inventionmod.failed.busy", MOST_REQUESTS_FOR_ONE_PLAYER));
			return;
		}
		if (!menu.canPay(player)) {
			refuse(player, request, input, Component.translatable("inventionmod.failed.cost"));
			return;
		}

		int paidLevels = player.hasInfiniteMaterials() ? 0 : cost.levels();
		PaidInvention paidInvention = new PaidInvention(request.recipeKey(), RecipeShape.readRows(input),
				listIngredients(input), menu.takePayment(player), paidLevels);
		paidInvention.rememberFor(player);
		WAITING_REQUESTS.add(waiting);
		// A changed game could send choices in survival too.
		AxisChoices choices = player.isCreative() ? request.choices() : AxisChoices.AUTOMATIC;
		askWorkshop(server, waiting, paidInvention, choices, 1, true);
	}

	private static void refuse(ServerPlayer player, InventRequest request, CraftingInput input, Component problem) {
		ServerPlayNetworking.send(player, new InventAnswer(request.recipeKey()));
		player.sendSystemMessage(Component.translatable("inventionmod.failed", listIngredients(input), problem));
	}

	/** The player is back, and may have paid for inventions that were not ready before. */
	private static void continueWaiting(ServerPlayer player) {
		for (PaidInvention paidInvention : PaidInvention.listOf(player)) {
			WaitingRequest waiting = new WaitingRequest(player.getUUID(), paidInvention.recipeKey());
			if (WAITING_REQUESTS.add(waiting)) {
				askWorkshop(player.level().getServer(), waiting, paidInvention, AxisChoices.AUTOMATIC, 1, false);
			}
		}
	}

	/** With several inventions at once, a message has to say which one it is about. */
	private static String listIngredients(CraftingInput input) {
		return input.items().stream()
				.filter(stack -> !stack.isEmpty())
				.map(stack -> stack.getHoverName().getString())
				.distinct()
				.collect(Collectors.joining(", "));
	}

	/**
	 * Asks again every few seconds, because inventing takes the workshop a minute or two.
	 * If a new request is answered right away, then the recipe already existed and costs nothing.
	 */
	private static void askWorkshop(MinecraftServer server, WaitingRequest waiting, PaidInvention paidInvention,
			AxisChoices choices, int questionNumber, boolean isNewRequest) {
		workshop.requestInvention(paidInvention.recipe(), choices).whenCompleteAsync((answer, problem) -> {
			// The world may have been closed in the meantime. The workshop still finishes the invention.
			if (!WAITING_REQUESTS.contains(waiting) || !server.isRunning()) {
				return;
			}
			if (problem != null || answer == null) {
				InventionMod.LOGGER.warn("Could not reach the workshop", problem);
				failAndPayBack(server, waiting, paidInvention, Component.translatable("inventionmod.failed.workshop"));
			} else if (answer.status.equals("ready") && answer.invention != null) {
				learn(server, answer.invention);
				if (removedIds.contains(answer.invention.id)) {
					failAndPayBack(server, waiting, paidInvention, Component.translatable("inventionmod.failed.removed"));
					return;
				}
				boolean existedAlready = isNewRequest && questionNumber == 1;
				succeed(server, waiting, paidInvention, answer.invention, existedAlready);
			} else if (answer.status.equals("inventing") && questionNumber < MOST_QUESTIONS) {
				CompletableFuture.delayedExecutor(SECONDS_BETWEEN_QUESTIONS, TimeUnit.SECONDS, server)
						.execute(() -> askWorkshop(server, waiting, paidInvention, choices, questionNumber + 1, isNewRequest));
			} else {
				failAndPayBack(server, waiting, paidInvention, Component.literal(answer.message));
			}
		}, server);
	}

	/** Only the inventor hears about it. Everyone else has to see it being used, and find out how it is made. */
	private static void succeed(MinecraftServer server, WaitingRequest waiting, PaidInvention paidInvention,
			Invention invention, boolean existedAlready) {
		ServerPlayer player = stopWaiting(server, waiting, paidInvention);
		if (player == null) {
			return;
		}
		if (existedAlready) {
			paidInvention.payBack(player);
			player.sendSystemMessage(Component.translatable("inventionmod.known"));
		} else {
			InventedRecipes.remember(player.getUUID(), invention.id, paidInvention.recipe());
			player.sendSystemMessage(Component.translatable("inventionmod.invented",
					invention.definition.name, KeyNames.fillIn(invention.definition.description)));
			CreativeAxes.tellInventor(player, waiting.recipeKey(), paidInvention.recipe());
		}
	}

	private static void failAndPayBack(MinecraftServer server, WaitingRequest waiting, PaidInvention paidInvention, Component problem) {
		ServerPlayer player = stopWaiting(server, waiting, paidInvention);
		if (player == null) {
			return;
		}
		player.sendSystemMessage(Component.translatable("inventionmod.failed", paidInvention.ingredientNames(), problem));
		if (paidInvention.payBack(player)) {
			player.sendSystemMessage(Component.translatable("inventionmod.paid_back"));
		}
	}

	/** Returns nothing if the player is away or dead. The payment then stays saved until the player is back. */
	private static @Nullable ServerPlayer stopWaiting(MinecraftServer server, WaitingRequest waiting, PaidInvention paidInvention) {
		WAITING_REQUESTS.remove(waiting);
		ServerPlayer player = server.getPlayerList().getPlayer(waiting.playerId());
		if (player == null || !player.isAlive()) {
			return null;
		}
		paidInvention.forgetFor(player);
		ServerPlayNetworking.send(player, new InventAnswer(waiting.recipeKey()));
		return player;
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
			boolean hasReadableRecipes = false;
			for (Invention invention : saved.inventions) {
				hasReadableRecipes |= !invention.recipeKey.isEmpty();
				invention.hideRecipe();
				if (removedIds.contains(invention.id)) {
					REMOVED.put(invention.id, invention);
				} else {
					invention.readFunctions();
					InventionLibrary.SERVER.add(invention);
				}
				lastChangeNumber = Math.max(lastChangeNumber, invention.changeNumber);
			}
			if (hasReadableRecipes) {
				saveInventions();
			}
		} catch (IOException | JsonParseException problem) {
			InventionMod.LOGGER.error("Could not read the saved inventions", problem);
		}
	}

	private static void saveInventions() {
		SavedInventions saved = new SavedInventions();
		saved.workshopAddress = ModSettings.load().workshopAddress;
		saved.bookId = bookId;
		saved.inventions = new ArrayList<>(InventionLibrary.SERVER.all());
		saved.inventions.addAll(REMOVED.values());
		try {
			Files.writeString(savedFile(), GSON.toJson(saved));
		} catch (IOException problem) {
			InventionMod.LOGGER.error("Could not save the inventions", problem);
		}
	}
}
