package inventionmod.test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.stream.Stream;
import java.util.concurrent.CopyOnWriteArrayList;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;

import inventionmod.ModContent;
import inventionmod.entity.InventedEntity;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.item.InventionStacks;
import inventionmod.table.InventingCost;
import inventionmod.table.InventingMenu;
import inventionmod.workshop.InventionServer;
import inventionmod.client.InventingScreen;

/** Plays through inventing three things in the real game. It needs workshop/demoWorkshop.py to be running. */
public class InventingTest implements FabricClientGameTest {
	private static final Item NOTHING = Items.AIR;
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
				.POST(HttpRequest.BodyPublishers.ofString("{\"recipe\": [[\"" + item + "\"]]}")).build();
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
			boolean isSecret = message.contains("invented") || message.contains("InventionInfo");
			check(!isSecret, "The second player should not have been told: " + message);
		}
		boolean knowsRecipe = context.computeOnClient(client -> InventionLibrary.CLIENT.all().stream()
				.anyMatch(invention -> !invention.recipeKey.isEmpty() || !invention.recipeFingerprint.isEmpty()));
		check(!knowsRecipe, "A player's game should not know recipes");
	}

	/** After joining again, a game knows what the player holds, and learns about other things when they appear. */
	private void testOnlySeenInventionsAreKnown(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		context.waitTicks(20);
		check(InventionLibrary.SERVER.all().size() >= 3, "The server should know every invention");
		List<String> names = knownNames(context);
		check(!names.contains("Bobber Rod"), "The game should not know about the rod before it is seen, but knows " + names);

		server.runOnServer(minecraftServer -> {
			Invention rod = InventionLibrary.SERVER.all().stream()
					.filter(invention -> invention.definition.name.equals("Bobber Rod")).findFirst().orElseThrow();
			ServerPlayer player = connection.getServerPlayer();
			ItemEntity item = new ItemEntity(player.level(), player.getX(), player.getY() + 1, player.getZ() + 2, InventionStacks.create(rod, 1));
			item.setNeverPickUp();
			player.level().addFreshEntity(item);
		});
		context.getInput().lookAt(0, 25);
		context.waitTicks(20);
		names = knownNames(context);
		check(names.contains("Bobber Rod"), "The game should know the rod once it is in view, but knows " + names);
		context.takeScreenshot("invention_seen_for_the_first_time");
	}

	private static List<String> knownNames(ClientGameTestContext context) {
		return context.computeOnClient(client -> InventionLibrary.CLIENT.all().stream()
				.map(invention -> invention.definition.name).toList());
	}

	private static boolean isButtonVisible(ClientGameTestContext context) {
		return context.computeOnClient(client -> Screens.getWidgets(client.gui.screen()).stream()
				.anyMatch(widget -> widget.isVisible() && widget.getMessage().getString().startsWith("Invent")));
	}

	private static boolean isButtonReady(ClientGameTestContext context) {
		return isButtonVisible(context) && context.computeOnClient(client -> Screens.getWidgets(client.gui.screen()).stream()
				.anyMatch(widget -> widget.active && widget.getMessage().getString().equals("Invent!")));
	}

	private static List<? extends InventedEntity> bobbers(TestServerConnection connection) {
		return InventedEntity.allIn(connection.getServerLevel());
	}

	/** Opens a crafting table and fills its grid, starting at the top left. */
	private static void openGrid(TestServerContext server, TestServerConnection connection, Item... items) {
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

	private static void fillGrid(TestServerContext server, TestServerConnection connection, Item... items) {
		server.runOnServer(minecraftServer -> {
			AbstractCraftingMenu menu = (AbstractCraftingMenu) connection.getServerPlayer().containerMenu;
			for (int slot = 0; slot < menu.getInputGridSlots().size(); slot++) {
				Item item = slot < items.length ? items[slot] : NOTHING;
				menu.getInputGridSlots().get(slot).set(new ItemStack(item));
			}
		});
	}

	private static void waitForResult(ClientGameTestContext context, String name) {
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

	private static void check(boolean isTrue, String problem) {
		if (!isTrue) {
			throw new AssertionError(problem);
		}
	}
}
