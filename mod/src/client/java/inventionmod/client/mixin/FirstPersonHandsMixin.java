package inventionmod.client.mixin;

import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import inventionmod.client.ScreenEffectDisplay;

/** Hides the hands while zoomed in, like Minecraft does for its spyglass. */
@Mixin(FirstPersonHandsAndItems.class)
abstract class FirstPersonHandsMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void hideHands(LocalPlayer player, float partialTicks, FirstPersonHandsAndItemsRenderState state, CallbackInfo callback) {
		if (ScreenEffectDisplay.isZoomed()) {
			state.isScoping = true;
		}
	}
}
