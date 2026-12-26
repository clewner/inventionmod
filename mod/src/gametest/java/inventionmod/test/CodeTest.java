package inventionmod.test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

import inventionmod.behavior.Behavior;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.item.InventionStacks;

/** Runs the code of the demo totem in the real game. It needs workshop/demoWorkshop.py to be running. */
public class CodeTest implements FabricClientGameTest {
	private static final int SECONDS_60 = 1200;
	private final List<String> chatMessages = new CopyOnWriteArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		ClientReceiveMessageEvents.GAME.register((message, isOverlay) -> chatMessages.add(message.getString()));
		invent("minecraft:clock");
		invent("minecraft:gravel");
		TestWorldSave savedWorld;
		Path markFile;
		try (TestSingleplayerContext game = context.worldBuilder()
				.adjustSettings(settings -> settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL)).create()) {
			savedWorld = game.getWorldSave();
			TestServerContext server = game.getServer();
			game.getConnection().waitForChunksRender();
			server.runCommand("gamerule minecraft:spawn_mobs false");
			server.runCommand("kill @e[type=!player]");
			server.waitFor(minecraftServer -> find("Blast Totem") != null && find("Loop Stone") != null, SECONDS_60);
			markFile = server.computeOnServer(minecraftServer ->
					minecraftServer.getWorldPath(LevelResource.ROOT).resolve("inventionmod-code-is-running"));

			check(!isTotemRunning(context, server, game.getConnection()), "The code must not run before anyone has the item");
			hold(server, game.getConnection(), "Blast Totem");
			server.waitFor(minecraftServer -> hasExtraHealth(game.getConnection()), SECONDS_60);
			check(countBackups() == 1, "There should be a backup from before the code ran, but there are " + countBackups());
			check(Files.exists(markFile), "The world should be marked while code runs");
			testHooks(context, server, game.getConnection());
			check(chatMessages.stream().noneMatch(message -> message.contains("does not run its code")), "The code had a problem");
			testOnlyServer(context);
			testSwitch(context, server, game.getConnection());
			testEndlessCode(context, server, game.getConnection());
			hold(server, game.getConnection(), "Blast Totem");
			context.waitTicks(5);
		}
		check(!Files.exists(markFile), "The mark should be gone after closing the world");

		// As if the computer lost its power while code was running.
		write(markFile);
		try (TestSingleplayerContext game = savedWorld.open()) {
			game.getConnection().waitForChunksRender();
			context.waitTicks(20);
			check(!hasExtraHealth(context, game), "After a crash, the code should stay off");
			check(chatMessages.stream().anyMatch(message -> message.startsWith("This world did not close normally")),
					"The player should hear why the code is off");
			runAsPlayer(context, "inventions code on");
			check(hasExtraHealth(context, game), "The command should switch the code on again");
			testMemory(context, game.getServer(), game.getConnection());
			testRemoving(context, game);
		}
	}

	private void testHooks(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		// @After on a method without a result.
		boolean isArrowGone = shootArrow(context, server, connection);
		check(isArrowGone, "The arrow should have exploded");

		// @Before that cancels, and @Before that changes an argument.
		float health = server.computeOnServer(minecraftServer -> {
			ServerPlayer player = connection.getServerPlayer();
			player.setHealth(20);
			player.causeFallDamage(12, 1, player.damageSources().fall());
			return player.getHealth();
		});
		check(health == 20, "The fall should not hurt, but the health is " + health);
		float damage = hurtCow(server, connection);
		check(damage == 6, "3 damage should become 6, not " + damage);
	}

	private void testOnlyServer(ClientGameTestContext context) {
		float health = context.computeOnClient(client -> client.player.getMaxHealth());
		boolean hasNoCode = InventionLibrary.CLIENT.all().stream().allMatch(invention -> !invention.hasCode()
				&& invention.definition.name.isEmpty() && invention.recipeKey.isEmpty());
		check(hasNoCode, "The code, name and recipe must stay on the server");
		check(health == 20, "The player's own game must not run the hook, but the highest health is " + health);
	}

	private void testSwitch(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		runAsPlayer(context, "inventions code off Blast Totem");
		check(!isTotemRunning(context, server, connection), "The code should be off for this invention");
		check(hurtCow(server, connection) == 3, "Without the hook, damage should be normal again");
		check(!shootArrow(context, server, connection), "Without the hook, arrows should stay");
		runAsPlayer(context, "inventions code on Blast Totem");
		check(isTotemRunning(context, server, connection), "The code should be on for this invention");
		runAsPlayer(context, "inventions code off");
		check(!isTotemRunning(context, server, connection), "The code should be off for all inventions");
		runAsPlayer(context, "inventions code on");
		check(isTotemRunning(context, server, connection), "The code should be on for all inventions");
		runAsPlayer(context, "inventions list");
		check(chatMessages.contains("Blast Totem (runs its own code)"), "The list should show the totem");
	}

	private void testEndlessCode(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		hold(server, connection, "Loop Stone");
		context.waitTicks(10);
		long startTime = System.currentTimeMillis();
		server.runOnServer(minecraftServer -> use(connection));
		long firstTime = System.currentTimeMillis() - startTime;
		check(firstTime > 1_000 && firstTime < 6_000, "Endless code should be stopped after 2 seconds, not " + firstTime);
		context.waitTicks(5);
		startTime = System.currentTimeMillis();
		server.runOnServer(minecraftServer -> use(connection));
		long secondTime = System.currentTimeMillis() - startTime;
		check(secondTime < 1_000, "Endless code should not run a second time, but that took " + secondTime);
	}

	/** What the code wrote down survives closing the world. */
	private void testMemory(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runOnServer(minecraftServer -> use(connection));
		int levels = server.computeOnServer(minecraftServer -> connection.getServerPlayer().experienceLevel);
		check(levels == 41, "The totem should remember 1 explosion, but gave " + levels + " levels");
	}

	private void testRemoving(ClientGameTestContext context, TestSingleplayerContext game) {
		runAsPlayer(context, "inventions remove Blast Totem");
		check(!hasExtraHealth(context, game), "A removed invention should not do anything");
		check(find("Blast Totem") == null, "A removed invention should be unknown");
		runAsPlayer(context, "inventions restore Blast Totem");
		context.waitTicks(40);
		check(find("Blast Totem") != null, "A restored invention should be known");
		game.getServer().waitFor(minecraftServer -> hasExtraHealth(game.getConnection()), SECONDS_60);
	}

	private boolean isTotemRunning(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		context.waitTicks(3);
		return server.computeOnServer(minecraftServer -> hasExtraHealth(connection));
	}

	private boolean hasExtraHealth(ClientGameTestContext context, TestSingleplayerContext game) {
		return isTotemRunning(context, game.getServer(), game.getConnection());
	}

	private static boolean hasExtraHealth(TestServerConnection connection) {
		return connection.getServerPlayer().getMaxHealth() == 22;
	}

	/** Returns whether the arrow is gone after it hit the ground. */
	private static boolean shootArrow(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runOnServer(minecraftServer -> {
			ServerPlayer player = connection.getServerPlayer();
			ServerLevel level = connection.getServerLevel();
			Arrow arrow = new Arrow(level, player, new ItemStack(Items.ARROW), null);
			arrow.setPos(player.position().add(6, 3, 0));
			arrow.setDeltaMovement(0, -1, 0);
			level.addFreshEntity(arrow);
		});
		context.waitTicks(20);
		return server.computeOnServer(minecraftServer -> {
			List<AbstractArrow> arrows = connection.getServerLevel().getEntitiesOfClass(AbstractArrow.class,
					new AABB(connection.getServerPlayer().blockPosition()).inflate(20));
			arrows.forEach(AbstractArrow::discard);
			return arrows.isEmpty();
		});
	}

	private static float hurtCow(TestServerContext server, TestServerConnection connection) {
		return server.computeOnServer(minecraftServer -> {
			ServerPlayer player = connection.getServerPlayer();
			Cow cow = new Cow(EntityTypes.COW, player.level());
			cow.snapTo(player.position());
			player.level().addFreshEntity(cow);
			float oldHealth = cow.getHealth();
			cow.hurtServer(player.level(), player.damageSources().playerAttack(player), 3);
			float damage = oldHealth - cow.getHealth();
			cow.discard();
			return damage;
		});
	}

	private static void use(TestServerConnection connection) {
		ServerPlayer player = connection.getServerPlayer();
		ItemStack stack = player.getMainHandItem();
		Invention invention = InventionLibrary.SERVER.findByItem(stack);
		Behavior.forItem(invention, player.level(), player, stack, EquipmentSlot.MAINHAND).run("onUse");
	}

	private static void hold(TestServerContext server, TestServerConnection connection, String name) {
		server.runOnServer(minecraftServer ->
				connection.getServerPlayer().setItemInHand(InteractionHand.MAIN_HAND, InventionStacks.create(find(name), 1)));
	}

	private static void runAsPlayer(ClientGameTestContext context, String command) {
		context.runOnClient(client -> client.player.connection.sendCommand(command));
		context.waitTicks(10);
	}

	private static Invention find(String name) {
		return InventionLibrary.SERVER.all().stream()
				.filter(invention -> invention.definition.name.equals(name)).findFirst().orElse(null);
	}

	private static long countBackups() {
		Path folder = FabricLoader.getInstance().getGameDir().resolve("backups");
		try (Stream<Path> files = Files.list(folder)) {
			return files.filter(file -> file.toString().endsWith(".zip")).count();
		} catch (IOException problem) {
			return 0;
		}
	}

	private static void write(Path file) {
		try {
			Files.writeString(file, "");
		} catch (IOException problem) {
			throw new AssertionError(problem);
		}
	}

	private static void invent(String item) {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:8787/inventions"))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString("{\"recipe\": [[\"" + item + "\", \"minecraft:stick\"]]}")).build();
		HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString()).join();
	}

	private static void check(boolean isTrue, String problem) {
		if (!isTrue) {
			throw new AssertionError(problem);
		}
	}
}
