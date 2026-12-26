package inventionmod.client;

import java.util.HashMap;
import java.util.Map;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import inventionmod.client.WindowLayout.Place;
import inventionmod.player.KeyNames;
import inventionmod.window.InventionWindowMenu;
import inventionmod.window.WindowContent;
import inventionmod.window.WindowElement;
import inventionmod.window.WindowPackets.ButtonPress;
import inventionmod.window.WindowPackets.WindowUpdate;

/** The window of an invention. The invention only says what is in it, and this decides where everything goes. */
public class InventionWindowScreen extends AbstractContainerScreen<InventionWindowMenu> {
	private static final Identifier SLOT_FRAME = Identifier.withDefaultNamespace("container/slot");
	private static final int WINDOW_WIDTH = 176;
	private static final int CONTENT_WIDTH = WINDOW_WIDTH - 2 * InventionWindowMenu.LEFT;
	private static final int TITLE_HEIGHT = 18;
	private static final int BOTTOM_EDGE = 7;
	private static final int INVENTORY_HEIGHT = 76;
	private static final int DARK_TEXT = 0xFF404040;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int BLACK = 0xFF000000;
	private static final int BACKGROUND = 0xFFC6C6C6;
	private static final int LIGHT_EDGE = 0xFFFFFFFF;
	private static final int DARK_EDGE = 0xFF555555;

	private WindowLayout layout;
	private final Map<String, EditBox> inputs = new HashMap<>();
	private String shownControls = "";
	/** Where the title and the content are. The slots are below, or beside them if there is not enough room. */
	private int panelLeft;
	private int panelTop;
	private int panelHeight;

