package inventionmod.client;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

import inventionmod.InventionMod;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.player.KeyNames;
import inventionmod.screen.ScreenEffect;
import inventionmod.screen.ScreenEffectKind;

/** Shows the effects that inventions have on this player's own screen. They fade, so that nothing can flicker hard. */
public class ScreenEffectDisplay {
	private static final float ZOOM_SPEED = 0.4f;
	private static final float FADE_SPEED = 0.34f;
	private static final float TINT_SPEED = 0.15f;
	private static final float SHAKE_DEGREES = 4;
	private static final int WHITE = 0xFFFFFF;
	private static final int METER_WIDTH = 42;
	private static final int METER_HEIGHT = 5;
	private static final int METER_DISTANCE = 22;
	private static final int PANEL_LEFT = 6;
	private static final int PANEL_WIDTH = 120;
	private static final int PANEL_LINE_HEIGHT = 10;
	private static final int TICKS_BETWEEN_FILTERS = 10;

	private static final Map<ScreenEffectKind, ShownEffect> SHOWN_EFFECTS = new EnumMap<>(ScreenEffectKind.class);
	private static float zoom = 1;
	private static float oldZoom = 1;
	private static @Nullable Identifier filter;
	private static int ticksUntilNextFilter;

	/** One effect, and how visible it is while it fades in or out. */
	private static class ShownEffect {
		ScreenEffect effect;
		int ticksLeft;
		float visibility;
		float oldVisibility;
		float amount;
		int color;

