package inventionmod;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import inventionmod.book.BookPackets;
import inventionmod.code.CodeRunner;
import inventionmod.code.InventionCommands;
import inventionmod.network.AxisPackets;
import inventionmod.network.InventionPackets;
import inventionmod.player.PlayerKeys;
import inventionmod.screen.ScreenEffects;
import inventionmod.visual.VisualPackets;
import inventionmod.window.Windows;
import inventionmod.workshop.InventionServer;

public class InventionMod implements ModInitializer {
	public static final String MOD_ID = "inventionmod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModContent.register();
		InventionPackets.register();
		AxisPackets.register();
		BookPackets.register();
		ScreenEffects.register();
		VisualPackets.register();
		PlayerKeys.register();
		Windows.register();
		CodeRunner.register();
		InventionCommands.register();
		InventionServer.register();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
