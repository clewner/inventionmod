package inventionmod.code;

import java.util.List;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import inventionmod.InventionMod;
import inventionmod.ModContent;
import inventionmod.block.InventedBlockEntity;
import inventionmod.entity.InventedEntity;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.item.InventionStacks;
import inventionmod.player.KeyNames;
import inventionmod.player.PlayerKeys;
import inventionmod.screen.ScreenEffect;
import inventionmod.screen.ScreenEffectKind;
import inventionmod.screen.ScreenEffects;
import inventionmod.visual.Visuals;
import inventionmod.window.Storages;
import inventionmod.window.WindowContent;
import inventionmod.window.WindowSource;
import inventionmod.window.Windows;

/**
 * The code of an invention extends this. There is one object for the whole world, from the moment someone first has the
 * item. It is made again when the world is opened, so everything that has to last belongs in readWorldData or on the item.
 */
public abstract class InventionCode {
	private String inventionId = "";
	private MinecraftServer server;

	final void prepare(String newInventionId, MinecraftServer newServer) {
		inventionId = newInventionId;
		server = newServer;
	}

	// These run when something happens. An invention overrides the ones it needs.

	/** The world was opened, or the first player got the item, or this code was replaced by a newer version. */
	public void start() {
	}

	/** The world is closing, or the invention is switched off. Undo lasting changes here, such as changed attributes. */
	public void stop() {
	}

	/** 20 times a second, whether or not anyone holds the item. */
	public void everyTick() {
	}

	public boolean onUse(InventionEvent event) {
		return false;
	}

	/** Return true if the click did something. Otherwise onUse is called too. */
	public boolean onUseOnBlock(InventionEvent event) {
		return false;
	}

	/** A click on an entity never calls onUse too, whatever this returns. */
	public boolean onUseOnEntity(InventionEvent event) {
		return false;
	}

	public boolean onHitEntity(InventionEvent event) {
		return false;
	}

	public boolean onBreakBlock(InventionEvent event) {
		return false;
	}

	public boolean onEaten(InventionEvent event) {
		return false;
	}

	public boolean onHeldTick(InventionEvent event) {
		return false;
	}

	public boolean onWornTick(InventionEvent event) {
		return false;
	}

	public boolean onEntityTick(InventionEvent event) {
		return false;
	}

	public boolean onEntityHitBlock(InventionEvent event) {
		return false;
	}

	public boolean onEntityHitEntity(InventionEvent event) {
		return false;
	}

	/** The target right-clicked one of the entities. Return false to let them sit on it, if it can be driven. */
	public boolean onEntityUsed(InventionEvent event) {
		return false;
	}

	/** The target hit one of the entities, which never breaks by itself. Return true if that did something. */
	public boolean onEntityHurt(InventionEvent event) {
		return false;
	}

	/** The player pressed or let go of an extra key, while holding or wearing the item or riding the entity. */
	public boolean onKey(InventionEvent event) {
		return false;
	}

	/** The target pressed a button in a window that showWindow opened. */
	public boolean onButton(InventionEvent event) {
		return false;
	}

	public boolean onBlockUsed(InventionEvent event) {
		return false;
	}

	public boolean onBlockTick(InventionEvent event) {
		return false;
	}

	public boolean onBlockSteppedOn(InventionEvent event) {
		return false;
	}

	// These are for the invention to use.

	public final MinecraftServer server() {
		return server;
	}

	/** Writes a line to the game's log. */
	public final void log(String text) {
		InventionMod.LOGGER.info("[{}] {}", invention().definition.name, text);
	}

	private Invention invention() {
		Invention invention = InventionLibrary.SERVER.findById(inventionId);
		if (invention == null) {
			throw new IllegalStateException("This invention no longer exists.");
		}
		return invention;
	}

	/** Whether this is the invention's own item. */
	public final boolean isMine(@Nullable ItemStack stack) {
		return stack != null && inventionId.equals(stack.get(ModContent.INVENTION_ID));
	}

	/** Whether this is one of the invention's own entities. */
	public final boolean isMine(@Nullable Entity entity) {
		return entity instanceof InventedEntity inventedEntity && inventedEntity.inventionId().equals(inventionId);
	}

