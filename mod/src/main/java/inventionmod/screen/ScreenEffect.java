package inventionmod.screen;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import inventionmod.InventionMod;

/**
 * Tells a player's game to show one effect, or to stop it when there are 0 ticks.
 * The text is the overlay's id or the words under the meter. The amount is the zoom, opacity, strength or filling.
 */
public record ScreenEffect(ScreenEffectKind kind, String inventionId, String text, int color, float amount, int ticks)
		implements CustomPacketPayload {
	public static final int LONGEST_TEXT = 1000;
	public static final Type<ScreenEffect> TYPE = new Type<>(InventionMod.id("screen_effect"));
	private static final StreamCodec<ByteBuf, ScreenEffectKind> KIND = ByteBufCodecs.VAR_INT.map(
			number -> ScreenEffectKind.values()[number], ScreenEffectKind::ordinal);
	public static final StreamCodec<ByteBuf, ScreenEffect> CODEC = StreamCodec.composite(
			KIND, ScreenEffect::kind,
			ByteBufCodecs.stringUtf8(64), ScreenEffect::inventionId,
			ByteBufCodecs.stringUtf8(LONGEST_TEXT), ScreenEffect::text,
			ByteBufCodecs.INT, ScreenEffect::color,
			ByteBufCodecs.FLOAT, ScreenEffect::amount,
			ByteBufCodecs.VAR_INT, ScreenEffect::ticks,
			ScreenEffect::new);

	public static ScreenEffect stop(ScreenEffectKind kind) {
		return new ScreenEffect(kind, "", "", 0, 0, 0);
	}

	public ScreenEffect withTicks(int newTicks) {
		return new ScreenEffect(kind, inventionId, text, color, amount, newTicks);
	}

	@Override
	public Type<ScreenEffect> type() {
		return TYPE;
	}
}
