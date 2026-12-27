package inventionmod.behavior;

import java.util.Comparator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import inventionmod.entity.InventedEntity;
import inventionmod.invention.Invention;
import inventionmod.script.ScriptArguments;
import inventionmod.script.ScriptHandle;
import inventionmod.script.ScriptPosition;
import inventionmod.script.ScriptProblem;
import inventionmod.visual.Visuals;

/** Everything a script can do with the world. */
class WorldHandle {
	private static final double FARTHEST_REACH = 128;
	private static final int MOST_ENTITIES_PER_PLAYER = 32;
	private static final double STRONGEST_EXPLOSION = 20;

	private final Behavior behavior;
	private final ServerLevel level;
	private final @Nullable Player player;

	WorldHandle(Behavior behavior) {
		this.behavior = behavior;
		this.level = behavior.level();
		this.player = behavior.player();
	}

	ScriptHandle create() {
		ScriptHandle handle = new ScriptHandle(behavior.script());
		handle.addValue("time", level::getGameTime);
		handle.addValue("isDay", level::isBrightOutside);
		handle.addValue("isRaining", level::isRaining);
		handle.addValue("dimension", () -> level.dimension().identifier().toString());

		handle.addFunction("random", arguments -> level.getRandom().nextDouble());
		handle.addFunction("randomInteger", this::randomInteger);

		handle.addFunction("getBlock", arguments ->
				BuiltInRegistries.BLOCK.getKey(level.getBlockState(readLoadedBlock(arguments, 0)).getBlock()).toString());
		handle.addFunction("isAir", arguments -> level.getBlockState(readLoadedBlock(arguments, 0)).isAir());
		handle.addFunction("isWater", arguments -> level.getFluidState(readLoadedBlock(arguments, 0)).is(FluidTags.WATER));
		handle.addFunction("isSolid", arguments -> {
			BlockPos position = readLoadedBlock(arguments, 0);
			return !level.getBlockState(position).getCollisionShape(level, position).isEmpty();
		});
		handle.addFunction("setBlock", this::setBlock);
		handle.addFunction("breakBlock", this::breakBlock);
		handle.addFunction("growPlant", this::growPlant);

		handle.addFunction("spawn", this::spawn);
		handle.addFunction("summon", this::summon);
		handle.addFunction("dropItem", this::dropItem);
		handle.addFunction("dropLoot", this::dropLoot);
		handle.addFunction("creaturesNear", this::creaturesNear);

		handle.addFunction("playSound", this::playSound);
		handle.addFunction("showParticles", this::showParticles);
		handle.addFunction("showBeam", this::showBeam);
		handle.addFunction("strikeLightning", this::strikeLightning);
		handle.addFunction("explode", this::explode);
		return handle;
	}

	private Object randomInteger(ScriptArguments arguments) {
		int lowest = arguments.integerBetween(0, -1_000_000, 1_000_000);
		int highest = arguments.integerBetween(1, lowest, 1_000_000);
		return lowest + level.getRandom().nextInt(highest - lowest + 1);
	}

	/** Scripts only work near where they happen, so that they never load far away parts of the world. */
	private Vec3 readNearPosition(ScriptArguments arguments, int index) {
		Vec3 position = GameLookup.toVector(arguments.position(index));
		if (position.distanceTo(behavior.origin()) > FARTHEST_REACH) {
			throw new ScriptProblem("That position is more than " + (int) FARTHEST_REACH + " blocks away.");
		}
		return position;
	}

	private BlockPos readLoadedBlock(ScriptArguments arguments, int index) {
		BlockPos position = BlockPos.containing(readNearPosition(arguments, index));
		if (!level.isLoaded(position)) {
			throw new ScriptProblem("That part of the world is not loaded.");
		}
		return position;
	}

	private boolean mayChange(BlockPos position) {
		if (!level.isInWorldBounds(position) || level.getBlockState(position).getDestroySpeed(level, position) < 0) {
			return false;
		}
		return player == null || (player.mayBuild() && level.mayInteract(player, position));
	}

	private Object setBlock(ScriptArguments arguments) {
		BlockPos position = readLoadedBlock(arguments, 0);
		Block block = GameLookup.find(BuiltInRegistries.BLOCK, "block", arguments.text(1)).value();
		BlockState state = block.defaultBlockState();
		boolean isUnbreakable = state.getDestroySpeed(level, position) < 0;
		if (isUnbreakable || !mayChange(position)) {
			return false;
		}
		return level.setBlockAndUpdate(position, state);
	}

	private Object breakBlock(ScriptArguments arguments) {
		BlockPos position = readLoadedBlock(arguments, 0);
		return mayChange(position) && level.destroyBlock(position, true, player);
	}

