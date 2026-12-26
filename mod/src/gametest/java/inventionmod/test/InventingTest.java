package inventionmod.test;

import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;

import inventionmod.ModContent;
import inventionmod.entity.InventedEntity;

/** Plays through inventing three things in the real game. It needs workshop/demoWorkshop.py to be running. */
public class InventingTest implements FabricClientGameTest {
	private static final Item NOTHING = Items.AIR;
	private static final int SECONDS_20 = 400;

	@Override
	public void runTest(ClientGameTestContext context) {
		TestWorldSave savedWorld;
		try (TestSingleplayerContext game = context.worldBuilder()
				.adjustSettings(settings -> settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL)).create()) {
			savedWorld = game.getWorldSave();
			game.getConnection().waitForChunksRender();
			game.getServer().runCommand("time set noon");
			game.getServer().runCommand("gamerule minecraft:spawn_mobs false");
			game.getServer().runCommand("kill @e[type=!player]");

			testNormalRecipeHasNoButton(context, game.getServer(), game.getConnection());
			testSeveralAtOnce(context, game.getServer(), game.getConnection());
			testPaddle(context, game.getServer(), game.getConnection());
			testRod(context, game.getServer(), game.getConnection());
			testCrate(context, game.getServer(), game.getConnection());
		}

		// Leave the world while something is being invented.
		try (TestSingleplayerContext game = savedWorld.open()) {
			game.getConnection().waitForChunksRender();
			openGrid(game.getServer(), game.getConnection(), Items.COBBLESTONE, NOTHING, Items.STICK);
			context.waitForScreen(CraftingScreen.class);
			context.waitTicks(10);
			context.clickScreenButton("inventionmod.button.invent");
			context.waitTicks(2);
			check(!isButtonReady(context), "The recipe should be busy when the player leaves");
			fillGrid(game.getServer(), game.getConnection(), NOTHING);
			context.setScreen(() -> null);
			context.waitTicks(2);
		}

		try (TestSingleplayerContext game = savedWorld.open()) {
			game.getConnection().waitForChunksRender();
			openGrid(game.getServer(), game.getConnection(), Items.COBBLESTONE, NOTHING, NOTHING, Items.STICK);
			context.waitForScreen(CraftingScreen.class);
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
		context.waitForScreen(CraftingScreen.class);
		context.waitTicks(20);
		check(!isButtonVisible(context), "A normal recipe must not show the button");
		context.setScreen(() -> null);
		context.waitTicks(5);
	}

	/** The paddle, rod and crate each take the workshop a while, so all of them overlap here. */
	private void testSeveralAtOnce(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		openGrid(server, connection, Items.COBBLESTONE, Items.STICK, Items.COBBLESTONE);
		context.waitForScreen(CraftingScreen.class);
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
		fillGrid(server, connection, NOTHING, NOTHING, NOTHING, NOTHING);
		context.setScreen(() -> null);
		context.waitTicks(5);
	}

	private void testPaddle(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		openGrid(server, connection, Items.OAK_PLANKS, NOTHING, Items.STICK, Items.OAK_PLANKS, Items.BIRCH_PLANKS);
		context.waitForScreen(CraftingScreen.class);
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
		context.waitForScreen(CraftingScreen.class);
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
		context.waitForScreen(CraftingScreen.class);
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
			player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new CraftingMenu(id, inventory, access) {
				@Override
				public boolean stillValid(net.minecraft.world.entity.player.Player someone) {
					return true;
				}
			}, Component.literal("Crafting")));
		});
		fillGrid(server, connection, items);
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
