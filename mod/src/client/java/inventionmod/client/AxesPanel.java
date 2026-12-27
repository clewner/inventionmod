package inventionmod.client;

import java.util.function.Consumer;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import inventionmod.network.AxisPackets.AxesInfo;
import inventionmod.network.AxisPackets.AxesQuestion;
import inventionmod.table.AxisChoices;

/**
 * Beside the inventing table, for creative mode only: shows how rare the recipe is and what an invention was made with,
 * and lets the player choose weirdness, impact and rarity.
 */
class AxesPanel {
	private static final int WIDTH = 112;
	private static final int HEIGHT = 128;
	private static final int GAP = 4;
	/** How much room the panel needs on the right of the window. */
	static final int NEEDED_WIDTH = GAP + WIDTH;
	private static final int MARGIN = 7;
	private static final int LONGEST_RARITY = 4;

	/** The choices stay as they are when the table is opened again. */
	private static int weirdness = AxisChoices.ANY_WEIRDNESS;
	private static String impact = AxisChoices.ANY_IMPACT;
	private static String rarityText = "";
	private static @Nullable AxesInfo info;

	private final Font font;
	private final CycleButton<Integer> weirdnessButton;
	private final CycleButton<String> impactButton;
	private final EditBox rarityInput;
	private String askedRecipeKey = "";
	private int left;
	private int top;
	private boolean isVisible;

	AxesPanel(Font font, Consumer<AbstractWidget> adder) {
		this.font = font;
		int buttonWidth = WIDTH - 2 * MARGIN;
		weirdnessButton = CycleButton.<Integer>builder(AxesPanel::nameWeirdness, weirdness)
				.withValues(AxisChoices.ANY_WEIRDNESS, 1, 2, 3, 4, 5, 6)
				.create(0, 0, buttonWidth, 18, Component.translatable("inventionmod.axes.weirdness"),
						(button, value) -> weirdness = value);
		impactButton = CycleButton.<String>builder(AxesPanel::nameImpact, impact)
				.withValues(AxisChoices.ANY_IMPACT, AxisChoices.MATERIAL, "1", "2", "3", "4", "5")
				.create(0, 0, buttonWidth, 18, Component.translatable("inventionmod.axes.impact"),
						(button, value) -> impact = value);
		rarityInput = new EditBox(font, 0, 0, 50, 16, Component.translatable("inventionmod.axes.rarity"));
		rarityInput.setMaxLength(LONGEST_RARITY);
		rarityInput.setValue(rarityText);
		rarityInput.setResponder(this::changeRarity);
		rarityInput.setTooltip(Tooltip.create(Component.translatable("inventionmod.axes.rarity.tooltip")));
		adder.accept(weirdnessButton);
		adder.accept(impactButton);
		adder.accept(rarityInput);
	}

	private static Component nameWeirdness(int value) {
		return value == AxisChoices.ANY_WEIRDNESS
				? Component.translatable("inventionmod.axes.automatic") : Component.literal(String.valueOf(value));
	}

	private static Component nameImpact(String value) {
		if (value.equals(AxisChoices.ANY_IMPACT)) {
			return Component.translatable("inventionmod.axes.automatic");
		}
		return value.equals(AxisChoices.MATERIAL) ? Component.translatable("inventionmod.axes.material") : Component.literal(value);
	}

	/** Only digits are kept. */
	private void changeRarity(String text) {
		String digits = text.replaceAll("[^0-9]", "");
		rarityText = digits;
		if (!digits.equals(text)) {
			rarityInput.setValue(digits);
		}
	}

	static AxisChoices choices() {
		int rarity = rarityText.isEmpty() ? AxisChoices.ANY_RARITY : Math.min(1000, Integer.parseInt(rarityText));
		return new AxisChoices(weirdness, impact, rarity);
	}

	static void receive(AxesInfo newInfo) {
		info = newInfo;
	}

	/** An invention is ready, so what it was made with has to be asked again. */
	void askAgain() {
		askedRecipeKey = "";
	}

	/** The server checks this too. */
	static boolean isAllowed() {
		Minecraft client = Minecraft.getInstance();
		return client.player != null && client.player.isCreative();
	}

	/** Moves everything beside the window, and hides it if there is no room or the player is not in creative mode. */
	void place(int windowRight, int windowTop, int screenWidth) {
		left = windowRight + GAP;
		top = windowTop;
		isVisible = isAllowed() && windowRight + NEEDED_WIDTH <= screenWidth;
		weirdnessButton.setPosition(left + MARGIN, top + 18);
		impactButton.setPosition(left + MARGIN, top + 38);
		rarityInput.setPosition(left + WIDTH - MARGIN - rarityInput.getWidth(), top + 60);
		weirdnessButton.setVisible(isVisible);
		impactButton.setVisible(isVisible);
		rarityInput.setVisible(isVisible);
	}

	void askAbout(int containerId, String recipeKey, boolean hasIngredients) {
		if (!isVisible || recipeKey.equals(askedRecipeKey)) {
			return;
		}
		askedRecipeKey = recipeKey;
		info = null;
		if (hasIngredients) {
			ClientPlayNetworking.send(new AxesQuestion(containerId, recipeKey));
		}
	}

	boolean isVisible() {
		return isVisible;
	}

	boolean contains(double x, double y) {
		return isVisible && x >= left && x < left + WIDTH && y >= top && y < top + HEIGHT;
	}

	void draw(GuiGraphicsExtractor graphics) {
		if (!isVisible) {
			return;
		}
		Panels.draw(graphics, left, top, WIDTH, HEIGHT);
		drawLine(graphics, Component.translatable("inventionmod.axes.title"), 6);
		drawLine(graphics, Component.translatable("inventionmod.axes.rarity"), 64);

		AxesInfo shownInfo = info != null && info.recipeKey().equals(askedRecipeKey) ? info : null;
		String formulaRarity = shownInfo == null || shownInfo.rarity().isEmpty() ? "?" : shownInfo.rarity();
		rarityInput.setHint(Component.literal(formulaRarity));
		if (shownInfo != null && shownInfo.isInvented()) {
			drawLine(graphics, Component.translatable("inventionmod.axes.made_with"), 82);
			drawLine(graphics, describe("weirdness", Component.literal(shownInfo.usedWeirdness())), 93);
			drawLine(graphics, describe("impact", nameImpact(shownInfo.usedImpact())), 103);
			drawLine(graphics, describe("rarity", Component.literal(shownInfo.usedRarity())), 113);
		}
	}

	private static Component describe(String axis, Component value) {
		return Component.translatable("inventionmod.axes." + axis).append(": ").append(value);
	}

	private void drawLine(GuiGraphicsExtractor graphics, Component text, int y) {
		graphics.text(font, text, left + MARGIN, top + y, Panels.DARK_TEXT, false);
	}
}
