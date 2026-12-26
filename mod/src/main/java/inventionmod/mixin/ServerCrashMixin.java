package inventionmod.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import inventionmod.code.CodeSwitch;

/** Remembers a crash, so that the code of inventions stays off when the world is opened again. */
@Mixin(MinecraftServer.class)
abstract class ServerCrashMixin {
	@Inject(method = "runServer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/MinecraftServer;onServerCrash(Lnet/minecraft/CrashReport;)V"))
	private void noticeCrash(CallbackInfo callback) {
		CodeSwitch.noticeCrash();
	}
}
