package inventionmod.invention;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import inventionmod.item.InventionStacks;

/** One Minecraft recipe that stands for the recipes of all inventions. */
public class InventedRecipe extends CustomRecipe {
	private static final InventedRecipe INSTANCE = new InventedRecipe();
	public static final MapCodec<InventedRecipe> MAP_CODEC = MapCodec.unit(INSTANCE);
	public static final StreamCodec<RegistryFriendlyByteBuf, InventedRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);
	public static final RecipeSerializer<InventedRecipe> SERIALIZER = new RecipeSerializer<>(MAP_CODEC, STREAM_CODEC);

	@Override
	public boolean matches(CraftingInput input, Level level) {
		return !input.isEmpty() && InventionLibrary.SERVER.findByRecipe(RecipeShape.makeKey(input)) != null;
	}

	@Override
	public ItemStack assemble(CraftingInput input) {
		Invention invention = InventionLibrary.SERVER.findByRecipe(RecipeShape.makeKey(input));
		if (invention == null) {
			return ItemStack.EMPTY;
		}
		return InventionStacks.create(invention, invention.definition.craftedCount);
	}

	@Override
	public RecipeSerializer<InventedRecipe> getSerializer() {
		return SERIALIZER;
	}
}
