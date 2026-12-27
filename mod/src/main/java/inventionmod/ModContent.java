package inventionmod;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import inventionmod.block.InventedBlock;
import inventionmod.block.InventedBlockEntity;
import inventionmod.book.InventionBookItem;
import inventionmod.entity.InventedEntity;
import inventionmod.invention.InventedRecipe;
import inventionmod.item.InventedItem;
import inventionmod.table.InventingCost;
import inventionmod.table.InventingMenu;
import inventionmod.table.InventingTableBlock;
import inventionmod.window.InventionWindowMenu;
import inventionmod.window.WindowContent;

/**
 * Minecraft fixes its lists of items, blocks and entities when it starts.
 * So the mod adds one of each, and every invention is that one thing wearing a different id.
 */
public class ModContent {
	private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, InventionMod.id("invention"));
	private static final ResourceKey<EntityType<?>> ENTITY_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, InventionMod.id("invention_entity"));

	/** Which invention an item is. */
	public static final DataComponentType<String> INVENTION_ID = DataComponentType.<String>builder()
			.persistent(Codec.STRING)
			.networkSynchronized(ByteBufCodecs.STRING_UTF8)
			.build();

	/** What the invention's script remembers on one item. */
	public static final DataComponentType<CompoundTag> INVENTION_DATA = DataComponentType.<CompoundTag>builder()
			.persistent(CompoundTag.CODEC)
			.networkSynchronized(ByteBufCodecs.TRUSTED_COMPOUND_TAG)
			.ignoreSwapAnimation()
			.build();

	public static final InventedItem ITEM = new InventedItem(new Item.Properties().setId(ITEM_KEY));

	public static final InventedBlock BLOCK = new InventedBlock(BlockBehaviour.Properties.of()
			.setId(ResourceKey.create(Registries.BLOCK, InventionMod.id("invention_block")))
			.strength(1.5F)
			.noOcclusion());

	public static final BlockEntityType<InventedBlockEntity> BLOCK_ENTITY =
			FabricBlockEntityTypeBuilder.create(InventedBlockEntity::new, BLOCK).build();

	public static final EntityType<InventedEntity> ENTITY = EntityType.Builder
			.<InventedEntity>of(InventedEntity::new, MobCategory.MISC)
			.sized(0.5F, 0.5F)
			.clientTrackingRange(6)
			.updateInterval(1)
			.build(ENTITY_KEY);

	public static final InventingTableBlock INVENTING_TABLE = new InventingTableBlock(BlockBehaviour.Properties.of()
			.setId(ResourceKey.create(Registries.BLOCK, InventionMod.id("inventing_table")))
			.strength(2.5F)
			.sound(BlockSoundSets.WOOD));

	private static final ResourceKey<Item> INVENTING_TABLE_ITEM_KEY =
			ResourceKey.create(Registries.ITEM, InventionMod.id("inventing_table"));
	public static final BlockItem INVENTING_TABLE_ITEM = new BlockItem(INVENTING_TABLE,
			new Item.Properties().setId(INVENTING_TABLE_ITEM_KEY).useBlockDescriptionPrefix());

	private static final ResourceKey<Item> BOOK_KEY = ResourceKey.create(Registries.ITEM, InventionMod.id("invention_book"));
	public static final InventionBookItem BOOK = new InventionBookItem(new Item.Properties().setId(BOOK_KEY).stacksTo(1));

	public static final ExtendedMenuType<InventingMenu, InventingCost> INVENTING_MENU =
			new ExtendedMenuType<>(InventingMenu::new, InventingCost.CODEC);

	public static final ExtendedMenuType<InventionWindowMenu, WindowContent> WINDOW_MENU =
			new ExtendedMenuType<>(InventionWindowMenu::new, WindowContent.CODEC);

	public static void register() {
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, InventionMod.id("invention_id"), INVENTION_ID);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, InventionMod.id("invention_data"), INVENTION_DATA);
		Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, ITEM);
		Registry.register(BuiltInRegistries.BLOCK, InventionMod.id("invention_block"), BLOCK);
		Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, InventionMod.id("invention_block"), BLOCK_ENTITY);
		Registry.register(BuiltInRegistries.ENTITY_TYPE, ENTITY_KEY, ENTITY);
		Registry.register(BuiltInRegistries.BLOCK, InventionMod.id("inventing_table"), INVENTING_TABLE);
		Registry.register(BuiltInRegistries.ITEM, INVENTING_TABLE_ITEM_KEY, INVENTING_TABLE_ITEM);
		Registry.register(BuiltInRegistries.ITEM, BOOK_KEY, BOOK);
		Registry.register(BuiltInRegistries.MENU, InventionMod.id("inventing_table"), INVENTING_MENU);
		Registry.register(BuiltInRegistries.MENU, InventionMod.id("window"), WINDOW_MENU);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
				.register(output -> output.insertAfter(Items.CRAFTING_TABLE, INVENTING_TABLE_ITEM, BOOK));
		Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, InventionMod.id("invented"), InventedRecipe.SERIALIZER);
	}
}
