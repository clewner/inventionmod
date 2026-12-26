package inventionmod.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;

import inventionmod.InventionMod;
import inventionmod.ModContent;
import inventionmod.invention.InventionLibrary;
import inventionmod.network.InventionPackets.InventAnswer;
import inventionmod.network.InventionPackets.InventionInfo;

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
		ClientPlayNetworking.registerGlobalReceiver(InventionInfo.TYPE,
				(info, context) -> InventionLibrary.CLIENT.add(info.read()));
		ClientPlayNetworking.registerGlobalReceiver(InventAnswer.TYPE,
				(answer, context) -> InventButton.finishWaiting(answer.recipeKey()));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
			InventionLibrary.CLIENT.clear();
			InventionTextures.removeAll();
			InventButton.stopWaiting();
		}));
		InventButton.register();
	}
}
