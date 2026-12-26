package inventionmod.test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import inventionmod.behavior.Behavior;
import inventionmod.client.ScreenEffectDisplay;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.item.InventionStacks;
import inventionmod.screen.ScreenEffectKind;
import inventionmod.screen.ScreenEffects;

/** Looks through the demo scope in the real game. It needs workshop/demoWorkshop.py to be running. */
public class ScreenEffectsTest implements FabricClientGameTest {
	private static final String SCOPE_NAME = "Lookout Scope";
	private static final int SECONDS_40 = 800;

	@Override
	public void runTest(ClientGameTestContext context) {
		inventScope();
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			game.getConnection().waitForChunksRender();
			game.getServer().runCommand("time set noon");
			game.getServer().runCommand("kill @e[type=!player]");
			game.getServer().waitFor(server -> findScope() != null, SECONDS_40);
			context.getInput().lookAt(0, 0);
			testScope(context, game.getServer(), game.getConnection());
			testPuttingAway(context, game.getServer(), game.getConnection());
			testShaking(context, game.getServer(), game.getConnection());
			testOtherPlayers(context, game.getServer(), game.getConnection());
			testDying(context, game.getServer(), game.getConnection());
			testBrokenScript(context, game.getServer(), game.getConnection());
			holdScope(game.getServer(), game.getConnection());
			context.waitTicks(3);
			openScope(context);
		}

