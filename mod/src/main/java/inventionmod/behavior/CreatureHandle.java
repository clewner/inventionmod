package inventionmod.behavior;

import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import net.minecraft.core.Holder;

import inventionmod.ModContent;
import inventionmod.entity.InventedEntity;
import inventionmod.item.InventionStacks;
import inventionmod.player.KeyNames;
import inventionmod.player.PlayerKeys;
import inventionmod.script.ScriptArguments;
import inventionmod.script.ScriptHandle;
import inventionmod.script.ScriptPosition;
import inventionmod.script.ScriptProblem;
import inventionmod.window.WindowContent;
import inventionmod.window.WindowSource;
import inventionmod.window.Windows;

/** Everything a script can do with a creature, a player or one of its own entities. */
class CreatureHandle {
	private static final double FASTEST_SPEED = 4;
	private static final double FARTHEST_TELEPORT = 128;
	private static final double FARTHEST_VIEW = 128;
	// The game itself does not go higher than these.
	private static final double MOST_DAMAGE = 2048;
	private static final double MOST_HEALTH = 1024;
	private static final int HIGHEST_EFFECT_LEVEL = 256;
	private static final double FARTHEST_RIDER = 16;

	private final Behavior behavior;
	private final Entity entity;

	CreatureHandle(Behavior behavior, Entity entity) {
		this.behavior = behavior;
		this.entity = entity;
	}

	ScriptHandle create() {
		ScriptHandle handle = new ScriptHandle(behavior.script());
		addDescription(handle);
		addMovement(handle);
		addHealth(handle);
		if (entity instanceof InventedEntity inventedEntity) {
			addInventedEntity(handle, inventedEntity);
		} else {
			handle.addFunction("remove", arguments -> {
				throw new ScriptProblem("Only your own entities can be removed.");
			});
		}
		if (entity instanceof ServerPlayer player) {
			addPlayer(handle, player);
		}
		return handle;
	}

	static Vec3 readVelocity(ScriptArguments arguments, int index) {
		Vec3 velocity = GameLookup.toVector(arguments.position(index));
		double speed = velocity.length();
		return speed > FASTEST_SPEED ? velocity.scale(FASTEST_SPEED / speed) : velocity;
	}