	public InventionWindowScreen(InventionWindowMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WINDOW_WIDTH, slotAreaHeight(menu));
	}

	private static int slotAreaHeight(InventionWindowMenu menu) {
		if (menu.storageSlots() == 0) {
			return 0;
		}
		int storageHeight = InventionWindowMenu.storageRows(menu.storageSlots()) * InventionWindowMenu.SLOT_SIZE;
		return storageHeight + InventionWindowMenu.GAP + INVENTORY_HEIGHT + BOTTOM_EDGE;
	}

	static void receive(WindowUpdate update) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null && client.player.containerMenu instanceof InventionWindowMenu menu
				&& menu.containerId == update.containerId()) {
			menu.setContent(update.content());
			if (client.gui.screen() instanceof InventionWindowScreen screen) {
				screen.updateContent();
			}
		}
	}

	@Override
	protected void init() {
		super.init();
		shownControls = "";
		updateContent();
	}

	/** An invention can change its window many times a second, so buttons and inputs are only made again if they changed. */
	private void updateContent() {
		layout = new WindowLayout(font, menu.content(), CONTENT_WIDTH);
		placeWindow();
		String controls = describeControls();
		if (controls.equals(shownControls)) {
			return;
		}
		shownControls = controls;

		Map<String, EditBox> oldInputs = new HashMap<>(inputs);
		inputs.clear();
		clearWidgets();
		updateSlotWidgets();
		for (Place place : layout.places()) {
			if (place.element().type.equals("button")) {
				addButton(place);
			} else if (place.element().type.equals("input")) {
				addInput(place, oldInputs.get(place.element().id));
			}
		}
	}

	private void placeWindow() {
		int contentHeight = layout.height();
		boolean hasSlots = menu.storageSlots() > 0;
		panelHeight = TITLE_HEIGHT + contentHeight + (hasSlots ? 0 : BOTTOM_EDGE);
		boolean fitsBelow = panelHeight + imageHeight <= height;
		if (fitsBelow || !hasSlots) {
			panelLeft = (width - WINDOW_WIDTH) / 2;
			panelTop = Math.max(0, (height - panelHeight - imageHeight) / 2);
			leftPos = panelLeft;
			topPos = panelTop + panelHeight;
		} else {
			panelHeight += BOTTOM_EDGE;
			panelLeft = width / 2 - WINDOW_WIDTH;
			panelTop = Math.max(0, (height - panelHeight) / 2);
			leftPos = width / 2;
			topPos = (height - imageHeight) / 2;
		}
	}

	private String describeControls() {
		StringBuilder description = new StringBuilder();
		description.append(leftPos).append(',').append(topPos);
		for (Place place : layout.places()) {
			WindowElement element = place.element();
			if (element.type.equals("button") || element.type.equals("input")) {
				description.append('\n').append(place.x()).append(',').append(place.y()).append(',').append(element.type)
						.append(',').append(element.id).append(',').append(element.text).append(',').append(element.color)
						.append(',').append(element.isDisabled);
			}
		}
		return description.toString();
	}

	private int left(Place place) {
		return panelLeft + InventionWindowMenu.LEFT + place.x();
	}

	private int top(Place place) {
		return panelTop + TITLE_HEIGHT + place.y();
	}

	private static MutableComponent textOf(WindowElement element) {
		MutableComponent text = KeyNames.fillIn(element.text);
		return element.color.isEmpty() ? text : text.withColor(InventionTextures.parseColor(element.color) & 0xFFFFFF);
	}

	private void addButton(Place place) {
		WindowElement element = place.element();
		Button button = addRenderableWidget(Button.builder(textOf(element), pressed -> press(element.id))
				.pos(left(place), top(place))
				.size(place.width(), place.height())
				.build());
		button.active = !element.isDisabled;
	}

	private void addInput(Place place, EditBox oldInput) {
		WindowElement element = place.element();
		EditBox input = new EditBox(font, left(place), top(place), place.width(), place.height(), Component.literal(element.id));
		input.setMaxLength(100);
		input.setHint(textOf(element));
		addRenderableWidget(input);
		if (oldInput != null) {
			input.setValue(oldInput.getValue());
			if (oldInput.isFocused()) {
				setFocused(input);
			}
		}
		inputs.put(element.id, input);
	}

	private void press(String buttonId) {
		Map<String, String> texts = new HashMap<>();
		inputs.forEach((id, input) -> texts.put(id, input.getValue()));
		ClientPlayNetworking.send(new ButtonPress(menu.containerId, buttonId, texts));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		if (menu.storageSlots() == 0) {
			drawPanel(graphics, panelLeft, panelTop, panelHeight);
			return;
		}
		boolean isOnePanel = panelLeft == leftPos;
		if (isOnePanel) {
			drawPanel(graphics, panelLeft, panelTop, panelHeight + imageHeight);
		} else {
			drawPanel(graphics, panelLeft, panelTop, panelHeight);
			drawPanel(graphics, leftPos, topPos - BOTTOM_EDGE, imageHeight + BOTTOM_EDGE);
		}
		for (Slot slot : menu.slots) {
			graphics.blitSprite(GuiPipeline.TEXTURED, SLOT_FRAME, leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18);
		}
	}

	private static void drawPanel(GuiGraphicsExtractor graphics, int left, int top, int height) {
		int right = left + WINDOW_WIDTH;
		int bottom = top + height;
		graphics.fill(left + 1, top, right - 1, bottom, BLACK);
		graphics.fill(left, top + 1, right, bottom - 1, BLACK);
		graphics.fill(left + 1, top + 1, right - 1, bottom - 1, DARK_EDGE);
		graphics.fill(left + 1, top + 1, right - 3, bottom - 3, LIGHT_EDGE);
		graphics.fill(left + 3, top + 3, right - 3, bottom - 3, BACKGROUND);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(-leftPos, -topPos);
		graphics.text(font, title, panelLeft + InventionWindowMenu.LEFT, panelTop + 6, DARK_TEXT, false);
		if (menu.storageSlots() > 0) {
			int storageHeight = InventionWindowMenu.storageRows(menu.storageSlots()) * InventionWindowMenu.SLOT_SIZE;
			graphics.text(font, playerInventoryTitle, leftPos + InventionWindowMenu.LEFT, topPos + storageHeight + 3, DARK_TEXT, false);
		}
		for (Place place : layout.places()) {
			drawElement(graphics, place);
		}
		graphics.pose().popMatrix();
	}

	private void drawElement(GuiGraphicsExtractor graphics, Place place) {
		switch (place.element().type) {
			case "text" -> drawText(graphics, place);
			case "meter" -> drawMeter(graphics, place);
			case "picture" -> drawPicture(graphics, place);
			case "item" -> drawItem(graphics, place);
			default -> {
				// Minecraft draws the buttons and inputs itself.
			}
		}
	}

	private void drawText(GuiGraphicsExtractor graphics, Place place) {
		int y = top(place);
		for (FormattedCharSequence line : font.split(textOf(place.element()), place.width())) {
			graphics.text(font, line, left(place), y, DARK_TEXT, false);
			y += WindowLayout.LINE_HEIGHT;
		}
	}

	private void drawMeter(GuiGraphicsExtractor graphics, Place place) {
		WindowElement element = place.element();
		int left = left(place);
		int top = top(place);
		int filledWidth = (int) Math.round((place.width() - 2) * Math.clamp(element.filled, 0, 1));
		int color = element.color.isEmpty() ? 0xFF30A030 : InventionTextures.parseColor(element.color);
		graphics.fill(left, top, left + place.width(), top + place.height(), DARK_TEXT);
		if (filledWidth > 0) {
			graphics.fill(left + 1, top + 1, left + 1 + filledWidth, top + place.height() - 1, color);
		}
		graphics.centeredText(font, KeyNames.fillIn(element.text), left + place.width() / 2, top + 2, WHITE);
	}

	private void drawPicture(GuiGraphicsExtractor graphics, Place place) {
		int size = place.height();
		int left = left(place) + (place.width() - size) / 2;
		Identifier picture = InventionTextures.find(menu.content().inventionId(), place.element().texture);
		graphics.blit(GuiPipeline.TEXTURED, picture, left, top(place), 0, 0, size, size, size, size);
	}

	private void drawItem(GuiGraphicsExtractor graphics, Place place) {
		Identifier itemId = Identifier.tryParse(place.element().item);
		if (itemId == null) {
			return;
		}
		ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(itemId), Math.clamp(place.element().count, 1, 999));
		int left = left(place) + (place.width() - place.height()) / 2;
		graphics.item(stack, left, top(place));
		graphics.itemDecorations(font, stack, left, top(place));
	}

	@Override
	protected boolean hasClickedOutside(double x, double y) {
		boolean isInPanel = x >= panelLeft && x < panelLeft + WINDOW_WIDTH && y >= panelTop && y < panelTop + panelHeight;
		return !isInPanel && super.hasClickedOutside(x, y);
	}
}
