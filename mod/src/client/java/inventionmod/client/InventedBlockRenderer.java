package inventionmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import inventionmod.block.InventedBlockEntity;
import inventionmod.invention.Invention;

/** Draws placed inventions. */
class InventedBlockRenderer implements BlockEntityRenderer<InventedBlockEntity, InventedBlockRenderer.State> {
	static class State extends BlockEntityRenderState {
		@Nullable Invention invention;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(InventedBlockEntity blockEntity, State state, float partialTick, Vec3 cameraPosition,
			ModelFeatureRenderer.@Nullable CrumblingOverlay breakingOverlay) {
		BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTick, cameraPosition, breakingOverlay);
		state.invention = blockEntity.invention();
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.invention != null) {
			InventionShapes.submitBlock(state.invention, poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, false);
		}
	}
}
