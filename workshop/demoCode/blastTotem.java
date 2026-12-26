package inventionmod.invented;

import inventionmod.code.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.Level;

/** Arrows of the holder explode, the holder never falls hard, and everything they hit is hurt twice as much. */
public class Code extends InventionCode {
	@After(type = AbstractArrow.class, method = "onHitBlock")
	void explodeArrow(HookCall call) {
		AbstractArrow arrow = call.self();
		if (arrow.getOwner() instanceof Player shooter && isHeldBy(shooter) && !arrow.isRemoved()) {
			arrow.level().explode(arrow, arrow.getX(), arrow.getY(), arrow.getZ(), 2, Level.ExplosionInteraction.NONE);
			arrow.discard();
			CompoundTag data = readWorldData();
			data.putInt("explosions", data.getIntOr("explosions", 0) + 1);
			writeWorldData(data);
		}
	}

	@Before(type = LivingEntity.class, method = "causeFallDamage")
	void landSoftly(HookCall call) {
		if (isHeldBy(call.self())) {
			call.cancelWith(false);
		}
	}

	@Before(type = LivingEntity.class, method = "hurtServer", parameters = {ServerLevel.class, DamageSource.class, float.class})
	void hurtMore(HookCall call) {
		DamageSource source = call.argument(1);
		float damage = call.argument(2);
		if (isHeldBy(source.getEntity())) {
			call.setArgument(2, damage * 2);
		}
	}

	@After(type = LivingEntity.class, method = "getMaxHealth")
	void addHealth(HookCall call) {
		if (isHeldBy(call.self())) {
			float health = call.result();
			call.setResult(health + 2);
		}
	}

	@Override
	public boolean onUse(InventionEvent event) {
		if (event.player() instanceof ServerPlayer player) {
			player.setExperienceLevels(readWorldData().getIntOr("explosions", 0) + 40);
		}
		return true;
	}
}
