package inventionmod.test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.concurrent.CopyOnWriteArrayList;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.CropBlock;

import inventionmod.ModContent;
import inventionmod.behavior.Behavior;
import inventionmod.entity.InventedEntity;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.item.InventionStacks;
import inventionmod.network.InventionPackets.InventRequest;
import inventionmod.table.AxisChoices;
import inventionmod.table.InventingCost;
import inventionmod.table.InventingMenu;
import inventionmod.workshop.InventionServer;
import inventionmod.client.InventingScreen;

/** Plays through inventing three things in the real game. It needs workshop/demoWorkshop.py to be running. */
public class InventingTest implements FabricClientGameTest {
	static final Item NOTHING = Items.AIR;
	private static final int SECONDS_20 = 400;
	private static final int DIAMONDS_IN_SLOT = 8;
	private static final int LEVELS = 30;
	private final List<String> chatMessages = new CopyOnWriteArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		ClientReceiveMessageEvents.GAME.register((message, isOverlay) -> chatMessages.add(message.getString()));
		TestWorldSave savedWorld;
		try (TestSingleplayerContext game = context.worldBuilder()
				.adjustSettings(settings -> settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL)).create()) {
			savedWorld = game.getWorldSave();
			game.getConnection().waitForChunksRender();
			game.getServer().runCommand("time set noon");
			game.getServer().runCommand("gamerule minecraft:spawn_mobs false");
			game.getServer().runCommand("kill @e[type=!player]");

			SecondPlayer secondPlayer = game.getServer().computeOnServer(SecondPlayer::join);
			testNormalRecipeHasNoButton(context, game.getServer(), game.getConnection());
			testTables(context, game.getServer(), game.getConnection());
			testPayingBack(context, game.getServer(), game.getConnection());
			testSeveralAtOnce(context, game.getServer(), game.getConnection());
			testPaddle(context, game.getServer(), game.getConnection());
			testRod(context, game.getServer(), game.getConnection());
			testCrate(context, game.getServer(), game.getConnection());
			testSecretsAreKept(context, game.getServer(), secondPlayer);
		}

		// Leave the world while something is being invented.
		try (TestSingleplayerContext game = savedWorld.open()) {
			game.getConnection().waitForChunksRender();
			testOnlySeenInventionsAreKnown(context, game.getServer(), game.getConnection());
			openGrid(game.getServer(), game.getConnection(), Items.COBBLESTONE, NOTHING, Items.STICK);
			context.waitForScreen(InventingScreen.class);
			context.waitTicks(10);
			context.clickScreenButton("inventionmod.button.invent");
			context.waitTicks(2);
			check(!isButtonReady(context), "The recipe should be busy when the player leaves");
			fillGrid(game.getServer(), game.getConnection(), Items.ROTTEN_FLESH, NOTHING, Items.ROTTEN_FLESH);
			context.waitTicks(10);
			context.clickScreenButton("inventionmod.button.invent");
			context.waitTicks(2);
			checkPaid(game.getServer(), game.getConnection(), 2, "before leaving");
			chatMessages.clear();
			fillGrid(game.getServer(), game.getConnection(), NOTHING);
			context.setScreen(() -> null);
			context.waitTicks(2);
		}

		try (TestSingleplayerContext game = savedWorld.open()) {
			game.getConnection().waitForChunksRender();
			context.waitFor(client -> chatMessages.stream().anyMatch(message -> message.startsWith("You invented the")), SECONDS_20);
			context.waitFor(client -> chatMessages.contains("You got back what you paid."), SECONDS_20);
			context.waitTicks(2);
			int levels = levels(game.getServer(), game.getConnection());
			check(levels == LEVELS - 5, "Only the invention that worked stays paid after leaving, but the player has " + levels + " levels");
			openGrid(game.getServer(), game.getConnection(), Items.COBBLESTONE, NOTHING, NOTHING, Items.STICK);
			context.waitForScreen(InventingScreen.class);
			context.waitTicks(10);
			check(isButtonReady(context), "The button must not stay busy after leaving the world");
			fillGrid(game.getServer(), game.getConnection(), Items.COBBLESTONE, NOTHING, Items.STICK);
			waitForResult(context, "Plank Paddle");
			fillGrid(game.getServer(), game.getConnection(), NOTHING);
			context.setScreen(() -> null);
			context.waitTicks(20);
			String name = game.getServer().computeOnServer(server ->
					game.getConnection().getServerPlayer().getMainHandItem().getHoverName().getString());
			check(name.equals("Sprout Crate"), "The item should survive closing the world, but the hand holds " + name);
			context.takeScreenshot("invention_after_reopening");
		}
	}

	private void testNormalRecipeHasNoButton(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		openGrid(server, connection, Items.OAK_PLANKS, NOTHING, NOTHING, Items.OAK_PLANKS);
		context.waitForScreen(InventingScreen.class);
		context.waitTicks(20);
		check(!isButtonVisible(context), "A normal recipe must not show the button");
		fillGrid(server, connection, NOTHING, NOTHING, NOTHING, NOTHING);
		context.setScreen(() -> null);
		context.waitTicks(5);
	}

	/** The real table has to be used, and the normal crafting table must not offer inventing. */
	private void testTables(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		CraftingInput tableRecipe = CraftingInput.of(3, 3, Stream.of(Items.GOLD_INGOT, Items.BOOK, Items.GOLD_INGOT, Items.DIAMOND,
				Items.CRAFTING_TABLE, Items.DIAMOND, Items.OBSIDIAN, Items.OBSIDIAN, Items.OBSIDIAN).map(ItemStack::new).toList());
		boolean canBeCrafted = server.computeOnServer(minecraftServer -> minecraftServer.getRecipeManager()
				.getRecipeFor(RecipeType.CRAFTING, tableRecipe, connection.getServerLevel())
				.filter(recipe -> recipe.value().assemble(tableRecipe).is(ModContent.INVENTING_TABLE_ITEM)).isPresent());
		check(canBeCrafted, "The inventing table should have a recipe");

		BlockPos place = server.computeOnServer(minecraftServer -> {
			BlockPos position = connection.getServerPlayer().blockPosition().offset(0, 0, 2);
			connection.getServerLevel().setBlockAndUpdate(position, Blocks.CRAFTING_TABLE.defaultBlockState());
			return position;
		});
		context.getInput().lookAt(place);
		context.waitTicks(3);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(CraftingScreen.class);
		fillGrid(server, connection, Items.COBBLESTONE, Items.STICK, Items.COBBLESTONE);
		context.waitTicks(20);
		check(!isButtonVisible(context), "The crafting table must not show the button");
		fillGrid(server, connection, NOTHING);
		context.setScreen(() -> null);

		server.runOnServer(minecraftServer -> {
			connection.getServerLevel().setBlockAndUpdate(place, ModContent.INVENTING_TABLE.defaultBlockState());
			ServerPlayer player = connection.getServerPlayer();
			player.setExperienceLevels(4);
			player.getInventory().clearContent();
			player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 2));
		});
		context.waitTicks(5);
		context.takeScreenshot("inventing_table");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(InventingScreen.class);
		fillGrid(server, connection, Items.COBBLESTONE, Items.STICK, Items.COBBLESTONE);
		context.waitTicks(10);
		check(isButtonVisible(context) && !isButtonReady(context), "Without a diamond the button should not work");
		context.takeScreenshot("inventing_table_unpaid");

		// Shift and click puts the diamonds in their own slot.
		server.runOnServer(minecraftServer -> {
			ServerPlayer player = connection.getServerPlayer();
			player.containerMenu.quickMoveStack(player, 10);
		});
		context.waitTicks(3);
		check(diamondsInSlot(server, connection) == 2, "The diamonds should be in the payment slot");
		check(!isButtonReady(context), "With 4 levels the button should not work");
		server.runOnServer(minecraftServer -> connection.getServerPlayer().setExperienceLevels(5));
		context.waitTicks(3);
		check(isButtonReady(context), "With a diamond and 5 levels the button should work");
		context.takeScreenshot("inventing_table_paid");

		fillGrid(server, connection, NOTHING);
		server.runOnServer(minecraftServer -> connection.getServerPlayer().closeContainer());
		context.waitTicks(3);
		int diamonds = countDiamonds(server, connection);
		check(diamonds == 2, "Closing the table should give the 2 diamonds back, not " + diamonds);
		server.runOnServer(minecraftServer -> {
			connection.getServerPlayer().getInventory().clearContent();
			connection.getServerLevel().setBlockAndUpdate(place, Blocks.AIR.defaultBlockState());
		});
	}

	private void testPayingBack(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		openGrid(server, connection, Items.ROTTEN_FLESH, Items.ROTTEN_FLESH);
		context.waitForScreen(InventingScreen.class);
		context.waitTicks(10);
		context.clickScreenButton("inventionmod.button.invent");
		context.waitTicks(3);
		checkPaid(server, connection, 1, "right after pressing");
		context.waitFor(client -> chatMessages.stream().anyMatch(message -> message.equals("You got back what you paid.")), SECONDS_20);
		context.waitTicks(2);
		check(levels(server, connection) == LEVELS, "A failure should give the levels back");
		check(countDiamonds(server, connection) == 1, "A failure should give the diamond back");
		check(isButtonReady(context), "After a failure the player can try again");

		// Another game invents something right after this game asked for changes, so this game does not know about it.
		server.waitFor(minecraftServer -> minecraftServer.getTickCount() % 400 == 20, 500);
		inventElsewhere("minecraft:feather");
		context.waitTicks(60);
		fillGrid(server, connection, Items.FEATHER);
		context.waitTicks(10);
		check(isButtonVisible(context) && !isButtonReady(context), "One item alone should not be enough to invent");
		context.takeScreenshot("inventing_table_one_item");
		// A changed game could still ask, so the server has to refuse as well.
		context.runOnClient(client -> ClientPlayNetworking.send(
				new InventRequest(client.player.containerMenu.containerId, "minecraft:feather", AxisChoices.AUTOMATIC)));
		context.waitFor(client -> chatMessages.stream().anyMatch(message -> message.contains("At least two slots")), SECONDS_20);
		check(levels(server, connection) == LEVELS, "A refused request should not cost levels");

		fillGrid(server, connection, Items.FEATHER, Items.STICK);
		context.waitTicks(10);
		check(isButtonReady(context), "This game should not know the recipe yet");
		context.clickScreenButton("inventionmod.button.invent");
		waitForResult(context, "Plank Paddle");
		context.waitTicks(2);
		check(levels(server, connection) == LEVELS, "A recipe that existed already should not cost levels");
		check(countDiamonds(server, connection) == 2, "A recipe that existed already should not cost a diamond");
		fillGrid(server, connection, NOTHING);
		server.runOnServer(minecraftServer -> {
			connection.getServerPlayer().closeContainer();
			connection.getServerPlayer().getInventory().clearContent();
		});
		context.waitTicks(3);
	}

	private static void inventElsewhere(String item) {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:8787/inventions"))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString("{\"recipe\": [[\"" + item + "\", \"minecraft:stick\"]]}")).build();
		HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString()).join();
	}

	private static int countDiamonds(TestServerContext server, TestServerConnection connection) {
		return server.computeOnServer(minecraftServer -> connection.getServerPlayer().getInventory().countItem(Items.DIAMOND));
	}

	/** The paddle, rod and crate each take the workshop a while, so all of them overlap here. */
	private void testSeveralAtOnce(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		openGrid(server, connection, Items.COBBLESTONE, Items.STICK, Items.COBBLESTONE);
		context.waitForScreen(InventingScreen.class);
		context.waitTicks(10);
		check(isButtonReady(context), "The first recipe should be ready to invent");
		context.clickScreenButton("inventionmod.button.invent");
		context.waitTicks(2);
		check(!isButtonReady(context), "The first recipe should be busy");

		fillGrid(server, connection, Items.COBBLESTONE, Items.STRING);
		context.waitTicks(10);
		check(isButtonReady(context), "Another recipe should be ready while the first is being made");
		context.takeScreenshot("invention_second_at_once");
		context.clickScreenButton("inventionmod.button.invent");
		context.waitTicks(2);

		fillGrid(server, connection, Items.COBBLESTONE, Items.STICK, Items.COBBLESTONE);
		context.waitTicks(8);
		check(!isButtonReady(context), "The first recipe should still be busy");
		waitForResult(context, "Plank Paddle");
		fillGrid(server, connection, Items.COBBLESTONE, Items.STRING);
		waitForResult(context, "Bobber Rod");
		context.waitTicks(5);
		checkPaid(server, connection, 2, "after two inventions at once");
		fillGrid(server, connection, NOTHING, NOTHING, NOTHING, NOTHING);
		context.setScreen(() -> null);
		context.waitTicks(5);
	}

	private void testPaddle(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		openGrid(server, connection, Items.OAK_PLANKS, NOTHING, Items.STICK, Items.OAK_PLANKS, Items.BIRCH_PLANKS);
		context.waitForScreen(InventingScreen.class);
		context.waitTicks(10);
		context.takeScreenshot("invention_button");
		check(isButtonVisible(context), "The button should show when the items make nothing");
		context.clickScreenButton("inventionmod.button.invent");
		context.waitTicks(5);
		context.takeScreenshot("invention_waiting");
		waitForResult(context, "Plank Paddle");
		context.takeScreenshot("invention_result");
		takeResult(context, server, connection);

		double upwardSpeed = server.computeOnServer(minecraftServer -> {
			ServerPlayer player = connection.getServerPlayer();
			Cow cow = new Cow(EntityTypes.COW, player.level());
			cow.snapTo(player.position().add(player.getLookAngle().multiply(2, 0, 2)));
			player.level().addFreshEntity(cow);
			player.resetAttackStrengthTicker();
			player.attack(cow);
			return cow.getDeltaMovement().y;
		});
		check(upwardSpeed > 0.5, "The paddle should launch the cow, but its speed is " + upwardSpeed);
		int damage = server.computeOnServer(minecraftServer -> connection.getServerPlayer().getMainHandItem().getDamageValue());
		check(damage == 1, "Hitting should wear the paddle by 1, not " + damage);
		context.waitTicks(3);
		context.takeScreenshot("invention_paddle_in_hand");
		server.runCommand("kill @e[type=!player]");
	}

	private void testRod(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		openGrid(server, connection, Items.STICK, Items.STRING);
		context.waitForScreen(InventingScreen.class);
		context.waitTicks(10);
		check(isButtonVisible(context), "The button should show when the items make nothing");
		context.clickScreenButton("inventionmod.button.invent");
		waitForResult(context, "Bobber Rod");
		takeResult(context, server, connection);

		server.runOnServer(minecraftServer -> {
			BlockPos player = connection.getServerPlayer().blockPosition();
			for (BlockPos position : BlockPos.betweenClosed(player.offset(-6, -3, 2), player.offset(6, -1, 16))) {
				connection.getServerLevel().setBlockAndUpdate(position, Blocks.WATER.defaultBlockState());
			}
			for (BlockPos position : BlockPos.betweenClosed(player.offset(-6, 0, 2), player.offset(6, 6, 16))) {
				connection.getServerLevel().setBlockAndUpdate(position, Blocks.AIR.defaultBlockState());
			}
		});
		context.getInput().lookAt(0, 5);
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyUse);
		server.waitFor(minecraftServer -> !bobbers(connection).isEmpty());
		context.waitTicks(40);
		context.takeScreenshot("invention_bobber");

		boolean isInWater = server.computeOnServer(minecraftServer -> bobbers(connection).getFirst().isInWater());
		check(isInWater, "The bobber should float in the water");
		server.waitFor(minecraftServer -> {
			var ticksLeft = bobbers(connection).getFirst().read().getDoubleOr("biteTicksLeft", 0);
			return ticksLeft > 5;
		}, 700);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(3);

		check(server.computeOnServer(minecraftServer -> bobbers(connection).isEmpty()), "Reeling in should remove the bobber");
		int damage = server.computeOnServer(minecraftServer -> connection.getServerPlayer().getMainHandItem().getDamageValue());
		check(damage == 1, "A catch should wear the rod by 1, not " + damage);
		boolean hasCatch = server.computeOnServer(minecraftServer -> {
			ServerPlayer player = connection.getServerPlayer();
			boolean isOnGround = !connection.getServerLevel()
					.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(5)).isEmpty();
			boolean isPickedUp = player.getInventory().getNonEquipmentItems().stream().filter(stack -> !stack.isEmpty()).count() > 1;
			return isOnGround || isPickedUp;
		});
		check(hasCatch, "A catch should give an item");
	}

	private void testCrate(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		openGrid(server, connection, Items.OAK_PLANKS, Items.DIRT);
		context.waitForScreen(InventingScreen.class);
		context.waitTicks(10);
		check(isButtonVisible(context), "The button should show when the items make nothing");
		context.clickScreenButton("inventionmod.button.invent");
		waitForResult(context, "Sprout Crate");
		takeResult(context, server, connection);

		BlockPos crate = server.computeOnServer(minecraftServer -> {
			connection.getServerPlayer().getMainHandItem().setCount(2);
			BlockPos position = connection.getServerPlayer().blockPosition().offset(0, 0, -3);
			for (BlockPos ground : BlockPos.betweenClosed(position.offset(-2, -1, -2), position.offset(2, -1, 2))) {
				connection.getServerLevel().setBlockAndUpdate(ground, Blocks.FARMLAND.defaultBlockState());
				connection.getServerLevel().setBlockAndUpdate(ground.above(), Blocks.WHEAT.defaultBlockState());
			}
			// Clear the wheat between the player and the crate, so that the player can reach the ground.
			connection.getServerLevel().setBlockAndUpdate(position.south(), Blocks.AIR.defaultBlockState());
			connection.getServerLevel().setBlockAndUpdate(position.south(2), Blocks.AIR.defaultBlockState());
			connection.getServerLevel().setBlockAndUpdate(position, Blocks.AIR.defaultBlockState());
			connection.getServerLevel().setBlockAndUpdate(position.below(), Blocks.STONE.defaultBlockState());
			return position;
		});
		context.waitTicks(5);
		context.getInput().lookAt(180, 28);
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		server.waitFor(minecraftServer -> connection.getServerLevel().getBlockState(crate).is(ModContent.BLOCK));
		int count = server.computeOnServer(minecraftServer -> connection.getServerPlayer().getMainHandItem().getCount());
		check(count == 1, "Placing should use up one crate, but " + count + " are left");

		server.waitFor(minecraftServer -> BlockPos.betweenClosedStream(crate.offset(-2, 0, -2), crate.offset(2, 0, 2))
				.map(position -> connection.getServerLevel().getBlockState(position))
				.anyMatch(state -> state.is(Blocks.WHEAT) && state.getValue(CropBlock.AGE) > 1), SECONDS_20);
		context.getInput().lookAt(crate);
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		context.takeScreenshot("invention_crate");

		boolean dropsItself = server.computeOnServer(minecraftServer -> {
			connection.getServerPlayer().gameMode.destroyBlock(crate);
			return connection.getServerLevel().getEntitiesOfClass(ItemEntity.class, connection.getServerPlayer().getBoundingBox().inflate(8))
					.stream().anyMatch(item -> item.getItem().getHoverName().getString().equals("Sprout Crate"));
		});
		check(dropsItself, "Breaking the crate should drop it");
	}

	/** The second player was there all the time, and must not have heard about any invention. */
	private void testSecretsAreKept(ClientGameTestContext context, TestServerContext server, SecondPlayer secondPlayer) {
		long messageCount = chatMessages.stream().filter(message -> message.startsWith("You invented the")).count();
		check(messageCount >= 3, "The inventor should be told about each invention, but heard " + messageCount);
		List<String> heard = server.computeOnServer(minecraftServer -> {
			minecraftServer.getPlayerList().broadcastSystemMessage(Component.literal("Hello everyone"), false);
			return secondPlayer.listMessages();
		});
		check(heard.stream().anyMatch(message -> message.contains("Hello everyone")), "The second player should hear normal messages");
		for (String message : heard) {
			// Its game gets the look of the bobber, because the bobber was in view.
			boolean isSecret = Stream.of("invented", "Bobber Rod", "Plank Paddle", "Sprout Crate", "Cast into water", "function")
					.anyMatch(message.replace("\"scriptFunctions\":[]", "")::contains);
			check(!isSecret, "The second player should not have been told: " + message);
		}
		boolean knowsRecipe = context.computeOnClient(client -> InventionLibrary.CLIENT.all().stream()
				.anyMatch(invention -> !invention.recipeKey.isEmpty() || !invention.recipeFingerprint.isEmpty()));
		check(!knowsRecipe, "A player's game should not know recipes");
	}

	/** After joining again, a game learns about an invention bit by bit: first its look, and the rest when it is needed. */
	private void testOnlySeenInventionsAreKnown(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		context.waitTicks(20);
		ItemStack rod = server.computeOnServer(minecraftServer -> InventionStacks.create(InventionLibrary.SERVER.all().stream()
				.filter(invention -> invention.definition.name.equals("Bobber Rod")).findFirst().orElseThrow(), 1));
		String rodId = rod.get(ModContent.INVENTION_ID);
		check(context.computeOnClient(client -> InventionLibrary.CLIENT.findById(rodId)) == null, "The rod was not seen yet");

		// A second player holds the rod. There is one on the ground, in a frame, on a shelf and in a bundle too.
		BlockPos home = server.computeOnServer(minecraftServer -> connection.getServerPlayer().blockPosition());
		BlockPos shelf = home.offset(3, 1, 4);
		SecondPlayer secondPlayer = server.computeOnServer(minecraftServer -> {
			var level = connection.getServerLevel();
			SecondPlayer other = SecondPlayer.join(minecraftServer);
			other.player().setGameMode(GameType.SURVIVAL);
			other.player().teleportTo(home.getX() + 0.5, home.getY(), home.getZ() + 3.5);
			other.player().setItemInHand(InteractionHand.MAIN_HAND, rod.copy());
			ItemStack bundle = new ItemStack(Items.BUNDLE);
			bundle.set(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY.copyWithContents(Stream.of(rod.copy())));
			other.player().setItemInHand(InteractionHand.OFF_HAND, bundle);
			// Without a game behind it, nothing else makes this player look at its own hands.
			other.player().doTick();

			ItemEntity item = new ItemEntity(level, home.getX() - 1.5, home.getY() + 1, home.getZ() + 3.5, rod.copy());
			item.setNeverPickUp();
			level.addFreshEntity(item);
			level.setBlockAndUpdate(home.offset(-3, 1, 5), Blocks.OAK_PLANKS.defaultBlockState());
			ItemFrame frame = new ItemFrame(level, home.offset(-3, 1, 4), Direction.NORTH);
			frame.setItem(rod.copy());
			level.addFreshEntity(frame);
			level.setBlockAndUpdate(shelf, Blocks.OAK_SHELF.defaultBlockState());
			ShelfBlockEntity shelfEntity = (ShelfBlockEntity) level.getBlockEntity(shelf);
			shelfEntity.setItem(1, rod.copy());
			shelfEntity.setChanged();
			level.sendBlockUpdated(shelf, shelfEntity.getBlockState(), shelfEntity.getBlockState(), Block.UPDATE_ALL);
			return other;
		});
		context.getInput().lookAt(0, 10);
		context.waitTicks(30);
		context.takeScreenshot("invention_seen_for_the_first_time");

		context.runOnClient(client -> {
			Player other = client.level.players().stream().filter(player -> player != client.player).findFirst().orElseThrow();
			checkOnlyLook(other.getMainHandItem(), "in another player's hand");
			BundleContents contents = other.getOffhandItem().get(DataComponents.BUNDLE_CONTENTS);
			checkOnlyLook(contents.itemCopies().findFirst().orElseThrow(), "in another player's bundle");
			AABB surroundings = client.player.getBoundingBox().inflate(8);
			checkOnlyLook(client.level.getEntitiesOfClass(ItemEntity.class, surroundings,
					item -> item.getItem().is(ModContent.ITEM)).getFirst().getItem(), "on the ground");
			checkOnlyLook(client.level.getEntitiesOfClass(ItemFrame.class, surroundings).getFirst().getItem(), "in a frame");
			checkOnlyLook(((ShelfBlockEntity) client.level.getBlockEntity(shelf)).getItem(1), "on a shelf");

			Invention known = InventionLibrary.CLIENT.findById(rodId);
			check(known != null && !known.definition.itemTexture.isEmpty(), "The game should know what the rod looks like");
			check(known.definition.name.isEmpty() && known.definition.description.isEmpty(), "The name should be hidden");
			check(known.scriptFunctions.isEmpty(), "The functions should be hidden, but are " + known.scriptFunctions);
			check(known.definition.entities.isEmpty(), "The bobber should be hidden until it is thrown");
			check(known.definition.textures.size() == 1, "Only the rod's own texture should be known");
		});
		String deathMessage = server.computeOnServer(minecraftServer -> rod.getDisplayName().getStyle().getHoverEvent().toString());
		check(!deathMessage.contains("Cast into water"), "Pointing at the name in chat should not show the description");
		boolean stillHasDetails = server.computeOnServer(minecraftServer ->
				secondPlayer.player().getMainHandItem().has(DataComponents.LORE));
		check(stillHasDetails, "The real item should keep its details");

		// The rod is in the player's own inventory now, so the tooltip shows everything.
		server.runOnServer(minecraftServer -> connection.getServerPlayer().getInventory().setItem(5, rod.copy()));
		context.waitTicks(5);
		context.runOnClient(client -> {
			ItemStack own = client.player.getInventory().getItem(5);
			check(own.getHoverName().getString().equals("Bobber Rod") && own.has(DataComponents.LORE), "An owner should see the details");
			Invention known = InventionLibrary.CLIENT.findById(rodId);
			check(known.scriptFunctions.equals(Set.of("onUse")), "An owner's game should only know the click, not " + known.scriptFunctions);
			check(known.definition.entities.isEmpty(), "The bobber should still be hidden");
		});

		// Another player throws the bobber.
		server.runOnServer(minecraftServer -> {
			Invention invention = InventionLibrary.SERVER.findById(rodId);
			Behavior.forItem(invention, connection.getServerLevel(), secondPlayer.player(),
					secondPlayer.player().getMainHandItem(), EquipmentSlot.MAINHAND).run("onUse");
		});
		context.waitTicks(5);
		context.runOnClient(client -> {
			Invention known = InventionLibrary.CLIENT.findById(rodId);
			check(known.definition.entities.size() == 1, "The bobber should be known once it is in view");
			check(known.definition.entities.getFirst().gravity == 0, "How the bobber moves should stay on the server");
		});
		server.runOnServer(minecraftServer -> {
			minecraftServer.getPlayerList().remove(secondPlayer.player());
			connection.getServerPlayer().getInventory().setItem(5, ItemStack.EMPTY);
		});
		context.waitTicks(2);
	}

	private static void checkOnlyLook(ItemStack stack, String place) {
		boolean isInvention = stack.is(ModContent.ITEM) && stack.has(ModContent.INVENTION_ID);
		check(isInvention, "The rod should be visible " + place + ", not " + stack);
		boolean isHidden = !stack.has(DataComponents.ITEM_NAME) || stack.getHoverName().getString().equals("Unknown Invention");
		boolean hasStats = stack.has(DataComponents.MAX_DAMAGE) || stack.has(DataComponents.USE_COOLDOWN)
				|| !stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().isEmpty();
		check(isHidden && !hasStats, "The details should be hidden " + place + ", but are " + stack.getComponents());
	}

	static boolean isButtonVisible(ClientGameTestContext context) {
		return context.computeOnClient(client -> Screens.getWidgets(client.gui.screen()).stream()
				.anyMatch(widget -> widget.isVisible() && widget.getMessage().getString().startsWith("Invent")));
	}

	static boolean isButtonReady(ClientGameTestContext context) {
		return isButtonVisible(context) && context.computeOnClient(client -> Screens.getWidgets(client.gui.screen()).stream()
				.anyMatch(widget -> widget.active && widget.getMessage().getString().equals("Invent!")));
	}

	private static List<? extends InventedEntity> bobbers(TestServerConnection connection) {
		return InventedEntity.allIn(connection.getServerLevel());
	}

	/** Opens a crafting table and fills its grid, starting at the top left. */
	static void openGrid(TestServerContext server, TestServerConnection connection, Item... items) {
		server.runOnServer(minecraftServer -> {
			ServerPlayer player = connection.getServerPlayer();
			ContainerLevelAccess access = ContainerLevelAccess.create(player.level(), player.blockPosition());
			player.openMenu(new ExtendedMenuProvider<InventingCost>() {
				@Override
				public InventingCost getScreenOpeningData(ServerPlayer openingPlayer) {
					return InventionServer.cost();
				}

				@Override
				public Component getDisplayName() {
					return Component.literal("Inventing Table");
				}

				@Override
				public AbstractContainerMenu createMenu(int id, Inventory inventory, Player owner) {
					return new InventingMenu(id, inventory, InventionServer.cost(), access) {
						@Override
						public boolean stillValid(Player someone) {
							return true;
						}
					};
				}
			});
			InventingMenu menu = (InventingMenu) player.containerMenu;
			menu.paymentSlot().set(new ItemStack(Items.DIAMOND, DIAMONDS_IN_SLOT));
			player.setExperienceLevels(LEVELS);
		});
		fillGrid(server, connection, items);
	}

	private static int diamondsInSlot(TestServerContext server, TestServerConnection connection) {
		return server.computeOnServer(minecraftServer ->
				((InventingMenu) connection.getServerPlayer().containerMenu).paymentSlot().getItem().getCount());
	}

	private static int levels(TestServerContext server, TestServerConnection connection) {
		return server.computeOnServer(minecraftServer -> connection.getServerPlayer().experienceLevel);
	}

	private void checkPaid(TestServerContext server, TestServerConnection connection, int times, String moment) {
		int diamonds = diamondsInSlot(server, connection);
		int levels = levels(server, connection);
		boolean isRight = diamonds == DIAMONDS_IN_SLOT - times && levels == LEVELS - 5 * times;
		check(isRight, "Expected " + times + " payments " + moment + ", but there are " + diamonds + " diamonds and " + levels + " levels");
	}

	static void fillGrid(TestServerContext server, TestServerConnection connection, Item... items) {
		server.runOnServer(minecraftServer -> {
			AbstractCraftingMenu menu = (AbstractCraftingMenu) connection.getServerPlayer().containerMenu;
			for (int slot = 0; slot < menu.getInputGridSlots().size(); slot++) {
				Item item = slot < items.length ? items[slot] : NOTHING;
				menu.getInputGridSlots().get(slot).set(new ItemStack(item));
			}
		});
	}

	static void waitForResult(ClientGameTestContext context, String name) {
		context.waitFor(client -> {
			if (client.player.containerMenu instanceof AbstractCraftingMenu menu) {
				return menu.getResultSlot().getItem().getHoverName().getString().equals(name);
			}
			return false;
		}, SECONDS_20 * 2);
	}

	/** Takes the crafted item like a player would, and puts it in the player's hand. */
	private static void takeResult(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runOnServer(minecraftServer -> {
			ServerPlayer player = connection.getServerPlayer();
			AbstractCraftingMenu menu = (AbstractCraftingMenu) player.containerMenu;
			player.getInventory().clearContent();
			ItemStack result = menu.getResultSlot().getItem().copy();
			menu.quickMoveStack(player, menu.getResultSlot().index);
			check(menu.getInputGridSlots().stream().noneMatch(slot -> slot.hasItem()), "Crafting should use up the ingredients");
			boolean hasResult = player.getInventory().getNonEquipmentItems().stream()
					.anyMatch(stack -> ItemStack.isSameItemSameComponents(stack, result));
			check(hasResult, "Crafting should give the invention");
			player.getInventory().clearContent();
			player.setItemInHand(InteractionHand.MAIN_HAND, result);
			player.closeContainer();
		});
		context.waitTicks(10);
	}

	static void check(boolean isTrue, String problem) {
		if (!isTrue) {
			throw new AssertionError(problem);
		}
	}
}
