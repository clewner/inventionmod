package inventionmod.client;

import java.util.function.Consumer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;

/** Draws an invention as an item, in the hand, on the ground and in the inventory. */
class InventedItemRenderer implements SpecialModelRenderer<Invention> {
	@Override
	public @Nullable Invention extractArgument(ItemStack stack) {
		return InventionLibrary.CLIENT.findByItem(stack);
	}

	@Override
	public void submit(@Nullable Invention invention, PoseStack poseStack, SubmitNodeCollector collector,
			int light, int overlay, boolean shimmers, int outlineColor) {
		if (invention == null) {
			return;
		}
		if (invention.definition.block != null) {
			InventionShapes.submitBlock(invention, poseStack, collector, light, overlay, shimmers);
		} else {
			InventionShapes.submitFlat(invention, poseStack, collector, light, overlay, shimmers);
		}
	}

	@Override
	public void getExtents(Consumer<Vector3fc> output) {
		output.accept(new Vector3f(0, 0, 0));
		output.accept(new Vector3f(1, 1, 1));
	}

	record Unbaked() implements SpecialModelRenderer.Unbaked<Invention> {
		static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked());

		@Override
		public SpecialModelRenderer<Invention> bake(SpecialModelRenderer.BakingContext context) {
			return new InventedItemRenderer();
		}

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}
	}
}
