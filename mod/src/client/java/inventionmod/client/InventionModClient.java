package inventionmod.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;

import inventionmod.InventionMod;
import inventionmod.ModContent;
import inventionmod.book.BookPackets.BookPart;
import inventionmod.invention.InventionLibrary;
import inventionmod.network.AxisPackets.AxesInfo;
import inventionmod.network.InventionPackets.InventAnswer;
import inventionmod.network.InventionPackets.InventionInfo;
import inventionmod.window.WindowPackets.WindowUpdate;

public class InventionModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		Registry.register(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE,
				InventionMod.id("invention"), InventedItemRenderer.Unbaked.MAP_CODEC);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModContent.ENTITY, InventedEntityRenderer::new);
		BlockEntityRenderers.register(
				(WritableRegistry<BlockEntityRendererProvider<?, ?>>) BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, ModContent.BLOCK_ENTITY,
				context -> new InventedBlockRenderer());

		InventionLibrary.CLIENT.listenForChanges(InventionTextures::upload);
		InventionLibrary.CLIENT.listenForUnknownIds(InventionQuestions::ask);
		ClientPlayNetworking.registerGlobalReceiver(InventionInfo.TYPE,
				(info, context) -> InventionQuestions.receive(context.client(), info.read()));
		ClientPlayNetworking.registerGlobalReceiver(InventAnswer.TYPE,
				(answer, context) -> InventingScreen.finishWaiting(answer.recipeKey()));
		ClientPlayNetworking.registerGlobalReceiver(AxesInfo.TYPE, (info, context) -> InventingScreen.receiveAxes(info));
		ClientPlayNetworking.registerGlobalReceiver(BookPart.TYPE, (part, context) -> InventionBookScreen.receive(part));
		// Minecraft drops waiting work when a player leaves, so the old world is forgotten when the next one starts.
		ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> {
			InventionLibrary.CLIENT.clear();
			InventionTextures.removeAll();
			InventionQuestions.clear();
			ScreenEffectDisplay.clear();
			WorldVisuals.clear();
			InventionKeys.clear();
			InventingScreen.stopWaiting();
		});
		ScreenEffectDisplay.register();
		WorldVisuals.register();
		InventionKeys.register();
		ClientPlayNetworking.registerGlobalReceiver(WindowUpdate.TYPE, (update, context) -> InventionWindowScreen.receive(update));
		MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN,
				ModContent.INVENTING_MENU, InventingScreen::new);
		MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN,
				ModContent.WINDOW_MENU, InventionWindowScreen::new);
	}
}
