package inventionmod.item;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

import inventionmod.ModContent;
import inventionmod.behavior.Behavior;
import inventionmod.block.InventedBlockEntity;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.workshop.InventionServer;

/** The one item behind all inventions. It passes everything that happens to the invention's script. */
public class InventedItem extends Item {
	/**
	 * After a right click on a block or creature, the player's game also sends a normal right click.
	 * This remembers who already had their click handled, and when.
	 */
	private final Map<UUID, Long> handledClicks = new HashMap<>();

	public InventedItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		Invention invention = InventionLibrary.of(level).findByItem(stack);
		if (invention == null) {
			return InteractionResult.PASS;
		}
		if (stack.has(DataComponents.CONSUMABLE)) {
			return super.use(level, player, hand);
		}
		if (!invention.hasFunction("onUse")) {
			return super.use(level, player, hand);
		}
		if (level instanceof ServerLevel serverLevel) {
			if (wasClickHandled(player, level)) {
				return InteractionResult.PASS;
			}
			Behavior.forItem(invention, serverLevel, player, stack, hand.asEquipmentSlot()).withClicker(player).run("onUse");
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Player player = context.getPlayer();
		ItemStack stack = context.getItemInHand();
		Invention invention = InventionLibrary.of(context.getLevel()).findByItem(stack);
		if (invention == null || player == null || !(context.getLevel() instanceof ServerLevel level)) {
			return InteractionResult.PASS;
		}

		boolean isHandled;
		if (invention.definition.block != null) {
			isHandled = placeBlock(invention, new BlockPlaceContext(context));
		} else {
			isHandled = Behavior.forItem(invention, level, player, stack, context.getHand().asEquipmentSlot())
					.withBlock(context.getClickedPos())
					.withFace(context.getClickedFace())
					.withClicker(player)
					.run("onUseOnBlock");
		}
		if (!isHandled) {
			return InteractionResult.PASS;
		}
		handledClicks.put(player.getUUID(), level.getGameTime());
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
		Invention invention = InventionLibrary.of(player.level()).findByItem(stack);
		if (invention == null || !invention.hasFunction("onUseOnEntity")) {
			return InteractionResult.PASS;
		}
		if (player.level() instanceof ServerLevel level) {
			Behavior.forItem(invention, level, player, stack, hand.asEquipmentSlot())
					.withTarget(target)
					.withClicker(player)
					.run("onUseOnEntity");
			handledClicks.put(player.getUUID(), level.getGameTime());
		}
		return InteractionResult.SUCCESS;
	}

	private boolean wasClickHandled(Player player, Level level) {
		Long handledTime = handledClicks.remove(player.getUUID());
		return handledTime != null && level.getGameTime() - handledTime <= 1;
	}

	private static boolean placeBlock(Invention invention, BlockPlaceContext context) {
		Level level = context.getLevel();
		BlockPos position = context.getClickedPos();
		Player player = context.getPlayer();
		BlockState state = ModContent.BLOCK.defaultBlockState();

		boolean hasRoom = level.isUnobstructed(state, position, CollisionContext.placementContext(player));
		if (!context.canPlace() || !hasRoom || !level.setBlock(position, state, 11)) {
			return false;
		}
		if (level.getBlockEntity(position) instanceof InventedBlockEntity blockEntity) {
			blockEntity.setInventionId(invention.id);
		}
		state.getSounds(level).placeSound().ifPresent(
				sound -> level.playSound(null, position, sound, SoundSource.BLOCKS, 1, 0.8F));
		context.getItemInHand().consume(1, player);
		return true;
	}

	@Override
	public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		Invention invention = InventionLibrary.of(attacker.level()).findByItem(stack);
		if (invention != null && attacker.level() instanceof ServerLevel level) {
			Behavior.forItem(invention, level, attacker, stack, EquipmentSlot.MAINHAND).withTarget(target).run("onHitEntity");
		}
	}

	@Override
	public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos position, LivingEntity miner) {
		Invention invention = InventionLibrary.of(level).findByItem(stack);
		if (invention != null && level instanceof ServerLevel serverLevel) {
			Behavior.forItem(invention, serverLevel, miner, stack, EquipmentSlot.MAINHAND)
					.withBlock(position)
					.withBlockState(state)
					.run("onBreakBlock");
		}
		return super.mineBlock(stack, level, state, position, miner);
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity eater) {
		Invention invention = InventionLibrary.of(level).findByItem(stack);
		ItemStack remaining = super.finishUsingItem(stack, level, eater);
		if (invention != null && level instanceof ServerLevel serverLevel) {
			Behavior.forItem(invention, serverLevel, eater, remaining, EquipmentSlot.MAINHAND).run("onEaten");
		}
		return remaining;
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
		Invention invention = InventionLibrary.SERVER.findByItem(stack);
		if (invention == null || !(owner instanceof ServerPlayer player)) {
			return;
		}
		InventionServer.showOwned(player, invention.id);
		if (slot == null) {
			return;
		}
		boolean isHeld = slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND;
		String functionName = isHeld ? "onHeldTick" : "onWornTick";
		if (invention.hasFunction(functionName)) {
			Behavior.forItem(invention, level, player, stack, slot).run(functionName);
		}
	}
}
