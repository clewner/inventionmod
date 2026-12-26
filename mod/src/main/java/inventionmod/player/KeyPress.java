package inventionmod.player;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import inventionmod.InventionMod;

/** A player pressed or let go of one of the extra keys. The keys are numbered from 1. */
public record KeyPress(int key, boolean isPressed) implements CustomPacketPayload {
	public static final Type<KeyPress> TYPE = new Type<>(InventionMod.id("key_press"));
	public static final StreamCodec<RegistryFriendlyByteBuf, KeyPress> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, KeyPress::key,
			ByteBufCodecs.BOOL, KeyPress::isPressed,
			KeyPress::new);

	@Override
	public Type<KeyPress> type() {
		return TYPE;
	}
}
