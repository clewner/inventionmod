package inventionmod.test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.stream.Stream;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;

import inventionmod.ModContent;
import inventionmod.book.BookPackets.BookEntry;
import inventionmod.book.InventionBookItem;
import inventionmod.client.InventingScreen;
import inventionmod.client.InventionBookScreen;
import inventionmod.invention.InventionLibrary;
import inventionmod.network.InventionPackets.InventRequest;
import inventionmod.table.AxisChoices;
import inventionmod.workshop.BookAxes;

/** Chooses the axes in creative mode, checks that survival cannot, and reads the Book of Inventions. */
public class CreativeTest implements FabricClientGameTest {
	private static final int SECONDS_20 = 400;
	private static final String OLD_ID = "fromtheoldbook";
	private final List<String> chatMessages = new CopyOnWriteArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		ClientReceiveMessageEvents.GAME.register((message, isOverlay) -> chatMessages.add(message.getString()));
		pretendOldBook();
		try (TestSingleplayerContext game = context.worldBuilder()
				.adjustSettings(settings -> settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE)).create()) {
			game.getConnection().waitForChunksRender();
			SecondPlayer secondPlayer = game.getServer().computeOnServer(SecondPlayer::join);
			testOldInventionsAreForgotten(context, game.getServer(), game.getConnection());
			testChoosing(context, game.getServer(), game.getConnection());
			testSmallWindows(context, game.getServer(), game.getConnection());
			testSurvival(context, game.getServer(), game.getConnection());
			testMatching(context, game.getServer(), game.getConnection());
			testBook(context, game.getServer(), game.getConnection(), secondPlayer);
		}
	}

	/** As if the workshop started fresh since this game was last open. */
	private static void pretendOldBook() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("inventionmod-inventions.json");
		String text = """
				{"workshopAddress": "http://127.0.0.1:8787", "bookId": "old", "inventions": [
				{"id": "%s", "recipeFingerprint": "abc", "revision": 1, "changeNumber": 900, "definition": {"name": "Old Thing"}}]}
				""".formatted(OLD_ID);
		try {
			Files.writeString(file, text);
		} catch (IOException problem) {
			throw new AssertionError(problem);
		}
	}

	private void testOldInventionsAreForgotten(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runOnServer(minecraftServer -> {
			ItemStack oldThing = new ItemStack(ModContent.ITEM);
			oldThing.set(ModContent.INVENTION_ID, OLD_ID);
			connection.getServerPlayer().getInventory().setItem(0, oldThing);
		});
		server.waitFor(minecraftServer -> InventionLibrary.SERVER.findById(OLD_ID) == null, SECONDS_20 * 2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		boolean isStillThere = server.computeOnServer(minecraftServer ->
				connection.getServerPlayer().getInventory().getItem(0).is(ModContent.ITEM));
		InventingTest.check(isStillThere, "An old item should stay, even if it does nothing any more");
	}

	private void testChoosing(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		InventingTest.openGrid(server, connection, Items.DIAMOND, Items.DIAMOND, Items.FLINT);
		context.waitForScreen(InventingScreen.class);
		context.waitTicks(30);
		context.takeScreenshot("creative_automatic");

		click(context, "Weirdness: Auto");
		click(context, "Weirdness: 1");
		click(context, "Weirdness: 2");
		click(context, "Weirdness: 3");
		click(context, "Impact: Auto");
		click(context, "Rarity");
		context.getInput().typeChars("1e50");
		context.waitTicks(5);
		context.getInput().setCursorPos(0, 0);
		context.waitTicks(5);
		context.takeScreenshot("creative_chosen");
		context.clickScreenButton("inventionmod.button.invent");
		InventingTest.waitForResult(context, "Plank Paddle");
		context.waitFor(client -> chatMessages.contains("It was made with weirdness 4, impact material and rarity 150.0."), SECONDS_20);
		context.waitTicks(20);
		context.getInput().setCursorPos(0, 0);
		context.waitTicks(5);
		context.takeScreenshot("creative_made_with");
	}

	/** The panel has to fit in every size that Minecraft's own windows fit in. */
	private void testSmallWindows(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		// The first one is a big Mac screen with the automatic size of the interface. The second one is the smallest there is.
		int[][] sizes = {{756, 490}, {640, 480}, {854, 480}};
		for (int[] size : sizes) {
			context.getInput().resizeWindow(size[0], size[1]);
			context.waitTicks(5);
			checkPanelFits(context);
			context.takeScreenshot("creative_panel_" + size[0]);

			// Slots have to move along with the window.
			clickAt(context, client -> {
				Slot slot = client.player.containerMenu.getSlot(1);
				return client.gui.screen() instanceof InventingScreen screen
						? new int[] {screen.leftEdge() + slot.x + 8, screen.topEdge() + slot.y + 8} : null;
			});
			context.waitTicks(5);
			boolean isPickedUp = context.computeOnClient(client -> client.player.containerMenu.getCarried().is(Items.DIAMOND));
			InventingTest.check(isPickedUp, "A click on a slot missed it in a window of " + size[0]);
			InventingTest.fillGrid(server, connection, Items.DIAMOND, Items.DIAMOND, Items.FLINT);
			server.runOnServer(minecraftServer -> connection.getServerPlayer().containerMenu.setCarried(ItemStack.EMPTY));
			context.waitTicks(5);
		}

		context.runOnClient(client -> findRecipeBookButton(client.gui.screen()).onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false)));
		context.waitTicks(5);
		context.takeScreenshot("creative_recipe_book_open");
		InventingTest.check(!isPanelVisible(context), "There is no room for the panel beside the recipe book");
		click(context, "Axes");
		context.waitTicks(5);
		checkPanelFits(context);
	}

	private static ImageButton findRecipeBookButton(Screen screen) {
		return (ImageButton) widgets(screen).filter(widget -> widget instanceof ImageButton).findFirst().orElseThrow();
	}

	private static boolean isPanelVisible(ClientGameTestContext context) {
		return context.computeOnClient(client -> widgets(client.gui.screen())
				.anyMatch(widget -> widget.isVisible() && widget.getMessage().getString().startsWith("Weirdness")));
	}

	private static void checkPanelFits(ClientGameTestContext context) {
		InventingTest.check(isPanelVisible(context), "The panel should be visible");
		boolean isInside = context.computeOnClient(client -> widgets(client.gui.screen())
				.filter(AbstractWidget::isVisible)
				.allMatch(widget -> widget.getX() >= 0 && widget.getX() + widget.getWidth() <= client.gui.screen().width));
		InventingTest.check(isInside, "Everything should be inside the screen");
	}

	private void testSurvival(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runOnServer(minecraftServer -> connection.getServerPlayer().setGameMode(GameType.SURVIVAL));
		InventingTest.fillGrid(server, connection, Items.CLAY_BALL, Items.FLINT);
		context.waitTicks(20);
		InventingTest.check(!isPanelVisible(context), "Survival must not show the axes");
		context.takeScreenshot("creative_not_in_survival");

		// A changed game could still send choices.
		chatMessages.clear();
		context.runOnClient(client -> ClientPlayNetworking.send(new InventRequest(client.player.containerMenu.containerId,
				"minecraft:clay_ball,minecraft:flint", new AxisChoices(6, "5", 999))));
		InventingTest.waitForResult(context, "Plank Paddle");
		context.waitTicks(20);
		InventingTest.check(chatMessages.stream().noneMatch(message -> message.contains("weirdness")), "Survival must not hear about the axes");
		String axes = askWorkshop("{\"recipe\": [[\"minecraft:clay_ball\", \"minecraft:flint\"]]}");
		InventingTest.check(!axes.contains("999"), "The server must ignore choices in survival, but the workshop says " + axes);
		InventingTest.fillGrid(server, connection, InventingTest.NOTHING);
		context.setScreen(() -> null);
	}

	/** The demo matches this with the diamond recipe above, which was made with chosen weirdness and impact. */
	private void testMatching(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		InventingTest.openGrid(server, connection, Items.EMERALD, Items.EMERALD, Items.FLINT);
		context.waitForScreen(InventingScreen.class);
		context.waitTicks(20);
		context.clickScreenButton("inventionmod.button.invent");
		InventingTest.waitForResult(context, "Plank Paddle");
		InventingTest.fillGrid(server, connection, InventingTest.NOTHING);
		context.setScreen(() -> null);
	}

	private void testBook(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, SecondPlayer secondPlayer) {
		CraftingInput bookRecipe = CraftingInput.of(2, 1, Stream.of(Items.CRAFTING_TABLE, Items.BOOK).map(ItemStack::new).toList());
		boolean canBeCrafted = server.computeOnServer(minecraftServer -> minecraftServer.getRecipeManager()
				.getRecipeFor(RecipeType.CRAFTING, bookRecipe, connection.getServerLevel())
				.filter(recipe -> recipe.value().assemble(bookRecipe).is(ModContent.BOOK)).isPresent());
		InventingTest.check(canBeCrafted, "The Book of Inventions should have a recipe");

		server.runOnServer(minecraftServer ->
				connection.getServerPlayer().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModContent.BOOK)));
		context.waitTicks(10);
		context.takeScreenshot("book_in_hand");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(InventionBookScreen.class);
		// The messages about new recipes in the corner need this long to go away.
		context.waitTicks(150);
		context.takeScreenshot("book_open");

		List<BookEntry> entries = server.computeOnServer(minecraftServer -> InventionBookItem.listEntries(connection.getServerPlayer(), Map.of()));
		BookEntry newest = entries.getFirst();
		boolean isNewestRight = newest.columns() == 3 && newest.ingredients().get(0).is(Items.EMERALD)
				&& newest.ingredients().get(2).is(Items.FLINT);
		InventingTest.check(isNewestRight, "The newest recipe should come first, but it is " + newest);
		CompletableFuture<Map<String, List<Component>>> answer =
				server.computeOnServer(minecraftServer -> BookAxes.describe(connection.getServerPlayer()));
		server.waitFor(minecraftServer -> answer.isDone(), SECONDS_20);
		Map<String, List<Component>> axes = answer.join();
		String newestId = newest.result().get(ModContent.INVENTION_ID);
		List<String> lines = axes.get(newestId).stream().map(Component::getString).toList();
		boolean areLinesRight = lines.contains("Weirdness: 4") && lines.contains("Impact: Material") && lines.contains("Matches: Plank Paddle");
		InventingTest.check(areLinesRight, "The book should show the axes and the match, but it shows " + lines);
		int countOfOther = server.computeOnServer(minecraftServer -> InventionBookItem.listEntries(secondPlayer.player(), Map.of()).size());
		InventingTest.check(countOfOther == 0, "Someone else must not see these recipes");
		context.setScreen(() -> null);
	}

	private static Stream<AbstractWidget> widgets(Screen screen) {
		return Screens.getWidgets(screen).stream();
	}

	private static void click(ClientGameTestContext context, String message) {
		clickAt(context, client -> {
			AbstractWidget found = widgets(client.gui.screen())
					.filter(widget -> widget.isVisible() && widget.getMessage().getString().equals(message))
					.findFirst().orElseThrow(() -> new AssertionError("There is nothing called " + message));
			return new int[] {found.getX() + found.getWidth() / 2, found.getY() + found.getHeight() / 2};
		});
	}

	private static void clickAt(ClientGameTestContext context, Function<Minecraft, int[]> findPlace) {
		double[] position = context.computeOnClient(client -> {
			int[] place = findPlace.apply(client);
			double scale = client.getWindow().getGuiScale();
			return new double[] {place[0] * scale, place[1] * scale};
		});
		context.getInput().setCursorPos(position[0], position[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTick();
	}

	private static String askWorkshop(String body) {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:8787/axes"))
				.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
		return HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString()).join().body();
	}
}
