package inventionmod.window;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import inventionmod.InventionMod;

/** The messages about windows between a player's game and the game server. */
public class WindowPackets {
	static final int LONGEST_INPUT = 200;
	private static final int MOST_INPUTS = 60;

	/** The window that is open looks different now. */
	public record WindowUpdate(int containerId, WindowContent content) implements CustomPacketPayload {
		public static final Type<WindowUpdate> TYPE = new Type<>(InventionMod.id("window_update"));
		public static final StreamCodec<RegistryFriendlyByteBuf, WindowUpdate> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, WindowUpdate::containerId,
				WindowContent.CODEC, WindowUpdate::content,
				WindowUpdate::new);

		@Override
		public Type<WindowUpdate> type() {
			return TYPE;
		}
	}

	/** The player pressed a button. What is written in the inputs comes along. */
	public record ButtonPress(int containerId, String button, Map<String, String> inputs) implements CustomPacketPayload {
		public static final Type<ButtonPress> TYPE = new Type<>(InventionMod.id("window_button"));
		private static final StreamCodec<io.netty.buffer.ByteBuf, Map<String, String>> INPUTS = ByteBufCodecs.map(
				HashMap::new, ByteBufCodecs.stringUtf8(64), ByteBufCodecs.stringUtf8(LONGEST_INPUT), MOST_INPUTS);
		public static final StreamCodec<RegistryFriendlyByteBuf, ButtonPress> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, ButtonPress::containerId,
				ByteBufCodecs.stringUtf8(64), ButtonPress::button,
				INPUTS, ButtonPress::inputs,
				ButtonPress::new);

		@Override
		public Type<ButtonPress> type() {
			return TYPE;
		}
	}
}