	private Object growPlant(ScriptArguments arguments) {
		BlockPos position = readLoadedBlock(arguments, 0);
		return mayChange(position) && BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), level, position);
	}

	private Object spawn(ScriptArguments arguments) {
		String entityId = arguments.text(0);
		Invention.EntityDefinition definition = behavior.invention().findEntity(entityId);
		if (definition == null) {
			throw new ScriptProblem("This invention has no entity called '" + entityId + "'.");
		}
		Vec3 position = readNearPosition(arguments, 1);
		if (behavior.findOwnedEntities(null).size() >= MOST_ENTITIES_PER_PLAYER) {
			throw new ScriptProblem("There are already " + MOST_ENTITIES_PER_PLAYER + " entities. Remove some first.");
		}

		InventedEntity entity = new InventedEntity(level, behavior.invention(), definition, player);
		entity.snapTo(position.x, position.y, position.z);
		if (arguments.has(2)) {
			entity.setDeltaMovement(CreatureHandle.readVelocity(arguments, 2));
		}
		level.addFreshEntity(entity);
		return behavior.handleOf(entity);
	}

	private Object summon(ScriptArguments arguments) {
		EntityType<?> type = GameLookup.find(BuiltInRegistries.ENTITY_TYPE, "creature", arguments.text(0)).value();
		BlockPos position = readLoadedBlock(arguments, 1);
		if (!type.canSummon()) {
			throw new ScriptProblem("'" + arguments.text(0) + "' cannot be summoned.");
		}
		Entity entity = type.spawn(level, position, EntitySpawnReason.MOB_SUMMONED);
		return entity == null ? null : behavior.handleOf(entity);
	}

	private Object dropItem(ScriptArguments arguments) {
		Item item = GameLookup.find(BuiltInRegistries.ITEM, "item", arguments.text(0)).value();
		int count = arguments.integerBetween(1, 1, 64);
		drop(new ItemStack(item, count), readNearPosition(arguments, 2));
		return null;
	}

	private void drop(ItemStack stack, Vec3 position) {
		ItemEntity itemEntity = new ItemEntity(level, position.x, position.y, position.z, stack);
		itemEntity.setDefaultPickUpDelay();
		level.addFreshEntity(itemEntity);
	}

	private Object dropLoot(ScriptArguments arguments) {
		String tableId = arguments.text(0);
		Vec3 position = readNearPosition(arguments, 1);
		ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, GameLookup.parseId(tableId));
		LootTable table = level.getServer().reloadableRegistries().getLootTable(key);
		if (table == LootTable.EMPTY) {
			throw new ScriptProblem("There is no loot table called '" + tableId + "'.");
		}

		LootParams.Builder parameters = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, position);
		if (table.getParamSet() == LootContextParamSets.FISHING) {
			parameters.withParameter(LootContextParams.TOOL, new ItemStack(Items.FISHING_ROD));
		} else if (table.getParamSet() != LootContextParamSets.CHEST) {
			throw new ScriptProblem("Only fishing and chest loot tables can be used, and '" + tableId + "' is not one.");
		}
		table.getRandomItems(parameters.create(table.getParamSet()), stack -> drop(stack, position));
		return null;
	}

	private Object creaturesNear(ScriptArguments arguments) {
		Vec3 position = readNearPosition(arguments, 0);
		double radius = arguments.numberBetween(1, 0, 32);
		List<LivingEntity> creatures = level.getEntitiesOfClass(LivingEntity.class,
				AABB.ofSize(position, radius * 2, radius * 2, radius * 2),
				creature -> creature.isAlive() && !creature.isSpectator() && creature.distanceToSqr(position) <= radius * radius);
		return creatures.stream()
				.sorted(Comparator.comparingDouble(creature -> creature.distanceToSqr(position)))
				.limit(100)
				.map(behavior::handleOf)
				.toList();
	}

	private Object playSound(ScriptArguments arguments) {
		SoundEvent sound = GameLookup.find(BuiltInRegistries.SOUND_EVENT, "sound", arguments.text(0)).value();
		Vec3 position = readNearPosition(arguments, 1);
		float volume = arguments.has(2) ? (float) arguments.numberBetween(2, 0, 4) : 1;
		float pitch = arguments.has(3) ? (float) arguments.numberBetween(3, 0.5, 2) : 1;
		level.playSound(null, position.x, position.y, position.z, sound, SoundSource.PLAYERS, volume, pitch);
		return null;
	}

	private Object showParticles(ScriptArguments arguments) {
		ParticleType<?> type = GameLookup.find(BuiltInRegistries.PARTICLE_TYPE, "particle", arguments.text(0)).value();
		if (!(type instanceof ParticleOptions particle)) {
			throw new ScriptProblem("The particle '" + arguments.text(0) + "' needs extra settings, so it cannot be used.");
		}
		Vec3 position = readNearPosition(arguments, 1);
		int count = arguments.has(2) ? arguments.integerBetween(2, 1, 200) : 1;
		double spread = arguments.has(3) ? arguments.numberBetween(3, 0, 16) : 0;
		double speed = arguments.has(4) ? arguments.numberBetween(4, 0, 4) : 0;
		level.sendParticles(particle, position.x, position.y, position.z, count, spread, spread, spread, speed);
		return null;
	}

	private Object showBeam(ScriptArguments arguments) {
		Vec3 from = readNearPosition(arguments, 0);
		Vec3 to = GameLookup.toVector(arguments.position(1));
		int color = ScreenFunctions.readColor(arguments, 2);
		double width = arguments.has(3) ? arguments.number(3) : 0.1;
		double seconds = arguments.has(4) ? arguments.number(4) : 0.3;
		Visuals.showBeam(level, from, to, color, width, seconds);
		return null;
	}

	private Object strikeLightning(ScriptArguments arguments) {
		EntityTypes.LIGHTNING_BOLT.spawn(level, readLoadedBlock(arguments, 0), EntitySpawnReason.TRIGGERED);
		return null;
	}

	private Object explode(ScriptArguments arguments) {
		Vec3 position = readNearPosition(arguments, 0);
		float power = (float) arguments.numberBetween(1, 0, STRONGEST_EXPLOSION);
		boolean mayBreakBlocks = arguments.isTrue(2) && mayChange(BlockPos.containing(position));
		level.explode(player, position.x, position.y, position.z, power,
				mayBreakBlocks ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
		return null;
	}
}
