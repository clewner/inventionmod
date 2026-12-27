package inventionmod.book;

import java.util.List;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

import inventionmod.InventionMod;

/** What the server tells a player who opens a Book of Inventions. */
public class BookPackets {
	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(BookPart.TYPE, BookPart.CODEC);
	}

	/** One recipe. The ingredients are listed row by row, and an empty stack is an empty slot. The axes
	 * are lines of text that say how weird, important and rare it is. */
	public record BookEntry(ItemStack result, int columns, List<ItemStack> ingredients, List<Component> axes) {
		static final StreamCodec<RegistryFriendlyByteBuf, BookEntry> CODEC = StreamCodec.composite(
				ItemStack.STREAM_CODEC, BookEntry::result,
				ByteBufCodecs.VAR_INT, BookEntry::columns,
				ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(9)), BookEntry::ingredients,
				ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(4)), BookEntry::axes,
				BookEntry::new);
	}

	/** A long book is sent in several parts. The first one opens it. */
	public record BookPart(boolean isFirst, List<BookEntry> entries) implements CustomPacketPayload {
		public static final Type<BookPart> TYPE = new Type<>(InventionMod.id("book_part"));
		static final StreamCodec<RegistryFriendlyByteBuf, BookPart> CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, BookPart::isFirst,
				BookEntry.CODEC.apply(ByteBufCodecs.list()), BookPart::entries,
				BookPart::new);

		@Override
		public Type<BookPart> type() {
			return TYPE;
		}
	}
}
