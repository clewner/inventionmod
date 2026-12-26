package inventionmod.client.mixin;

import java.util.ArrayList;
import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import inventionmod.client.ScreenEffectDisplay;

/** Adds the color filter of an invention to the ones that Minecraft shows. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
	@ModifyReturnValue(method = "getActivePostEffects", at = @At("RETURN"))
	private List<Identifier> addFilter(List<Identifier> postEffects) {
		Identifier filter = ScreenEffectDisplay.filter();
		if (filter == null) {
			return postEffects;
		}
		List<Identifier> allEffects = new ArrayList<>(postEffects);
		allEffects.add(filter);
		return allEffects;
	}
}