	private void addDescription(ScriptHandle handle) {
		handle.addValue("id", () -> entity.getUUID().toString());
		handle.addValue("type", () -> BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
		handle.addValue("name", () -> entity.getName().getString());
		handle.addValue("position", () -> GameLookup.toScript(entity.position()));
		handle.addValue("eyePosition", () -> GameLookup.toScript(entity.getEyePosition()));
		handle.addValue("velocity", () -> GameLookup.toScript(entity.getDeltaMovement()));
		handle.addValue("lookDirection", () -> GameLookup.toScript(entity.getLookAngle()));
		handle.addValue("isPlayer", () -> entity instanceof Player);
		handle.addValue("isAlive", entity::isAlive);
		handle.addValue("isOnGround", entity::onGround);
		handle.addValue("isInWater", entity::isInWater);
		handle.addValue("isSneaking", entity::isShiftKeyDown);
		handle.addValue("vehicle", () -> entity.getVehicle() == null ? null : behavior.handleOf(entity.getVehicle()));
		handle.addValue("riders", () -> entity.getPassengers().stream().map(behavior::handleOf).toList());
	}

	private void addMovement(ScriptHandle handle) {
		handle.addFunction("setVelocity", arguments -> {
			changeVelocity(readVelocity(arguments, 0));
			return null;
		});
		handle.addFunction("push", arguments -> {
			changeVelocity(entity.getDeltaMovement().add(readVelocity(arguments, 0)));
			return null;
		});
		handle.addFunction("teleport", arguments -> {
			Vec3 position = GameLookup.toVector(arguments.position(0));
			boolean isTooFar = position.distanceTo(entity.position()) > FARTHEST_TELEPORT;
			if (isTooFar || !behavior.level().getWorldBorder().isWithinBounds(position)) {
				throw new ScriptProblem("teleport can move at most " + (int) FARTHEST_TELEPORT + " blocks.");
			}
			entity.teleportTo(position.x, position.y, position.z);
			entity.resetFallDistance();
			return null;
		});
	}

	private void changeVelocity(Vec3 velocity) {
		entity.setDeltaMovement(velocity);
		entity.needsSync = true;
		// Players move themselves, so their game has to be told about the change.
		entity.syncVelocity = true;
	}

	private void addHealth(ScriptHandle handle) {
		handle.addValue("health", () -> entity instanceof LivingEntity creature ? creature.getHealth() : 0);
		handle.addValue("maxHealth", () -> entity instanceof LivingEntity creature ? creature.getMaxHealth() : 0);
		handle.addFunction("damage", arguments -> {
			float amount = (float) arguments.numberBetween(0, 0, MOST_DAMAGE);
			ServerLevel level = behavior.level();
			Player player = behavior.player();
			boolean isAnotherPlayer = entity instanceof Player && player != null && entity != player;
			if (isAnotherPlayer && !player.canHarmPlayer((Player) entity)) {
				return false;
			}
			return entity.hurtServer(level,
					player == null ? level.damageSources().magic() : level.damageSources().indirectMagic(player, player), amount);
		});
		handle.addFunction("heal", arguments -> {
			if (entity instanceof LivingEntity creature) {
				creature.heal((float) arguments.numberBetween(0, 0, MOST_HEALTH));
			}
			return null;
		});
		handle.addFunction("setOnFire", arguments -> {
			entity.igniteForSeconds((float) arguments.numberBetween(0, 0, 3600));
			return null;
		});
		handle.addFunction("addEffect", arguments -> {
			Holder<MobEffect> effect = GameLookup.find(BuiltInRegistries.MOB_EFFECT, "effect", arguments.text(0));
			int ticks = (int) (arguments.numberBetween(1, 0, 3600) * 20);
			int level = arguments.has(2) ? arguments.integerBetween(2, 1, HIGHEST_EFFECT_LEVEL) : 1;
			if (entity instanceof LivingEntity creature) {
				creature.addEffect(new MobEffectInstance(effect, ticks, level - 1), behavior.player());
			}
			return null;
		});
	}

	private void addInventedEntity(ScriptHandle handle, InventedEntity inventedEntity) {
		handle.addValue("entityId", inventedEntity::entityId);
		handle.addValue("age", inventedEntity::age);
		ScriptHandle data = ScriptData.createHandle(behavior.script(), inventedEntity);
		handle.addValue("data", () -> data);
		handle.addFunction("setTexture", arguments -> {
			inventedEntity.setTexture(arguments.text(0));
			return null;
		});
		handle.addValue("driver", () -> {
			LivingEntity driver = inventedEntity.getControllingPassenger();
			return driver == null ? null : behavior.handleOf(driver);
		});
		handle.addValue("speed", () -> inventedEntity.getDeltaMovement().length() * 20);
		handle.addFunction("setDrivePower", arguments -> {
			inventedEntity.setDrivePower(arguments.number(0));
			return null;
		});
		handle.addFunction("addRider", arguments -> {
			Entity rider = behavior.findCreature(arguments, 0);
			boolean isNear = rider != null && rider.distanceTo(inventedEntity) <= FARTHEST_RIDER;
			// Nobody else can put a player on something.
			boolean isWilling = !(rider instanceof Player player) || Windows.isClicking(player);
			return isNear && isWilling && rider instanceof LivingEntity && rider.startRiding(inventedEntity);
		});
		handle.addFunction("ejectRiders", arguments -> {
			inventedEntity.ejectPassengers();
			return null;
		});
		handle.addFunction("lookAt", arguments -> {
			inventedEntity.bodyMovement().lookAt(GameLookup.toVector(arguments.position(0)));
			return null;
		});
		handle.addFunction("remove", arguments -> {
			inventedEntity.discard();
			return null;
		});
	}

	private void addWindow(ScriptHandle handle, ServerPlayer player) {
		WindowSource source = behavior.windowSource();
		handle.addFunction("openWindow", arguments -> {
			WindowContent content = WindowContent.read(behavior.script().writeJson(arguments.raw(0)));
			return Windows.show(player, behavior.invention(), source, content);
		});
		handle.addFunction("isWindowOpen", arguments -> Windows.isShowing(player, source));
		handle.addFunction("closeWindow", arguments -> {
			Windows.close(player, source);
			return null;
		});
	}

	private void addPlayer(ScriptHandle handle, ServerPlayer player) {
		handle.addFunction("giveItem", arguments -> {
			Item item = GameLookup.find(BuiltInRegistries.ITEM, "item", arguments.text(0)).value();
			int count = arguments.has(1) ? arguments.integerBetween(1, 1, 64) : 1;
			player.handleExtraItemsCreatedOnUse(new ItemStack(item, count));
			return null;
		});
		handle.addFunction("giveInvention", arguments -> {
			ItemStack stack = InventionStacks.create(behavior.invention(), arguments.integerBetween(0, 1, 64));
			if (arguments.has(1)) {
				stack.set(ModContent.INVENTION_DATA, ScriptData.readObject(arguments.raw(1)));
			}
			player.handleExtraItemsCreatedOnUse(stack);
			return null;
		});
		handle.addFunction("showMessage", arguments -> {
			String text = arguments.text(0);
			player.sendOverlayMessage(KeyNames.fillIn(text.substring(0, Math.min(text.length(), 200))));
			return null;
		});
		handle.addFunction("startCooldown", arguments -> {
			int ticks = (int) (arguments.numberBetween(0, 0, 3600) * 20);
			player.getCooldowns().addCooldown(behavior.cooldownGroup(), ticks);
			return null;
		});
		handle.addFunction("addFood", arguments -> {
			player.getFoodData().eat(arguments.integerBetween(0, 0, 20), 0);
			return null;
		});
		handle.addFunction("addExperience", arguments -> {
			player.giveExperiencePoints(arguments.integerBetween(0, 0, 100_000));
			return null;
		});
		handle.addFunction("isKeyDown", arguments -> PlayerKeys.isPressing(player, arguments.text(0)));
		addWindow(handle, player);
		new ScreenFunctions(behavior, player).addTo(handle);
		handle.addFunction("lookingAtBlock", arguments -> lookingAtBlock(player, arguments));
		handle.addFunction("lookingAtCreature", arguments -> lookingAtCreature(player, arguments));
		handle.addFunction("ownedEntities", arguments -> {
			if (player != behavior.player()) {
				return List.of();
			}
			return behavior.findOwnedEntities(arguments.text(0)).stream().map(behavior::handleOf).toList();
		});
	}

	private BlockHitResult findBlockInView(ServerPlayer player, double distance) {
		Vec3 start = player.getEyePosition();
		Vec3 end = start.add(player.getLookAngle().scale(distance));
		return player.level().clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
	}

	private Object lookingAtBlock(ServerPlayer player, ScriptArguments arguments) {
		BlockHitResult hit = findBlockInView(player, arguments.numberBetween(0, 0, FARTHEST_VIEW));
		if (hit.getType() == HitResult.Type.MISS) {
			return null;
		}
		ScriptPosition position = GameLookup.toScript(hit.getBlockPos());
		ScriptHandle result = new ScriptHandle(behavior.script());
		result.addValue("position", () -> position);
		result.addValue("face", () -> hit.getDirection().getName());
		return result;
	}

	private Object lookingAtCreature(ServerPlayer player, ScriptArguments arguments) {
		double distance = arguments.numberBetween(0, 0, FARTHEST_VIEW);
		Vec3 start = player.getEyePosition();
		Vec3 end = findBlockInView(player, distance).getLocation();
		AABB searchArea = new AABB(start, end).inflate(1);
		EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, start, end, searchArea,
				target -> target instanceof LivingEntity && target.isAlive() && !target.isSpectator(), distance * distance);
		return hit == null ? null : behavior.handleOf(hit.getEntity());
	}
}
