package inventionmod.screen;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

import inventionmod.player.InventionUse;

/**
 * Keeps track of the effects on each player's screen, and ends them when the item is put away, the player dies
 * or the script fails. That way nobody gets stuck with one, whatever the script does.
 */
public class ScreenEffects {
	private static final float STRONGEST_TINT_FOR_OTHERS = 0.25f;
	private static final float STRONGEST_SHAKE_FOR_OTHERS = 0.4f;
	private static final int LONGEST_TINT_FOR_OTHERS = 2 * 20;
	private static final int LONGEST_SHAKE_FOR_OTHERS = 20;
	private static final int TICKS_BETWEEN_EFFECTS_FROM_OTHERS = 5 * 20;
	/** An effect that goes on is sent again this long before the player's game would end it. */
	private static final int TICKS_TO_SEND_AHEAD = 5;

	private static final int LONGEST_PANEL_TEXT = 300;

	private static final Map<UUID, Map<ScreenEffectKind, ActiveEffect>> ACTIVE_EFFECTS = new HashMap<>();
	/** When someone else's invention may next do something to this player's screen. */
	private static final Map<UUID, Long> NEXT_EFFECT_FROM_OTHERS = new HashMap<>();

	private static class ActiveEffect {
		ScreenEffect effect;
		boolean needsItem;
		boolean isStopped;
		long endTick;
		/** The end that the player's game knows about. */
		long sentEndTick;
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(ScreenEffect.TYPE, ScreenEffect.CODEC);
		ServerTickEvents.END_SERVER_TICK.register(ScreenEffects::update);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ACTIVE_EFFECTS.remove(handler.player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			ACTIVE_EFFECTS.clear();
			NEXT_EFFECT_FROM_OTHERS.clear();
		});
	}

	/**
	 * Shows an effect to a player, caused by another player or by a thing without an owner if there is no causer.
	 * Returns false if it is not allowed. Players can do what they like to their own screen while they hold, wear or ride
	 * the invention, but only weak and short things to someone else's.
	 */
	public static boolean show(ServerPlayer player, @Nullable Player causer, ScreenEffect effect) {
		if (!player.isAlive()) {
			return false;
		}
		boolean isRider = InventionUse.isRiding(player, effect.inventionId());
		if (isRider || player == causer && InventionUse.isUsing(player, effect.inventionId())) {
			start(player, effect, true);
			return true;
		}
		return showFromOthers(player, causer, effect);
	}

	private static boolean showFromOthers(ServerPlayer player, @Nullable Player causer, ScreenEffect effect) {
		boolean isTint = effect.kind() == ScreenEffectKind.TINT;
		boolean isShake = effect.kind() == ScreenEffectKind.SHAKE;
		boolean isAllowed = causer == null || causer == player || causer.canHarmPlayer(player);
		long now = player.level().getServer().getTickCount();
		boolean isTooSoon = now < NEXT_EFFECT_FROM_OTHERS.getOrDefault(player.getUUID(), 0L);
		if (!(isTint || isShake) || !isAllowed || isTooSoon || effectsOf(player).containsKey(effect.kind())) {
			return false;
		}
		float strongest = isTint ? STRONGEST_TINT_FOR_OTHERS : STRONGEST_SHAKE_FOR_OTHERS;
		int longest = isTint ? LONGEST_TINT_FOR_OTHERS : LONGEST_SHAKE_FOR_OTHERS;
		NEXT_EFFECT_FROM_OTHERS.put(player.getUUID(), now + TICKS_BETWEEN_EFFECTS_FROM_OTHERS);
		start(player, new ScreenEffect(effect.kind(), effect.inventionId(), effect.text(), effect.color(),
				Math.min(effect.amount(), strongest), Math.min(effect.ticks(), longest)), false);
		return true;
	}

	private static void start(ServerPlayer player, ScreenEffect effect, boolean needsItem) {
		long now = player.level().getServer().getTickCount();
		ActiveEffect known = effectsOf(player).get(effect.kind());
		ActiveEffect active = new ActiveEffect();
		active.effect = effect;
		active.needsItem = needsItem;
		active.endTick = now + effect.ticks();
		effectsOf(player).put(effect.kind(), active);

		// Many scripts ask for the same thing every tick, and the player's game does not need to hear that every time.
		boolean isSame = known != null && !known.isStopped && known.effect.withTicks(0).equals(effect.withTicks(0));
		if (isSame && known.sentEndTick <= active.endTick) {
			active.sentEndTick = known.sentEndTick;
		} else {
			send(player, active, now);
		}
	}

	private static void send(ServerPlayer player, ActiveEffect active, long now) {
		active.sentEndTick = active.endTick;
		ServerPlayNetworking.send(player, active.effect.withTicks((int) (active.endTick - now)));
	}

	/** Whether this invention is showing this kind of effect to this player now. */
	public static boolean isShowing(ServerPlayer player, String inventionId, ScreenEffectKind kind) {
		ActiveEffect active = effectsOf(player).get(kind);
		return active != null && !active.isStopped && active.effect.inventionId().equals(inventionId);
	}

	public static void stop(ServerPlayer player, String inventionId, ScreenEffectKind kind) {
		if (isShowing(player, inventionId, kind)) {
			effectsOf(player).remove(kind);
			ServerPlayNetworking.send(player, ScreenEffect.stop(kind));
		}
	}

	/** The invention's script failed or was replaced, so it may never end its effects by itself. */
	public static void stopAllOf(String inventionId) {
		for (Map<ScreenEffectKind, ActiveEffect> effects : ACTIVE_EFFECTS.values()) {
			for (ActiveEffect active : effects.values()) {
				if (active.effect.inventionId().equals(inventionId)) {
					active.isStopped = true;
				}
			}
		}
	}

	private static void update(MinecraftServer server) {
		long now = server.getTickCount();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			effectsOf(player).entrySet().removeIf(entry -> {
				ActiveEffect active = entry.getValue();
				boolean isPutAway = active.needsItem && !InventionUse.isUsing(player, active.effect.inventionId());
				if (active.isStopped || isPutAway || !player.isAlive() || now >= active.endTick) {
					ServerPlayNetworking.send(player, ScreenEffect.stop(entry.getKey()));
					return true;
				}
				boolean endsTooEarly = active.sentEndTick < active.endTick;
				if (endsTooEarly && now >= active.sentEndTick - TICKS_TO_SEND_AHEAD) {
					send(player, active, now);
				}
				return false;
			});
		}
	}

	private static Map<ScreenEffectKind, ActiveEffect> effectsOf(ServerPlayer player) {
		return ACTIVE_EFFECTS.computeIfAbsent(player.getUUID(), playerId -> new EnumMap<>(ScreenEffectKind.class));
	}

	/** The text of a panel. Text that is much too long is cut off. */
	public static String joinLines(List<String> lines) {
		String text = String.join("\n", lines);
		return text.substring(0, Math.min(text.length(), LONGEST_PANEL_TEXT));
	}
}
