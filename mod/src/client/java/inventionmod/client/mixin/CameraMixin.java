package inventionmod.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import inventionmod.client.ScreenEffectDisplay;

/** Lets inventions zoom and shake the view. Neither changes where the player really looks. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	private float yRot;
	@Shadow
	private float xRot;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
	private float zoomIn(float fieldOfView, float partialTicks) {
		return fieldOfView / ScreenEffectDisplay.zoom(partialTicks);
	}

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void shake(float partialTicks, CallbackInfo callback) {
		float sideways = ScreenEffectDisplay.shakeAngle(partialTicks, 0);
		float upwards = ScreenEffectDisplay.shakeAngle(partialTicks, 2);
		if (sideways != 0 || upwards != 0) {
			setRotation(yRot + sideways, xRot + upwards);
		}
	}
}