		// The player left while looking through the scope.
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			game.getConnection().waitForChunksRender();
			checkZoom(context, 1, "in another world");
		}
	}

	private void testScope(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		holdScope(server, connection);
		context.waitTicks(5);
		float normalFieldOfView = fieldOfView(context);
		context.takeScreenshot("scope_closed");
		openScope(context);
		context.takeScreenshot("scope_open");
		checkZoom(context, 5, "with the scope open");
		float zoomedFieldOfView = fieldOfView(context);
		check(Math.abs(normalFieldOfView / zoomedFieldOfView - 5) < 0.2,
				"The view should be 5 times closer, but went from " + normalFieldOfView + " to " + zoomedFieldOfView);
		check(server.computeOnServer(minecraftServer -> !connection.getServerPlayer().hasEffect(MobEffects.SLOWNESS)),
				"Zooming should not need slowness");

		// The game ignores the very first movement of the mouse.
		context.getInput().moveCursor(1, 0);
		context.waitTicks(2);
		float oldDirection = context.computeOnClient(client -> client.player.getYRot());
		context.getInput().moveCursor(100, 0);
		context.waitTicks(3);
		float zoomedTurn = context.computeOnClient(client -> client.player.getYRot()) - oldDirection;
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(20);
		checkZoom(context, 1, "after closing the scope");
		oldDirection = context.computeOnClient(client -> client.player.getYRot());
		context.getInput().moveCursor(100, 0);
		context.waitTicks(3);
		float normalTurn = context.computeOnClient(client -> client.player.getYRot()) - oldDirection;
		check(normalTurn > 4 * zoomedTurn && zoomedTurn > 0,
				"The mouse should turn slower while zoomed, but turned " + zoomedTurn + " and " + normalTurn);
		context.getInput().lookAt(0, 0);
	}

	private void testPuttingAway(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		openScope(context);
		checkZoom(context, 5, "before putting the scope away");
		context.getInput().pressKey(options -> options.keyHotbarSlots[4]);
		context.waitTicks(20);
		checkZoom(context, 1, "after putting the scope away");
		check(!isShowing(server, connection, ScreenEffectKind.OVERLAY), "The overlay should be gone with the scope");
		context.takeScreenshot("scope_put_away");
		context.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		context.waitTicks(20);
		checkZoom(context, 1, "after taking the scope again");
	}

	private void testShaking(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		float direction = context.computeOnClient(client -> client.player.getYRot());
		server.runOnServer(minecraftServer -> hitWithScope(connection.getServerPlayer(), connection.getServerPlayer()));
		context.waitTicks(8);
		context.takeScreenshot("scope_shaking");
		boolean isShaking = context.computeOnClient(client ->
				ScreenEffectDisplay.shakeAngle(0, 0) != 0 || ScreenEffectDisplay.shakeAngle(0, 2) != 0);
		check(isShaking, "The camera should shake");
		context.waitTicks(50);
		check(context.computeOnClient(client -> ScreenEffectDisplay.shakeAngle(0, 0)) == 0, "The shaking should stop");
		check(context.computeOnClient(client -> client.player.getYRot()) == direction, "Shaking should not turn the player");
	}

	/** On someone else, the script tries a full zoom and a strong tint for 10 minutes. Twice. */
	private void testOtherPlayers(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		SecondPlayer secondPlayer = server.computeOnServer(SecondPlayer::join);
		context.waitTicks(3);
		server.runOnServer(minecraftServer -> {
			hitWithScope(connection.getServerPlayer(), secondPlayer.player());
			hitWithScope(connection.getServerPlayer(), secondPlayer.player());
		});
		List<String> effects = server.computeOnServer(minecraftServer -> secondPlayer.listMessages().stream()
				.filter(message -> message.contains("ScreenEffect[")).toList());
		check(effects.size() == 1, "The other player should get one effect, but got " + effects);
		String effect = effects.getFirst();
		check(effect.contains("kind=TINT") && effect.contains("amount=0.25") && effect.contains("ticks=40"),
				"The other player should only get a weak, short tint, but got " + effect);
	}

	private void testDying(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runCommand("gamerule minecraft:keep_inventory true");
		server.runCommand("gamerule minecraft:immediate_respawn true");
		openScope(context);
		server.runOnServer(minecraftServer -> connection.getServerPlayer().kill(connection.getServerLevel()));
		context.waitTicks(40);
		checkZoom(context, 1, "after dying");
		boolean stillHasScope = server.computeOnServer(minecraftServer -> !connection.getServerPlayer().getMainHandItem().isEmpty());
		check(stillHasScope, "The player should still have the scope for this test to say something");
	}

	private void testBrokenScript(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		holdScope(server, connection);
		context.waitTicks(3);
		server.runOnServer(minecraftServer -> {
			connection.getServerPlayer().setShiftKeyDown(true);
			ItemStack stack = connection.getServerPlayer().getMainHandItem();
			Behavior.forItem(findScope(), connection.getServerLevel(), connection.getServerPlayer(), stack, EquipmentSlot.MAINHAND)
					.run("onUse");
			connection.getServerPlayer().setShiftKeyDown(false);
		});
		context.waitTicks(20);
		checkZoom(context, 1, "after the script failed");
		check(!isShowing(server, connection, ScreenEffectKind.TINT), "The tint should end when the script fails");
	}

	private static void inventScope() {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:8787/inventions"))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString("{\"recipe\": [[\"minecraft:glass\", \"minecraft:stick\"]]}")).build();
		HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString()).join();
	}

	private static Invention findScope() {
		return InventionLibrary.SERVER.all().stream()
				.filter(invention -> invention.definition.name.equals(SCOPE_NAME)).findFirst().orElse(null);
	}

	private static void holdScope(TestServerContext server, TestServerConnection connection) {
		server.runOnServer(minecraftServer ->
				connection.getServerPlayer().setItemInHand(InteractionHand.MAIN_HAND, InventionStacks.create(findScope(), 1)));
	}

	private static void hitWithScope(ServerPlayer player, ServerPlayer target) {
		Behavior.forItem(findScope(), player.level(), player, player.getMainHandItem(), EquipmentSlot.MAINHAND)
				.withTarget(target).run("onHitEntity");
	}

	private static void openScope(ClientGameTestContext context) {
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(25);
	}

	private static boolean isShowing(TestServerContext server, TestServerConnection connection, ScreenEffectKind kind) {
		return server.computeOnServer(minecraftServer ->
				ScreenEffects.isShowing(connection.getServerPlayer(), findScope().id, kind));
	}

	private static float fieldOfView(ClientGameTestContext context) {
		return context.computeOnClient(client -> client.gameRenderer.mainCamera().getFov());
	}

	private static void checkZoom(ClientGameTestContext context, float expected, String moment) {
		float zoom = context.computeOnClient(client -> ScreenEffectDisplay.zoom(1));
		check(Math.abs(zoom - expected) < 0.05, "The zoom should be " + expected + " " + moment + ", but is " + zoom);
	}

	private static void check(boolean isTrue, String problem) {
		if (!isTrue) {
			throw new AssertionError(problem);
		}
	}
}