	public final boolean isMine(@Nullable InventedBlockEntity blockEntity) {
		return blockEntity != null && blockEntity.invention() == invention();
	}

	/** Hooks can run while Minecraft is still creating a creature. It has no equipment yet then. */
	private static boolean isComplete(LivingEntity creature) {
		boolean hasInventory = !(creature instanceof Player player) || player.getInventory() != null;
		return creature.equipment != null && hasInventory;
	}

	public final boolean isHeldBy(@Nullable Entity entity) {
		return entity instanceof LivingEntity creature && isComplete(creature) && (isMine(creature.getMainHandItem()) || isMine(creature.getOffhandItem()));
	}

	/** Whether the creature has the item on its head, body, legs or feet. */
	public final boolean isWornBy(@Nullable Entity entity) {
		if (!(entity instanceof LivingEntity creature) || !isComplete(creature)) {
			return false;
		}
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (slot.getType() != EquipmentSlot.Type.HAND && isMine(creature.getItemBySlot(slot))) {
				return true;
			}
		}
		return false;
	}

	/** Whether the player has the item anywhere in the inventory. */
	public final boolean isCarriedBy(Player player) {
		return isComplete(player) && player.getInventory().contains(this::isMine);
	}

	public final List<ServerPlayer> players() {
		return server.getPlayerList().getPlayers();
	}

	/** Makes one of the invention's own entities. */
	public final InventedEntity spawn(ServerLevel level, String entityId, Vec3 position, Vec3 velocity, @Nullable Player owner) {
		Invention.EntityDefinition definition = invention().findEntity(entityId);
		if (definition == null) {
			throw new IllegalArgumentException("This invention has no entity called '" + entityId + "'.");
		}
		InventedEntity entity = new InventedEntity(level, invention(), definition, owner);
		entity.snapTo(position.x, position.y, position.z);
		entity.setDeltaMovement(velocity);
		level.addFreshEntity(entity);
		return entity;
	}

	/** Makes the invention's own item, for example to give an entity back as an item. */
	public final ItemStack makeItem(int count) {
		return InventionStacks.create(invention(), count);
	}

	/** Until then, right clicks with the invention do nothing. Every invention has its own cooldown. */
	public final void startCooldown(Player player, double seconds) {
		player.getCooldowns().addCooldown(InventionMod.id("invention/" + inventionId), (int) (seconds * 20));
	}

	/** Wears the item down. It breaks when its durability is used up. */
	public final void damageItem(ItemStack stack, LivingEntity holder, int amount) {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (holder.getItemBySlot(slot) == stack) {
				stack.hurtAndBreak(amount, holder, slot);
				return;
			}
		}
	}

	/** Shows a short text above the player's hotbar. */
	public final void showMessage(Player player, String text) {
		player.sendOverlayMessage(KeyNames.fillIn(text));
	}

	/** Whether the player is pressing forward, backward, left, right, jump, sneak, sprint, key1, key2 or key3 now. */
	public final boolean isKeyDown(ServerPlayer player, String key) {
		return PlayerKeys.isPressing(player, key);
	}

	/**
	 * Opens a window for the item, entity or block of the event, or changes it if it is open already.
	 * A new window only opens during onUse, onKey, onEntityUsed and the other events that a click of the player causes.
	 */
	public final boolean showWindow(ServerPlayer player, InventionEvent event, WindowContent content) {
		return Windows.show(player, invention(), sourceOf(event), content);
	}

	/** Whether the player sees the window of this item, entity or block now. */
	public final boolean isWindowOpen(ServerPlayer player, InventionEvent event) {
		return Windows.isShowing(player, sourceOf(event));
	}

	public final void closeWindow(ServerPlayer player, InventionEvent event) {
		Windows.close(player, sourceOf(event));
	}

	private WindowSource sourceOf(InventionEvent event) {
		return new WindowSource(inventionId, event.stack(), event.entity(), event.blockEntity());
	}

	/** The items inside the item, entity or block of the event. Only the first storageSlots slots can be seen. */
	public final @Nullable Container storageOf(InventionEvent event) {
		return Storages.find(invention(), event.stack(), event.entity(), event.blockEntity());
	}

	/** A glowing line, such as a laser. Everyone near can see it. */
	public final void showBeam(ServerLevel level, Vec3 from, Vec3 to, int color, double width, double seconds) {
		Visuals.showBeam(level, from, to, color, width, seconds);
	}

	/** Shows this player the outline of an entity through walls, only while the player uses the item. */
	public final boolean showOutline(ServerPlayer player, Entity target, int color, double seconds) {
		return Visuals.showOutline(player, inventionId, target, color, seconds);
	}

	/** What the invention stored on its item. Change the copy that this gives, and write it back. */
	public final CompoundTag readData(ItemStack stack) {
		return stack.getOrDefault(ModContent.INVENTION_DATA, new CompoundTag()).copy();
	}

	public final void writeData(ItemStack stack, CompoundTag data) {
		stack.set(ModContent.INVENTION_DATA, data);
	}

	/** What the invention stored for the whole world. Change the copy that this gives, and write it back. */
	public final CompoundTag readWorldData() {
		return CodeStorage.readData(server, inventionId);
	}

	public final void writeWorldData(CompoundTag data) {
		CodeStorage.writeData(server, inventionId, data);
	}

	/** Runs a command such as "weather thunder" with the rights of a command block. */
	public final void runCommand(ServerLevel level, Vec3 position, String command) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withPosition(position)
				.withPermission(LevelBasedPermissionSet.GAMEMASTER).withSuppressedOutput(), command);
	}

	/** Makes everything look 1 to 10 times closer. Like the other screen effects, only while the player uses the item. */
	public final boolean zoom(ServerPlayer player, double times, double seconds) {
		return show(player, ScreenEffectKind.ZOOM, "", 0, Math.clamp(times, 1, 10), seconds);
	}

	/** Shows one of the invention's overlays. */
	public final boolean showOverlay(ServerPlayer player, String overlayId, double seconds) {
		return show(player, ScreenEffectKind.OVERLAY, overlayId, 0, 1, seconds);
	}

	/** The color is a number such as 0x30ff30. The opacity is at most 0.5. */
	public final boolean tintScreen(ServerPlayer player, int color, double opacity, double seconds) {
		return show(player, ScreenEffectKind.TINT, "", color, Math.clamp(opacity, 0, 0.5), seconds);
	}

	public final boolean shakeCamera(ServerPlayer player, double strength, double seconds) {
		return show(player, ScreenEffectKind.SHAKE, "", 0, Math.clamp(strength, 0, 1), seconds);
	}

	public final boolean showMeter(ServerPlayer player, double filled, int color, String text, double seconds) {
		String shortText = text.substring(0, Math.min(text.length(), 24));
		return show(player, ScreenEffectKind.METER, shortText, color, Math.clamp(filled, 0, 1), seconds);
	}

	/** Lines of text at the side of the screen. */
	public final boolean showPanel(ServerPlayer player, List<String> lines, int color, double seconds) {
		return show(player, ScreenEffectKind.PANEL, ScreenEffects.joinLines(lines), color, 1, seconds);
	}

	/** Changes the colors of everything: gray, sepia, green, warm, cold, invert, pixels or blur. */
	public final boolean showFilter(ServerPlayer player, String filter, double seconds) {
		ScreenEffectKind.checkFilter(filter);
		return show(player, ScreenEffectKind.FILTER, filter, 0, 1, seconds);
	}

	private boolean show(ServerPlayer player, ScreenEffectKind kind, String text, int color, double amount, double seconds) {
		int ticks = (int) Math.clamp(seconds * 20, 1, 12_000);
		return ScreenEffects.show(player, player, new ScreenEffect(kind, inventionId, text, color, (float) amount, ticks));
	}

	/** Reads a field of Minecraft that is not public. The type is the class that declares the field. */
	public final Object readHidden(Class<?> type, @Nullable Object object, String field) {
		return HiddenMembers.read(type, object, field);
	}

	public final void writeHidden(Class<?> type, @Nullable Object object, String field, @Nullable Object value) {
		HiddenMembers.write(type, object, field, value);
	}

	/** Calls a method of Minecraft that is not public. The type is the class that declares the method. */
	public final @Nullable Object callHidden(Class<?> type, @Nullable Object object, String method, Object... arguments) {
		return HiddenMembers.call(type, object, method, arguments);
	}
}
