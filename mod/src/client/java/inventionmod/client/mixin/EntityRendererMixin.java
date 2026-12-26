package inventionmod.client.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import inventionmod.client.WorldVisuals;

/** Gives the outlines of inventions their own color. */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void colorOutline(Entity entity, EntityRenderState state, float partialTicks, CallbackInfo callback) {
		int color = WorldVisuals.outlineColor(entity);
		if (color != 0) {
			state.outlineColor = color;
		}
	}
}
