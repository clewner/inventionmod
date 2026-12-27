package inventionmod.client;

import java.util.HashSet;
import java.util.Set;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.CraftingRecipeBookComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import inventionmod.invention.RecipeShape;
import inventionmod.network.AxisPackets.AxesInfo;
import inventionmod.network.InventionPackets.InventRequest;
import inventionmod.table.InventingCost;
import inventionmod.table.InventingMenu;

/** The window of the inventing table: a crafting table with a payment slot and the Invent button. */
public class InventingScreen extends AbstractRecipeBookScreen<InventingMenu> {
	private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("textures/gui/container/crafting_table.png");
	private static final Identifier SLOT_FRAME = Identifier.withDefaultNamespace("container/slot");
	private static final Identifier DIAMOND_OUTLINE = Identifier.withDefaultNamespace("container/slot/diamond");
	private static final int BACKGROUND_SIZE = 256;
	private static final int ENOUGH_LEVELS_COLOR = 0xFF80FF20;
	private static final int TOO_FEW_LEVELS_COLOR = 0xFFFF6060;
	/** The server needs a moment to answer after each change, so the button waits this long to avoid flickering. */
	private static final int TICKS_BEFORE_SHOWING = 5;

	/** The recipes that are being invented right now. Each one has its own place, so the player can start more. */
	private static final Set<String> WAITING_RECIPES = new HashSet<>();

	private final CraftingRecipeBookComponent recipeBook;
	private Button inventButton;
	private Button showAxesButton;
	private AxesPanel axesPanel;
	private @Nullable Component shownTooltip;
	private int ticksWithoutResult;

	public InventingScreen(InventingMenu menu, Inventory inventory, Component title) {
		this(menu, new CraftingRecipeBookComponent(menu), inventory, title);
	}

	private InventingScreen(InventingMenu menu, CraftingRecipeBookComponent recipeBook, Inventory inventory, Component title) {
		super(menu, recipeBook, inventory, title);
		this.recipeBook = recipeBook;
	}

	public static void finishWaiting(String recipeKey) {
		WAITING_RECIPES.remove(recipeKey);
		if (Minecraft.getInstance().gui.screen() instanceof InventingScreen screen) {
			screen.axesPanel.askAgain();
		}
	}

	public static void stopWaiting() {
		WAITING_RECIPES.clear();
	}

	@Override
	protected void init() {
		super.init();
		titleLabelX = 29;
		shownTooltip = null;
		inventButton = addRenderableWidget(
				Button.builder(Component.translatable("inventionmod.button.invent"), button -> askForInvention())
						.size(52, 16)
						.build());
		showAxesButton = addRenderableWidget(
				Button.builder(Component.translatable("inventionmod.button.axes"), button -> closeRecipeBook())
						.size(42, 13)
						.tooltip(Tooltip.create(Component.translatable("inventionmod.button.axes.tooltip")))
						.build());
		axesPanel = new AxesPanel(font, this::addRenderableWidget);
		updateButton();
		placeAxesPanel();
	}

	/** Moves the window to the left if the panel would not fit beside it, as on a small screen or with a big interface. */
	@Override
	public void updateScreenPositions() {
		super.updateScreenPositions();
		int highestLeft = Math.max(0, width - imageWidth - AxesPanel.NEEDED_WIDTH);
		if (AxesPanel.isAllowed() && !recipeBook.isVisible() && leftPos > highestLeft) {
			leftPos = highestLeft;
			updateSlotWidgets();
		}
	}

	/** Opening Minecraft's own recipe book moves the window, so this has to follow. If the book takes up the room of the
	 * panel, there is a button to get it back. */
	private void placeAxesPanel() {
		axesPanel.place(leftPos + imageWidth, topPos, width);
		showAxesButton.setPosition(leftPos + imageWidth - 7 - showAxesButton.getWidth(), topPos + 3);
		showAxesButton.setVisible(AxesPanel.isAllowed() && !axesPanel.isVisible() && recipeBook.isVisible());
	}

	/** For the tests. */
	public int leftEdge() {
		return leftPos;
	}

	public int topEdge() {
		return topPos;
	}

	private void closeRecipeBook() {
		recipeBook.setVisible(false);
		rebuildWidgets();
	}

