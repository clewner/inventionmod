package inventionmod.behavior;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import inventionmod.InventionMod;
import inventionmod.ModContent;
import inventionmod.block.InventedBlockEntity;
import inventionmod.code.CodeRunner;
import inventionmod.code.InventionEvent;
import inventionmod.entity.InventedEntity;
import inventionmod.invention.Invention;
import inventionmod.script.InventionScript;
import inventionmod.script.ScriptHandle;

/** One thing that happened to an invention, ready to be passed to its script as the event. */
public class Behavior {
	private final Invention invention;
	private final ServerLevel level;
	private final Vec3 origin;
	private @Nullable Player player;
	private @Nullable LivingEntity holder;
	private @Nullable ItemStack stack;
	private EquipmentSlot stackSlot = EquipmentSlot.MAINHAND;
	private @Nullable InventedEntity entity;
	private @Nullable Entity target;
	private @Nullable BlockPos blockPosition;
	private @Nullable BlockState blockState;
	private @Nullable Direction face;
	private @Nullable InventedBlockEntity blockEntity;
	private InventionScript script;

	private Behavior(Invention invention, ServerLevel level, Vec3 origin) {
		this.invention = invention;
		this.level = level;
		this.origin = origin;
	}

	public static Behavior forItem(Invention invention, ServerLevel level, LivingEntity holder, ItemStack stack, EquipmentSlot slot) {
		Behavior behavior = new Behavior(invention, level, holder.position());
		behavior.player = holder instanceof Player player ? player : null;
		behavior.holder = holder;
		behavior.stack = stack;
		behavior.stackSlot = slot;
		return behavior;
	}

	public static Behavior forEntity(Invention invention, ServerLevel level, InventedEntity entity) {
		Behavior behavior = new Behavior(invention, level, entity.position());
		behavior.player = entity.findOwner();
		behavior.entity = entity;
		return behavior;
	}

	public static Behavior forBlock(Invention invention, ServerLevel level, InventedBlockEntity blockEntity, @Nullable Player player) {
		Behavior behavior = new Behavior(invention, level, Vec3.atCenterOf(blockEntity.getBlockPos()));
		behavior.player = player;
		behavior.blockPosition = blockEntity.getBlockPos();
		behavior.blockEntity = blockEntity;
		return behavior;
	}

	public Behavior withTarget(Entity target) {
		this.target = target;
		return this;
	}

	public Behavior withBlock(BlockPos position) {
		this.blockPosition = position;
		return this;
	}

	public Behavior withBlockState(BlockState state) {
		this.blockState = state;
		return this;
	}

	public Behavior withFace(Direction face) {
		this.face = face;
		return this;
	}

	/** Runs one function of the code and the script. Returns true only if one of them returned true. */
	public boolean run(String functionName) {
		boolean isHandledByCode = CodeRunner.handleEvent(invention, functionName, createCodeEvent());
		return runScript(functionName) || isHandledByCode;
	}

	private InventionEvent createCodeEvent() {
		return new InventionEvent(level, player, holder, stack, entity, target, blockPosition, blockState, face, blockEntity);
	}

	private boolean runScript(String functionName) {
		if (!invention.scriptFunctions.contains(functionName)) {
			return false;
		}
		return ScriptRunner.run(invention, loadedScript -> {
			script = loadedScript;
			return loadedScript.call(functionName, createEvent());
		});
	}

	private ScriptHandle createEvent() {
		ScriptHandle event = new ScriptHandle(script);
		addObject(event, "world", new WorldHandle(this).create());
		addObject(event, "player", player == null ? null : handleOf(player));
		addObject(event, "item", stack == null ? null : createItemHandle());
		addObject(event, "entity", entity == null ? null : handleOf(entity));
		addObject(event, "target", target == null ? null : handleOf(target));
		addObject(event, "blockData", blockEntity == null ? null : ScriptData.createHandle(script, blockEntity));
		event.addValue("position", () -> blockPosition == null ? null : GameLookup.toScript(blockPosition));
		event.addValue("face", () -> face == null ? null : face.getName());
		event.addValue("blockId", () -> blockState == null ? null : BuiltInRegistries.BLOCK.getKey(blockState.getBlock()).toString());
		return event;
	}

	private static void addObject(ScriptHandle event, String name, @Nullable ScriptHandle object) {
		event.addValue(name, () -> object);
	}

	private ScriptHandle createItemHandle() {
		ScriptHandle handle = new ScriptHandle(script);
		handle.addValue("count", stack::getCount);
		handle.addFunction("damage", arguments -> {
			stack.hurtAndBreak(arguments.integerBetween(0, 0, 5000), holder, stackSlot);
			return null;
		});
		handle.addFunction("consume", arguments -> {
			stack.consume(arguments.integerBetween(0, 0, 64), holder);
			return null;
		});
		ScriptHandle data = ScriptData.createHandle(script, new ScriptData.Storage() {
			@Override
			public CompoundTag read() {
				return stack.getOrDefault(ModContent.INVENTION_DATA, new CompoundTag());
			}

			@Override
			public void write(CompoundTag newData) {
				if (!stack.isEmpty()) {
					stack.set(ModContent.INVENTION_DATA, newData);
				}
			}
		});
		handle.addValue("data", () -> data);
		return handle;
	}

	ScriptHandle handleOf(Entity someEntity) {
		return new CreatureHandle(this, someEntity).create();
	}

	/** The living entities that this invention made for the player. With no entity id, it finds every kind. */
	List<InventedEntity> findOwnedEntities(@Nullable String entityId) {
		List<InventedEntity> found = new ArrayList<>();
		for (InventedEntity candidate : InventedEntity.allIn(level)) {
			boolean isSameInvention = candidate.inventionId().equals(invention.id);
			boolean isSameKind = entityId == null || candidate.entityId().equals(entityId);
			boolean hasSameOwner = player == null ? !candidate.hasOwner() : candidate.isOwnedBy(player);
			if (isSameInvention && isSameKind && hasSameOwner && !candidate.isRemoved()) {
				found.add(candidate);
			}
		}
		return found;
	}

	Identifier cooldownGroup() {
		return InventionMod.id("invention/" + invention.id);
	}

	Invention invention() {
		return invention;
	}

	ServerLevel level() {
		return level;
	}

	Vec3 origin() {
		return origin;
	}

	@Nullable Player player() {
		return player;
	}

	InventionScript script() {
		return script;
	}
}