		float visibility(float partialTick) {
			return Mth.lerp(partialTick, oldVisibility, visibility);
		}
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(ScreenEffect.TYPE, (effect, context) -> receive(effect));
		ClientTickEvents.END_CLIENT_TICK.register(ScreenEffectDisplay::update);
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS,
				InventionMod.id("screen_effects"), ScreenEffectDisplay::drawBehind);
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR,
				InventionMod.id("meter"), ScreenEffectDisplay::drawMeter);
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR,
				InventionMod.id("panel"), ScreenEffectDisplay::drawPanel);
	}

	public static void clear() {
		SHOWN_EFFECTS.clear();
		filter = null;
		zoom = 1;
		oldZoom = 1;
	}

	private static void receive(ScreenEffect effect) {
		ShownEffect shown = SHOWN_EFFECTS.get(effect.kind());
		if (effect.ticks() <= 0) {
			if (shown != null) {
				shown.ticksLeft = 0;
			}
			return;
		}
		if (shown == null) {
			shown = new ShownEffect();
			shown.amount = effect.amount();
			shown.color = effect.color();
			SHOWN_EFFECTS.put(effect.kind(), shown);
		}
		shown.effect = effect;
		shown.ticksLeft = effect.ticks();
	}

	private static void update(Minecraft client) {
		if (client.isPaused()) {
			return;
		}
		for (ShownEffect shown : SHOWN_EFFECTS.values()) {
			float target = shown.ticksLeft > 0 ? 1 : 0;
			float speed = shown.effect.kind() == ScreenEffectKind.TINT ? TINT_SPEED : FADE_SPEED;
			shown.oldVisibility = shown.visibility;
			shown.visibility = moveTowards(shown.visibility, target, speed);
			shown.amount = Mth.lerp(FADE_SPEED, shown.amount, shown.effect.amount());
			shown.color = ARGB.srgbLerp(TINT_SPEED, shown.color, shown.effect.color());
			shown.ticksLeft = Math.max(0, shown.ticksLeft - 1);
		}
		SHOWN_EFFECTS.values().removeIf(shown -> shown.ticksLeft == 0 && shown.visibility == 0 && shown.oldVisibility == 0);

		ShownEffect zoomEffect = SHOWN_EFFECTS.get(ScreenEffectKind.ZOOM);
		float wantedZoom = zoomEffect == null || zoomEffect.ticksLeft == 0 ? 1 : zoomEffect.effect.amount();
		oldZoom = zoom;
		zoom = Mth.lerp(ZOOM_SPEED, zoom, wantedZoom);
		updateFilter();
	}

	/** Filters cannot fade, so they change at most twice a second. */
	private static void updateFilter() {
		ShownEffect shown = SHOWN_EFFECTS.get(ScreenEffectKind.FILTER);
		Identifier wantedFilter = null;
		if (shown != null && shown.ticksLeft > 0 && ScreenEffectKind.FILTERS.contains(shown.effect.text())) {
			wantedFilter = InventionMod.id(shown.effect.text());
		}
		ticksUntilNextFilter = Math.max(0, ticksUntilNextFilter - 1);
		if (!Objects.equals(filter, wantedFilter) && ticksUntilNextFilter == 0) {
			filter = wantedFilter;
			ticksUntilNextFilter = TICKS_BETWEEN_FILTERS;
		}
	}

	public static @Nullable Identifier filter() {
		return filter;
	}

	private static float moveTowards(float value, float target, float step) {
		return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
	}

	/** Someone who looks at themselves from outside does not look through the scope. */
	private static boolean isFirstPerson() {
		Minecraft client = Minecraft.getInstance();
		return client.options.getCameraType().isFirstPerson() && client.getCameraEntity() == client.player;
	}

	/** How many times closer everything looks. 1 is normal. */
	public static float zoom(float partialTick) {
		return isFirstPerson() ? Mth.lerp(partialTick, oldZoom, zoom) : 1;
	}

	public static boolean isZoomed() {
		return isFirstPerson() && zoom > 1.1f;
	}

	/** How far the camera is turned by shaking, in degrees. The game's own setting for damage tilt makes it weaker. */
	public static float shakeAngle(float partialTick, float direction) {
		Minecraft client = Minecraft.getInstance();
		ShownEffect shake = SHOWN_EFFECTS.get(ScreenEffectKind.SHAKE);
		if (shake == null || client.level == null) {
			return 0;
		}
		float time = client.level.getGameTime() % 24_000 + partialTick;
		float wave = Mth.sin(time * 1.9f + direction) * 0.7f + Mth.sin(time * 3.1f + direction * 2) * 0.3f;
		float setting = client.options.damageTiltStrength().get().floatValue();
		return wave * SHAKE_DEGREES * shake.amount * shake.visibility(partialTick) * setting / zoom(partialTick);
	}

	private static float partialTick() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
	}

	private static void drawBehind(GuiGraphicsExtractor graphics) {
		ShownEffect tint = SHOWN_EFFECTS.get(ScreenEffectKind.TINT);
		if (tint != null) {
			float opacity = tint.amount * tint.visibility(partialTick());
			graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), ARGB.color(opacity, tint.color));
		}
		ShownEffect overlay = SHOWN_EFFECTS.get(ScreenEffectKind.OVERLAY);
		if (overlay != null && isFirstPerson()) {
			drawOverlay(graphics, overlay.effect, overlay.visibility(partialTick()));
		}
	}

	private static void drawOverlay(GuiGraphicsExtractor graphics, ScreenEffect effect, float visibility) {
		Invention.Overlay overlay = findOverlay(effect);
		Identifier picture = InventionTextures.findOverlay(effect.inventionId(), effect.text());
		if (overlay == null || picture == null) {
			return;
		}
		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();
		int side = Math.min(screenWidth, screenHeight);
		int width = overlay.fillsScreen ? screenWidth : side;
		int height = overlay.fillsScreen ? screenHeight : side;
		int left = (screenWidth - width) / 2;
		int top = (screenHeight - height) / 2;
		graphics.blit(GuiPipeline.TEXTURED, picture, left, top, 0, 0, width, height, width, height, ARGB.color(visibility, WHITE));

		// A square picture leaves room beside it, which gets the color of the picture's corner.
		int cornerColor = InventionTextures.cornerColor(overlay);
		int sideColor = ARGB.color(ARGB.alpha(cornerColor) / 255f * visibility, cornerColor);
		fillArea(graphics, 0, 0, left, screenHeight, sideColor);
		fillArea(graphics, left + width, 0, screenWidth, screenHeight, sideColor);
		fillArea(graphics, left, 0, left + width, top, sideColor);
		fillArea(graphics, left, top + height, left + width, screenHeight, sideColor);
	}

	private static void fillArea(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color) {
		if (left < right && top < bottom) {
			graphics.fill(left, top, right, bottom, color);
		}
	}

	private static Invention.@Nullable Overlay findOverlay(ScreenEffect effect) {
		Invention invention = InventionLibrary.CLIENT.findById(effect.inventionId());
		if (invention == null) {
			return null;
		}
		return invention.definition.overlays.stream()
				.filter(overlay -> overlay.id.equals(effect.text()))
				.findFirst().orElse(null);
	}

	/** Lines of text at the left side. The first line has the color that the invention chose. */
	private static void drawPanel(GuiGraphicsExtractor graphics) {
		ShownEffect panel = SHOWN_EFFECTS.get(ScreenEffectKind.PANEL);
		if (panel == null) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		float visibility = panel.visibility(partialTick());
		List<FormattedCharSequence> lines = font.split(KeyNames.fillIn(panel.effect.text()), PANEL_WIDTH);
		int firstTextLines = font.split(KeyNames.fillIn(panel.effect.text().lines().findFirst().orElse("")), PANEL_WIDTH).size();
		int width = lines.stream().mapToInt(font::width).max().orElse(0);
		int height = lines.size() * PANEL_LINE_HEIGHT;
		int top = Math.max(PANEL_LEFT, graphics.guiHeight() / 3 - height / 2);
		graphics.fill(PANEL_LEFT - 3, top - 3, PANEL_LEFT + width + 3, top + height + 1, ARGB.color(0.5f * visibility, 0));
		for (int number = 0; number < lines.size(); number++) {
			int color = number < firstTextLines ? panel.effect.color() : WHITE;
			graphics.text(font, lines.get(number), PANEL_LEFT, top + number * PANEL_LINE_HEIGHT, ARGB.color(visibility, color));
		}
	}

	/** A small bar under the crosshair, for example for ammunition or how charged something is. */
	private static void drawMeter(GuiGraphicsExtractor graphics) {
		ShownEffect meter = SHOWN_EFFECTS.get(ScreenEffectKind.METER);
		if (meter == null) {
			return;
		}
		float visibility = meter.visibility(partialTick());
		int left = (graphics.guiWidth() - METER_WIDTH) / 2;
		int top = graphics.guiHeight() / 2 + METER_DISTANCE;
		int filledWidth = Math.round((METER_WIDTH - 2) * meter.amount);
		graphics.fill(left, top, left + METER_WIDTH, top + METER_HEIGHT, ARGB.color(0.6f * visibility, 0));
		fillArea(graphics, left + 1, top + 1, left + 1 + filledWidth, top + METER_HEIGHT - 1,
				ARGB.color(visibility, meter.effect.color()));
		if (!meter.effect.text().isEmpty()) {
			graphics.centeredText(Minecraft.getInstance().font, meter.effect.text(), graphics.guiWidth() / 2,
					top + METER_HEIGHT + 3, ARGB.color(visibility, WHITE));
		}
	}
}
