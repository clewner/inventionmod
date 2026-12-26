package inventionmod.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import inventionmod.client.WorldVisuals;

/** Lets inventions show the outline of an entity to one player. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
	private boolean showOutline(boolean isGlowing, Entity entity) {
		return isGlowing || WorldVisuals.outlineColor(entity) != 0;
	}
}
