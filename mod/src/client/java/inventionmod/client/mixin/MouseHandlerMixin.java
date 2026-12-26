package inventionmod.client.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import inventionmod.client.ScreenEffectDisplay;

/** Makes the mouse slower while the view is zoomed in, because small movements look large then. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
	private static final String TURN = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V";

	@ModifyArg(method = "turnPlayer", at = @At(value = "INVOKE", target = TURN), index = 0)
	private double slowDownSideways(double movement) {
		return movement / ScreenEffectDisplay.zoom(1);
	}

	@ModifyArg(method = "turnPlayer", at = @At(value = "INVOKE", target = TURN), index = 1)
	private double slowDownUpwards(double movement) {
		return movement / ScreenEffectDisplay.zoom(1);
	}
}
