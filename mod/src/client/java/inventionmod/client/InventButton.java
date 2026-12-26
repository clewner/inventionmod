package inventionmod.client;

import java.util.HashSet;
import java.util.Set;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.Slot;

import inventionmod.invention.RecipeShape;
import inventionmod.network.InventionPackets.InventRequest;

/** The button that appears when the items in the crafting grid make nothing. */
public class InventButton {
	private static final int HEIGHT = 16;
	/** The server needs a moment to answer after each change, so the button waits this long to avoid flickering. */
	private static final int TICKS_BEFORE_SHOWING = 5;

	/** The recipes that are being invented right now. Each one has its own place, so the player can start more. */
	private static final Set<String> WAITING_RECIPES = new HashSet<>();

	private final AbstractRecipeBookScreen<? extends AbstractCraftingMenu> screen;
	private final int leftOffset;
	private final int topOffset;
	private final Button button;
	private int ticksWithoutResult;

	private InventButton(AbstractRecipeBookScreen<? extends AbstractCraftingMenu> screen, int leftOffset, int topOffset, int width) {
		this.screen = screen;
		this.leftOffset = leftOffset;
		this.topOffset = topOffset;
		this.button = Button.builder(Component.translatable("inventionmod.button.invent"), pressedButton -> askForInvention())
				.size(width, HEIGHT)
				.tooltip(Tooltip.create(Component.translatable("inventionmod.button.tooltip")))
				.build();
	}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof CraftingScreen craftingScreen) {
				new InventButton(craftingScreen, 98, 61, 70).addToScreen();
			} else if (screen instanceof InventoryScreen inventoryScreen) {
				new InventButton(inventoryScreen, 126, 62, 46).addToScreen();
			}
		});
	}

	public static void finishWaiting(String recipeKey) {
		WAITING_RECIPES.remove(recipeKey);
	}

	public static void stopWaiting() {
		WAITING_RECIPES.clear();
	}

	private void addToScreen() {
		Screens.getWidgets(screen).add(button);
		ScreenEvents.afterTick(screen).register(tickedScreen -> countTicks());
		ScreenEvents.beforeExtract(screen).register((drawnScreen, graphics) -> update());
		update();
	}

	private void askForInvention() {
		String recipeKey = currentRecipeKey();
		WAITING_RECIPES.add(recipeKey);
		ClientPlayNetworking.send(new InventRequest(screen.getMenu().containerId, recipeKey));
	}

	private String currentRecipeKey() {
		return RecipeShape.makeKey(screen.getMenu().craftSlots.asCraftInput());
	}

	private void countTicks() {
		ticksWithoutResult = makesNothing() ? ticksWithoutResult + 1 : 0;
	}

	private boolean makesNothing() {
		AbstractCraftingMenu menu = screen.getMenu();
		boolean hasIngredients = menu.getInputGridSlots().stream().anyMatch(Slot::hasItem);
		return hasIngredients && !menu.getResultSlot().hasItem();
	}

	private void update() {
		button.setPosition(screen.leftPos + leftOffset, screen.topPos + topOffset);
		button.setVisible(makesNothing() && ticksWithoutResult >= TICKS_BEFORE_SHOWING);
		boolean isWaiting = WAITING_RECIPES.contains(currentRecipeKey());
		button.active = !isWaiting;
		button.setMessage(Component.translatable(isWaiting ? "inventionmod.button.inventing" : "inventionmod.button.invent"));
	}
}