	static void receiveAxes(AxesInfo info) {
		AxesPanel.receive(info);
	}

	@Override
	protected boolean hasClickedOutside(double x, double y) {
		return !axesPanel.contains(x, y) && super.hasClickedOutside(x, y);
	}

	@Override
	protected ScreenPosition getRecipeBookButtonPosition() {
		return new ScreenPosition(leftPos + 5, height / 2 - 49);
	}

	@Override
	public void containerTick() {
		super.containerTick();
		ticksWithoutResult = makesNothing() ? ticksWithoutResult + 1 : 0;
		axesPanel.askAbout(menu.containerId, currentRecipeKey(), hasIngredients());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		updateButton();
		placeAxesPanel();
		super.extractRenderState(graphics);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		graphics.blit(GuiPipeline.TEXTURED, BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight, BACKGROUND_SIZE, BACKGROUND_SIZE);

		int slotX = leftPos + InventingMenu.PAYMENT_X;
		int slotY = topPos + InventingMenu.PAYMENT_Y;
		graphics.blitSprite(GuiPipeline.TEXTURED, SLOT_FRAME, slotX - 1, slotY - 1, 18, 18);
		boolean isEmpty = !menu.paymentSlot().hasItem();
		if (isEmpty && menu.cost().item() == Items.DIAMOND) {
			graphics.blitSprite(GuiPipeline.TEXTURED, DIAMOND_OUTLINE, slotX, slotY, 16, 16);
		}
		axesPanel.draw(graphics);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		super.extractLabels(graphics);
		int levels = menu.cost().levels();
		if (levels == 0 || minecraft.player.hasInfiniteMaterials()) {
			return;
		}
		Component text = Component.translatable("inventionmod.cost.levels", levels);
		int color = minecraft.player.experienceLevel >= levels ? ENOUGH_LEVELS_COLOR : TOO_FEW_LEVELS_COLOR;
		graphics.text(font, text, imageWidth - 8 - font.width(text), titleLabelY, color, true);
	}

	private void askForInvention() {
		String recipeKey = currentRecipeKey();
		WAITING_RECIPES.add(recipeKey);
		ClientPlayNetworking.send(new InventRequest(menu.containerId, recipeKey, AxesPanel.choices()));
	}

	private String currentRecipeKey() {
		return RecipeShape.makeKey(menu.craftSlots.asCraftInput());
	}

	private boolean makesNothing() {
		return hasIngredients() && !menu.getResultSlot().hasItem();
	}

	private boolean hasIngredients() {
		return menu.getInputGridSlots().stream().anyMatch(Slot::hasItem);
	}

	private void updateButton() {
		boolean isWaiting = WAITING_RECIPES.contains(currentRecipeKey());
		boolean canPay = menu.canPay(minecraft.player);
		inventButton.setPosition(leftPos + 118, topPos + 60);
		inventButton.setVisible(makesNothing() && ticksWithoutResult >= TICKS_BEFORE_SHOWING);
		boolean hasEnoughItems = RecipeShape.hasEnoughIngredients(menu.craftSlots.asCraftInput());
		inventButton.active = !isWaiting && canPay && hasEnoughItems;
		inventButton.setMessage(Component.translatable(isWaiting ? "inventionmod.button.inventing" : "inventionmod.button.invent"));

		Component tooltip = hasEnoughItems
				? makeCostTooltip(isWaiting || canPay)
				: Component.translatable("inventionmod.button.one_item");
		if (!tooltip.equals(shownTooltip)) {
			shownTooltip = tooltip;
			inventButton.setTooltip(Tooltip.create(tooltip));
		}
	}

	private Component makeCostTooltip(boolean hasEnough) {
		InventingCost cost = menu.cost();
		MutableComponent tooltip = Component.translatable("inventionmod.button.tooltip");
		tooltip.append(" ").append(Component.translatable("inventionmod.button.cost",
				cost.itemCount(), cost.item().getDefaultInstance().getHoverName(), cost.levels()));
		if (!hasEnough) {
			tooltip.append(" ").append(Component.translatable("inventionmod.button.too_little"));
		}
		return tooltip;
	}
}
