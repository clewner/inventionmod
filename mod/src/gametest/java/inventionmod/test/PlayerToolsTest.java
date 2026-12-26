package inventionmod.test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import inventionmod.ModContent;
import inventionmod.client.InventionWindowScreen;
import inventionmod.client.ScreenEffectDisplay;
import inventionmod.client.WorldVisuals;
import inventionmod.entity.InventedEntity;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.item.InventionStacks;
import inventionmod.player.KeyNames;
import inventionmod.window.InventionWindowMenu;
import inventionmod.window.WindowPackets.ButtonPress;

/** Drives the demo cart and uses the windows, extra keys and pictures. It needs workshop/demoWorkshop.py to be running. */
public class PlayerToolsTest implements FabricClientGameTest {
	private static final int SECONDS_40 = 800;

	@Override
	public void runTest(ClientGameTestContext context) {
		invent("minecraft:saddle");
		invent("minecraft:copper_ingot");
		invent("minecraft:lever");
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			TestServerConnection connection = game.getConnection();
			connection.waitForChunksRender();
			server.runCommand("time set noon");
			server.runCommand("gamerule minecraft:spawn_mobs false");
			server.runCommand("gamemode survival @a");
			server.runCommand("kill @e[type=!player]");
			server.waitFor(minecraftServer -> find("Saddle Cart") != null && find("Gadget Pack") != null
					&& find("Switchboard") != null, SECONDS_40);
			testDriving(context, server, connection);
			testTrunk(context, server, connection);
			testOtherKinds(context, server, connection);
			testPickingUp(context, server, connection);
			testWindow(context, server, connection);
			testKeysAndPictures(context, server, connection);
			testCodeWindow(context, server, connection);
		}
	}

	private void testDriving(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		hold(server, connection, "Saddle Cart");
		look(context, 0, 60);
		context.waitTicks(3);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		check(server.computeOnServer(minecraftServer -> findCart(connection) != null), "The cart should be there");
		check(server.computeOnServer(minecraftServer -> connection.getServerPlayer().getMainHandItem().isEmpty()),
				"The item should be used up");
		context.takeScreenshot("cart_placed");

		clickCart(context, server, connection);
		check(context.computeOnClient(client -> client.player.getVehicle() instanceof InventedEntity), "The player should sit on the cart");
		SecondPlayer secondPlayer = server.computeOnServer(SecondPlayer::join);
		boolean sitsToo = server.computeOnServer(minecraftServer -> {
			ServerPlayer player = secondPlayer.player();
			player.snapTo(connection.getServerPlayer().position());
			return player.startRiding(findCart(connection));
		});
		check(sitsToo, "The second seat should be free for the second player");
		check(!server.computeOnServer(minecraftServer -> {
			Entity pig = EntityTypes.PIG.create(connection.getServerLevel(), EntitySpawnReason.COMMAND);
			return pig.startRiding(findCart(connection));
		}), "There should be no third seat");

		Vec3 start = context.computeOnClient(client -> client.player.getVehicle().position());
		context.getInput().holdKey(options -> options.keyUp);
		context.waitTicks(40);
		context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
		context.waitTicks(3);
		context.takeScreenshot("cart_driving");
		double speed = context.computeOnClient(client -> client.player.getVehicle().getDeltaMovement().horizontalDistance() * 20);
		check(Math.abs(speed - 12) < 0.5, "The cart should drive 12 blocks per second, but drives " + speed);
		float oldTurn = context.computeOnClient(client -> client.player.getYRot());
		context.getInput().holdKeyFor(options -> options.keyRight, 15);
		float turn = context.computeOnClient(client -> client.player.getYRot()) - oldTurn;
		check(turn > 60 && turn < 120, "The driver should turn along with the cart, but turned " + turn);
		context.getInput().releaseKey(options -> options.keyUp);
		context.waitTicks(60);

		Vec3 clientEnd = context.computeOnClient(client -> client.player.getVehicle().position());
		Vec3 serverEnd = server.computeOnServer(minecraftServer -> findCart(connection).position());
		check(clientEnd.distanceTo(start) > 20, "The cart should have moved far, but only moved " + clientEnd.distanceTo(start));
		check(clientEnd.distanceTo(serverEnd) < 0.2, "Both sides should agree, but have " + clientEnd + " and " + serverEnd);
		check(server.computeOnServer(minecraftServer -> secondPlayer.player().distanceTo(findCart(connection)) < 2),
				"The second player should have come along");
		double noticedSpeed = server.computeOnServer(minecraftServer -> findCart(connection).read().getDoubleOr("lastSpeed", -1));
		check(noticedSpeed == 0, "The script should know that the cart stands still, but it says " + noticedSpeed);

		context.getInput().pressKey(key(1));
		context.waitTicks(5);
		check(server.computeOnServer(minecraftServer -> findCart(connection).read().getDoubleOr("honks", 0)) == 1,
				"The horn should have sounded once");
		context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		context.waitTicks(3);
		context.takeScreenshot("cart_horn");
		server.runOnServer(minecraftServer -> {
			InventedEntity cart = findCart(connection);
			cart.setDeltaMovement(0, 0.8, 0);
			cart.syncVelocity = true;
		});
		context.waitTicks(4);
		double height = context.computeOnClient(client -> client.player.getVehicle().getY()) - clientEnd.y;
		check(height > 1, "A push from an invention should throw the cart up, but it only rose " + height);
		context.waitTicks(40);
		server.runOnServer(minecraftServer -> secondPlayer.player().stopRiding());
		context.getInput().holdKeyFor(options -> options.keyShift, 5);
		context.waitTicks(5);
		check(context.computeOnClient(client -> client.player.getVehicle() == null), "Sneaking should get off");
	}

	private void testTrunk(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runOnServer(minecraftServer ->
				connection.getServerPlayer().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COAL, 5)));
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(3);
		clickCart(context, server, connection);
		context.getInput().releaseKey(options -> options.keyShift);
		context.waitForScreen(InventionWindowScreen.class);
		context.waitTicks(3);
		// Shift and click moves the coal from the hotbar into the trunk.
		int hotbarSlot = 9 + 27 + server.computeOnServer(minecraftServer -> connection.getServerPlayer().getInventory().getSelectedSlot());
		clickSlot(context, hotbarSlot, 0, ContainerInput.QUICK_MOVE);
		context.waitTicks(5);
		pressButton(context, "Burn a coal");
		context.takeScreenshot("cart_trunk");
		check(server.computeOnServer(minecraftServer -> findCart(connection).storage().getItem(0).getCount()) == 4,
				"One of the five coals should be burned");
		check(context.computeOnClient(client -> ((InventionWindowMenu) client.player.containerMenu).content().elements.getFirst().text)
				.equals("Coal: 4"), "The open window should change");
		check(server.computeOnServer(minecraftServer -> findCart(connection).drivePower()) == 2, "Coal should make the cart faster");
		context.setScreen(() -> null);
		context.waitTicks(3);
	}

	/** The cart as a flying carpet, and then as a boat. */
	private void testOtherKinds(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runOnServer(minecraftServer -> findCart(connection).setDrivePower(1));
		changeCart(context, server, "air", true);
		clickCart(context, server, connection);
		double ground = context.computeOnClient(client -> client.player.getVehicle().getY());
		context.getInput().holdKeyFor(options -> options.keyJump, 30);
		look(context, 90, 0);
		context.getInput().holdKeyFor(options -> options.keyUp, 60);
		context.waitTicks(100);
		double height = context.computeOnClient(client -> client.player.getVehicle().getY()) - ground;
		check(height > 6 && height < 12, "The carpet should hover about 8 blocks up, but is at " + height);
		float turn = context.computeOnClient(client -> client.player.getVehicle().getYRot());
		check(Math.abs(turn - 90) < 1, "The carpet should turn to where the driver looks, but turned to " + turn);
		check(context.computeOnClient(client -> client.player.getVehicle() != null), "Nobody should be thrown out in the air");
		context.takeScreenshot("carpet_flying");
		context.getInput().holdKeyFor(options -> options.keySprint, 60);
		context.waitTicks(20);
		float health = server.computeOnServer(minecraftServer -> connection.getServerPlayer().getHealth());
		check(health == 20, "Landing should not hurt, but the health is " + health);

		server.runCommand("execute at @p run fill ~-8 ~-4 ~-8 ~8 ~-1 ~8 minecraft:water");
		changeCart(context, server, "water", false);
		context.waitTicks(60);
		Vec3 start = context.computeOnClient(client -> client.player.getVehicle().position());
		check(context.computeOnClient(client -> client.player.getVehicle().isInWater() && !client.player.isUnderWater()),
				"The boat should float");
		context.getInput().holdKeyFor(options -> options.keyUp, 20);
		context.takeScreenshot("cart_as_boat");
		double way = context.computeOnClient(client -> client.player.getVehicle().position()).subtract(start).horizontalDistance();
		check(way > 3, "The boat should move, but only moved " + way);
		context.waitTicks(40);
		context.getInput().holdKeyFor(options -> options.keyShift, 5);
		server.runCommand("execute at @p run fill ~-12 ~-6 ~-12 ~12 ~-1 ~12 minecraft:stone");
		server.runOnServer(minecraftServer -> {
			ServerPlayer player = connection.getServerPlayer();
			player.teleportTo(player.getX(), player.getY() + 1, player.getZ());
			findCart(connection).snapTo(player.position().add(1.5, 0, 0));
		});
		changeCart(context, server, "ground", false);
		context.waitTicks(20);
	}

	private static void changeCart(ClientGameTestContext context, TestServerContext server, String kind, boolean steersWithView) {
		String cartId = server.computeOnServer(minecraftServer -> find("Saddle Cart").id);
		server.runOnServer(minecraftServer -> change(InventionLibrary.SERVER.findById(cartId), kind, steersWithView));
		context.runOnClient(client -> change(InventionLibrary.CLIENT.findById(cartId), kind, steersWithView));
	}

	private static void change(Invention invention, String kind, boolean steersWithView) {
		Invention.EntityDefinition cart = invention.findEntity("cart");
		cart.drive.kind = kind;
		cart.drive.steersWithView = steersWithView;
		cart.floatsOnWater = kind.equals("water");
	}

	private void testPickingUp(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		aimAtCart(context, server, connection);
		context.getInput().pressKey(options -> options.keyAttack);
		context.waitTicks(10);
		check(server.computeOnServer(minecraftServer -> findCart(connection) == null), "A hit should pick up the cart");
		int coalCount = server.computeOnServer(minecraftServer -> {
			ServerPlayer player = connection.getServerPlayer();
			AABB area = player.getBoundingBox().inflate(6);
			int onGround = connection.getServerLevel().getEntitiesOfClass(ItemEntity.class, area).stream()
					.mapToInt(item -> item.getItem().is(Items.COAL) ? item.getItem().getCount() : 0).sum();
			return onGround + player.getInventory().countItem(Items.COAL);
		});
		check(coalCount == 4, "The coal in the trunk should drop, but there is " + coalCount);
		check(server.computeOnServer(minecraftServer -> connection.getServerPlayer().getInventory()
				.contains(stack -> find("Saddle Cart").id.equals(stack.get(ModContent.INVENTION_ID)))), "The item should be back");
	}

	private void testWindow(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		hold(server, connection, "Gadget Pack");
		server.runOnServer(minecraftServer -> connection.getServerPlayer().getInventory().setItem(9, new ItemStack(Items.APPLE, 7)));
		look(context, 0, -60);
		context.waitTicks(3);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(InventionWindowScreen.class);
		context.waitTicks(3);
		clickSlot(context, 18, 0, ContainerInput.QUICK_MOVE);
		clickOn(context, findWidget(context, EditBox.class, null));
		// The letter e closes other windows, but not while someone types.
		context.getInput().pressKey(options -> options.keyInventory);
		context.getInput().typeChars("Eve");
		context.waitTicks(3);
		pressButton(context, "Greet");
		context.takeScreenshot("pack_window");
		String status = context.computeOnClient(client ->
				((InventionWindowMenu) client.player.containerMenu).content().elements.getFirst().elements.get(2).text);
		check(status.equals("Hello Eve, 7 apples"), "The window should greet, but says " + status);
		check(context.computeOnClient(client -> client.gui.screen().children().stream()
				.anyMatch(child -> child instanceof EditBox input && input.getValue().equals("Eve"))), "The typed text should stay");

		// A changed game can ask for anything. The pack itself must stay outside the pack, and only real buttons count.
		int hotbarSlot = server.computeOnServer(minecraftServer -> connection.getServerPlayer().getInventory().getSelectedSlot());
		clickSlot(context, 3, hotbarSlot, ContainerInput.SWAP);
		clickSlot(context, 18 + 27 + hotbarSlot, 0, ContainerInput.QUICK_MOVE);
		clickSlot(context, 18 + 27 + hotbarSlot, 0, ContainerInput.PICKUP);
		clickSlot(context, 18 + 27 + hotbarSlot, 1, ContainerInput.THROW);
		context.runOnClient(client -> {
			int containerId = client.player.containerMenu.containerId;
			ClientPlayNetworking.send(new ButtonPress(containerId, "never", Map.of()));
			ClientPlayNetworking.send(new ButtonPress(containerId + 1, "greet", Map.of()));
			ClientPlayNetworking.send(new ButtonPress(containerId, "somethingElse", Map.of("name", "x")));
		});
		context.waitTicks(5);
		check(server.computeOnServer(minecraftServer -> {
			ItemStack pack = connection.getServerPlayer().getMainHandItem();
			return isHolding(connection, "Gadget Pack") && pack.has(DataComponents.CONTAINER)
					&& pack.get(ModContent.INVENTION_DATA).getStringOr("lastButton", "").equals("greet");
		}), "The pack should still be in the hand, with only the greeting pressed");

		// The pack goes away while its window is open.
		server.runOnServer(minecraftServer -> {
			ServerPlayer player = connection.getServerPlayer();
			ItemStack pack = player.getMainHandItem();
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			player.getInventory().setItem(20, pack);
		});
		context.waitTicks(5);
		check(context.computeOnClient(client -> client.gui.screen() == null), "The window should close without the pack");
		server.runOnServer(minecraftServer -> {
			ServerPlayer player = connection.getServerPlayer();
			ItemStack pack = player.getInventory().getItem(20).copy();
			player.getInventory().setItem(20, ItemStack.EMPTY);
			player.setItemInHand(InteractionHand.MAIN_HAND, pack);
		});
		context.waitTicks(3);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(InventionWindowScreen.class);
		context.waitTicks(5);
		check(context.computeOnClient(client -> client.player.containerMenu.getSlot(0).getItem().getCount()) == 7,
				"The apples should still be in the pack");
		context.setScreen(() -> null);
		context.waitTicks(3);
	}

	private void testKeysAndPictures(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		SecondPlayer secondPlayer = server.computeOnServer(SecondPlayer::join);
		server.runOnServer(minecraftServer -> {
			ServerLevel level = connection.getServerLevel();
			ServerPlayer player = connection.getServerPlayer();
			secondPlayer.player().snapTo(player.position().add(3, 0, 0));
			Entity cow = EntityTypes.COW.spawn(level, player.blockPosition().offset(0, 0, 9), EntitySpawnReason.COMMAND);
			cow.addTag("behind_wall");
			for (int x = -3; x <= 3; x++) {
				for (int y = 0; y < 4; y++) {
					level.setBlockAndUpdate(player.blockPosition().offset(x, y, 6), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
				}
			}
		});
		look(context, 0, 0);
		context.waitTicks(10);
		context.getInput().pressKey(key(3));
		context.waitTicks(10);
		context.takeScreenshot("pack_radar_and_laser");
		check(context.computeOnClient(client -> WorldVisuals.beamCount()) == 1, "There should be one beam");
		check(context.computeOnClient(client -> {
			for (Entity entity : client.level.entitiesForRendering()) {
				if (entity.getType() == EntityTypes.COW && WorldVisuals.outlineColor(entity) == 0xFFFF4040) {
					return client.shouldEntityAppearGlowing(entity);
				}
			}
			return false;
		}), "The cow should have a red outline");
		check(!server.computeOnServer(minecraftServer -> connection.getServerLevel()
				.getEntities(EntityTypes.COW, cow -> cow.isCurrentlyGlowing()).size() > 0), "Only this player should see the outline");
		List<String> messages = server.computeOnServer(minecraftServer -> secondPlayer.listMessages());
		check(messages.stream().anyMatch(message -> message.contains("Beam[")), "The second player should see the beam");
		check(messages.stream().noneMatch(message -> message.contains("Outline[")), "The second player should not see the outline");

		context.getInput().pressKey(key(2));
		context.waitTicks(15);
		context.takeScreenshot("pack_night_eye");
		check(context.computeOnClient(client -> ScreenEffectDisplay.filter() != null), "The filter should be on");
		check(context.computeOnClient(client -> client.gameRenderer.getAppliedPostEffects().contains(ScreenEffectDisplay.filter())),
				"Minecraft should really use the filter");
		for (String filter : inventionmod.screen.ScreenEffectKind.FILTERS) {
			server.runOnServer(minecraftServer -> inventionmod.screen.ScreenEffects.show(connection.getServerPlayer(),
					connection.getServerPlayer(), new inventionmod.screen.ScreenEffect(inventionmod.screen.ScreenEffectKind.FILTER,
							find("Gadget Pack").id, filter, 0, 1, 200)));
			context.waitTicks(15);
			check(context.computeOnClient(client -> client.gameRenderer.getAppliedPostEffects().stream()
					.anyMatch(effect -> effect.getPath().equals(filter))), "The filter " + filter + " should work");
			context.takeScreenshot("filter_" + filter);
		}

		context.getInput().pressKey(options -> options.keyHotbarSlots[5]);
		context.waitTicks(20);
		check(context.computeOnClient(client -> ScreenEffectDisplay.filter() == null), "The filter should end without the pack");
		check(context.computeOnClient(client -> {
			for (Entity entity : client.level.entitiesForRendering()) {
				if (WorldVisuals.outlineColor(entity) != 0) {
					return false;
				}
			}
			return true;
		}), "The outlines should end without the pack");
		context.getInput().pressKey(options -> options.keyHotbarSlots[0]);
	}

	private void testCodeWindow(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		context.waitTicks(3);
		hold(server, connection, "Switchboard");
		look(context, 180, -30);
		context.waitTicks(200);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(InventionWindowScreen.class);
		context.waitTicks(3);
		pressButton(context, "Press");
		pressButton(context, "Press");
		context.takeScreenshot("switchboard");
		String text = context.computeOnClient(client ->
				((InventionWindowMenu) client.player.containerMenu).content().elements.getFirst().text).strip();
		check(text.equals("Presses: 2"), "The code should count the presses, but says " + text);
	}

	private static void invent(String ingredient) {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:8787/inventions"))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString("{\"recipe\": [[\"" + ingredient + "\", \"minecraft:stick\"]]}")).build();
		HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString()).join();
	}

	private static Invention find(String name) {
		return InventionLibrary.SERVER.all().stream()
				.filter(invention -> invention.definition.name.equals(name)).findFirst().orElse(null);
	}

	private static void hold(TestServerContext server, TestServerConnection connection, String name) {
		server.runOnServer(minecraftServer -> connection.getServerPlayer()
				.setItemInHand(InteractionHand.MAIN_HAND, InventionStacks.create(find(name), 1)));
	}

	private static boolean isHolding(TestServerConnection connection, String name) {
		return find(name).id.equals(connection.getServerPlayer().getMainHandItem().get(ModContent.INVENTION_ID));
	}

	private static InventedEntity findCart(TestServerConnection connection) {
		return InventedEntity.allIn(connection.getServerLevel()).stream().findFirst().orElse(null);
	}

	private static void look(ClientGameTestContext context, float yaw, float pitch) {
		context.runOnClient(client -> {
			client.player.setYRot(yaw);
			client.player.setXRot(pitch);
		});
	}

	private static void aimAtCart(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		Vec3 target = server.computeOnServer(minecraftServer -> findCart(connection).getBoundingBox().getCenter());
		context.runOnClient(client -> client.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target));
		context.waitTicks(3);
	}

	private static void clickCart(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		aimAtCart(context, server, connection);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
	}

	private static net.minecraft.client.KeyMapping key(int number) {
		return net.minecraft.client.KeyMapping.get(KeyNames.settingName(number));
	}

	private static void clickSlot(ClientGameTestContext context, int slot, int button, ContainerInput input) {
		context.runOnClient(client ->
				client.gameMode.handleContainerInput(client.player.containerMenu.containerId, slot, button, input, client.player));
		context.waitTicks(2);
	}

	private static void pressButton(ClientGameTestContext context, String text) {
		clickOn(context, findWidget(context, Button.class, text));
		context.waitTicks(5);
	}

	/** The middle of a button or input, in pixels of the window. */
	private static double[] findWidget(ClientGameTestContext context, Class<?> type, String text) {
		return context.computeOnClient(client -> {
			for (GuiEventListener child : client.gui.screen().children()) {
				if (type.isInstance(child) && child instanceof net.minecraft.client.gui.components.AbstractWidget widget
						&& (text == null || widget.getMessage().getString().equals(text))) {
					double scale = Minecraft.getInstance().getWindow().getGuiScale();
					return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
				}
			}
			throw new AssertionError("There is no " + text);
		});
	}

	private static void clickOn(ClientGameTestContext context, double[] place) {
		context.getInput().setCursorPos(place[0], place[1]);
		context.waitTick();
		context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void check(boolean isTrue, String problem) {
		if (!isTrue) {
			throw new AssertionError(problem);
		}
	}
}
